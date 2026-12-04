package de.waifjyux.satisfactorycalculator.backend.logistics;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import de.waifjyux.satisfactorycalculator.backend.resource.Transport;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LogisticsTiersTest {

    @Test
    void theFastestSingleConnectorDecides() {
        GameSettings settings = new GameSettings();
        Factory f = new Factory();
        FactoryMachine miners = f.addMachine(Machines.MINER_MK2);
        miners.setExtractedResource(Resource.IRON_ORE);
        miners.setNodeQuality(ResourceQuality.PURE);  // 240 per miner
        miners.setQuantity(3);                         // 720 together, but every miner has its own belt
        LogisticsTiers.Need belt = LogisticsTiers.belt(f, settings);
        assertEquals(Transport.BELT_MK3, belt.tier());
        assertEquals(240, belt.perMinute(), 0.01);
        assertTrue(LogisticsTiers.tooSmall(belt, Transport.BELT_MK2));
        assertFalse(LogisticsTiers.tooSmall(belt, Transport.BELT_MK3));
        assertNull(LogisticsTiers.pipe(f, settings).tier());
        assertFalse(LogisticsTiers.tooSmall(LogisticsTiers.pipe(f, settings), Transport.PIPE_MK1));
    }
}
