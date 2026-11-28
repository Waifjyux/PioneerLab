package de.waifjyux.satisfactorycalculator.view;

import de.waifjyux.satisfactorycalculator.backend.ui.Connection;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryLink;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import lombok.Getter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * State of one browser tab: the save that is edited + what is selected (a factory, a machine in a factory or
 * a connection in a factory). Lives only in the session (hosting plan a.1), components listen for changes.
 */
@Getter
class CalculatorState {

    // what changed, so the selection bar only rebuilds when the selection changes (keeps focus in its fields)
    enum Change { DATA, SELECTION, SAVE }

    private FactorySave save;
    private Integer selectedFactoryIndex;     // factory of the selection (also set when a machine / connection is selected)
    private Integer selectedMachineId;
    private Connection selectedConnection;
    private FactoryLink selectedLink;          // link between two factories (no factory index)
    private final List<Consumer<Change>> listeners = new ArrayList<>();

    CalculatorState() {
        setSave(new FactorySave("My save"));
    }

    // ---------- Access ----------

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

    void setSave(FactorySave save) {
        this.save = save;
        clear();
        fire(Change.SAVE);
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
        fire(Change.SELECTION);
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
        // links whose resource is no longer made / needed go away (e.g. after a recipe change)
        save.removeInvalidLinks();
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

    void addListener(Consumer<Change> listener) {
        listeners.add(listener);
    }

    private void fire(Change change) {
        listeners.forEach(listener -> listener.accept(change));
    }

}
