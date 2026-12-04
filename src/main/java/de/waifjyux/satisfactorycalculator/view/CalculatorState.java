package de.waifjyux.satisfactorycalculator.view;

import de.waifjyux.satisfactorycalculator.backend.ui.SnapshotHistory;

import de.waifjyux.satisfactorycalculator.backend.ui.Connection;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryLink;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.server.VaadinSession;
import de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits;
import de.waifjyux.satisfactorycalculator.backend.session.PlanSession;
import de.waifjyux.satisfactorycalculator.backend.session.PrivateWorld;
import de.waifjyux.satisfactorycalculator.backend.session.PrivateWorlds;
import de.waifjyux.satisfactorycalculator.backend.session.Profile;
import com.vaadin.flow.component.UI;
import lombok.Getter;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.List;
import java.util.function.Consumer;

/**
 * State of one visitor: the save that is edited + what is selected (a factory, a machine in a factory, a connection
 * in a factory or a link). Stored in the Vaadin session, so a reload keeps it; the session ends 10 minutes after the
 * last contact (server.servlet.session.timeout, an open tab keeps it alive). Components listen for changes.
 * Keeps an undo / redo history of json snapshots and puts the last state back when a change breaks the SaveLimits.
 * <p>
 * Plan together: a visitor has one state for the own world (forSession) and one per joined session (forPlan). In a
 * session every change is published to the {@link PlanSession} (the others get it pushed), undo / redo is the history
 * of the session (last change of anybody) and changes of the others come in through {@link #applyRemote}.
 * <p>
 * Private worlds: every own world is stored on the server ({@link PrivateWorlds}, two years). A state per opened world
 * (forWorld); "/" without any world is an unsaved state (forSession) that becomes a private world with its first
 * change (then the address changes to /w/{id}).
 */
@Getter
class CalculatorState {

    // undo history: at most this many steps and roughly this many bytes (gzip: a big logistics world is ~0.7 MB of
    // json, ~50 kB compressed)
    private static final int MAX_STEPS = 100;
    private static final int MAX_HISTORY_BYTES = 2_000_000;

    // what changed, so the selection bar only rebuilds when the selection changes (keeps focus in its fields).
    // DISPLAY = only how things are shown (icon style), everything that shows pictures is drawn again
    // WORLDS = the list of worlds of this browser changed (an unsaved world was stored)
    enum Change { DATA, SELECTION, SAVE, DISPLAY, WORLDS }

    private FactorySave save;
    private Integer selectedFactoryIndex;     // factory of the selection (also set when a machine / connection is selected)
    private Integer selectedMachineId;
    // several machines of one factory (Ctrl+click / Ctrl+drag), only used with 2 or more (one = selectedMachineId)
    private final Set<Integer> selectedMachineIds = new LinkedHashSet<>();
    private Connection selectedConnection;
    private FactoryLink selectedLink;          // link between two factories (no factory index)
    private Integer selectedBeltId;            // logistics mode: belt / pipe of the factory of the selection
    private Integer selectedPartId;            // logistics mode: splitter / merger / junction
    private final List<Consumer<Change>> listeners = new ArrayList<>();
    private final SnapshotHistory undo = new SnapshotHistory(MAX_STEPS, MAX_HISTORY_BYTES);
    private final SnapshotHistory redo = new SnapshotHistory(MAX_STEPS, MAX_HISTORY_BYTES);
    private String current;                    // json of the save as it is now (top of the history)
    // machines clicked in the factory of the selection, newest first (Auto balance follows the last clicked neighbour)
    private final List<Integer> recentMachines = new ArrayList<>();
    private Integer recentFactory;
    // Plan together (null for the own world): the session, this visitor in it, the version of the session shown
    private PlanSession plan;
    private PlanSession.Member member;
    private long planVersion;
    // what the others changed lately (shown as floating names on the grid for a few seconds), with the time
    private final List<RemoteMark> remoteMarks = new ArrayList<>();
    // the open views of this state (several tabs), changes of the others are put into their UIs
    private final List<UI> uis = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final List<Runnable> presenceListeners = new ArrayList<>();
    // private world (null: Plan together, or not stored yet), the store and the profile of this browser
    private PrivateWorld world;
    private PrivateWorlds worlds;
    private Profile profile;
    private boolean limitWarned;
    // practice world of the tutorial (not stored) and the step the player is at
    private boolean tutorial;
    private int tutorialStep;

