package de.waifjyux.satisfactorycalculator.backend.machine;

import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;

// Generators whose output depends on the quality of the node they are built on (e.g. Geothermal Generator on a geyser)
public interface MachineQualityPowerProduction extends MachinePowerConsumption {

    // Returns the average power production in MW on a node of the given quality (positive, generator)
    int getPowerConsumption(ResourceQuality quality);

}
