package de.waifjyux.satisfactorycalculator.backend.session;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The pioneer behind one browser (no account): found by the hash of a random key the browser keeps (cookie +
 * localStorage, see the view's Owner). Lists the private worlds of the pioneer and the Plan together sessions it
 * joined (with the last known world name, so the menu does not load every world). The key itself is never stored on
 * the server, only its SHA-256 hash (= the file name). Thread safe, changed only through {@link PrivateWorlds}.
 */
public class Profile {

    /** A world / session in the menu: id, world name when last seen, last use. */
    public record Entry(String id, String name, Instant used) {
    }

    private final String id;
    private String keyHash;
    private final Instant created;
    private Instant lastUsed;
    private Instant lastAccess;
    private final List<Entry> worlds = new ArrayList<>();
    private final List<Entry> together = new ArrayList<>();
    private boolean dirty;

    Profile(String id, String keyHash, Instant created, Instant lastUsed) {
        this.id = id;
        this.keyHash = keyHash;
        this.created = created;
        this.lastUsed = lastUsed;
        this.lastAccess = Instant.now();
    }

    public String getId() {
        return id;
    }

    synchronized String getKeyHash() {
        return keyHash;
    }

    synchronized void setKeyHash(String keyHash) {
        this.keyHash = keyHash;
    }

    synchronized Instant getCreated() {
        return created;
    }

    public synchronized Instant getLastUsed() {
        return lastUsed;
    }

    synchronized Instant getLastAccess() {
        return lastAccess;
    }

    synchronized void touch() {
        lastAccess = Instant.now();
    }

    synchronized boolean isDirty() {
        return dirty;
    }

    synchronized void setDirty(boolean dirty) {
        this.dirty = dirty;
    }

    // private worlds, last used first
    public synchronized List<Entry> getWorlds() {
        return sorted(worlds);
    }

    // Plan together sessions, last used first
    public synchronized List<Entry> getTogether() {
        return sorted(together);
    }

    public synchronized boolean hasWorld(String worldId) {
        return worlds.stream().anyMatch(e -> e.id().equals(worldId));
    }

    public synchronized boolean hasTogether(String sessionId) {
        return together.stream().anyMatch(e -> e.id().equals(sessionId));
    }

    private static List<Entry> sorted(List<Entry> list) {
        return list.stream().sorted(Comparator.comparing(Entry::used).reversed()).toList();
    }

    // ---------- Changes (PrivateWorlds writes the file) ----------

    synchronized List<Entry> worlds() {
        return worlds;
    }

    synchronized List<Entry> together() {
        return together;
    }

    // name + time of an entry; true when the list changed
    synchronized boolean put(List<Entry> list, String entryId, String name, boolean use) {
        Instant now = Instant.now();
        lastAccess = now;
        if (use) {
            lastUsed = now;
        }
        for (int i = 0; i < list.size(); i++) {
            Entry e = list.get(i);
            if (e.id().equals(entryId)) {
                String newName = name == null ? e.name() : name;
                // the time only counts once a minute (no write for every click)
                Instant used = use && e.used().isBefore(now.minusSeconds(60)) ? now : e.used();
                if (newName.equals(e.name()) && used.equals(e.used())) {
                    return false;
                }
                list.set(i, new Entry(entryId, newName, used));
                dirty = true;
                return true;
            }
        }
        list.add(new Entry(entryId, name == null ? "" : name, now));
        dirty = true;
        return true;
    }

    synchronized boolean remove(List<Entry> list, String entryId) {
        boolean removed = list.removeIf(e -> e.id().equals(entryId));
        dirty |= removed;
        return removed;
    }

}