    record RemoteMark(PlanSession.Mark mark, long version, long time) {
    }

    private static final String GAME_PICTURES = "pl-game-pictures";
    private static final String PLAN_STATES = "pl-plan-states";
    private static final String WORLD_STATES = "pl-world-states";
    private static final String TUTORIAL_STATE = "pl-tutorial-state";

    CalculatorState() {
        setSave(FactorySave.newWorld("My save"));
    }

    // the state of this visitor, created on the first visit
    static CalculatorState forSession() {
        VaadinSession session = VaadinSession.getCurrent();
        CalculatorState state = session.getAttribute(CalculatorState.class);
        if (state == null) {
            state = new CalculatorState();
            session.setAttribute(CalculatorState.class, state);
        }
        return state;
    }

    // "/" without a stored world: becomes a private world of this browser with its first change
    static CalculatorState unsaved(PrivateWorlds worlds, Profile profile) {
        CalculatorState state = forSession();
        state.worlds = worlds;
        state.profile = profile;
        return state;
    }

    // the practice world of the tutorial: never stored (no PrivateWorlds), kept in the browser session so a reload
    // keeps the progress; fresh = start again from an empty world (button in the help dialog)
    static CalculatorState forTutorial(boolean fresh) {
        VaadinSession session = VaadinSession.getCurrent();
        CalculatorState state = (CalculatorState) session.getAttribute(TUTORIAL_STATE);
        if (state == null || fresh) {
            state = new CalculatorState();
            state.tutorial = true;
            state.setSave(FactorySave.newWorld("Tutorial"));
            session.setAttribute(TUTORIAL_STATE, state);
        }
        return state;
    }

    // the tutorial is closed: its world is thrown away
    static void endTutorial() {
        VaadinSession.getCurrent().setAttribute(TUTORIAL_STATE, null);
    }

    void setTutorialStep(int step) {
        tutorialStep = step;
    }

    // the state of an opened private world (kept in the browser session with its undo history); loaded again when the
    // world was changed somewhere else (another browser with the same code)
    static CalculatorState forWorld(PrivateWorlds worlds, Profile profile, PrivateWorld world) {
        java.util.Map<String, CalculatorState> states = worldStates();
        CalculatorState state = states.get(world.getId());
        if (state == null) {
            state = new CalculatorState();
            states.put(world.getId(), state);
        }
        state.worlds = worlds;
        state.profile = profile;
        if (state.world != world || !world.getJson().equals(state.current)) {
            state.world = world;
            state.loadWorld();
        }
        return state;
    }

    // the state of a world is not needed any more (deleted)
    static void forgetWorld(String id) {
        worldStates().remove(id);
    }

    // states of the private worlds opened in this browser session, by world id
    @SuppressWarnings("unchecked")
    private static java.util.Map<String, CalculatorState> worldStates() {
        VaadinSession session = VaadinSession.getCurrent();
        java.util.Map<String, CalculatorState> states = (java.util.Map<String, CalculatorState>) session.getAttribute(WORLD_STATES);
        if (states == null) {
            states = new java.util.concurrent.ConcurrentHashMap<>();
            session.setAttribute(WORLD_STATES, states);
        }
        return states;
    }

    // the world as it is stored; a broken file opens as an empty world (the next change overwrites it)
    private void loadWorld() {
        String json = world.getJson();
        FactorySave loaded;
        try {
            loaded = FactorySave.fromJson(json);
        } catch (RuntimeException ex) {
            loaded = FactorySave.newWorld("My world");
        }
        save = loaded;
        undo.clear();
        redo.clear();
        current = json;
        clear();
        recentMachines.clear();
    }

    // the private world of this state is stored on the server with every change; an unsaved world ("/") becomes one
    private void persist() {
        if (worlds == null || plan != null) {
            return;
        }
        if (world != null) {
            PrivateWorld now = worlds.update(profile, world, current, save.getName());
            if (now != null) {
                world = now;
            }
            return;
        }
        try {
            if (profile == null) {
                profile = worlds.profileOrCreate(Owner.ensure());
            }
            world = worlds.create(profile, current, save.getName());
        } catch (PrivateWorlds.LimitException ex) {
            if (!limitWarned) {
                limitWarned = true;
                Notifications.warning("This world is not saved: " + ex.getMessage());
            }
            return;
        }
        // from now on this state belongs to the stored world: "/" opens the newest world, the address shows this one
        VaadinSession session = VaadinSession.getCurrent();
        if (session.getAttribute(CalculatorState.class) == this) {
            session.setAttribute(CalculatorState.class, null);
        }
        worldStates().put(world.getId(), this);
        UI ui = UI.getCurrent();
        if (ui != null) {
            ui.getPage().getHistory().replaceState(null, "w/" + world.getId());
        }
        fire(Change.WORLDS);
    }

