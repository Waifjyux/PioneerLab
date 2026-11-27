package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineItemInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineOutput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachinePowerConsumption;

public class Assembler extends Machine implements MachineItemInput, MachineOutput, MachinePowerConsumption {

    public Assembler() {
        super("Assembler");
    }

    @Override
    public int getInputItemAmount() {
        return 2;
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
        return -15;
    }

}
