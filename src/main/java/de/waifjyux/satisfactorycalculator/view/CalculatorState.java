package de.waifjyux.satisfactorycalculator.view;

import de.waifjyux.satisfactorycalculator.backend.ui.Connection;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryLink;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.server.VaadinSession;
import de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits;
import lombok.Getter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;

/**
 * State of one visitor: the save that is edited + what is selected (a factory, a machine in a factory, a connection
 * in a factory or a link). Stored in the Vaadin session, so a reload keeps it; the session ends 10 minutes after the
 * last contact (server.servlet.session.timeout, an open tab keeps it alive). Components listen for changes.
 * Keeps an undo / redo history of json snapshots and puts the last state back when a change breaks the SaveLimits.
 */
@Getter
class CalculatorState {

    // undo history: at most this many steps and roughly this much text (a big world is ~100 kB of json)
    private static final int MAX_STEPS = 100;
    private static final int MAX_HISTORY_CHARS = 1_000_000;

    // what changed, so the selection bar only rebuilds when the selection changes (keeps focus in its fields).
    // DISPLAY = only how things are shown (icon style), everything that shows pictures is drawn again
    enum Change { DATA, SELECTION, SAVE, DISPLAY }

    private FactorySave save;
    private Integer selectedFactoryIndex;     // factory of the selection (also set when a machine / connection is selected)
    private Integer selectedMachineId;
    private Connection selectedConnection;
    private FactoryLink selectedLink;          // link between two factories (no factory index)
    private final List<Consumer<Change>> listeners = new ArrayList<>();
    private final Deque<String> undo = new ArrayDeque<>();
    private final Deque<String> redo = new ArrayDeque<>();
    private String current;                    // json of the save as it is now (top of the history)
    // machines clicked in the factory of the selection, newest first (Auto balance follows the last clicked neighbour)
    private final List<Integer> recentMachines = new ArrayList<>();
    private Integer recentFactory;
    // settings menu: official game pictures instead of the drawn icons (remembered in the browser, see TopBar)
    private boolean gamePictures;

    CalculatorState() {
        setSave(new FactorySave("My save"));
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

    // ---------- Access ----------

    void setGamePictures(boolean gamePictures) {
        if (this.gamePictures != gamePictures) {
            this.gamePictures = gamePictures;
            fire(Change.DISPLAY);
        }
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
        return selectedFactoryIndex != null && selectedMachineId == null && selectedConnection == null
                && selectedLink == null;
    }

    // ---------- Changes ----------

    // a new / loaded world starts a new history
    void setSave(FactorySave save) {
        this.save = save;
        undo.clear();
        redo.clear();
        current = save.toJson();
        clear();
        recentMachines.clear();
        fire(Change.SAVE);
    }

    // ---------- Undo / redo ----------

    boolean canUndo() {
        return !undo.isEmpty();
    }

    boolean canRedo() {
        return !redo.isEmpty();
    }

    boolean undo() {
        if (undo.isEmpty()) {
            return false;
        }
        redo.push(current);
        restore(undo.pop());
        return true;
    }

    boolean redo() {
        if (redo.isEmpty()) {
            return false;
        }
        undo.push(current);
        restore(redo.pop());
        return true;
    }

    private void restore(String json) {
        current = json;
        save = FactorySave.fromJson(json);
        clear();
        fire(Change.SAVE);
    }

    // remembers the state before a change (only if something really changed)
    private void record() {
        String json = save.toJson();
        if (json.equals(current)) {
            return;
        }
        undo.push(current);
        redo.clear();
        current = json;
        int chars = 0;
        int steps = 0;
        for (var it = undo.iterator(); it.hasNext(); ) {
            String step = it.next();
            chars += step.length();
            steps++;
            if (steps > MAX_STEPS || chars > MAX_HISTORY_CHARS) {
                it.remove();
            }
        }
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
        // a deleted factory / machine / connection / link can not stay selected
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
        return selectedConnection == null || factory.getConnections().contains(selectedConnection);
    }

    private void clear() {
        selectedFactoryIndex = null;
        selectedMachineId = null;
        selectedConnection = null;
        selectedLink = null;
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