    // a new (empty) private world, opened right away; the limit message as LimitException
    static String createWorld(PrivateWorlds worlds, CalculatorState from) {
        Profile profile = from.profile != null ? from.profile : worlds.profileOrCreate(Owner.ensure());
        return worlds.create(profile, FactorySave.newWorld("My world").toJson(), "My world").getId();
    }

    // the state of this visitor in a Plan together session, null if not logged in there yet (in this browser session)
    @SuppressWarnings("unchecked")
    static CalculatorState forPlan(String id) {
        java.util.Map<String, CalculatorState> states =
                (java.util.Map<String, CalculatorState>) VaadinSession.getCurrent().getAttribute(PLAN_STATES);
        return states == null ? null : states.get(id);
    }

    // logs this visitor into the session with a name; the world of the session is loaded
    @SuppressWarnings("unchecked")
    static CalculatorState joinPlan(PlanSession plan, String name) {
        VaadinSession session = VaadinSession.getCurrent();
        java.util.Map<String, CalculatorState> states = (java.util.Map<String, CalculatorState>) session.getAttribute(PLAN_STATES);
        if (states == null) {
            states = new java.util.HashMap<>();
            session.setAttribute(PLAN_STATES, states);
        }
        CalculatorState state = new CalculatorState();
        state.plan = plan;
        state.loadPlan();
        state.member = plan.join(name, state.new RemoteListener());
        states.put(plan.getId(), state);
        return state;
    }

    // ---------- Access ----------

    // settings menu: official game pictures instead of the drawn icons (remembered in the browser, see TopBar);
    // one choice for the whole browser session (own world and sessions); default = game pictures when installed
    static boolean gamePicturesOfSession() {
        VaadinSession session = VaadinSession.getCurrent();
        if (session == null) {
            return false;
        }
        Object chosen = session.getAttribute(GAME_PICTURES);
        return chosen == null ? Icons.gamePicturesAvailable() : Boolean.TRUE.equals(chosen);
    }

    boolean isGamePictures() {
        return gamePicturesOfSession();
    }

    void setGamePictures(boolean gamePictures) {
        if (isGamePictures() != gamePictures) {
            VaadinSession.getCurrent().setAttribute(GAME_PICTURES, gamePictures);
            fire(Change.DISPLAY);
        }
    }

    boolean isPlanTogether() {
        return plan != null;
    }

    GameSettings getSettings() {
        return save.getSettings();
    }

    // factory of the current selection, null if nothing is selected
    Factory getFactory() {
        return selectedFactoryIndex == null ? null : save.getFactories().get(selectedFactoryIndex);
    }

    FactoryMachine getSelectedMachine() {
        return selectedMachineId == null ? null : getFactory().getMachine(selectedMachineId);
    }

    boolean isFactorySelected() {
        return selectedFactoryIndex != null && selectedMachineId == null && selectedMachineIds.isEmpty()
                && selectedConnection == null && selectedLink == null && selectedBeltId == null && selectedPartId == null;
    }

    // two or more machines selected (they are all in the factory of the selection)
    boolean isMultiSelection() {
        return !selectedMachineIds.isEmpty();
    }

    // the selected machines: several, the one selected machine or none
    List<FactoryMachine> getSelectedMachines() {
        if (isMultiSelection()) {
            return selectedMachineIds.stream().map(getFactory()::getMachine).toList();
        }
        FactoryMachine single = getSelectedMachine();
        return single == null ? List.of() : List.of(single);
    }

    boolean isMachineSelected(int factory, int machineId) {
        return Integer.valueOf(factory).equals(selectedFactoryIndex)
                && (Integer.valueOf(machineId).equals(selectedMachineId) || selectedMachineIds.contains(machineId));
    }

    // ---------- Changes ----------

