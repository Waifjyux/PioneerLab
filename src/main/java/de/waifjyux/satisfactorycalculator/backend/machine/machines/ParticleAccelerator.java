package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineItemInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineFluidInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineOutput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineVariablePowerConsumption;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.ParticleAcceleratorRecipes;

// Power varies per recipe (250 - 1500 MW), see getPowerConsumption(ParticleAcceleratorRecipes).
// getPowerConsumption() has no default value and throws, the recipe is always needed.
public class ParticleAccelerator extends Machine implements MachineItemInput, MachineFluidInput, MachineOutput, MachineVariablePowerConsumption<ParticleAcceleratorRecipes> {

    public ParticleAccelerator() {
        super("Particle Accelerator");
    }

    @Override
    public int getInputItemAmount() {
        return 2;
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
        throw new UnsupportedOperationException(getName() + " has no default power consumption, use getPowerConsumption(ParticleAcceleratorRecipes)");
    }

    @Override
    public int getPowerConsumption(ParticleAcceleratorRecipes recipe) {
        return switch (recipe) {
            // 250 - 750 MW
            case DIAMONDS,
                 ALT_CLOUDY_DIAMONDS,
                 ALT_OIL_BASED_DIAMONDS,
                 ALT_PETROLEUM_DIAMONDS,
                 ALT_TURBO_DIAMONDS,
                 PLUTONIUM_PELLET,
                 ALT_INSTANT_PLUTONIUM_CELL -> -500;
            // 500 - 1500 MW
            case DARK_MATTER_CRYSTAL,
                 ALT_DARK_MATTER_CRYSTALLIZATION,
                 ALT_DARK_MATTER_TRAP,
                 NUCLEAR_PASTA,
                 FICSONIUM -> -1000;
        };
    }

}
