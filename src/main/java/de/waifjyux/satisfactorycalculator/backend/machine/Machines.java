package de.waifjyux.satisfactorycalculator.backend.machine;

import de.waifjyux.satisfactorycalculator.backend.machine.machines.*;
import lombok.Getter;

/**
 * Every machine as a single shared instance for easy access, e.g. {@code Machines.ASSEMBLER.getMachine()}.
 */
@Getter
public enum Machines {

    // ---------- Extraction ----------
    MINER_MK1(new MinerMk1()),
    MINER_MK2(new MinerMk2()),
    MINER_MK3(new MinerMk3()),
    WATER_EXTRACTOR(new WaterExtractor()),
    OIL_EXTRACTOR(new OilExtractor()),
    RESOURCE_WELL_PRESSURIZER(new ResourceWellPressurizer()),
    RESOURCE_WELL_EXTRACTOR(new ResourceWellExtractor()),

    // ---------- Production ----------
    SMELTER(new Smelter()),
    FOUNDRY(new Foundry()),
    CONSTRUCTOR(new Constructor()),
    ASSEMBLER(new Assembler()),
    MANUFACTURER(new Manufacturer()),
    REFINERY(new Refinery()),
    PACKAGER(new Packager()),
    BLENDER(new Blender()),
    PARTICLE_ACCELERATOR(new ParticleAccelerator()),
    CONVERTER(new Converter()),
    QUANTUM_ENCODER(new QuantumEncoder()),
    AWESOME_SINK(new AwesomeSink()),

    // ---------- Power ----------
    BIOMASS_BURNER(new BiomassBurner()),
    COAL_GENERATOR(new CoalGenerator()),
    FUEL_GENERATOR(new FuelGenerator()),
    NUCLEAR_POWER_PLANT(new NuclearPowerPlant()),
    GEOTHERMAL_GENERATOR(new GeothermalGenerator()),
    ALIEN_POWER_AUGMENTER(new AlienPowerAugmenter());

    private final Machine machine;

    Machines(Machine machine) {
        this.machine = machine;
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
