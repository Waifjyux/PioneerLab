package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineQualityPowerProduction;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;

// Output depends on the geyser quality and fluctuates, see getPowerConsumption(ResourceQuality).
// Impure 50 - 150, normal 100 - 300, pure 200 - 600 MW, the average is used.
// getPowerConsumption() has no default value and throws, the geyser quality is always needed.
public class GeothermalGenerator extends Machine implements MachineQualityPowerProduction {

    public GeothermalGenerator() {
        super("Geothermal Generator");
    }

    @Override
    public int getPowerConsumption() {
        throw new UnsupportedOperationException(getName() + " has no default power production, use getPowerConsumption(ResourceQuality)");
    }

    @Override
    public int getPowerConsumption(ResourceQuality quality) {
        return switch (quality) {
            case IMPURE -> 100;
            case NORMAL -> 200;
            case PURE -> 400;
        };
    }

}
