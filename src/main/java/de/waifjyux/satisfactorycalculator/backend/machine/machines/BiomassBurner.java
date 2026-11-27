package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineItemInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachinePowerConsumption;

public class BiomassBurner extends Machine implements MachineItemInput, MachinePowerConsumption {

    public BiomassBurner() {
        super("Biomass Burner");
    }

    @Override
    public int getInputItemAmount() {
        return 1;
    }

    @Override
    public int getPowerConsumption() {
        return 30;
    }

}
