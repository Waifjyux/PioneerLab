package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineItemInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachinePowerConsumption;

// Base output without Alien Power Matrix fuel; with fuel it additionally boosts the grid.
public class AlienPowerAugmenter extends Machine implements MachineItemInput, MachinePowerConsumption {

    public AlienPowerAugmenter() {
        super("Alien Power Augmenter");
    }

    @Override
    public int getInputItemAmount() {
        return 1;
    }

    @Override
    public int getPowerConsumption() {
        return 500;
    }

}
