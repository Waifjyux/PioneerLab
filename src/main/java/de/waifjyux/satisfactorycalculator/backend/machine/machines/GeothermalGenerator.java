package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachinePowerConsumption;

// Output depends on the geyser purity and fluctuates (avg. impure 100 / normal 200 / pure 400 MW), the normal average is used.
public class GeothermalGenerator extends Machine implements MachinePowerConsumption {

    public GeothermalGenerator() {
        super("Geothermal Generator");
    }

    @Override
    public int getPowerConsumption() {
        return 200;
    }

}
