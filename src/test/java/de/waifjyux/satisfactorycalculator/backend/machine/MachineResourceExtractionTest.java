package de.waifjyux.satisfactorycalculator.backend.machine;

import de.waifjyux.satisfactorycalculator.backend.machine.machines.*;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MachineResourceExtractionTest {

    @Test
    void minersScaleWithTier() {
        assertEquals(30f, new MinerMk1().getExtractionPerMinute(Resource.IRON_ORE, ResourceQuality.IMPURE));
        assertEquals(120f, new MinerMk2().getExtractionPerMinute(Resource.IRON_ORE, ResourceQuality.NORMAL));
        assertEquals(480f, new MinerMk3().getExtractionPerMinute(Resource.IRON_ORE, ResourceQuality.PURE));
    }

    @Test
    void minersOnlyExtractSolidNodeResources() {
        MinerMk1 miner = new MinerMk1();
        assertTrue(miner.canExtract(Resource.SAM));
        assertFalse(miner.canExtract(Resource.CRUDE_OIL));
        assertFalse(miner.canExtract(Resource.IRON_INGOT));
        assertThrows(IllegalArgumentException.class,
                () -> miner.getExtractionPerMinute(Resource.CRUDE_OIL, ResourceQuality.PURE));
    }

    @Test
    void fluidExtractors() {
        assertEquals(240f, new OilExtractor().getExtractionPerMinute(Resource.CRUDE_OIL, ResourceQuality.PURE));
        assertEquals(60f, new ResourceWellExtractor().getExtractionPerMinute(Resource.CRUDE_OIL, ResourceQuality.NORMAL));
        assertEquals(120f, new ResourceWellExtractor().getExtractionPerMinute(Resource.NITROGEN_GAS, ResourceQuality.PURE));
        assertEquals(120f, new WaterExtractor().getExtractionPerMinute(Resource.WATER, ResourceQuality.IMPURE));
    }

}