    // a new / loaded world starts a new history (in a session it is a change like every other, for everybody)
    void setSave(FactorySave save) {
        if (plan != null) {
            this.save = save;
            clear();
            String json = save.toJson();
            if (!json.equals(current)) {
                current = json;
                planVersion = plan.publish(member, json);
            }
            fire(Change.SAVE);
            return;
        }
        this.save = save;
        undo.clear();
        redo.clear();
        current = save.toJson();
        clear();
        recentMachines.clear();
        persist();
        fire(Change.SAVE);
    }

    // ---------- Undo / redo ----------

    boolean canUndo() {
        return plan != null ? plan.canUndo() : !undo.isEmpty();
    }

    boolean canRedo() {
        return plan != null ? plan.canRedo() : !redo.isEmpty();
    }

    // in a session: the last change of anybody (the result comes back through applyRemote)
    boolean undo() {
        if (plan != null) {
            return plan.undo(member);
        }
        if (undo.isEmpty()) {
            return false;
        }
        redo.push(current);
        restore(undo.pop());
        return true;
    }

    boolean redo() {
        if (plan != null) {
            return plan.redo(member);
        }
        if (redo.isEmpty()) {
            return false;
        }
        undo.push(current);
        restore(redo.pop());
        return true;
    }

    private void restore(String json) {
        boolean changed = !json.equals(current);
        current = json;
        save = FactorySave.fromJson(json);
        clear();
        if (changed) {
            persist();
        }
        fire(Change.SAVE);
    }

    // remembers the state before a change (only if something really changed); in a session it goes to the others
    private void record() {
        String json = save.toJson();
        if (json.equals(current)) {
            return;
        }
        if (plan != null) {
            current = json;
            planVersion = plan.publish(member, json);
            return;
        }
        undo.push(current);
        redo.clear();
        current = json;
        persist();
    }

    void selectFactory(int factory) {
        clear();
        selectedFactoryIndex = factory;
        fire(Change.SELECTION);
    }

    void selectMachine(int factory, int machineId) {
        clear();
        selectedFactoryIndex = factory;
        selectedMachineId = machineId;
        if (!Integer.valueOf(factory).equals(recentFactory)) {
            recentMachines.clear();
            recentFactory = factory;
        }
        recentMachines.remove(Integer.valueOf(machineId));
        recentMachines.addFirst(machineId);
        if (recentMachines.size() > 20) {
            recentMachines.removeLast();
        }
        fire(Change.SELECTION);
    }

    // Ctrl+click: adds the machine to the selection or takes it out. In another factory (or when no machine is
    // selected) it starts a new selection, a selection always stays inside one factory
    void toggleMachine(int factory, int machineId) {
        if (!Integer.valueOf(factory).equals(selectedFactoryIndex) || (selectedMachineId == null && !isMultiSelection())) {
            selectMachine(factory, machineId);
            return;
        }
        Set<Integer> ids = new LinkedHashSet<>(selectedMachineIds);
        if (selectedMachineId != null) {
            ids.add(selectedMachineId);
        }
        if (!ids.remove(machineId)) {
            ids.add(machineId);
        }
        selectMachines(factory, ids);
    }

    // several machines of one factory (one = normal selection, none = nothing selected)
    void selectMachines(int factory, java.util.Collection<Integer> ids) {
        if (ids.isEmpty()) {
            clear();
            fire(Change.SELECTION);
        } else if (ids.size() == 1) {
            selectMachine(factory, ids.iterator().next());
        } else {
            clear();
            selectedFactoryIndex = factory;
            selectedMachineIds.addAll(ids);
            fire(Change.SELECTION);
        }
    }

    // the machine connected to this one (either direction) that was clicked last before it, null if none
    Integer lastClickedNeighbour(int machineId) {
        Factory factory = getFactory();
        if (factory == null || !Integer.valueOf(selectedFactoryIndex).equals(recentFactory)) {
            return null;
        }
        return recentMachines.stream()
                .filter(id -> id != machineId)
                .filter(id -> factory.getConnections().stream().anyMatch(c ->
                        (c.fromMachineId() == id && c.toMachineId() == machineId)
                                || (c.toMachineId() == id && c.fromMachineId() == machineId)))
                .findFirst().orElse(null);
    }

    void selectConnection(int factory, Connection connection) {
        clear();
        selectedFactoryIndex = factory;
        selectedConnection = connection;
        fire(Change.SELECTION);
    }

