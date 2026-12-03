package de.waifjyux.satisfactorycalculator.backend.session;

import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.*;

class PrivateWorldsTest {

    @TempDir
    Path dir;

    private PrivateWorlds store() {
        return new PrivateWorlds(dir.resolve("private").toString(), dir.resolve("profiles").toString(), 60, 730, 100, 100);
    }

    private static String json(String name) {
        return new FactorySave(name).toJson();
    }

    @Test
    void keysAreRandomAndOnlyTheHashIsStored() {
        String a = PrivateWorlds.newKey();
        String b = PrivateWorlds.newKey();
        assertNotEquals(a, b);
        assertEquals(a, PrivateWorlds.cleanKey(" " + a.substring(0, 20) + "\n" + a.substring(20) + " "));
        assertNull(PrivateWorlds.cleanKey("short"));
        assertNull(PrivateWorlds.cleanKey("../../etc/passwd/aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"));

        PrivateWorlds store = store();
        assertNull(store.profile(a));
        Profile profile = store.profileOrCreate(a);
        assertSame(profile, store.profile(a));
        assertTrue(Files.exists(dir.resolve("profiles").resolve(PrivateWorlds.hash(a) + ".json")));
        assertFalse(Files.exists(dir.resolve("profiles").resolve(a + ".json")));
    }

    @Test
    void onlyTheOwnerOpensAWorldAndItSurvivesARestart() {
        PrivateWorlds store = store();
        String key = PrivateWorlds.newKey();
        Profile owner = store.profileOrCreate(key);
        Profile other = store.profileOrCreate(PrivateWorlds.newKey());
        PrivateWorld world = store.create(owner, json("Mine"), "Mine");

        assertNotNull(store.open(owner, world.getId()));
        assertNull(store.open(other, world.getId()));
        assertNull(store.open(null, world.getId()));
        assertNull(store.open(owner, "not-a-uuid"));

        assertNotNull(store.update(owner, world, json("Renamed"), "Renamed"));
        assertNull(store.update(other, world, json("Hacked"), "Hacked"));
        store.saveAll();

        // a new store (restart): reads profile and world from the files
        PrivateWorlds again = store();
        Profile loaded = again.profile(key);
        assertEquals("Renamed", loaded.getWorlds().getFirst().name());
        PrivateWorld opened = again.open(loaded, world.getId());
        assertEquals("Renamed", FactorySave.fromJson(opened.getJson()).getName());
    }

    @Test
    void atMostTenWorldsAndTwentySessions() {
        PrivateWorlds store = store();
        Profile profile = store.profileOrCreate(PrivateWorlds.newKey());
        PrivateWorld first = null;
        for (int i = 0; i < PrivateWorlds.MAX_WORLDS; i++) {
            PrivateWorld w = store.create(profile, json("W" + i), "W" + i);
            first = first == null ? w : first;
        }
        assertThrows(PrivateWorlds.LimitException.class, () -> store.create(profile, json("too many"), "x"));
        // delete one: room again, the deleted one can not be opened or changed any more
        assertTrue(store.delete(profile, first.getId()));
        assertNull(store.open(profile, first.getId()));
        assertNull(store.update(profile, first, json("back?"), "back?"));
        assertFalse(Files.exists(dir.resolve("private").resolve(first.getId() + ".json")));
        assertNotNull(store.create(profile, json("new"), "new"));

        for (int i = 0; i < PrivateWorlds.MAX_TOGETHER; i++) {
            store.addTogether(profile, java.util.UUID.randomUUID().toString(), "S" + i);
        }
        String extra = java.util.UUID.randomUUID().toString();
        assertFalse(store.canAddTogether(profile, extra));
        assertThrows(PrivateWorlds.LimitException.class, () -> store.addTogether(profile, extra, "x"));
        // one that is in the list already can always be opened again
        String known = profile.getTogether().getFirst().id();
        assertDoesNotThrow(() -> store.addTogether(profile, known, "again"));
        store.removeTogether(profile, known);
        assertDoesNotThrow(() -> store.addTogether(profile, extra, "x"));
    }

    @Test
    void aNewCodeLocksOutTheOldOne() {
        PrivateWorlds store = store();
        String oldKey = PrivateWorlds.newKey();
        Profile profile = store.profileOrCreate(oldKey);
        PrivateWorld world = store.create(profile, json("Mine"), "Mine");
        String newKey = store.changeKey(profile);
        assertNull(store.profile(oldKey));
        assertSame(profile, store.profile(newKey));
        assertNotNull(store.open(profile, world.getId()));
        // also after a restart
        assertNull(store().profile(oldKey));
        assertNotNull(store().profile(newKey));
    }

    @Test
    void usingACodeFromAnotherBrowserMergesTheWorlds() {
        PrivateWorlds store = store();
        String pcKey = PrivateWorlds.newKey();
        Profile pc = store.profileOrCreate(pcKey);
        PrivateWorld onPc = store.create(pc, json("PC"), "PC");
        Profile laptop = store.profileOrCreate(PrivateWorlds.newKey());
        PrivateWorld onLaptop = store.create(laptop, json("Laptop"), "Laptop");
        String session = java.util.UUID.randomUUID().toString();
        store.addTogether(laptop, session, "Friends");

        Profile merged = store.merge(laptop, pcKey);
        assertSame(pc, merged);
        assertNotNull(store.open(merged, onPc.getId()));
        assertNotNull(store.open(merged, onLaptop.getId()));
        assertTrue(merged.hasTogether(session));
        assertNull(store.merge(laptop, PrivateWorlds.newKey()), "unknown code");

        // too many together: refused, nothing changed
        Profile full = store.profileOrCreate(PrivateWorlds.newKey());
        for (int i = 0; i < PrivateWorlds.MAX_WORLDS; i++) {
            store.create(full, json("F" + i), "F" + i);
        }
        assertThrows(PrivateWorlds.LimitException.class, () -> store.merge(full, pcKey));
        assertEquals(2, pc.getWorlds().size());
        assertEquals(PrivateWorlds.MAX_WORLDS, full.getWorlds().size());
    }

    @Test
    void goneSessionsAndOldWorldsLeave() throws Exception {
        PrivateWorlds store = store();
        String key = PrivateWorlds.newKey();
        Profile profile = store.profileOrCreate(key);
        PrivateWorld world = store.create(profile, json("Old"), "Old");
        PrivateWorld fresh = store.create(profile, json("Fresh"), "Fresh");
        String gone = java.util.UUID.randomUUID().toString();
        store.addTogether(profile, gone, "Gone");
        store.saveAll();

        // nobody used it for two years: the file goes (after a restart, nothing in memory), the menu entry with the
        // next cleanup; the other world stays
        Path file = dir.resolve("private").resolve(world.getId() + ".json");
        Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.from(Instant.now().minus(731, ChronoUnit.DAYS)));
        PrivateWorlds later = store();
        later.deleteOld();
        assertFalse(Files.exists(file));
        Profile again = later.profile(key);
        assertEquals(2, again.getWorlds().size());
        later.cleanup(again, id -> false);
        assertEquals(java.util.List.of(fresh.getId()), again.getWorlds().stream().map(Profile.Entry::id).toList());
        assertFalse(again.hasTogether(gone));
        assertNull(later.open(again, world.getId()));
    }

}
