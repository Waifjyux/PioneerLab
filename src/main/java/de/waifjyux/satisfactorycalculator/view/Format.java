package de.waifjyux.satisfactorycalculator.view;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.stream.Collectors;

// Number and name formatting for the ui
final class Format {

    // max. 2 decimals, no trailing zeros: 30, 22.5, 0.33
    static String number(double value) {
        if (Math.abs(value) < 0.005) {
            return "0";
        }
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    static String unit(Resource resource) {
        return resource.isFluid() ? "m³/min" : "/min";
    }

    static String perMinute(Resource resource, double value) {
        return number(value) + " " + unit(resource);
    }

    static String power(double mw) {
        return number(mw) + " MW";
    }

    static String percent(float clockSpeed) {
        return number(clockSpeed * 100) + " %";
    }

    static String machineName(FactoryMachine machine) {
        return machine.getMachine().getMachine().getName() + " #" + machine.getId();
    }

    static String recipeName(MachineRecipe recipe) {
        Recipe r = recipe.getRecipe();
        return r.isAltRecipe() ? r.name() + " (Alternate)" : r.name();
    }

    // "30 Iron Ore → 30 Iron Ingot" (per minute)
    static String recipeFlow(MachineRecipe recipe) {
        Recipe r = recipe.getRecipe();
        String in = throughputs(r.inputs());
        String out = throughputs(r.outputs());
        return (in.isEmpty() ? "–" : in) + "  →  " + (out.isEmpty() ? "–" : out);
    }

    private static String throughputs(List<RecipeThroughput> list) {
        return list.stream()
                .map(t -> number(t.amountPerMinute()) + " " + t.resource().getDisplayName())
                .collect(Collectors.joining(", "));
    }

    static String category(Machines machine) {
        return switch (machine) {
            case MINER_MK1, MINER_MK2, MINER_MK3, WATER_EXTRACTOR, OIL_EXTRACTOR,
                 RESOURCE_WELL_PRESSURIZER, RESOURCE_WELL_EXTRACTOR -> "Extraction";
            case BIOMASS_BURNER, COAL_GENERATOR, FUEL_GENERATOR, NUCLEAR_POWER_PLANT,
                 GEOTHERMAL_GENERATOR, ALIEN_POWER_AUGMENTER -> "Power";
            default -> "Production";
        };
    }

    static String quality(Enum<?> quality) {
        String name = quality.name();
        return name.charAt(0) + name.substring(1).toLowerCase();
    }

    private Format() {
    }

}
