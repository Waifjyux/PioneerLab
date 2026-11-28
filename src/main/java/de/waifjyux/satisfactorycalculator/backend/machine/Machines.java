package de.waifjyux.satisfactorycalculator.backend.machine;

import de.waifjyux.satisfactorycalculator.backend.machine.machines.*;
import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.recipes.*;
import lombok.Getter;

import java.util.List;

/**
 * Every machine as a single shared instance for easy access, e.g. {@code Machines.ASSEMBLER.getMachine()}.
 * recipeType = the recipe/fuel enum of the machine (null if it has none, e.g. miners),
 * somersloopSlots = max. somersloops (production amplifier), 0 if not supported.
 */
@Getter
public enum Machines {

    // ---------- Extraction ----------
    MINER_MK1(new MinerMk1(), null, 0),
    MINER_MK2(new MinerMk2(), null, 0),
    MINER_MK3(new MinerMk3(), null, 0),
    WATER_EXTRACTOR(new WaterExtractor(), null, 0),
    OIL_EXTRACTOR(new OilExtractor(), null, 0),
    RESOURCE_WELL_PRESSURIZER(new ResourceWellPressurizer(), null, 0),
    RESOURCE_WELL_EXTRACTOR(new ResourceWellExtractor(), null, 0),

    // ---------- Production ----------
    SMELTER(new Smelter(), SmelterRecipes.class, 1),
    FOUNDRY(new Foundry(), FoundryRecipes.class, 2),
    CONSTRUCTOR(new Constructor(), ConstructorRecipes.class, 1),
    ASSEMBLER(new Assembler(), AssemblerRecipes.class, 2),
    MANUFACTURER(new Manufacturer(), ManufacturerRecipes.class, 4),
    REFINERY(new Refinery(), RefineryRecipes.class, 2),
    PACKAGER(new Packager(), PackagerRecipes.class, 0),
    BLENDER(new Blender(), BlenderRecipes.class, 4),
    PARTICLE_ACCELERATOR(new ParticleAccelerator(), ParticleAcceleratorRecipes.class, 4),
    CONVERTER(new Converter(), ConverterRecipes.class, 2),
    QUANTUM_ENCODER(new QuantumEncoder(), QuantumEncoderRecipes.class, 4),
    AWESOME_SINK(new AwesomeSink(), null, 0),

    // ---------- Power ----------
    BIOMASS_BURNER(new BiomassBurner(), BiomassBurnerFuels.class, 0),
    COAL_GENERATOR(new CoalGenerator(), CoalGeneratorFuels.class, 0),
    FUEL_GENERATOR(new FuelGenerator(), FuelGeneratorFuels.class, 0),
    NUCLEAR_POWER_PLANT(new NuclearPowerPlant(), NuclearPowerPlantFuels.class, 0),
    GEOTHERMAL_GENERATOR(new GeothermalGenerator(), null, 0),
    ALIEN_POWER_AUGMENTER(new AlienPowerAugmenter(), AlienPowerAugmenterFuels.class, 0);

    private final Machine machine;
    private final Class<? extends MachineRecipe> recipeType;
    private final int somersloopSlots;

    Machines(Machine machine, Class<? extends MachineRecipe> recipeType, int somersloopSlots) {
        this.machine = machine;
        this.recipeType = recipeType;
        this.somersloopSlots = somersloopSlots;
    }

    public boolean hasRecipes() {
        return recipeType != null;
    }

    // All recipes / fuels of this machine, empty if it has none
    public List<MachineRecipe> getRecipes() {
        return hasRecipes() ? List.of(recipeType.getEnumConstants()) : List.of();
    }

    // Resolves a recipe of this machine by its enum constant name (e.g. "TIME_CRYSTAL"), used for json loading
    public MachineRecipe getRecipe(String name) {
        if (!hasRecipes()) {
            throw new IllegalArgumentException(machine.getName() + " has no recipes");
        }
        for (MachineRecipe recipe : recipeType.getEnumConstants()) {
            if (((Enum<?>) recipe).name().equals(name)) {
                return recipe;
            }
        }
        throw new IllegalArgumentException("Recipe " + name + " does not exist for " + machine.getName());
    }

    public boolean isValidRecipe(MachineRecipe recipe) {
        return hasRecipes() && recipeType.isInstance(recipe);
    }

    // true if the machine implements the given interface, e.g. is(MachineResourceExtraction.class)
    public boolean is(Class<?> type) {
        return type.isInstance(machine);
    }

    // Returns the machine as the given interface/class, e.g. as(MachineResourceExtraction.class)
    public <T> T as(Class<T> type) {
        if (!is(type)) {
            throw new IllegalArgumentException(machine.getName() + " is not a " + type.getSimpleName());
        }
        return type.cast(machine);
    }

}
