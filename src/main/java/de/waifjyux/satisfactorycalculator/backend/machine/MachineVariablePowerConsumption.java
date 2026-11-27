package de.waifjyux.satisfactorycalculator.backend.machine;

import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;

// R = the recipe enum of the machine, so only recipes of this machine can be passed
public interface MachineVariablePowerConsumption<R extends Enum<R> & MachineRecipe> extends MachinePowerConsumption {

    // Returns the average power consumption of the machine in MW for the given recipe
    // (the power cycles between a min and max value, the average is the midpoint)
    // Negative values for Machines and positive values for generators
    int getPowerConsumption(R recipe);

}
