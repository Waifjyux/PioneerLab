package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachinePowerConsumption;

// Powers the Resource Well Extractors of a well; the extractors deliver the fluid.
public class ResourceWellPressurizer extends Machine implements MachinePowerConsumption {

    public ResourceWellPressurizer() {
        super("Resource Well Pressurizer");
    }

    @Override
    public int getPowerConsumption() {
        return -150;
    }

}
