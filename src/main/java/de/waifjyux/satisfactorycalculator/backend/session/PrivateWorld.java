package de.waifjyux.satisfactorycalculator.backend.session;

import java.time.Instant;
import java.util.UUID;

/**
 * A world of one pioneer ("private session"): no password, only the owner (the {@link Profile} that lists it) can open
 * it. Stored as json file by {@link PrivateWorlds}, kept two years after the last use. Thread safe.
 */
public class PrivateWorld {

    private final String id;
    private final Instant created;
    private Instant lastUsed;
    private Instant lastAccess;  // in memory: unloaded an hour after it
    private String json;
    private long version;
    private long savedVersion;
    private boolean deleted;

    PrivateWorld(String id, Instant created, Instant lastUsed, String json) {
        this.id = id;
        this.created = created;
        this.lastUsed = lastUsed;
        this.lastAccess = Instant.now();
        this.json = json;
    }

    static PrivateWorld create(String json) {
        Instant now = Instant.now();
        PrivateWorld world = new PrivateWorld(UUID.randomUUID().toString(), now, now, json);
        world.version = 1;
        return world;
    }

    public String getId() {
        return id;
    }

    public synchronized String getJson() {
        return json;
    }

    public synchronized long getVersion() {
        return version;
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

    synchronized boolean isDirty() {
        return version != savedVersion;
    }

    synchronized void saved(long version) {
        savedVersion = Math.max(savedVersion, version);
    }

    public synchronized boolean isDeleted() {
        return deleted;
    }

    synchronized void markDeleted() {
        deleted = true;
    }

    // opened / a tab is open: counts as use (the two years start again)
    synchronized void used() {
        lastAccess = Instant.now();
        lastUsed = lastAccess;
        version++;  // written soon, the file time is the last use
    }

    synchronized void touch() {
        lastAccess = Instant.now();
    }

    // the owner changed the world; false when it was deleted in between (another tab)
    synchronized boolean set(String newJson) {
        if (deleted) {
            return false;
        }
        if (!newJson.equals(json)) {
            json = newJson;
        }
        used();
        return true;
    }

}
