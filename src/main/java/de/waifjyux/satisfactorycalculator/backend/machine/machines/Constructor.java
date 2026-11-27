package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineItemInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineOutput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachinePowerConsumption;

public class Constructor extends Machine implements MachineItemInput, MachineOutput, MachinePowerConsumption {

    public Constructor() {
        super("Constructor");
    }

    @Override
    public int getInputItemAmount() {
        return 1;
    }

    @Override
    public boolean hasOutputFluid() {
        return false;
    }

    @Override
    public boolean hasOutputItem() {
        return true;
    }

    @Override
    public int getPowerConsumption() {
        return -4;
    }

}
