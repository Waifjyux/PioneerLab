package de.waifjyux.satisfactorycalculator.backend.session;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * All "Plan together" sessions. Each one is a json file in pioneerlab.sessions.dir ({id, password, created,
 * lastAccess, save}). A session is loaded into memory when somebody opens its link and stays there until nobody was
 * in it for pioneerlab.sessions.unload-minutes (60). Changed sessions are written every
 * pioneerlab.sessions.save-seconds (60), when they are unloaded and when the application stops. Sessions nobody opened
 * for pioneerlab.sessions.delete-days (180, half a year) are deleted, at most pioneerlab.sessions.max exist (disk space).
 */
@Component
public class PlanSessions {

    private static final Logger LOG = LoggerFactory.getLogger(PlanSessions.class);
    private static final JsonMapper MAPPER = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    private final Path dir;
    private final Duration unloadAfter;
    private final Duration deleteAfter;
    private final int max;
    private final Map<String, PlanSession> loaded = new ConcurrentHashMap<>();

    public PlanSessions(@Value("${pioneerlab.sessions.dir:sessions}") String dir,
                        @Value("${pioneerlab.sessions.unload-minutes:60}") long unloadMinutes,
                        @Value("${pioneerlab.sessions.delete-days:180}") long deleteDays,
                        @Value("${pioneerlab.sessions.max:5000}") int max) {
        this.dir = Path.of(dir);
        this.unloadAfter = Duration.ofMinutes(unloadMinutes);
        this.deleteAfter = Duration.ofDays(deleteDays);
        this.max = max;
    }

    /** Thrown when no new session can be made (too many on the server). */
    public static class FullException extends RuntimeException {
        FullException(String message) {
            super(message);
        }
    }

    // a new session with this password and world, written to disk right away
    public PlanSession create(String password, String saveJson) {
        if (count() >= max) {
            throw new FullException("There are too many sessions on this server right now, please try again later");
        }
        if (password == null || password.isEmpty() || password.length() > PlanSession.MAX_PASSWORD) {
            throw new IllegalArgumentException("The password must have 1 to " + PlanSession.MAX_PASSWORD + " characters");
        }
        PlanSession session = PlanSession.create(password, saveJson);
        if (!write(session)) {
            throw new FullException("The session could not be stored on the server, please try again later");
        }
        loaded.put(session.getId(), session);
        return session;
    }

    // the session with this id (loaded from its file if needed), null if there is none
    public PlanSession find(String id) {
        String key = normalize(id);
        if (key == null) {
            return null;
        }
        // one step with the unloading (compute is atomic per id): a session that is found is touched, so it is not
        // unloaded while somebody logs in to it
        return loaded.compute(key, (k, session) -> {
            if (session == null) {
                Path file = file(k);
                if (!Files.isRegularFile(file)) {
                    return null;
                }
                try {
                    session = read(file);
                } catch (IOException | RuntimeException ex) {
                    LOG.warn("Can not read plan session {}: {}", file, ex.getMessage());
                    return null;
                }
            }
            session.touch();
            return session;
        });
    }

    // the session still exists (in memory or as file), without loading it
    public boolean exists(String id) {
        String key = normalize(id);
        return key != null && (loaded.containsKey(key) || Files.isRegularFile(file(key)));
    }

