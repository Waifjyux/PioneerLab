package de.waifjyux.satisfactorycalculator.backend.ui;

import de.waifjyux.satisfactorycalculator.backend.machine.BuildCost;
import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BuildCostSummaryTest {

    @Test
    void everyMachineHasACost() {
        for (Machines m : Machines.values()) {
            BuildCost cost = BuildCost.of(m);
            assertFalse(cost.items().isEmpty(), m.name());
            cost.items().values().forEach(a -> assertTrue(a > 0, m.name()));
        }
        // a few values straight from the 1.2 Docs
        assertEquals(2, BuildCost.of(Machines.CONSTRUCTOR).items().get(Resource.REINFORCED_IRON_PLATE));
        assertEquals(8, BuildCost.of(Machines.CONSTRUCTOR).items().get(Resource.CABLE));
        assertEquals(10, BuildCost.of(Machines.ALIEN_POWER_AUGMENTER).somersloops());
    }

    @Test
    void stepsAndTotal() {
        FactoryMachine smelters = new FactoryMachine(0, Machines.SMELTER);
        smelters.setQuantity(4);
        FactoryMachine constructors = new FactoryMachine(1, Machines.CONSTRUCTOR);
        constructors.setQuantity(3);
        constructors.setClockSpeed(1.6f);                       // 2 shards each
        FactoryMachine moreSmelters = new FactoryMachine(2, Machines.SMELTER);
        moreSmelters.setSomersloops(1);                          // 1 smelter with a sloop

        BuildCostSummary cost = BuildCostSummary.of(List.of(constructors, smelters, moreSmelters));
        assertEquals(2, cost.steps().size());
        assertEquals(Machines.SMELTER, cost.steps().get(0).machine());      // order of Machines
        assertEquals(5, cost.steps().get(0).buildings());
        assertEquals(25, cost.steps().get(0).items().get(Resource.IRON_ROD));
        assertEquals(8, cost.total().get(Resource.CABLE) / 3);
        assertEquals(40, cost.total().get(Resource.WIRE));
        assertEquals(6, cost.powerShards());
        assertEquals(1, cost.somersloops());
        assertEquals(8, cost.buildings());
    }

    @Test
    void shards() {
        assertEquals(0, BuildCostSummary.powerShards(1f));
        assertEquals(0, BuildCostSummary.powerShards(0.5f));
        assertEquals(1, BuildCostSummary.powerShards(1.5f));
        assertEquals(2, BuildCostSummary.powerShards(1.51f));
        assertEquals(3, BuildCostSummary.powerShards(2.5f));
    }
}
