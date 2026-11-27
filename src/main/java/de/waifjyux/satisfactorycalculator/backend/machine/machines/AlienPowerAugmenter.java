package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineItemInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachinePowerConsumption;

// Produces a fixed 500 MW and additionally boosts the power production of the attached grid:
// +10% without fuel, +30% while fueled with Alien Power Matrix (see AlienPowerAugmenterFuels).
public class AlienPowerAugmenter extends Machine implements MachineItemInput, MachinePowerConsumption {

    private static final float BASE_BOOST = 0.1f;
    private static final float FUEL_BOOST = 0.2f;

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

    // Returns the grid boost as a factor (0.1 = +10%)
    public float getGridBoost(boolean fueled) {
        return fueled ? BASE_BOOST + FUEL_BOOST : BASE_BOOST;
    }

}