    void selectBelt(int factory, int beltId) {
        clear();
        selectedFactoryIndex = factory;
        selectedBeltId = beltId;
        fire(Change.SELECTION);
    }

    void selectPart(int factory, int partId) {
        clear();
        selectedFactoryIndex = factory;
        selectedPartId = partId;
        fire(Change.SELECTION);
    }

    de.waifjyux.satisfactorycalculator.backend.logistics.Belt getSelectedBelt() {
        Factory factory = getFactory();
        return selectedBeltId == null || factory == null || !factory.isLogisticsMode() ? null
                : factory.getLogistics().findBelt(selectedBeltId);
    }

    de.waifjyux.satisfactorycalculator.backend.logistics.Part getSelectedPart() {
        Factory factory = getFactory();
        return selectedPartId == null || factory == null || !factory.isLogisticsMode() ? null
                : factory.getLogistics().findPart(selectedPartId);
    }

    void selectLink(FactoryLink link) {
        clear();
        selectedLink = link;
        fire(Change.SELECTION);
    }

    void replaceSelectedLink(FactoryLink link) {
        selectedLink = link;
    }

    void clearSelection() {
        if (selectedFactoryIndex != null || selectedLink != null) {
            clear();
            fire(Change.SELECTION);
        }
    }

    // the selected connection record is replaced when its amount changes
    void replaceSelectedConnection(Connection connection) {
        selectedConnection = connection;
    }

    void dataChanged() {
        // too big already before the simulation (it would take long): back to the state before the change
        String before = SaveLimits.problem(save);
        if (before != null) {
            Notifications.error(before);
            restore(current);
            return;
        }
        // logistics mode: belts that no longer fit go away, the flow is simulated again (the connections follow it)
        try {
            save.getFactories().forEach(f -> f.refresh(save.getSettings()));
        } catch (RuntimeException ex) {
            Notifications.error("That did not work: " + ex.getMessage());
            restore(current);
            return;
        }
        // too big: back to the state before the change
        String tooBig = SaveLimits.problem(save);
        if (tooBig != null) {
            Notifications.error(tooBig);
            restore(current);
            return;
        }
        // links whose resource is no longer made / needed go away (e.g. after a recipe change)
        save.removeInvalidLinks();
        record();
        // simple factories with a kept logistics layout: the changed sections are laid again in the background
        LogisticsPrefetch.changed(save);
        // a deleted factory / machine / connection / link can not stay selected
        if (isMultiSelection() && selectedFactoryIndex < save.getFactories().size()) {
            Factory factory = getFactory();
            List<Integer> left = selectedMachineIds.stream()
                    .filter(id -> factory.getMachines().stream().anyMatch(m -> m.getId() == id)).toList();
            if (left.size() != selectedMachineIds.size()) {
                selectMachines(selectedFactoryIndex, left);
            }
        }
        if ((selectedFactoryIndex != null || selectedLink != null) && !stillExists()) {
            clearSelection();
        }
        fire(Change.DATA);
    }

    private boolean stillExists() {
        if (selectedLink != null) {
            return save.getLinks().contains(selectedLink);
        }
        if (selectedFactoryIndex >= save.getFactories().size()) {
            return false;
        }
        Factory factory = getFactory();
        if (selectedMachineId != null && factory.getMachines().stream().noneMatch(m -> m.getId() == selectedMachineId)) {
            return false;
        }
        if ((selectedBeltId != null && getSelectedBelt() == null) || (selectedPartId != null && getSelectedPart() == null)) {
            return false;
        }
        return selectedConnection == null || factory.getConnections().contains(selectedConnection);
    }

    // ---------- Plan together ----------

    // the world of the session as it is now
    private void loadPlan() {
        String json;
        synchronized (plan) {
            json = plan.getJson();
            planVersion = plan.getVersion();
        }
        save = FactorySave.fromJson(json);
        current = save.toJson();
    }

    // a view of this state was opened (tab, reload): it gets the changes of the others; a member that left (all
    // tabs closed) comes back with the same name
    void attachView(UI ui) {
        uis.add(ui);
        if (plan != null) {
            plan.attach(member);
            if (plan.getVersion() != planVersion) {
                loadPlan();
                clear();
                fire(Change.SAVE);
            }
        }
    }

    void detachView(UI ui) {
        uis.remove(ui);
        if (plan != null) {
            plan.detach(member);
        }
    }

