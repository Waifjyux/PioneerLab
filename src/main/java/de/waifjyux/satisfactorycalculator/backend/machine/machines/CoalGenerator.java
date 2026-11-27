package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineItemInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineFluidInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachinePowerConsumption;

public class CoalGenerator extends Machine implements MachineItemInput, MachineFluidInput, MachinePowerConsumption {

    public CoalGenerator() {
        super("Coal-Powered Generator");
    }

    @Override
    public int getInputItemAmount() {
        return 1;
    }

    @Override
    public int getInputFluidAmount() {
        return 1;
    }

    @Override
    public int getPowerConsumption() {
        return 75;
    }

}
