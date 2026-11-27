package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineItemInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineFluidInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineOutput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineVariablePowerConsumption;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.QuantumEncoderRecipes;

// Power varies per recipe (0 - 2000 MW), see getPowerConsumption(QuantumEncoderRecipes).
// getPowerConsumption() has no default value and throws, the recipe is always needed.
public class QuantumEncoder extends Machine implements MachineItemInput, MachineFluidInput, MachineOutput, MachineVariablePowerConsumption<QuantumEncoderRecipes> {

    public QuantumEncoder() {
        super("Quantum Encoder");
    }

    @Override
    public int getInputItemAmount() {
        return 3;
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
        throw new UnsupportedOperationException(getName() + " has no default power consumption, use getPowerConsumption(QuantumEncoderRecipes)");
    }

    @Override
    public int getPowerConsumption(QuantumEncoderRecipes recipe) {
        return switch (recipe) {
            // 0 - 2000 MW
            case AI_EXPANSION_SERVER,
                 ALIEN_POWER_MATRIX,
                 FICSONIUM_FUEL_ROD,
                 NEURAL_QUANTUM_PROCESSOR,
                 SUPERPOSITION_OSCILLATOR,
                 SYNTHETIC_POWER_SHARD -> -1000;
        };
    }

}
