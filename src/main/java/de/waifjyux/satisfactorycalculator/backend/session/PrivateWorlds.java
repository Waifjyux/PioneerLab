package de.waifjyux.satisfactorycalculator.backend.session;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Private worlds ("private sessions") and the profiles that own them. A browser keeps a random key (the view's Owner:
 * cookie + localStorage); its SHA-256 hash names the profile file, so the key is never stored here. A profile lists at
 * most {@link #MAX_WORLDS} private worlds and {@link #MAX_TOGETHER} Plan together sessions. Only the profile that
 * lists a world can open it (no password). The key can be copied to another browser ("device code") or replaced.
 * <p>
 * Files: {@code <worlds.dir>/<uuid>.json} ({id, created, lastUsed, save}) and {@code <profiles.dir>/<hash>.json}
 * ({id, created, lastUsed, worlds, together}), by default in sub folders of the Plan together sessions folder (same
 * volume / owner on the server). Changes are written every save-seconds (60), worlds leave the memory an hour after
 * the last access, files nobody used for delete-days (730 = two years) are deleted (file time = last use).
 */
@Component
public class PrivateWorlds {

    public static final int MAX_WORLDS = 10;
    public static final int MAX_TOGETHER = 20;

    private static final Logger LOG = LoggerFactory.getLogger(PrivateWorlds.class);
    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final SecureRandom RANDOM = new SecureRandom();

    /** Something the pioneer can not do right now (limit reached), the message is shown as it is. */
    public static class LimitException extends RuntimeException {
        LimitException(String message) {
            super(message);
        }
    }

    private final Path worldsDir;
    private final Path profilesDir;
    private final Duration unloadAfter;
    private final Duration deleteAfter;
    private final int maxWorlds;
    private final int maxProfiles;
    private final Map<String, PrivateWorld> worlds = new ConcurrentHashMap<>();
    private final Map<String, Profile> profiles = new ConcurrentHashMap<>();  // by key hash

    public PrivateWorlds(@Value("${pioneerlab.worlds.dir:${pioneerlab.sessions.dir:sessions}/private}") String worldsDir,
                         @Value("${pioneerlab.profiles.dir:${pioneerlab.sessions.dir:sessions}/profiles}") String profilesDir,
                         @Value("${pioneerlab.worlds.unload-minutes:60}") long unloadMinutes,
                         @Value("${pioneerlab.worlds.delete-days:730}") long deleteDays,
                         @Value("${pioneerlab.worlds.max:20000}") int maxWorlds,
                         @Value("${pioneerlab.profiles.max:50000}") int maxProfiles) {
        this.worldsDir = Path.of(worldsDir);
        this.profilesDir = Path.of(profilesDir);
        this.unloadAfter = Duration.ofMinutes(unloadMinutes);
        this.deleteAfter = Duration.ofDays(deleteDays);
        this.maxWorlds = maxWorlds;
        this.maxProfiles = maxProfiles;
    }

    // ---------- Keys ----------

    // a new random key for a browser (256 bit, url safe)
    public static String newKey() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    // the key as typed / pasted (spaces and line breaks removed), null if it can not be one
    public static String cleanKey(String key) {
        if (key == null) {
            return null;
        }
        String clean = key.replaceAll("\\s+", "");
        return KEY.matcher(clean).matches() ? clean : null;
    }

    static String hash(String key) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(key.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    // ---------- Profiles ----------

    // the profile of this key, null if the key is not valid or has no profile (yet)
    public Profile profile(String key) {
        String clean = cleanKey(key);
        if (clean == null) {
            return null;
        }
        Profile profile = profiles.computeIfAbsent(hash(clean), this::readProfile);
        if (profile != null) {
            profile.touch();
        }
        return profile;
    }

    // the profile of this key, made when there is none yet (written right away)
    public Profile profileOrCreate(String key) {
        String clean = cleanKey(key);
        if (clean == null) {
            throw new IllegalArgumentException("Not a key");
        }
        Profile existing = profile(clean);
        if (existing != null) {
            return existing;
        }
        if (count(profilesDir) >= maxProfiles) {
            throw new LimitException("PioneerLab can not store more worlds right now, please try again later");
        }
        String hash = hash(clean);
        Profile profile = profiles.computeIfAbsent(hash, h -> {
            Instant now = Instant.now();
            Profile p = new Profile(UUID.randomUUID().toString(), h, now, now);
            p.setDirty(true);
            return p;
        });
        synchronized (profile) {
            writeProfile(profile);
        }
        return profile;
    }

    // a new key for the profile: the old one (e.g. given to somebody by mistake) does not work any more
    public String changeKey(Profile profile) {
        String key = newKey();
        String hash = hash(key);
        synchronized (profile) {
            String old = profile.getKeyHash();
            profile.setKeyHash(hash);
            profile.setDirty(true);
            if (!writeProfile(profile)) {
                profile.setKeyHash(old);
                throw new LimitException("The new code could not be stored, please try again later");
            }
            profiles.put(hash, profile);
            profiles.remove(old);
            try {
                Files.deleteIfExists(profileFile(old));
            } catch (IOException ex) {
                LOG.warn("Can not delete old profile file: {}", ex.getMessage());
            }
        }
        return key;
    }

    // "use a code from another browser": the worlds / sessions of this browser (current, may be null) move to the
    // profile of the code, so both browsers share them. Null if the code belongs to nobody
    public Profile merge(Profile current, String otherKey) {
        Profile target = profile(otherKey);
        if (target == null || target == current) {
            return target;
        }
        if (current == null) {
            return target;
        }
        synchronized (target) {
            synchronized (current) {
                List<Profile.Entry> worldsAfter = union(target.worlds(), current.worlds());
                List<Profile.Entry> togetherAfter = union(target.together(), current.together());
                if (worldsAfter.size() > MAX_WORLDS) {
                    throw new LimitException("Together that would be " + worldsAfter.size() + " worlds, at most "
                            + MAX_WORLDS + " are possible. Delete some first.");
                }
                if (togetherAfter.size() > MAX_TOGETHER) {
                    throw new LimitException("Together that would be " + togetherAfter.size() + " Plan together "
                            + "sessions, at most " + MAX_TOGETHER + " are possible. Leave some first.");
                }
                target.worlds().clear();
                target.worlds().addAll(worldsAfter);
                target.together().clear();
                target.together().addAll(togetherAfter);
                target.setDirty(true);
                writeProfile(target);
                current.worlds().clear();
                current.together().clear();
                profiles.remove(current.getKeyHash());
                try {
                    Files.deleteIfExists(profileFile(current.getKeyHash()));
                } catch (IOException ex) {
                    LOG.warn("Can not delete merged profile file: {}", ex.getMessage());
                }
            }
        }
        return target;
    }

    private static List<Profile.Entry> union(List<Profile.Entry> a, List<Profile.Entry> b) {
        List<Profile.Entry> all = new ArrayList<>(a);
        b.stream().filter(e -> all.stream().noneMatch(x -> x.id().equals(e.id()))).forEach(all::add);
        return all;
    }

    // entries whose world / session is gone (deleted after a long time, file lost) leave the lists
    public void cleanup(Profile profile, Predicate<String> sessionExists) {
        synchronized (profile) {
            boolean changed = false;
            for (Profile.Entry e : List.copyOf(profile.worlds())) {
                if (!worlds.containsKey(e.id()) && !Files.isRegularFile(worldFile(e.id()))) {
                    changed |= profile.remove(profile.worlds(), e.id());
                }
            }
            for (Profile.Entry e : List.copyOf(profile.together())) {
                if (!sessionExists.test(e.id())) {
                    changed |= profile.remove(profile.together(), e.id());
                }
            }
            if (changed) {
                writeProfile(profile);
            }
        }
    }

    // ---------- Private worlds ----------

    // a new private world of the profile (written right away)
    public PrivateWorld create(Profile profile, String json, String name) {
        synchronized (profile) {
            if (profile.worlds().size() >= MAX_WORLDS) {
                throw new LimitException("You have " + MAX_WORLDS + " worlds already. Delete one in the world menu "
                        + "(next to the world name) to make room.");
            }
            if (count(worldsDir) >= maxWorlds) {
                throw new LimitException("PioneerLab can not store more worlds right now, please try again later");
            }
            PrivateWorld world = PrivateWorld.create(json);
            if (!writeWorld(world)) {
                throw new LimitException("The world could not be stored on the server, please try again later");
            }
            worlds.put(world.getId(), world);
            profile.put(profile.worlds(), world.getId(), name, true);
            writeProfile(profile);
            return world;
        }
    }

    // the world, only for the profile that owns it; null otherwise (or when it does not exist)
    public PrivateWorld open(Profile profile, String id) {
        String key = PlanSessions.normalize(id);
        if (profile == null || key == null || !profile.hasWorld(key)) {
            return null;
        }
        PrivateWorld world = worlds.computeIfAbsent(key, this::readWorld);
        if (world == null) {
            return null;
        }
        world.used();
        profile.put(profile.worlds(), key, null, true);
        return world;
    }

    // the owner changed the world: the new state (written within a minute); returns the world object that is in use
    // now (after an unload / reload it is another one), null when the world was deleted
    public PrivateWorld update(Profile profile, PrivateWorld world, String json, String name) {
        if (world.isDeleted() || profile == null || !profile.hasWorld(world.getId())) {
            return null;
        }
        PrivateWorld current = worlds.compute(world.getId(), (id, loaded) -> loaded != null ? loaded : world);
        if (!current.set(json)) {
            return null;
        }
        profile.put(profile.worlds(), world.getId(), name, true);
        return current;
    }

    // deleted for good (file + entry); false if the profile does not own it
    public boolean delete(Profile profile, String id) {
        synchronized (profile) {
            if (!profile.remove(profile.worlds(), id)) {
                return false;
            }
            writeProfile(profile);
        }
        PrivateWorld loaded = worlds.remove(id);
        if (loaded != null) {
            loaded.markDeleted();
        }
        try {
            Files.deleteIfExists(worldFile(id));
        } catch (IOException ex) {
            LOG.warn("Can not delete private world {}: {}", id, ex.getMessage());
        }
        return true;
    }

    // ---------- Plan together sessions of a profile ----------

    // the session is in the list of the profile (joined / hosted); at the limit only sessions that are in it already
    public void addTogether(Profile profile, String sessionId, String name) {
        synchronized (profile) {
            if (!profile.hasTogether(sessionId) && profile.together().size() >= MAX_TOGETHER) {
                throw new LimitException("You are in " + MAX_TOGETHER + " Plan together sessions already. Leave one in "
                        + "the world menu (next to the world name) to join another.");
            }
            if (profile.put(profile.together(), sessionId, name, true)) {
                writeProfile(profile);
            }
        }
    }

    public boolean canAddTogether(Profile profile, String sessionId) {
        return profile == null || profile.hasTogether(sessionId) || profile.getTogether().size() < MAX_TOGETHER;
    }

    // a session of the list was opened / renamed (nothing if it is not in the list)
    public void touchTogether(Profile profile, String sessionId, String name) {
        if (profile != null && profile.hasTogether(sessionId)) {
            profile.put(profile.together(), sessionId, name, true);
        }
    }

    public void removeTogether(Profile profile, String sessionId) {
        synchronized (profile) {
            if (profile.remove(profile.together(), sessionId)) {
                writeProfile(profile);
            }
        }
    }

    // ---------- Keeping ----------

    // the day the world is deleted if nobody opens it before
    public java.time.LocalDate deleteDate(Instant lastUsed) {
        return lastUsed.plus(deleteAfter).atZone(java.time.ZoneId.systemDefault()).toLocalDate();
    }

    public long deleteDays() {
        return deleteAfter.toDays();
    }

    int loadedWorlds() {
        return worlds.size();
    }

    // changed worlds / profiles are written, the ones nobody used for an hour leave the memory
    @Scheduled(fixedDelayString = "PT${pioneerlab.sessions.save-seconds:60}S", initialDelay = 30_000)
    public void saveAndUnload() {
        Instant limit = Instant.now().minus(unloadAfter);
        for (PrivateWorld world : List.copyOf(worlds.values())) {
            if (world.isDirty()) {
                writeWorld(world);
            }
            worlds.computeIfPresent(world.getId(), (id, w) -> w == world && !w.isDirty()
                    && w.getLastAccess().isBefore(limit) ? null : w);
        }
        for (Profile profile : List.copyOf(profiles.values())) {
            synchronized (profile) {
                if (profile.isDirty()) {
                    writeProfile(profile);
                }
                profiles.computeIfPresent(profile.getKeyHash(), (h, p) -> p == profile && !p.isDirty()
                        && p.getLastAccess().isBefore(limit) ? null : p);
            }
        }
    }

    // worlds and profiles nobody used for two years are deleted (file time = last use)
    @Scheduled(fixedDelay = 6 * 3600_000L, initialDelay = 90_000)
    public void deleteOld() {
        Instant limit = Instant.now().minus(deleteAfter);
        deleteOld(worldsDir, limit, worlds::containsKey, "private world");
        // a profile a day later: its worlds are gone by then
        deleteOld(profilesDir, limit.minus(Duration.ofDays(1)), profiles::containsKey, "profile");
    }

    private void deleteOld(Path dir, Instant limit, Predicate<String> loaded, String what) {
        if (!Files.isDirectory(dir)) {
            return;
        }
        try (Stream<Path> files = Files.list(dir)) {
            files.filter(f -> f.getFileName().toString().endsWith(".json")).forEach(f -> {
                String id = f.getFileName().toString().replace(".json", "");
                try {
                    if (!loaded.test(id) && Files.getLastModifiedTime(f).toInstant().isBefore(limit)) {
                        Files.delete(f);
                        LOG.info("Deleted {} (not used for {} days)", what, deleteAfter.toDays());
                    }
                } catch (IOException ex) {
                    LOG.warn("Can not delete {} {}: {}", what, f, ex.getMessage());
                }
            });
        } catch (IOException ex) {
            LOG.warn("Can not list {} files in {}: {}", what, dir, ex.getMessage());
        }
    }

    @PreDestroy
    public void saveAll() {
        worlds.values().stream().filter(PrivateWorld::isDirty).forEach(this::writeWorld);
        profiles.values().stream().filter(Profile::isDirty).forEach(p -> {
            synchronized (p) {
                writeProfile(p);
            }
        });
        LOG.info("Private worlds saved ({} in memory)", worlds.size());
    }

    // ---------- Files ----------

    private Path worldFile(String id) {
        return worldsDir.resolve(id + ".json");
    }

    private Path profileFile(String hash) {
        return profilesDir.resolve(hash + ".json");
    }

    private static long count(Path dir) {
        if (!Files.isDirectory(dir)) {
            return 0;
        }
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(f -> f.getFileName().toString().endsWith(".json")).count();
        } catch (IOException ex) {
            return 0;
        }
    }

    boolean writeWorld(PrivateWorld world) {
        ObjectNode root = MAPPER.createObjectNode();
        long version;
        Instant lastUsed;
        synchronized (world) {
            if (world.isDeleted()) {
                return true;
            }
            version = world.getVersion();
            lastUsed = world.getLastUsed();
            root.put("id", world.getId());
            root.put("created", world.getCreated().toString());
            root.put("lastUsed", lastUsed.toString());
            root.set("save", MAPPER.readTree(world.getJson()));
        }
        if (write(worldsDir, worldFile(world.getId()), MAPPER.writeValueAsString(root), lastUsed)) {
            world.saved(version);
            return true;
        }
        return false;
    }

    private PrivateWorld readWorld(String id) {
        Path file = worldFile(id);
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            JsonNode root = MAPPER.readTree(Files.readString(file, StandardCharsets.UTF_8));
            PrivateWorld world = new PrivateWorld(id, Instant.parse(root.path("created").asString()),
                    Instant.parse(root.path("lastUsed").asString()), MAPPER.writeValueAsString(root.path("save")));
            world.saved(world.getVersion());
            return world;
        } catch (IOException | RuntimeException ex) {
            LOG.warn("Can not read private world {}: {}", file, ex.getMessage());
            return null;
        }
    }

    // called with the profile locked
    private boolean writeProfile(Profile profile) {
        ObjectNode root = MAPPER.createObjectNode();
        root.put("id", profile.getId());
        root.put("created", profile.getCreated().toString());
        root.put("lastUsed", profile.getLastUsed().toString());
        root.set("worlds", entries(profile.worlds()));
        root.set("together", entries(profile.together()));
        if (write(profilesDir, profileFile(profile.getKeyHash()), MAPPER.writeValueAsString(root), profile.getLastUsed())) {
            profile.setDirty(false);
            return true;
        }
        return false;
    }

    private static ArrayNode entries(List<Profile.Entry> list) {
        ArrayNode array = MAPPER.createArrayNode();
        for (Profile.Entry e : list) {
            ObjectNode node = array.addObject();
            node.put("id", e.id());
            node.put("name", e.name());
            node.put("used", e.used().toString());
        }
        return array;
    }

    private Profile readProfile(String hash) {
        Path file = profileFile(hash);
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            JsonNode root = MAPPER.readTree(Files.readString(file, StandardCharsets.UTF_8));
            Profile profile = new Profile(root.path("id").asString(), hash,
                    Instant.parse(root.path("created").asString()), Instant.parse(root.path("lastUsed").asString()));
            readEntries(root.path("worlds"), profile.worlds());
            readEntries(root.path("together"), profile.together());
            return profile;
        } catch (IOException | RuntimeException ex) {
            LOG.warn("Can not read profile {}: {}", file, ex.getMessage());
            return null;
        }
    }

    private static void readEntries(JsonNode array, List<Profile.Entry> into) {
        for (JsonNode e : array) {
            String id = PlanSessions.normalize(e.path("id").asString());
            if (id != null) {
                into.add(new Profile.Entry(id, e.path("name").asString(), Instant.parse(e.path("used").asString())));
            }
        }
    }

    // into a temp file first (a crash never leaves half a file), file time = last use (deleting goes by it)
    private static boolean write(Path dir, Path file, String json, Instant lastUsed) {
        try {
            Files.createDirectories(dir);
            Path temp = dir.resolve(file.getFileName() + ".tmp");
            Files.writeString(temp, json, StandardCharsets.UTF_8);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            Files.setLastModifiedTime(file, FileTime.from(lastUsed));
            return true;
        } catch (IOException | RuntimeException ex) {
            LOG.error("Can not write {}: {}", file, ex.getMessage());
            return false;
        }
    }

}
