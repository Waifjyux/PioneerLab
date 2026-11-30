package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.planner.PlanBuilder;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

// a big factory (thousands of belts) is switched and simulated within a moment (the server answers every click)
class LogisticsTimingTest {

    @Test
    void bigFactoryIsFast() {
        GameSettings settings = new GameSettings();
        settings.setRecipeCostMultiplier(1f);
        ProductionPlanner.Plan plan = ProductionPlanner.plan(new ProductionPlanner.Request(Resource.HEAVY_MODULAR_FRAME, 20f,
                settings, Map.of(), Set.of(), Machines.MINER_MK1, ResourceQuality.IMPURE, true, Map.of()));
        Factory f = new Factory("big", 0, 0);
        PlanBuilder.build(f, plan);
        int i = 0;
        for (FactoryMachine m : f.getMachines()) {
            m.setPosition((i % 5) * 260.0, (i / 5) * 240.0);
            i++;
        }
        f.connectPorts(settings);
        long t0 = System.nanoTime();
        LogisticsBuilder.toLogistics(f, settings, true);
        long t1 = System.nanoTime();
        f.refresh(settings);
        long t2 = System.nanoTime();
        f.refresh(settings);
        long t3 = System.nanoTime();
        int machines = f.getMachines().stream().mapToInt(FactoryMachine::getQuantity).sum();
        System.out.println("TIMING machines " + machines + " belts " + f.getLogistics().getBelts().size() + " parts "
                + f.getLogistics().getParts().size() + " build " + (t1 - t0) / 1_000_000 + " ms, refresh "
                + (t2 - t1) / 1_000_000 + " ms, again " + (t3 - t2) / 1_000_000 + " ms, rounds " + LogisticsSimulation.lastRounds);
        assertTrue((t3 - t2) / 1_000_000 < 3000, "refresh too slow");
    }

}
