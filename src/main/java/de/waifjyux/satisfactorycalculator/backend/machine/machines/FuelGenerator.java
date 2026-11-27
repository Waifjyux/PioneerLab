package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineFluidInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachinePowerConsumption;

public class FuelGenerator extends Machine implements MachineFluidInput, MachinePowerConsumption {

    public FuelGenerator() {
        super("Fuel-Powered Generator");
    }

    @Override
    public int getInputFluidAmount() {
        return 1;
    }

    @Override
    public int getPowerConsumption() {
        return 250;
    }

}
