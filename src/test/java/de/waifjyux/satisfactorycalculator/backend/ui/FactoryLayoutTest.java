package de.waifjyux.satisfactorycalculator.backend.ui;

import de.waifjyux.satisfactorycalculator.backend.logistics.LogisticsBuilder;
import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.planner.PlanBuilder;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.BlenderRecipes;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FactoryLayoutTest {

    private static final GameSettings SETTINGS = new GameSettings();

    // Battery with every left over used again (the default of the Auto setup): water of the Blender goes back up
    private static Factory battery() {
        Set<Resource> reuse = EnumSet.noneOf(Resource.class);
        ProductionPlanner.Plan plan = null;
        for (int round = 0; round < 4; round++) {
            plan = ProductionPlanner.plan(new ProductionPlanner.Request(Resource.BATTERY, 10, SETTINGS, Map.of(), Set.of(),
                    Machines.MINER_MK1, ResourceQuality.NORMAL, true, Map.of(), Map.of(), Set.of(), reuse));
            Set<Resource> more = EnumSet.noneOf(Resource.class);
            plan.reusable().stream().filter(r -> !reuse.contains(r)).forEach(more::add);
            if (more.isEmpty()) {
                break;
            }
            reuse.addAll(more);
        }
        Factory f = new Factory("battery", 0, 0);
        PlanBuilder.buildAll(f, plan);
        f.connectPorts(SETTINGS);
        return f;
    }

    @Test
    void rowsFollowTheFlowAndOnlyByproductsGoUp() {
        Factory f = battery();
        Map<FactoryMachine, FactoryLayout.Place> places = FactoryLayout.arrange(f.getMachines(), f.getConnections(), SETTINGS,
                m -> 1, m -> 1, 0);
        int bottom = places.values().stream().mapToInt(FactoryLayout.Place::row).max().orElseThrow();
        Set<String> cells = new HashSet<>();
        for (Map.Entry<FactoryMachine, FactoryLayout.Place> e : places.entrySet()) {
            assertTrue(cells.add(e.getValue().row() + ":" + e.getValue().x()), "two machines on one cell");
            if (e.getKey().getRecipe() == BlenderRecipes.BATTERY) {
                assertEquals(bottom, e.getValue().row(), "the product is in the bottom row");
            }
        }
        for (Connection c : f.getConnections()) {
            if (c.fromMachineId() == Factory.PORT || c.toMachineId() == Factory.PORT) {
                continue;
            }
            FactoryMachine from = f.getMachine(c.fromMachineId());
            FactoryMachine to = f.getMachine(c.toMachineId());
            boolean main = from.getRecipe() == null
                    || from.getRecipe().getRecipe().outputs().getFirst().resource() == c.resource();
            if (main) {
                assertTrue(places.get(from).row() < places.get(to).row(), "main product goes down: " + c);
            }
        }
    }

    @Test
    void logisticsModeArrangesTheFactory() {
        Factory f = battery();
        LogisticsBuilder.toLogistics(f, SETTINGS, true);
        f.refresh(SETTINGS);
        // machines on the sub grid, every one runs at full speed
        f.getLogistics().getResult().instances().forEach((id, ratios) -> {
            for (float r : ratios) {
                assertTrue(r > 0.999f, "machine " + id + " runs at " + r);
            }
        });
        // laying the belts again keeps every machine where it is
        Map<Integer, String> before = new java.util.HashMap<>();
        f.getMachines().forEach(m -> before.put(m.getId(), m.getX() + "," + m.getY()));
        LogisticsBuilder.rebuild(f, SETTINGS);
        f.getMachines().forEach(m -> assertEquals(before.get(m.getId()), m.getX() + "," + m.getY()));
    }

    @Test
    void clearEmptiesTheFactoryButKeepsNameAndMode() {
        Factory f = battery();
        LogisticsBuilder.toLogistics(f, SETTINGS, true);
        int groups = f.getMachines().size();
        assertEquals(groups, f.clear());
        assertTrue(f.getMachines().isEmpty());
        assertTrue(f.getConnections().isEmpty());
        assertTrue(f.isLogisticsMode());
        assertTrue(f.getLogistics().getParts().isEmpty() && f.getLogistics().getBelts().isEmpty());
        assertEquals("battery", f.getName());
    }
}