    // leaves the session for good in this browser session (the next visit of the link asks for name + password)
    @SuppressWarnings("unchecked")
    void leavePlan() {
        if (plan == null) {
            return;
        }
        plan.leave(member);
        java.util.Map<String, CalculatorState> states =
                (java.util.Map<String, CalculatorState>) VaadinSession.getCurrent().getAttribute(PLAN_STATES);
        if (states != null) {
            states.remove(plan.getId());
        }
    }

    // leaves the session with this id in this browser session (if logged in there)
    static void leavePlan(String id) {
        CalculatorState state = forPlan(id);
        if (state != null) {
            state.leavePlan();
        }
    }

    // somebody else changed the session (or undid something): the newest state of the session is shown (also when
    // several changes came in at once), the names go to what was changed. Runs in the UI of this visitor.
    // The selection bar is only built again when what it shows was changed (so typing in it is not interrupted), the
    // world panel only when name / settings of the world changed
    void applyRemote(List<PlanSession.Mark> marks, String notice) {
        long now = System.currentTimeMillis();
        remoteMarks.removeIf(m -> now - m.time() > MARK_MILLIS * 2);
        if (plan.getVersion() != planVersion) {
            Integer factory = selectedFactoryIndex;
            Integer machine = selectedMachineId;
            Set<Integer> machines = new LinkedHashSet<>(selectedMachineIds);
            Connection connection = selectedConnection;
            FactoryLink link = selectedLink;
            Integer belt = selectedBeltId;
            Integer part = selectedPartId;
            String selectionBefore = selectionSnapshot();
            String worldBefore = worldSnapshot();
            loadPlan();
            reselect(factory, machine, machines, connection, link);
            if ((belt != null || part != null) && factory != null && factory < save.getFactories().size()) {
                selectedFactoryIndex = factory;
                selectedBeltId = belt;
                selectedPartId = part;
                if (!stillExists()) {
                    clear();
                }
            }
            marks.forEach(m -> remoteMarks.add(new RemoteMark(m, planVersion, now)));
            if (!worldBefore.equals(worldSnapshot())) {
                fire(Change.SAVE);
            } else {
                fire(Change.DATA);
                if (!selectionBefore.equals(selectionSnapshot())) {
                    fire(Change.SELECTION);
                }
            }
        } else if (!marks.isEmpty()) {
            marks.forEach(m -> remoteMarks.add(new RemoteMark(m, planVersion, now)));
            fire(Change.DATA);
        }
        if (notice != null) {
            // in every open tab of this visitor
            for (UI ui : uis) {
                try {
                    ui.access(() -> Notifications.info(notice));
                } catch (RuntimeException ex) {
                    // tab closed
                }
            }
        }
    }

    // how long the floating name of somebody else stays (the graph shows it a bit shorter)
    static final long MARK_MILLIS = 2500;

    // the floating names of the last seconds
    List<RemoteMark> getRecentMarks() {
        long now = System.currentTimeMillis();
        return remoteMarks.stream().filter(m -> now - m.time() < MARK_MILLIS).toList();
    }

    private static final tools.jackson.databind.json.JsonMapper SNAPSHOT = tools.jackson.databind.json.JsonMapper.builder().build();

    // name + settings of the world
    private String worldSnapshot() {
        return save.getName() + "|" + SNAPSHOT.writeValueAsString(save.getSettings());
    }

    // everything the selection bar shows for the selection (the thing itself + what is connected to it), "" = nothing
    private String selectionSnapshot() {
        if (selectedLink != null) {
            return "L" + SNAPSHOT.writeValueAsString(selectedLink) + save.getLinks().size();
        }
        if (selectedFactoryIndex == null) {
            return "";
        }
        Factory factory = getFactory();
        List<Integer> ids = isMultiSelection() ? List.copyOf(selectedMachineIds)
                : selectedMachineId != null ? List.of(selectedMachineId)
                : selectedConnection != null ? java.util.stream.Stream.of(selectedConnection.fromMachineId(),
                selectedConnection.toMachineId()).filter(id -> id != Factory.PORT).toList()
                : List.of();
        StringBuilder text = new StringBuilder(selectedFactoryIndex + "|" + factory.getName() + "|"
                + SNAPSHOT.writeValueAsString(selectedConnection) + "|" + factory.isLogisticsMode() + "|"
                + SNAPSHOT.writeValueAsString(getSelectedBelt()) + "|" + SNAPSHOT.writeValueAsString(getSelectedPart()) + "|");
        for (int id : ids) {
            text.append(SNAPSHOT.writeValueAsString(factory.getMachine(id)));
            factory.getConnections().stream().filter(c -> c.fromMachineId() == id || c.toMachineId() == id)
                    .map(SNAPSHOT::writeValueAsString).sorted().forEach(text::append);
        }
        return text.toString();
    }

