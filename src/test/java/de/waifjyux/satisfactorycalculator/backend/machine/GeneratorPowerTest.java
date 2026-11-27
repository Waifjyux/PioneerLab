package de.waifjyux.satisfactorycalculator.backend.machine;

import de.waifjyux.satisfactorycalculator.backend.machine.machines.AlienPowerAugmenter;
import de.waifjyux.satisfactorycalculator.backend.machine.machines.GeothermalGenerator;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GeneratorPowerTest {

    @Test
    void geothermalDependsOnGeyserQuality() {
        GeothermalGenerator generator = new GeothermalGenerator();
        assertEquals(100, generator.getPowerConsumption(ResourceQuality.IMPURE));
        assertEquals(200, generator.getPowerConsumption(ResourceQuality.NORMAL));
        assertEquals(400, generator.getPowerConsumption(ResourceQuality.PURE));
        assertThrows(UnsupportedOperationException.class, generator::getPowerConsumption);
    }

    @Test
    void alienPowerAugmenterBoost() {
        AlienPowerAugmenter augmenter = new AlienPowerAugmenter();
        assertEquals(500, augmenter.getPowerConsumption());
        assertEquals(0.1f, augmenter.getGridBoost(false), 0.0001f);
        assertEquals(0.3f, augmenter.getGridBoost(true), 0.0001f);
    }

}
