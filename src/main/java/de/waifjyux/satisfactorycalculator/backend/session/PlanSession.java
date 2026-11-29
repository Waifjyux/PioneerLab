package de.waifjyux.satisfactorycalculator.backend.session;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * "Plan together": one world that several pioneers edit at the same time. Holds the current save (json), the
 * password (plain text on purpose, the ui says so), the members that are connected right now and one undo / redo
 * history for everybody. Every change is sent to all other members right away (last write wins). Thread safe: all
 * methods are synchronized, members are told about changes through their {@link Listener} (the view puts the update
 * into the member's own Vaadin session).
 * Stored as json file by {@link PlanSessions}.
 */
public class PlanSession {

    public static final int MAX_NAME = 24;
    public static final int MAX_PASSWORD = 100;
    private static final int MAX_STEPS = 100;
    private static final int MAX_HISTORY_CHARS = 2_000_000;
    // wrong passwords: after this many from one address within the lock time, that address has to wait (only that
    // one: somebody guessing must not lock out the friends who know the password)
    private static final int MAX_WRONG = 5;
    private static final Duration WRONG_LOCK = Duration.ofSeconds(30);
    // more changed things than this in one change: the names are shown at the factories instead
    private static final int MAX_MARKS = 8;

    // colors of the members (name tags, the floating name at a changed machine), first free one is taken
    static final List<String> COLORS = List.of("#4fc3f7", "#f06292", "#aed581", "#ffb74d", "#ba68c8", "#4db6ac",
            "#e57373", "#fff176", "#9575cd", "#90a4ae");

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    /** What a member gets told: a change of the world (or of the member list). Called while the session is locked. */
    public interface Listener {
        // version = number of the change, marks = what was changed by whom (empty for undo / redo / own changes)
        void changed(long version, String author, List<Mark> marks, String notice);

        void membersChanged();
    }

    /**
     * One pioneer in the session (one per browser session, several tabs share it). A member stays in the session (its
     * name and color are reserved) until it leaves or its browser session ends; it is "online" while a tab is open.
     */
    public static final class Member {
        private final String name;
        private final String color;
        private final Listener listener;
        private int views;

        private Member(String name, String color, Listener listener) {
            this.name = name;
            this.color = color;
            this.listener = listener;
        }

        public String getName() {
            return name;
        }

        public String getColor() {
            return color;
        }

        public boolean isOnline() {
            return views > 0;
        }
    }

    /** Something a member changed: a machine (machine != null) or a whole factory (machine == null). */
    public record Mark(int factory, Integer machine, String name, String color) {
    }

    private final String id;
    private final String password;
    private final Instant created;
    private Instant lastAccess;  // any access (also only opening the link): keeps it in memory
    private Instant lastUsed;    // a logged in pioneer was there / changed something: the half year counts from here
    private String json;
    private long version;
    private boolean dirty;
    private final Deque<String> undo = new ArrayDeque<>();
    private final Deque<String> redo = new ArrayDeque<>();
    private final List<Member> members = new ArrayList<>();
    // wrong passwords per address (IP): count + time of the first one
    private final Map<String, Wrong> wrong = new HashMap<>();

    private static final class Wrong {
        int count;
        Instant since;
    }

    PlanSession(String id, String password, Instant created, Instant lastAccess, Instant lastUsed, String json) {
        this.id = id;
        this.password = password;
        this.created = created;
        this.lastAccess = lastAccess;
        this.lastUsed = lastUsed;
        this.json = json;
    }

    static PlanSession create(String password, String json) {
        Instant now = Instant.now();
        PlanSession session = new PlanSession(UUID.randomUUID().toString(), password, now, now, now, json);
        session.dirty = true;
        return session;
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

    synchronized String getPassword() {
        return password;
    }

    synchronized Instant getCreated() {
        return created;
    }

    synchronized Instant getLastAccess() {
        return lastAccess;
    }

    // last time a logged in pioneer used the session (the file is deleted half a year after it)
    public synchronized Instant getLastUsed() {
        return lastUsed;
    }

    synchronized boolean isDirty() {
        return dirty;
    }

    // the state of this version is on disk (a change after it keeps the session dirty)
    synchronized void saved(long savedVersion) {
        if (version == savedVersion) {
            dirty = false;
        }
    }

    synchronized boolean hasMembers() {
        return !members.isEmpty();
    }

    synchronized void touch() {
        lastAccess = Instant.now();
    }

    // a logged in pioneer: join, open tab, change (not: only opening the link / the login page)
    private void used() {
        touch();
        lastUsed = lastAccess;
        dirty = true;  // written soon, the file time is set to lastUsed
    }

    // ---------- Login ----------

    public enum Login { OK, WRONG, LOCKED }

    // checks the password; 5 wrong ones from one address (client = IP) lock that address for 30 seconds (against
    // guessing), other addresses can still log in
    public synchronized Login checkPassword(String given, String client) {
        Instant now = Instant.now();
        wrong.values().removeIf(w -> Duration.between(w.since, now).compareTo(WRONG_LOCK) >= 0);
        Wrong w = wrong.get(client);
        if (w != null && w.count >= MAX_WRONG) {
            return Login.LOCKED;
        }
        if (password.equals(given)) {
            wrong.remove(client);
            return Login.OK;
        }
        if (w == null) {
            w = new Wrong();
            w.since = now;
            wrong.put(client, w);
        }
        w.count++;
        return Login.WRONG;
    }

    // "Pioneer1", "Pioneer2", ... by the number of pioneers online, the first one that is not taken
    public synchronized String suggestName() {
        int n = (int) members.stream().filter(Member::isOnline).count() + 1;
        while (nameTaken("Pioneer" + n)) {
            n++;
        }
        return "Pioneer" + n;
    }

    public synchronized boolean nameTaken(String name) {
        return members.stream().anyMatch(m -> m.name.equalsIgnoreCase(name.trim()));
    }

    // a member with this name (+ a free color); the others are told
    public synchronized Member join(String name, Listener listener) {
        String color = COLORS.stream().filter(c -> members.stream().noneMatch(m -> m.color.equals(c)))
                .findFirst().orElse(COLORS.get(members.size() % COLORS.size()));
        String clean = name.trim();
        Member member = new Member(clean.length() > MAX_NAME ? clean.substring(0, MAX_NAME) : clean, color, listener);
        members.add(member);
        used();
        membersChanged();
        return member;
    }

    // one more open tab / view of the member
    public synchronized void attach(Member member) {
        if (!members.contains(member)) {
            return; // left the session already
        }
        member.views++;
        used();
        if (member.views == 1) {
            membersChanged();
        }
    }

    public synchronized void detach(Member member) {
        if (!members.contains(member) || member.views <= 0) {
            return;
        }
        member.views--;
        touch();
        if (member.views == 0) {
            membersChanged();
        }
    }

    // the member left (button) or its browser session ended: the name is free again
    public synchronized void leave(Member member) {
        member.views = 0;
        if (members.remove(member)) {
            touch();
            membersChanged();
        }
    }

    public synchronized boolean isMember(Member member) {
        return members.contains(member);
    }

    // the members with an open tab (shown in the top bar / login)
    public synchronized List<Member> getMembers() {
        return members.stream().filter(Member::isOnline).toList();
    }

    private void membersChanged() {
        List.copyOf(members).forEach(m -> m.listener.membersChanged());
    }

    // ---------- Changes ----------

    // a member changed the world: becomes the new state, the others get it with the names at what was changed
    public synchronized long publish(Member author, String newJson) {
        if (newJson.equals(json)) {
            return version;
        }
        List<Mark> marks = new ArrayList<>();
        String notice = changes(json, newJson, author, marks);
        push(undo, json);
        redo.clear();
        set(newJson);
        for (Member m : List.copyOf(members)) {
            if (m != author) {
                m.listener.changed(version, author.name, marks, notice);
            }
        }
        return version;
    }

    public synchronized boolean canUndo() {
        return !undo.isEmpty();
    }

    public synchronized boolean canRedo() {
        return !redo.isEmpty();
    }

    // undo / redo of the last change of anybody (one history for the whole session), everybody gets the result
    public synchronized boolean undo(Member author) {
        return step(author, undo, redo, "undid a change");
    }

    public synchronized boolean redo(Member author) {
        return step(author, redo, undo, "redid a change");
    }

    private boolean step(Member author, Deque<String> from, Deque<String> to, String what) {
        if (from.isEmpty()) {
            return false;
        }
        to.push(json);
        set(from.pop());
        for (Member m : List.copyOf(members)) {
            m.listener.changed(version, author.name, List.of(), m == author ? null : author.name + " " + what);
        }
        return true;
    }

    private void set(String newJson) {
        json = newJson;
        version++;
        used();
    }

    private static void push(Deque<String> history, String state) {
        history.push(state);
        int chars = 0;
        int steps = 0;
        for (var it = history.iterator(); it.hasNext(); ) {
            String step = it.next();
            chars += step.length();
            steps++;
            if (steps > MAX_STEPS || chars > MAX_HISTORY_CHARS) {
                it.remove();
            }
        }
    }

    // ---------- What was changed ----------

    // compares two saves: changed / new machines (also their belts), changed / new factories. Returns a notice for
    // changes that have no place on the grid (world settings, removed factories), null if there are none
    static String changes(String beforeJson, String afterJson, Member author, List<Mark> marks) {
        JsonNode before;
        JsonNode after;
        try {
            before = MAPPER.readTree(beforeJson);
            after = MAPPER.readTree(afterJson);
        } catch (RuntimeException ex) {
            return null;
        }
        List<String> notices = new ArrayList<>();
        if (!before.path("name").equals(after.path("name")) || !before.path("settings").equals(after.path("settings"))) {
            notices.add("changed the world settings");
        }
        JsonNode bf = before.path("factories");
        JsonNode af = after.path("factories");
        if (af.size() < bf.size()) {
            // the indices of the factories behind it moved, comparing them would mark the wrong things
            notices.add("removed a factory");
            return author.name + " " + String.join(", ", notices);
        }
        Set<List<Integer>> found = new LinkedHashSet<>();
        for (int i = 0; i < af.size(); i++) {
            if (i >= bf.size()) {
                found.add(List.of(i));
                continue;
            }
            diffFactory(i, bf.get(i), af.get(i), found);
        }
        // a new / changed link: at the factory it goes to
        Set<JsonNode> oldLinks = new HashSet<>();
        before.path("links").forEach(oldLinks::add);
        for (JsonNode link : after.path("links")) {
            if (!oldLinks.contains(link)) {
                found.add(List.of(link.path("toFactory").asInt()));
            }
        }
        if (found.size() > MAX_MARKS) {
            // a lot at once (moved a factory, auto setup, ...): once per factory
            Set<List<Integer>> factories = new LinkedHashSet<>();
            found.forEach(f -> factories.add(List.of(f.getFirst())));
            found = factories;
        }
        for (List<Integer> f : found) {
            marks.add(new Mark(f.getFirst(), f.size() > 1 ? f.get(1) : null, author.name, author.color));
        }
        return notices.isEmpty() ? null : author.name + " " + String.join(", ", notices);
    }

    private static void diffFactory(int index, JsonNode before, JsonNode after, Set<List<Integer>> found) {
        if (!before.path("name").equals(after.path("name"))) {
            found.add(List.of(index));
        }
        Map<Integer, JsonNode> oldMachines = new HashMap<>();
        before.path("machines").forEach(m -> oldMachines.put(m.path("id").asInt(), m));
        Set<Integer> ids = new HashSet<>();
        for (JsonNode m : after.path("machines")) {
            int id = m.path("id").asInt();
            ids.add(id);
            if (!m.equals(oldMachines.get(id))) {
                found.add(List.of(index, id));
            }
        }
        if (!ids.containsAll(oldMachines.keySet())) {
            found.add(List.of(index));
        }
        // belts that are new / changed / gone: at the machine they go into (or come from, for the output port)
        Set<JsonNode> oldBelts = new HashSet<>();
        before.path("connections").forEach(oldBelts::add);
        Set<JsonNode> newBelts = new HashSet<>();
        after.path("connections").forEach(newBelts::add);
        Set<JsonNode> changed = new HashSet<>(newBelts);
        changed.removeAll(oldBelts);
        oldBelts.removeAll(newBelts);
        changed.addAll(oldBelts);
        for (JsonNode belt : changed) {
            int to = belt.path("toMachineId").asInt();
            int from = belt.path("fromMachineId").asInt();
            int machine = to >= 0 && ids.contains(to) ? to : from;
            found.add(machine >= 0 && ids.contains(machine) ? List.of(index, machine) : List.of(index));
        }
    }

}