    // only real uuids (the id becomes a file name), lower case; null otherwise
    public static String normalize(String id) {
        if (id == null) {
            return null;
        }
        try {
            String text = id.trim().toLowerCase();
            return UUID.fromString(text).toString().equals(text) ? text : null;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    int loadedCount() {
        return loaded.size();
    }

    private long count() {
        if (!Files.isDirectory(dir)) {
            return 0;
        }
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(f -> f.getFileName().toString().endsWith(".json")).count();
        } catch (IOException ex) {
            return 0;
        }
    }

    // ---------- Saving / unloading ----------

    // changed sessions are written, sessions nobody used for an hour leave the memory
    @Scheduled(fixedDelayString = "PT${pioneerlab.sessions.save-seconds:60}S", initialDelay = 30_000)
    public void saveAndUnload() {
        Instant now = Instant.now();
        for (PlanSession session : List.copyOf(loaded.values())) {
            if (session.isDirty()) {
                write(session);
            }
            // written again before, so the file keeps the last access (deleting old sessions goes by it)
            loaded.computeIfPresent(session.getId(), (id, s) -> s == session && !s.hasMembers()
                    && Duration.between(s.getLastAccess(), now).compareTo(unloadAfter) >= 0 && write(s) ? null : s);
        }
    }

    // the day the session is deleted if no logged in pioneer uses it before
    public java.time.LocalDate deleteDate(PlanSession session) {
        return session.getLastUsed().plus(deleteAfter).atZone(java.time.ZoneId.systemDefault()).toLocalDate();
    }

    public long deleteDays() {
        return deleteAfter.toDays();
    }

    // sessions no logged in pioneer used for half a year are deleted (file time = last use, see write)
    @Scheduled(fixedDelay = 6 * 3600_000L, initialDelay = 60_000)
    public void deleteOld() {
        if (!Files.isDirectory(dir)) {
            return;
        }
        Instant limit = Instant.now().minus(deleteAfter);
        try (Stream<Path> files = Files.list(dir)) {
            files.filter(f -> f.getFileName().toString().endsWith(".json")).forEach(f -> {
                try {
                    String id = f.getFileName().toString().replace(".json", "");
                    if (!loaded.containsKey(id) && Files.getLastModifiedTime(f).toInstant().isBefore(limit)) {
                        Files.delete(f);
                        LOG.info("Deleted plan session {} (not used for {} days)", id, deleteAfter.toDays());
                    }
                } catch (IOException ex) {
                    LOG.warn("Can not delete plan session {}: {}", f, ex.getMessage());
                }
            });
        } catch (IOException ex) {
            LOG.warn("Can not list plan sessions in {}: {}", dir, ex.getMessage());
        }
    }

    @PreDestroy
    public void saveAll() {
        loaded.values().stream().filter(PlanSession::isDirty).forEach(this::write);
        LOG.info("Plan sessions saved ({} in memory)", loaded.size());
    }

    // ---------- Files ----------

    private Path file(String id) {
        return dir.resolve(id + ".json");
    }

    // false if the file could not be written (logged, the session stays changed and is tried again)
    boolean write(PlanSession session) {
        String json;
        long version;
        ObjectNode root = MAPPER.createObjectNode();
        synchronized (session) {
            version = session.getVersion();
            root.put("id", session.getId());
            root.put("password", session.getPassword());
            root.put("created", session.getCreated().toString());
            root.put("lastAccess", session.getLastAccess().toString());
            root.put("lastUsed", session.getLastUsed().toString());
            root.set("save", MAPPER.readTree(session.getJson()));
            json = MAPPER.writeValueAsString(root);
        }
        try {
            Files.createDirectories(dir);
            // first into a temp file, so a crash while writing never leaves half a file
            Path temp = dir.resolve(session.getId() + ".json.tmp");
            Files.writeString(temp, json, StandardCharsets.UTF_8);
            Files.move(temp, file(session.getId()), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            // deleting old sessions goes by the file time: the last use by a logged in pioneer, not the last write
            // (only opening the link writes the file on unload too, but must not keep the session alive)
            Files.setLastModifiedTime(file(session.getId()), java.nio.file.attribute.FileTime.from(session.getLastUsed()));
            session.saved(version);
            return true;
        } catch (IOException | RuntimeException ex) {
            LOG.error("Can not write plan session {}: {}", session.getId(), ex.getMessage());
            return false;
        }
    }

    private static PlanSession read(Path file) throws IOException {
        JsonNode root = MAPPER.readTree(Files.readString(file, StandardCharsets.UTF_8));
        Instant created = Instant.parse(root.path("created").asString());
        Instant lastAccess = Instant.parse(root.path("lastAccess").asString());
        // files from before 0.1.2 final have no lastUsed: the last access counts
        Instant lastUsed = root.hasNonNull("lastUsed") ? Instant.parse(root.path("lastUsed").asString()) : lastAccess;
        PlanSession session = new PlanSession(root.path("id").asString(), root.path("password").asString(),
                created, lastAccess, lastUsed, MAPPER.writeValueAsString(root.path("save")));
        session.touch();
        return session;
    }

}
