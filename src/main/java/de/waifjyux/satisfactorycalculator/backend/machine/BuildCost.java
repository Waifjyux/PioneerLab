package de.waifjyux.satisfactorycalculator.backend.machine;

import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static de.waifjyux.satisfactorycalculator.backend.resource.Resource.*;

/**
 * What one building costs to place with the build gun (Satisfactory 1.2 Docs, FGRecipe produced in BP_BuildGun).
 * items = parts in the order of the Docs, somersloops = Somersloops in the recipe (only the Alien Power Augmenter;
 * a Somersloop is not a {@link Resource}). Generated from the Docs, exhaustive switch without default.
 */
public record BuildCost(int somersloops, Map<Resource, Integer> items) {

    public static BuildCost of(Machines machine) {
        return switch (machine) {
            case MINER_MK1 -> cost(0, IRON_PLATE, 10, CONCRETE, 10);
            case MINER_MK2 -> cost(0, ENCASED_INDUSTRIAL_BEAM, 10, STEEL_PIPE, 20, MODULAR_FRAME, 10);
            case MINER_MK3 -> cost(0, STEEL_PIPE, 50, SUPERCOMPUTER, 5, FUSED_MODULAR_FRAME, 10, TURBO_MOTOR, 3);
            case WATER_EXTRACTOR -> cost(0, COPPER_SHEET, 20, REINFORCED_IRON_PLATE, 10, ROTOR, 10);
            case OIL_EXTRACTOR -> cost(0, MOTOR, 15, ENCASED_INDUSTRIAL_BEAM, 20, CABLE, 60);
            case RESOURCE_WELL_PRESSURIZER -> cost(0, RADIO_CONTROL_UNIT, 10, HEAVY_MODULAR_FRAME, 25, MOTOR, 50, ALCLAD_ALUMINUM_SHEET, 50, RUBBER, 100);
            case RESOURCE_WELL_EXTRACTOR -> cost(0, STEEL_BEAM, 10, ALUMINUM_CASING, 10);
            case SMELTER -> cost(0, IRON_ROD, 5, WIRE, 8);
            case FOUNDRY -> cost(0, MODULAR_FRAME, 10, ROTOR, 10, CONCRETE, 20);
            case CONSTRUCTOR -> cost(0, REINFORCED_IRON_PLATE, 2, CABLE, 8);
            case ASSEMBLER -> cost(0, REINFORCED_IRON_PLATE, 8, ROTOR, 4, CABLE, 10);
            case MANUFACTURER -> cost(0, MOTOR, 10, MODULAR_FRAME, 20, PLASTIC, 50, CABLE, 50);
            case REFINERY -> cost(0, MOTOR, 10, ENCASED_INDUSTRIAL_BEAM, 10, STEEL_PIPE, 30, COPPER_SHEET, 20);
            case PACKAGER -> cost(0, STEEL_BEAM, 20, RUBBER, 10, PLASTIC, 10);
            case BLENDER -> cost(0, COMPUTER, 10, HEAVY_MODULAR_FRAME, 10, MOTOR, 20, ALUMINUM_CASING, 50);
            case PARTICLE_ACCELERATOR -> cost(0, TURBO_MOTOR, 10, SUPERCOMPUTER, 10, FUSED_MODULAR_FRAME, 25, COOLING_SYSTEM, 50, QUICKWIRE, 500);
            case CONVERTER -> cost(0, FUSED_MODULAR_FRAME, 10, COOLING_SYSTEM, 25, RADIO_CONTROL_UNIT, 50, SAM_FLUCTUATOR, 100);
            case QUANTUM_ENCODER -> cost(0, TURBO_MOTOR, 20, SUPERCOMPUTER, 20, COOLING_SYSTEM, 50, TIME_CRYSTAL, 50, FICSITE_TRIGON, 100);
            case AWESOME_SINK -> cost(0, REINFORCED_IRON_PLATE, 15, CABLE, 30, CONCRETE, 45);
            case BIOMASS_BURNER -> cost(0, IRON_PLATE, 15, IRON_ROD, 15, WIRE, 25);
            case COAL_GENERATOR -> cost(0, REINFORCED_IRON_PLATE, 20, ROTOR, 10, CABLE, 30);
            case FUEL_GENERATOR -> cost(0, MOTOR, 15, ENCASED_INDUSTRIAL_BEAM, 15, COPPER_SHEET, 30, RUBBER, 50, QUICKWIRE, 50);
            case NUCLEAR_POWER_PLANT -> cost(0, SUPERCOMPUTER, 10, HEAVY_MODULAR_FRAME, 25, ALCLAD_ALUMINUM_SHEET, 100, CABLE, 200, CONCRETE, 250);
            case GEOTHERMAL_GENERATOR -> cost(0, MOTOR, 10, MODULAR_FRAME, 25, HIGH_SPEED_CONNECTOR, 25, COPPER_SHEET, 50, WIRE, 250);
            case ALIEN_POWER_AUGMENTER -> cost(10, SAM_FLUCTUATOR, 50, CABLE, 100, ENCASED_INDUSTRIAL_BEAM, 50, MOTOR, 25, COMPUTER, 10);
        };
    }

    // somersloops, then resource / amount pairs
    private static BuildCost cost(int somersloops, Object... pairs) {
        Map<Resource, Integer> items = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            items.put((Resource) pairs[i], (Integer) pairs[i + 1]);
        }
        return new BuildCost(somersloops, Collections.unmodifiableMap(items));
    }
}
