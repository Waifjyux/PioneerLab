package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;

import de.waifjyux.satisfactorycalculator.backend.ui.Factory;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Geometry of the logistics mode (same values in CalculatorView / factory-graph.tsx). A grid cell (260 x 240) has 4
 * connector columns of 65 px. A machine needs as many columns as it has connectors on one side (max of inputs /
 * outputs over all its recipes): Constructor 1 -> 4 per cell, Assembler 2 -> 2 per cell, Manufacturer 4 -> 1 per cell.
 * A group of 10 Constructors is 3 cells wide (2.5 used). Free cells are split into 4 x 3 sub cells (65 x 80) for
 * splitters / mergers / junctions: the top row for mergers (outputs of the row above), the bottom row for splitters
 * (inputs of the row below), the middle row is free for own parts, so a part sits right above / below the connector
 * it serves.
 */
public final class LogisticsGrid {

    public static final int CELL_WIDTH = 260;
    public static final int CELL_HEIGHT = 240;
    public static final int COLUMNS = 4;
    public static final int SUB_WIDTH = CELL_WIDTH / COLUMNS;   // 65
    public static final int SUB_ROWS = 3;
    public static final int SUB_HEIGHT = CELL_HEIGHT / SUB_ROWS; // 80

    private static final Map<Machines, Integer> SLOTS = new EnumMap<>(Machines.class);

    static {
        for (Machines machine : Machines.values()) {
            int slots = 1;
            for (MachineRecipe recipe : machine.getRecipes()) {
                slots = Math.max(slots, Math.max(distinct(recipe.getRecipe().inputs()), distinct(recipe.getRecipe().outputs())));
            }
            SLOTS.put(machine, Math.min(COLUMNS, slots));
        }
    }

    private LogisticsGrid() {
    }

    private static int distinct(List<Recipe.RecipeThroughput> list) {
        return (int) list.stream().map(Recipe.RecipeThroughput::resource).distinct().count();
    }

    // connector columns one machine of this type needs (1, 2 or 4)
    public static int columnsPerMachine(Machines machine) {
        return COLUMNS / machinesPerCell(machine);
    }

    public static int machinesPerCell(Machines machine) {
        return Math.max(1, COLUMNS / SLOTS.get(machine));
    }

    // cells the group is wide in the logistics mode
    public static int cells(FactoryMachine machine) {
        int perCell = machinesPerCell(machine.getMachine());
        return Math.max(1, (machine.getQuantity() + perCell - 1) / perCell);
    }

    // ---------- Everything on the sub grid (user 2026-11-30: "alles auf einem 4 breiten 3 hohen grid") ----------
    // In the logistics mode machines, splitters and mergers all sit on the sub cells (65 x 80). A machine group is
    // MACHINE_ROWS sub rows high and as wide as its machines (at least one cell = 4 columns); between two machine rows
    // the builder leaves FREE_ROWS sub rows (top: mergers of the row above, bottom: splitters of the row below).
    public static final int MACHINE_ROWS = 2;
    public static final int FREE_ROWS = 2;
    public static final int ROW_PITCH = (MACHINE_ROWS + FREE_ROWS) * SUB_HEIGHT;

    // sub columns of a machine group
    public static int subColumns(FactoryMachine machine) {
        return Math.max(COLUMNS, machine.getQuantity() * columnsPerMachine(machine.getMachine()));
    }

    public static double width(FactoryMachine machine) {
        return subColumns(machine) * SUB_WIDTH;
    }

    public static double height() {
        return MACHINE_ROWS * SUB_HEIGHT;
    }

    // sub cells ("col:row") a group covers
    public static List<String> subCells(FactoryMachine machine) {
        long cx = Math.round(machine.getX() / SUB_WIDTH);
        long cy = Math.round(machine.getY() / SUB_HEIGHT);
        List<String> cells = new ArrayList<>();
        for (int i = 0; i < subColumns(machine); i++) {
            for (int j = 0; j < MACHINE_ROWS; j++) {
                cells.add((cx + i) + ":" + (cy + j));
            }
        }
        return cells;
    }

