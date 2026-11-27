package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineItemInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineFluidInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineOutput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachinePowerConsumption;

// Outputs the nuclear waste of the used fuel rod.
public class NuclearPowerPlant extends Machine implements MachineItemInput, MachineFluidInput, MachineOutput, MachinePowerConsumption {

    public NuclearPowerPlant() {
        super("Nuclear Power Plant");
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
        return false;
    }

    @Override
    public boolean hasOutputItem() {
        return true;
    }

    @Override
    public int getPowerConsumption() {
        return 2500;
    }

}