    // the browser session of a visitor ended: it leaves all its sessions (the names are free again)
    @SuppressWarnings("unchecked")
    static void sessionEnded(VaadinSession session) {
        java.util.Map<String, CalculatorState> states =
                (java.util.Map<String, CalculatorState>) session.getAttribute(PLAN_STATES);
        if (states != null) {
            states.values().forEach(s -> s.plan.leave(s.member));
        }
    }

    // the session object this state works with is not the loaded one any more (or the member left): log in again
    boolean isStale(PlanSession current) {
        return plan != current || !plan.isMember(member);
    }

    // the selection stays when what was selected still exists in the new world
    private void reselect(Integer factory, Integer machine, Set<Integer> machines, Connection connection, FactoryLink link) {
        clear();
        if (link != null) {
            selectedLink = save.getLinks().stream().filter(l -> l.fromFactory() == link.fromFactory()
                    && l.toFactory() == link.toFactory() && l.resource() == link.resource()).findFirst().orElse(null);
            return;
        }
        if (factory == null || factory >= save.getFactories().size()) {
            return;
        }
        Factory f = save.getFactories().get(factory);
        java.util.function.IntPredicate exists = id -> f.getMachines().stream().anyMatch(m -> m.getId() == id);
        if (machine != null) {
            if (exists.test(machine)) {
                selectedFactoryIndex = factory;
                selectedMachineId = machine;
            }
        } else if (!machines.isEmpty()) {
            List<Integer> left = machines.stream().filter(exists::test).toList();
            if (left.size() == 1) {
                selectedFactoryIndex = factory;
                selectedMachineId = left.getFirst();
            } else if (left.size() > 1) {
                selectedFactoryIndex = factory;
                selectedMachineIds.addAll(left);
            }
        } else if (connection != null) {
            f.getConnections().stream().filter(c -> c.fromMachineId() == connection.fromMachineId()
                            && c.toMachineId() == connection.toMachineId() && c.resource() == connection.resource())
                    .findFirst().ifPresent(c -> {
                        selectedFactoryIndex = factory;
                        selectedConnection = c;
                    });
        } else {
            selectedFactoryIndex = factory;
        }
    }

    // TopBar: who is in the session (called in the UI)
    void addPresenceListener(Component owner, Runnable listener) {
        presenceListeners.add(listener);
        owner.addDetachListener(e -> presenceListeners.remove(listener));
    }

    // the session tells this visitor about changes; they are put into one open UI of the visitor (its Vaadin session
    // is locked there, so this never runs at the same time as a click of the visitor)
    private final class RemoteListener implements PlanSession.Listener {
        @Override
        public void changed(long version, String author, List<PlanSession.Mark> marks, String notice) {
            inUi(() -> applyRemote(marks, notice));
        }

        @Override
        public void membersChanged() {
            inUi(() -> List.copyOf(presenceListeners).forEach(Runnable::run));
        }

        private void inUi(Runnable task) {
            UI ui = uis.isEmpty() ? null : uis.getLast();
            if (ui == null) {
                return; // no tab open: the world is loaded again when one is opened (attachView)
            }
            try {
                ui.access(task::run);
            } catch (RuntimeException ex) {
                // the tab was just closed / the application stops
            }
        }
    }

    private void clear() {
        selectedFactoryIndex = null;
        selectedMachineId = null;
        selectedMachineIds.clear();
        selectedConnection = null;
        selectedLink = null;
        selectedBeltId = null;
        selectedPartId = null;
    }

    // the listener lives as long as its component is attached (the state outlives the views of a reloaded page)
    void addListener(Component owner, Consumer<Change> listener) {
        listeners.add(listener);
        owner.addDetachListener(e -> listeners.remove(listener));
    }

    private void fire(Change change) {
        List.copyOf(listeners).forEach(listener -> listener.accept(change));
    }

}
