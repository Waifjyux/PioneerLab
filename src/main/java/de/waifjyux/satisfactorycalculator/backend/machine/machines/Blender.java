package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineItemInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineFluidInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineOutput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachinePowerConsumption;

public class Blender extends Machine implements MachineItemInput, MachineFluidInput, MachineOutput, MachinePowerConsumption {

    public Blender() {
        super("Blender");
    }

    @Override
    public int getInputItemAmount() {
        return 2;
    }

    @Override
    public int getInputFluidAmount() {
        return 2;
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
        return -75;
    }

}
