package de.waifjyux.satisfactorycalculator.backend.machine.machines;

import de.waifjyux.satisfactorycalculator.backend.machine.Machine;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineItemInput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineOutput;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineVariablePowerConsumption;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.ConverterRecipes;

// Power varies per recipe (100 - 400 MW), see getPowerConsumption(ConverterRecipes).
// getPowerConsumption() has no default value and throws, the recipe is always needed.
public class Converter extends Machine implements MachineItemInput, MachineOutput, MachineVariablePowerConsumption<ConverterRecipes> {

    public Converter() {
        super("Converter");
    }

    @Override
    public int getInputItemAmount() {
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
        throw new UnsupportedOperationException(getName() + " has no default power consumption, use getPowerConsumption(ConverterRecipes)");
    }

    @Override
    public int getPowerConsumption(ConverterRecipes recipe) {
        return switch (recipe) {
            // 100 - 400 MW
            case BAUXITE_CATERIUM,
                 BAUXITE_COPPER,
                 CATERIUM_ORE_COPPER,
                 CATERIUM_ORE_QUARTZ,
                 COAL_IRON,
                 COAL_LIMESTONE,
                 COPPER_ORE_QUARTZ,
                 COPPER_ORE_SULFUR,
                 IRON_ORE_LIMESTONE,
                 LIMESTONE_SULFUR,
                 NITROGEN_GAS_BAUXITE,
                 NITROGEN_GAS_CATERIUM,
                 RAW_QUARTZ_BAUXITE,
                 RAW_QUARTZ_COAL,
                 SULFUR_COAL,
                 SULFUR_IRON,
                 URANIUM_ORE_BAUXITE,
                 DARK_MATTER_RESIDUE,
                 EXCITED_PHOTONIC_MATTER,
                 ALT_DARK_ION_FUEL,
                 FICSITE_INGOT_ALUMINUM,
                 FICSITE_INGOT_CATERIUM,
                 FICSITE_INGOT_IRON,
                 ALT_PINK_DIAMONDS,
                 TIME_CRYSTAL -> -250;
        };
    }

}
