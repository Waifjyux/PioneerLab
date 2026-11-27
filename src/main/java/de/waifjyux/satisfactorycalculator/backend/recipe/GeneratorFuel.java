package de.waifjyux.satisfactorycalculator.backend.recipe;

// Marker for the fuel enums of generators (e.g. CoalGeneratorFuels). Fuels are not real recipes:
// the recipe cost multiplier and somersloops do not apply to them.
public interface GeneratorFuel extends MachineRecipe {
}
