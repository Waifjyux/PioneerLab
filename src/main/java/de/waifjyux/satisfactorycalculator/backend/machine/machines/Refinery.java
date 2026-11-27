package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineItemInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineFluidInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineOutput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachinePowerConsumption;

public class Refinery extends Machine implements MachineItemInput, MachineFluidInput, MachineOutput, MachinePowerConsumption {

    public Refinery() {
        super("Refinery");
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
    public boolean hasOutputFluid() {
        return true;
    }

    @Override
    public boolean hasOutputItem() {
        return true;
    }

    @Override
    public int getPowerConsumption() {
        return -30;
    }

}
