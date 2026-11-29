package de.waifjyux.satisfactorycalculator.backend.session;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PlanSessionTest {

    // remembers what a member was told
    static class Recorder implements PlanSession.Listener {
        final List<List<PlanSession.Mark>> changes = new ArrayList<>();
        final List<String> notices = new ArrayList<>();
        int memberChanges;

        @Override
        public void changed(long version, String author, List<PlanSession.Mark> marks, String notice) {
            changes.add(marks);
            notices.add(notice);
        }

        @Override
        public void membersChanged() {
            memberChanges++;
        }
    }

    private static FactorySave world() {
        FactorySave save = new FactorySave("Our world");
        Factory factory = save.addFactory("Iron", 0, 0);
        factory.addMachine(Machines.MINER_MK1);
        factory.addMachine(Machines.SMELTER);
        return save;
    }

    @Test
    void changesGoToTheOthersWithTheChangedMachine() {
        PlanSession session = PlanSession.create("secret", world().toJson());
        Recorder georg = new Recorder();
        Recorder tom = new Recorder();
        PlanSession.Member g = session.join("Georg", georg);
        PlanSession.Member t = session.join("Tom", tom);
        // the suggestion counts the pioneers with an open tab
        assertEquals("Pioneer1", session.suggestName());
        session.attach(g);
        session.attach(t);
        assertEquals("Pioneer3", session.suggestName());
        assertTrue(session.nameTaken("tom"));

        FactorySave changed = FactorySave.fromJson(session.getJson());
        FactoryMachine smelter = changed.getFactories().getFirst().getMachines().get(1);
        smelter.setClockSpeed(1.5f);
        long version = session.publish(g, changed.toJson());

        assertEquals(1, version);
        assertTrue(georg.changes.isEmpty(), "the author is not told about the own change");
        assertEquals(1, tom.changes.size());
        assertEquals(List.of(new PlanSession.Mark(0, smelter.getId(), "Georg", g.getColor())), tom.changes.getFirst());
        assertTrue(session.isDirty());

        // undo is shared: everybody gets the result, the others with a notice
        assertTrue(session.undo(g));
        assertEquals(2, tom.changes.size());
        assertEquals("Georg undid a change", tom.notices.getLast());
        assertEquals(1, georg.changes.size());
        assertEquals(1f, FactorySave.fromJson(session.getJson()).getFactories().getFirst().getMachines().get(1).getClockSpeed());
        assertTrue(session.redo(g));
        assertEquals(1.5f, FactorySave.fromJson(session.getJson()).getFactories().getFirst().getMachines().get(1).getClockSpeed());
    }

    @Test
    void worldSettingsAndRemovedFactoriesAreANotice() {
        PlanSession session = PlanSession.create("secret", world().toJson());
        Recorder tom = new Recorder();
        PlanSession.Member g = session.join("Georg", new Recorder());
        session.join("Tom", tom);
        FactorySave changed = FactorySave.fromJson(session.getJson());
        changed.getSettings().setRecipeCostMultiplier(2f);
        session.publish(g, changed.toJson());
        assertEquals("Georg changed the world settings", tom.notices.getLast());
        changed.removeFactory(0);
        session.publish(g, changed.toJson());
        assertEquals("Georg removed a factory", tom.notices.getLast());
    }

    @Test
    void manyChangesAtOnceAreMarkedAtTheFactory() {
        FactorySave save = world();
        for (int i = 0; i < 10; i++) {
            save.getFactories().getFirst().addMachine(Machines.CONSTRUCTOR);
        }
        PlanSession session = PlanSession.create("secret", save.toJson());
        Recorder tom = new Recorder();
        PlanSession.Member g = session.join("Georg", new Recorder());
        session.join("Tom", tom);
        FactorySave moved = FactorySave.fromJson(session.getJson());
        moved.getFactories().getFirst().getMachines().forEach(m -> m.setPosition(m.getX() + 260, m.getY()));
        session.publish(g, moved.toJson());
        assertEquals(List.of(new PlanSession.Mark(0, null, "Georg", g.getColor())), tom.changes.getFirst());
    }

    @Test
    void wrongPasswordsLockOnlyThatAddress() {
        PlanSession session = PlanSession.create("secret", world().toJson());
        assertEquals(PlanSession.Login.OK, session.checkPassword("secret", "1.1.1.1"));
        for (int i = 0; i < 5; i++) {
            assertEquals(PlanSession.Login.WRONG, session.checkPassword("guess" + i, "6.6.6.6"));
        }
        assertEquals(PlanSession.Login.LOCKED, session.checkPassword("secret", "6.6.6.6"));
        // a friend who knows the password is not locked out by the one guessing
        assertEquals(PlanSession.Login.OK, session.checkPassword("secret", "1.1.1.1"));
        assertEquals(PlanSession.Login.WRONG, session.checkPassword("typo", "2.2.2.2"));
        assertEquals(PlanSession.Login.OK, session.checkPassword("secret", "2.2.2.2"));
    }

    @Test
    void membersComeAndGo() {
        PlanSession session = PlanSession.create("secret", world().toJson());
        Recorder georg = new Recorder();
        PlanSession.Member g = session.join("Georg", georg);
        session.attach(g);
        PlanSession.Member t = session.join("Tom", new Recorder());
        session.attach(t);
        assertNotEquals(g.getColor(), t.getColor());
        assertEquals(2, session.getMembers().size());
        session.detach(t);
        assertEquals(1, session.getMembers().size());
        // closed all tabs, but the name stays reserved until the browser session ends
        assertTrue(session.nameTaken("Tom"));
        session.leave(t);
        assertFalse(session.nameTaken("Tom"));
        // after leaving, an old tab does not bring the member back
        session.attach(t);
        assertEquals(1, session.getMembers().size());
        t = session.join("Tom", new Recorder());
        // the same member comes back (reload / new tab)
        session.attach(t);
        assertEquals(2, session.getMembers().size());
        assertTrue(georg.memberChanges >= 3);
    }

    @Test
    void sessionsAreStoredAsJsonFiles(@TempDir Path dir) throws Exception {
        PlanSessions sessions = new PlanSessions(dir.toString(), 60, 14, 100);
        PlanSession session = sessions.create("secret", world().toJson());
        Path file = dir.resolve(session.getId() + ".json");
        assertTrue(Files.isRegularFile(file));
        String text = Files.readString(file);
        assertTrue(text.contains("\"password\" : \"secret\""));
        assertTrue(text.contains("\"Our world\""));

        PlanSession.Member g = session.join("Georg", new Recorder());
        FactorySave changed = FactorySave.fromJson(session.getJson());
        changed.setName("Renamed");
        session.publish(g, changed.toJson());
        session.leave(g);
        sessions.saveAll();
        assertFalse(session.isDirty());

        // another server start reads it back from the file
        PlanSessions restarted = new PlanSessions(dir.toString(), 60, 14, 100);
        PlanSession loaded = restarted.find(session.getId().toUpperCase());
        assertNotNull(loaded);
        assertEquals("Renamed", FactorySave.fromJson(loaded.getJson()).getName());
        assertEquals(PlanSession.Login.OK, loaded.checkPassword("secret", "1.1.1.1"));

        assertNull(restarted.find("../" + session.getId()));
        assertNull(restarted.find("not-a-uuid"));
        assertNull(restarted.find(java.util.UUID.randomUUID().toString()));
    }

    @Test
    void unusedSessionsLeaveTheMemory(@TempDir Path dir) {
        // unload after 0 minutes: every session without members goes
        PlanSessions sessions = new PlanSessions(dir.toString(), 0, 14, 100);
        PlanSession session = sessions.create("secret", world().toJson());
        PlanSession.Member g = session.join("Georg", new Recorder());
        sessions.saveAndUnload();
        assertEquals(1, sessions.loadedCount(), "somebody is in it");
        session.leave(g);
        sessions.saveAndUnload();
        assertEquals(0, sessions.loadedCount());
        assertNotNull(sessions.find(session.getId()), "still on disk");
    }

    @Test
    void notMoreThanTheLimit(@TempDir Path dir) {
        PlanSessions sessions = new PlanSessions(dir.toString(), 60, 14, 1);
        sessions.create("a", world().toJson());
        assertThrows(PlanSessions.FullException.class, () -> sessions.create("b", world().toJson()));
    }


    // only opening the link does not keep a session alive, a logged in pioneer does
    @Test
    void onlyLoggedInUseKeepsTheSession(@TempDir Path dir) throws Exception {
        PlanSessions sessions = new PlanSessions(dir.toString(), 0, 180, 100);
        PlanSession visited = sessions.create("secret", world().toJson());
        PlanSession used = sessions.create("secret", world().toJson());
        sessions.saveAndUnload();
        String old = java.time.Instant.now().minus(java.time.Duration.ofDays(200)).toString();
        for (PlanSession s : List.of(visited, used)) {
            Path file = dir.resolve(s.getId() + ".json");
            Files.writeString(file, Files.readString(file)
                    .replaceAll("\"lastUsed\"\s*:\s*\"[^\"]+\"", "\"lastUsed\":\"" + old + "\"")
                    .replaceAll("\"lastAccess\"\s*:\s*\"[^\"]+\"", "\"lastAccess\":\"" + old + "\""));
            Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.from(java.time.Instant.parse(old)));
        }
        PlanSessions restarted = new PlanSessions(dir.toString(), 0, 180, 100);
        // somebody only opens the link of the first one (login page), logs in to the second one and leaves
        assertNotNull(restarted.find(visited.getId()));
        PlanSession loaded = restarted.find(used.getId());
        PlanSession.Member member = loaded.join("Georg", new Recorder());
        loaded.leave(member);
        assertEquals(java.time.LocalDate.now().plusDays(180), restarted.deleteDate(loaded));
        restarted.saveAndUnload();
        restarted.deleteOld();
        assertFalse(Files.exists(dir.resolve(visited.getId() + ".json")), "only visited: deleted");
        assertTrue(Files.exists(dir.resolve(used.getId() + ".json")), "logged in: kept");
    }
}