    public static String subCell(double x, double y) {
        return Math.round(x / SUB_WIDTH) + ":" + Math.round(y / SUB_HEIGHT);
    }

    // column (0 = first column of the group) of connector k of count on one side of machine `instance`
    public static int column(Machines machine, int instance, int k, int count) {
        int per = columnsPerMachine(machine);
        return instance * per + k + Math.max(0, (per - count) / 2);
    }

    // connector names of one machine of the group: resource names (enum order like the machine box), "ANY" for the
    // AWESOME Sink; a machine without recipe / resource has none
    public static List<String> inputs(FactoryMachine machine, GameSettings settings) {
        if (machine.isAcceptingAnyItem()) {
            return List.of(End.ANY);
        }
        if (machine.isOpen()) {
            return List.of();
        }
        return machine.getInputsPerMinute(settings).keySet().stream().map(Enum::name).toList();
    }

    public static List<String> outputs(FactoryMachine machine, GameSettings settings) {
        if (machine.isOpen()) {
            return List.of();
        }
        return machine.getOutputsPerMinute(settings).keySet().stream().map(Enum::name).toList();
    }

    // Connectors with the factory: a machine without recipe / resource (open) shows one connector per resource that
    // already has a belt + a free one ("ANY") while a recipe could still take / make something more, like the free
    // port of the simple mode. A belt dragged to the free one gets the resource of its other end.
    public static List<String> inputs(Factory factory, FactoryMachine machine, GameSettings settings) {
        return open(machine) ? openHandles(factory, machine, false, settings) : inputs(machine, settings);
    }

    public static List<String> outputs(Factory factory, FactoryMachine machine, GameSettings settings) {
        return open(machine) ? openHandles(factory, machine, true, settings) : outputs(machine, settings);
    }

    // can a belt with this connector name (resource name) be at the machine
    public static boolean accepts(Factory factory, FactoryMachine machine, String handle, boolean source, GameSettings settings) {
        if (!open(machine)) {
            return (source ? outputs(machine, settings) : inputs(machine, settings)).contains(handle);
        }
        Resource r = resource(handle);
        if (r == null) {
            return false;
        }
        if (beltResources(factory, machine.getId(), source).contains(r)) {
            return true;
        }
        return (source ? factory.getPossibleOutputs(machine.getId(), settings) : factory.getPossibleInputs(machine.getId(), settings))
                .contains(r);
    }

    public static boolean open(FactoryMachine machine) {
        return machine.isOpen() && !machine.isAcceptingAnyItem();
    }

    private static List<String> openHandles(Factory factory, FactoryMachine machine, boolean source, GameSettings settings) {
        List<String> handles = new ArrayList<>(beltResources(factory, machine.getId(), source).stream().map(Enum::name).toList());
        Set<Resource> possible = source ? factory.getPossibleOutputs(machine.getId(), settings)
                : factory.getPossibleInputs(machine.getId(), settings);
        if (!possible.isEmpty() && handles.size() < columnsPerMachine(machine.getMachine())) {
            handles.add(End.ANY);
        }
        return handles;
    }

    // resources of the belts at the connectors of a machine (all machines of the group), in enum order
    public static Set<Resource> beltResources(Factory factory, int machineId, boolean source) {
        Set<Resource> result = EnumSet.noneOf(Resource.class);
        Logistics lx = factory.getLogistics();
        if (lx == null) {
            return result;
        }
        for (Belt b : lx.getBelts()) {
            End end = source ? b.from() : b.to();
            if (end.kind() == End.Kind.MACHINE && end.id() == machineId) {
                Resource r = resource(end.handle());
                if (r != null) {
                    result.add(r);
                }
            }
        }
        return result;
    }

    // canvas x of the middle of a connector column / sub cell column
    public static double columnX(double machineX, int column) {
        return machineX + column * SUB_WIDTH;
    }

    public static Resource resource(String handle) {
        if (handle == null || End.ANY.equals(handle)) {
            return null;
        }
        try {
            return Resource.valueOf(handle);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    static List<Integer> range(int n) {
        List<Integer> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            list.add(i);
        }
        return list;
    }

}
