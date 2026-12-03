package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.planner.PlanBuilder;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import de.waifjyux.satisfactorycalculator.backend.resource.Transport;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// user 2026-12-03: the belts / pipes the player has unlocked are set once in the world
class WorldTiersTest {

    // user 2026-12-03: the miner the player can build is set in the world too (Auto setup starts with it)
    @Test
    void minerTierIsSavedAndMk1ByDefault() {
        GameSettings settings = new GameSettings();
        assertEquals(Machines.MINER_MK1, settings.minerTier());
        assertEquals(Machines.MINER_MK1, GameSettings.fromJson("{}").minerTier());
        settings.setMiner(Machines.MINER_MK3);
        assertEquals(Machines.MINER_MK3, GameSettings.fromJson(settings.toJson()).minerTier());
        // only miners count
        settings.setMiner(Machines.SMELTER);
        assertEquals(Machines.MINER_MK1, settings.minerTier());
    }

    @Test
    void worldTiersAreSavedAndUsedWhenAFactorySwitchesToLogistics() {
        GameSettings settings = new GameSettings();
        assertEquals(Transport.BELT_MK6, settings.beltLimit());
        settings.setMaxBelt(Transport.BELT_MK2);
        settings.setMaxPipe(Transport.PIPE_MK1);
        GameSettings loaded = GameSettings.fromJson(settings.toJson());
        assertEquals(Transport.BELT_MK2, loaded.getMaxBelt());
        assertEquals(Transport.PIPE_MK1, loaded.pipeLimit());
        // old saves without the fields: everything unlocked
        assertNull(GameSettings.fromJson("{}").getMaxBelt());

        ProductionPlanner.Plan plan = ProductionPlanner.plan(new ProductionPlanner.Request(Resource.REINFORCED_IRON_PLATE, 20,
                settings, Map.of(), Set.of(), Machines.MINER_MK1, ResourceQuality.NORMAL, true, Map.of()));
        Factory f = new Factory("w", 0, 0);
        PlanBuilder.build(f, plan);
        f.connectPorts(settings);
        LogisticsBuilder.toLogistics(f, settings, true);
        f.refresh(settings);
        assertEquals(Transport.BELT_MK2, f.getLogistics().getMaxBelt());
        assertTrue(f.getLogistics().getBelts().stream().noneMatch(b -> b.tier().ordinal() > Transport.BELT_MK2.ordinal()
                && !b.tier().isFluid()), "a belt above the unlocked Mk.2");
    }
}
