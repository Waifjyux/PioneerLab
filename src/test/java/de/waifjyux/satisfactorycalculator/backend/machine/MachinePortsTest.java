package de.waifjyux.satisfactorycalculator.backend.machine;

import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Every recipe / fuel must fit the conveyor / pipe ports of its machine (items in, fluids in, item out, fluid out).
 */
class MachinePortsTest {

    @Test
    void everyRecipeFitsThePortsOfItsMachine() {
        List<String> problems = new ArrayList<>();
        for (Machines machine : Machines.values()) {
            int itemIn = machine.is(MachineItemInput.class) ? machine.as(MachineItemInput.class).getInputItemAmount() : 0;
            int fluidIn = machine.is(MachineFluidInput.class) ? machine.as(MachineFluidInput.class).getInputFluidAmount() : 0;
            int itemOut = machine.is(MachineOutput.class) && machine.as(MachineOutput.class).hasOutputItem() ? 1 : 0;
            int fluidOut = machine.is(MachineOutput.class) && machine.as(MachineOutput.class).hasOutputFluid() ? 1 : 0;
            for (MachineRecipe recipe : machine.getRecipes()) {
                Recipe r = recipe.getRecipe();
                long items = r.inputs().stream().filter(t -> !t.resource().isFluid()).count();
                long fluids = r.inputs().stream().filter(t -> t.resource().isFluid()).count();
                long itemsOut = r.outputs().stream().filter(t -> !t.resource().isFluid()).count();
                long fluidsOut = r.outputs().stream().filter(t -> t.resource().isFluid()).count();
                if (items > itemIn || fluids > fluidIn || itemsOut > itemOut || fluidsOut > fluidOut) {
                    problems.add(machine + " " + r.name() + ": in " + items + "/" + itemIn + " items, " + fluids + "/"
                            + fluidIn + " fluids, out " + itemsOut + "/" + itemOut + " items, " + fluidsOut + "/" + fluidOut + " fluids");
                }
            }
        }
        assertEquals(List.of(), problems);
    }
}
