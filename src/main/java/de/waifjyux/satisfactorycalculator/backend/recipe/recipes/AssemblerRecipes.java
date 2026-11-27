package de.waifjyux.satisfactorycalculator.backend.recipe.recipes;

import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.List;

/**
 * All Assembler recipes (standard + alternate) of Satisfactory 1.2.
 * Amounts: per craft cycle / per minute at 100% clock speed (fluids in m³).
 */
public enum AssemblerRecipes implements MachineRecipe {

    AI_LIMITER(new Recipe(
            "AI Limiter", false,
            List.of(
                new RecipeThroughput(Resource.COPPER_SHEET, 5f, 25f),
                new RecipeThroughput(Resource.QUICKWIRE, 20f, 100f)
            ),
            List.of(
                new RecipeThroughput(Resource.AI_LIMITER, 1f, 5f)
            )
    )),

    ALCLAD_ALUMINUM_SHEET(new Recipe(
            "Alclad Aluminum Sheet", false,
            List.of(
                new RecipeThroughput(Resource.ALUMINUM_INGOT, 3f, 30f),
                new RecipeThroughput(Resource.COPPER_INGOT, 1f, 10f)
            ),
            List.of(
                new RecipeThroughput(Resource.ALCLAD_ALUMINUM_SHEET, 3f, 30f)
            )
    )),

    ASSEMBLY_DIRECTOR_SYSTEM(new Recipe(
            "Assembly Director System", false,
            List.of(
                new RecipeThroughput(Resource.ADAPTIVE_CONTROL_UNIT, 2f, 1.5f),
                new RecipeThroughput(Resource.SUPERCOMPUTER, 1f, 0.75f)
            ),
            List.of(
                new RecipeThroughput(Resource.ASSEMBLY_DIRECTOR_SYSTEM, 1f, 0.75f)
            )
    )),

    AUTOMATED_WIRING(new Recipe(
            "Automated Wiring", false,
            List.of(
                new RecipeThroughput(Resource.STATOR, 1f, 2.5f),
                new RecipeThroughput(Resource.CABLE, 20f, 50f)
            ),
            List.of(
                new RecipeThroughput(Resource.AUTOMATED_WIRING, 1f, 2.5f)
            )
    )),

    BLACK_POWDER(new Recipe(
            "Black Powder", false,
            List.of(
                new RecipeThroughput(Resource.COAL, 1f, 15f),
                new RecipeThroughput(Resource.SULFUR, 1f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.BLACK_POWDER, 2f, 30f)
            )
    )),

    CIRCUIT_BOARD(new Recipe(
            "Circuit Board", false,
            List.of(
                new RecipeThroughput(Resource.COPPER_SHEET, 2f, 15f),
                new RecipeThroughput(Resource.PLASTIC, 4f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.CIRCUIT_BOARD, 1f, 7.5f)
            )
    )),

    CLUSTER_NOBELISK(new Recipe(
            "Cluster Nobelisk", false,
            List.of(
                new RecipeThroughput(Resource.NOBELISK, 3f, 7.5f),
                new RecipeThroughput(Resource.SMOKELESS_POWDER, 4f, 10f)
            ),
            List.of(
                new RecipeThroughput(Resource.CLUSTER_NOBELISK, 1f, 2.5f)
            )
    )),

    ELECTROMAGNETIC_CONTROL_ROD(new Recipe(
            "Electromagnetic Control Rod", false,
            List.of(
                new RecipeThroughput(Resource.STATOR, 3f, 6f),
                new RecipeThroughput(Resource.AI_LIMITER, 2f, 4f)
            ),
            List.of(
                new RecipeThroughput(Resource.ELECTROMAGNETIC_CONTROL_ROD, 2f, 4f)
            )
    )),

    ENCASED_INDUSTRIAL_BEAM(new Recipe(
            "Encased Industrial Beam", false,
            List.of(
                new RecipeThroughput(Resource.STEEL_BEAM, 3f, 18f),
                new RecipeThroughput(Resource.CONCRETE, 6f, 36f)
            ),
            List.of(
                new RecipeThroughput(Resource.ENCASED_INDUSTRIAL_BEAM, 1f, 6f)
            )
    )),

    ENCASED_PLUTONIUM_CELL(new Recipe(
            "Encased Plutonium Cell", false,
            List.of(
                new RecipeThroughput(Resource.PLUTONIUM_PELLET, 2f, 10f),
                new RecipeThroughput(Resource.CONCRETE, 4f, 20f)
            ),
            List.of(
                new RecipeThroughput(Resource.ENCASED_PLUTONIUM_CELL, 1f, 5f)
            )
    )),

    FABRIC(new Recipe(
            "Fabric", false,
            List.of(
                new RecipeThroughput(Resource.MYCELIA, 1f, 15f),
                new RecipeThroughput(Resource.BIOMASS, 5f, 75f)
            ),
            List.of(
                new RecipeThroughput(Resource.FABRIC, 1f, 15f)
            )
    )),

    GAS_NOBELISK(new Recipe(
            "Gas Nobelisk", false,
            List.of(
                new RecipeThroughput(Resource.NOBELISK, 1f, 5f),
                new RecipeThroughput(Resource.BIOMASS, 10f, 50f)
            ),
            List.of(
                new RecipeThroughput(Resource.GAS_NOBELISK, 1f, 5f)
            )
    )),

    HEAT_SINK(new Recipe(
            "Heat Sink", false,
            List.of(
                new RecipeThroughput(Resource.ALCLAD_ALUMINUM_SHEET, 5f, 37.5f),
                new RecipeThroughput(Resource.COPPER_SHEET, 3f, 22.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.HEAT_SINK, 1f, 7.5f)
            )
    )),

    HOMING_RIFLE_AMMO(new Recipe(
            "Homing Rifle Ammo", false,
            List.of(
                new RecipeThroughput(Resource.RIFLE_AMMO, 20f, 50f),
                new RecipeThroughput(Resource.HIGH_SPEED_CONNECTOR, 1f, 2.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.HOMING_RIFLE_AMMO, 10f, 25f)
            )
    )),

    MAGNETIC_FIELD_GENERATOR(new Recipe(
            "Magnetic Field Generator", false,
            List.of(
                new RecipeThroughput(Resource.VERSATILE_FRAMEWORK, 5f, 2.5f),
                new RecipeThroughput(Resource.ELECTROMAGNETIC_CONTROL_ROD, 2f, 1f)
            ),
            List.of(
                new RecipeThroughput(Resource.MAGNETIC_FIELD_GENERATOR, 2f, 1f)
            )
    )),

    MODULAR_FRAME(new Recipe(
            "Modular Frame", false,
            List.of(
                new RecipeThroughput(Resource.REINFORCED_IRON_PLATE, 3f, 3f),
                new RecipeThroughput(Resource.IRON_ROD, 12f, 12f)
            ),
            List.of(
                new RecipeThroughput(Resource.MODULAR_FRAME, 2f, 2f)
            )
    )),

    MOTOR(new Recipe(
            "Motor", false,
            List.of(
                new RecipeThroughput(Resource.ROTOR, 2f, 10f),
                new RecipeThroughput(Resource.STATOR, 2f, 10f)
            ),
            List.of(
                new RecipeThroughput(Resource.MOTOR, 1f, 5f)
            )
    )),

    NOBELISK(new Recipe(
            "Nobelisk", false,
            List.of(
                new RecipeThroughput(Resource.BLACK_POWDER, 2f, 20f),
                new RecipeThroughput(Resource.STEEL_PIPE, 2f, 20f)
            ),
            List.of(
                new RecipeThroughput(Resource.NOBELISK, 1f, 10f)
            )
    )),

    PRESSURE_CONVERSION_CUBE(new Recipe(
            "Pressure Conversion Cube", false,
            List.of(
                new RecipeThroughput(Resource.FUSED_MODULAR_FRAME, 1f, 1f),
                new RecipeThroughput(Resource.RADIO_CONTROL_UNIT, 2f, 2f)
            ),
            List.of(
                new RecipeThroughput(Resource.PRESSURE_CONVERSION_CUBE, 1f, 1f)
            )
    )),

    PULSE_NOBELISK(new Recipe(
            "Pulse Nobelisk", false,
            List.of(
                new RecipeThroughput(Resource.NOBELISK, 5f, 5f),
                new RecipeThroughput(Resource.CRYSTAL_OSCILLATOR, 1f, 1f)
            ),
            List.of(
                new RecipeThroughput(Resource.PULSE_NOBELISK, 5f, 5f)
            )
    )),

    REINFORCED_IRON_PLATE(new Recipe(
            "Reinforced Iron Plate", false,
            List.of(
                new RecipeThroughput(Resource.IRON_PLATE, 6f, 30f),
                new RecipeThroughput(Resource.SCREW, 12f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.REINFORCED_IRON_PLATE, 1f, 5f)
            )
    )),

    RIFLE_AMMO(new Recipe(
            "Rifle Ammo", false,
            List.of(
                new RecipeThroughput(Resource.COPPER_SHEET, 3f, 15f),
                new RecipeThroughput(Resource.SMOKELESS_POWDER, 2f, 10f)
            ),
            List.of(
                new RecipeThroughput(Resource.RIFLE_AMMO, 15f, 75f)
            )
    )),

    ROTOR(new Recipe(
            "Rotor", false,
            List.of(
                new RecipeThroughput(Resource.IRON_ROD, 5f, 20f),
                new RecipeThroughput(Resource.SCREW, 25f, 100f)
            ),
            List.of(
                new RecipeThroughput(Resource.ROTOR, 1f, 4f)
            )
    )),

    SHATTER_REBAR(new Recipe(
            "Shatter Rebar", false,
            List.of(
                new RecipeThroughput(Resource.IRON_REBAR, 2f, 10f),
                new RecipeThroughput(Resource.QUARTZ_CRYSTAL, 3f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.SHATTER_REBAR, 1f, 5f)
            )
    )),

    SMART_PLATING(new Recipe(
            "Smart Plating", false,
            List.of(
                new RecipeThroughput(Resource.REINFORCED_IRON_PLATE, 1f, 2f),
                new RecipeThroughput(Resource.ROTOR, 1f, 2f)
            ),
            List.of(
                new RecipeThroughput(Resource.SMART_PLATING, 1f, 2f)
            )
    )),

    STATOR(new Recipe(
            "Stator", false,
            List.of(
                new RecipeThroughput(Resource.STEEL_PIPE, 3f, 15f),
                new RecipeThroughput(Resource.WIRE, 8f, 40f)
            ),
            List.of(
                new RecipeThroughput(Resource.STATOR, 1f, 5f)
            )
    )),

    STUN_REBAR(new Recipe(
            "Stun Rebar", false,
            List.of(
                new RecipeThroughput(Resource.IRON_REBAR, 1f, 10f),
                new RecipeThroughput(Resource.QUICKWIRE, 5f, 50f)
            ),
            List.of(
                new RecipeThroughput(Resource.STUN_REBAR, 1f, 10f)
            )
    )),

    VERSATILE_FRAMEWORK(new Recipe(
            "Versatile Framework", false,
            List.of(
                new RecipeThroughput(Resource.MODULAR_FRAME, 1f, 2.5f),
                new RecipeThroughput(Resource.STEEL_BEAM, 12f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.VERSATILE_FRAMEWORK, 2f, 5f)
            )
    )),

    ALT_ADHERED_IRON_PLATE(new Recipe(
            "Adhered Iron Plate", true,
            List.of(
                new RecipeThroughput(Resource.IRON_PLATE, 3f, 11.25f),
                new RecipeThroughput(Resource.RUBBER, 1f, 3.75f)
            ),
            List.of(
                new RecipeThroughput(Resource.REINFORCED_IRON_PLATE, 1f, 3.75f)
            )
    )),

    ALT_ALCLAD_CASING(new Recipe(
            "Alclad Casing", true,
            List.of(
                new RecipeThroughput(Resource.ALUMINUM_INGOT, 20f, 150f),
                new RecipeThroughput(Resource.COPPER_INGOT, 10f, 75f)
            ),
            List.of(
                new RecipeThroughput(Resource.ALUMINUM_CASING, 15f, 112.5f)
            )
    )),

    ALT_AUTOMATED_MINER(new Recipe(
            "Automated Miner", true,
            List.of(
                new RecipeThroughput(Resource.STEEL_PIPE, 4f, 4f),
                new RecipeThroughput(Resource.IRON_PLATE, 4f, 4f)
            ),
            List.of(
                new RecipeThroughput(Resource.PORTABLE_MINER, 1f, 1f)
            )
    )),

    ALT_BOLTED_FRAME(new Recipe(
            "Bolted Frame", true,
            List.of(
                new RecipeThroughput(Resource.REINFORCED_IRON_PLATE, 3f, 7.5f),
                new RecipeThroughput(Resource.SCREW, 56f, 140f)
            ),
            List.of(
                new RecipeThroughput(Resource.MODULAR_FRAME, 2f, 5f)
            )
    )),

    ALT_BOLTED_IRON_PLATE(new Recipe(
            "Bolted Iron Plate", true,
            List.of(
                new RecipeThroughput(Resource.IRON_PLATE, 18f, 90f),
                new RecipeThroughput(Resource.SCREW, 50f, 250f)
            ),
            List.of(
                new RecipeThroughput(Resource.REINFORCED_IRON_PLATE, 3f, 15f)
            )
    )),

    ALT_CATERIUM_CIRCUIT_BOARD(new Recipe(
            "Caterium Circuit Board", true,
            List.of(
                new RecipeThroughput(Resource.PLASTIC, 10f, 12.5f),
                new RecipeThroughput(Resource.QUICKWIRE, 30f, 37.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.CIRCUIT_BOARD, 7f, 8.75f)
            )
    )),

    ALT_CHEAP_SILICA(new Recipe(
            "Cheap Silica", true,
            List.of(
                new RecipeThroughput(Resource.RAW_QUARTZ, 3f, 22.5f),
                new RecipeThroughput(Resource.LIMESTONE, 5f, 37.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.SILICA, 7f, 52.5f)
            )
    )),

    ALT_COATED_IRON_CANISTER(new Recipe(
            "Coated Iron Canister", true,
            List.of(
                new RecipeThroughput(Resource.IRON_PLATE, 2f, 30f),
                new RecipeThroughput(Resource.COPPER_SHEET, 1f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.EMPTY_CANISTER, 4f, 60f)
            )
    )),

    ALT_COATED_IRON_PLATE(new Recipe(
            "Coated Iron Plate", true,
            List.of(
                new RecipeThroughput(Resource.IRON_INGOT, 5f, 37.5f),
                new RecipeThroughput(Resource.PLASTIC, 1f, 7.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.IRON_PLATE, 10f, 75f)
            )
    )),

    ALT_COMPACTED_COAL(new Recipe(
            "Compacted Coal", true,
            List.of(
                new RecipeThroughput(Resource.COAL, 5f, 25f),
                new RecipeThroughput(Resource.SULFUR, 5f, 25f)
            ),
            List.of(
                new RecipeThroughput(Resource.COMPACTED_COAL, 5f, 25f)
            )
    )),

    ALT_COPPER_ROTOR(new Recipe(
            "Copper Rotor", true,
            List.of(
                new RecipeThroughput(Resource.COPPER_SHEET, 6f, 22.5f),
                new RecipeThroughput(Resource.SCREW, 52f, 195f)
            ),
            List.of(
                new RecipeThroughput(Resource.ROTOR, 3f, 11.25f)
            )
    )),

    ALT_CRYSTAL_COMPUTER(new Recipe(
            "Crystal Computer", true,
            List.of(
                new RecipeThroughput(Resource.CIRCUIT_BOARD, 3f, 5f),
                new RecipeThroughput(Resource.CRYSTAL_OSCILLATOR, 1f, 1.6667f)
            ),
            List.of(
                new RecipeThroughput(Resource.COMPUTER, 2f, 3.3333f)
            )
    )),

    ALT_ELECTRIC_MOTOR(new Recipe(
            "Electric Motor", true,
            List.of(
                new RecipeThroughput(Resource.ELECTROMAGNETIC_CONTROL_ROD, 1f, 3.75f),
                new RecipeThroughput(Resource.ROTOR, 2f, 7.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.MOTOR, 2f, 7.5f)
            )
    )),

    ALT_ELECTRODE_CIRCUIT_BOARD(new Recipe(
            "Electrode Circuit Board", true,
            List.of(
                new RecipeThroughput(Resource.RUBBER, 4f, 20f),
                new RecipeThroughput(Resource.PETROLEUM_COKE, 8f, 40f)
            ),
            List.of(
                new RecipeThroughput(Resource.CIRCUIT_BOARD, 1f, 5f)
            )
    )),

    ALT_ELECTROMAGNETIC_CONNECTION_ROD(new Recipe(
            "Electromagnetic Connection Rod", true,
            List.of(
                new RecipeThroughput(Resource.STATOR, 2f, 8f),
                new RecipeThroughput(Resource.HIGH_SPEED_CONNECTOR, 1f, 4f)
            ),
            List.of(
                new RecipeThroughput(Resource.ELECTROMAGNETIC_CONTROL_ROD, 2f, 8f)
            )
    )),

    ALT_ENCASED_INDUSTRIAL_PIPE(new Recipe(
            "Encased Industrial Pipe", true,
            List.of(
                new RecipeThroughput(Resource.STEEL_PIPE, 6f, 24f),
                new RecipeThroughput(Resource.CONCRETE, 5f, 20f)
            ),
            List.of(
                new RecipeThroughput(Resource.ENCASED_INDUSTRIAL_BEAM, 1f, 4f)
            )
    )),

    ALT_FINE_BLACK_POWDER(new Recipe(
            "Fine Black Powder", true,
            List.of(
                new RecipeThroughput(Resource.SULFUR, 1f, 7.5f),
                new RecipeThroughput(Resource.COMPACTED_COAL, 2f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.BLACK_POWDER, 6f, 45f)
            )
    )),

    ALT_FINE_CONCRETE(new Recipe(
            "Fine Concrete", true,
            List.of(
                new RecipeThroughput(Resource.SILICA, 3f, 15f),
                new RecipeThroughput(Resource.LIMESTONE, 12f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.CONCRETE, 10f, 50f)
            )
    )),

    ALT_FUSED_QUICKWIRE(new Recipe(
            "Fused Quickwire", true,
            List.of(
                new RecipeThroughput(Resource.CATERIUM_INGOT, 1f, 7.5f),
                new RecipeThroughput(Resource.COPPER_INGOT, 5f, 37.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.QUICKWIRE, 12f, 90f)
            )
    )),

    ALT_FUSED_WIRE(new Recipe(
            "Fused Wire", true,
            List.of(
                new RecipeThroughput(Resource.COPPER_INGOT, 4f, 12f),
                new RecipeThroughput(Resource.CATERIUM_INGOT, 1f, 3f)
            ),
            List.of(
                new RecipeThroughput(Resource.WIRE, 30f, 90f)
            )
    )),

    ALT_HEAT_EXCHANGER(new Recipe(
            "Heat Exchanger", true,
            List.of(
                new RecipeThroughput(Resource.ALUMINUM_CASING, 3f, 30f),
                new RecipeThroughput(Resource.RUBBER, 3f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.HEAT_SINK, 1f, 10f)
            )
    )),

    ALT_INSULATED_CABLE(new Recipe(
            "Insulated Cable", true,
            List.of(
                new RecipeThroughput(Resource.WIRE, 9f, 45f),
                new RecipeThroughput(Resource.RUBBER, 6f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.CABLE, 20f, 100f)
            )
    )),

    ALT_OC_SUPERCOMPUTER(new Recipe(
            "OC Supercomputer", true,
            List.of(
                new RecipeThroughput(Resource.RADIO_CONTROL_UNIT, 2f, 6f),
                new RecipeThroughput(Resource.COOLING_SYSTEM, 2f, 6f)
            ),
            List.of(
                new RecipeThroughput(Resource.SUPERCOMPUTER, 1f, 3f)
            )
    )),

    ALT_PLASTIC_AI_LIMITER(new Recipe(
            "Plastic AI Limiter", true,
            List.of(
                new RecipeThroughput(Resource.QUICKWIRE, 30f, 120f),
                new RecipeThroughput(Resource.PLASTIC, 7f, 28f)
            ),
            List.of(
                new RecipeThroughput(Resource.AI_LIMITER, 2f, 8f)
            )
    )),

    ALT_PLUTONIUM_FUEL_UNIT(new Recipe(
            "Plutonium Fuel Unit", true,
            List.of(
                new RecipeThroughput(Resource.ENCASED_PLUTONIUM_CELL, 20f, 10f),
                new RecipeThroughput(Resource.PRESSURE_CONVERSION_CUBE, 1f, 0.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.PLUTONIUM_FUEL_ROD, 1f, 0.5f)
            )
    )),

    ALT_QUICKWIRE_CABLE(new Recipe(
            "Quickwire Cable", true,
            List.of(
                new RecipeThroughput(Resource.QUICKWIRE, 3f, 7.5f),
                new RecipeThroughput(Resource.RUBBER, 2f, 5f)
            ),
            List.of(
                new RecipeThroughput(Resource.CABLE, 11f, 27.5f)
            )
    )),

    ALT_QUICKWIRE_STATOR(new Recipe(
            "Quickwire Stator", true,
            List.of(
                new RecipeThroughput(Resource.STEEL_PIPE, 4f, 16f),
                new RecipeThroughput(Resource.QUICKWIRE, 15f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.STATOR, 2f, 8f)
            )
    )),

    ALT_RUBBER_CONCRETE(new Recipe(
            "Rubber Concrete", true,
            List.of(
                new RecipeThroughput(Resource.LIMESTONE, 10f, 100f),
                new RecipeThroughput(Resource.RUBBER, 2f, 20f)
            ),
            List.of(
                new RecipeThroughput(Resource.CONCRETE, 9f, 90f)
            )
    )),

    ALT_SILICON_CIRCUIT_BOARD(new Recipe(
            "Silicon Circuit Board", true,
            List.of(
                new RecipeThroughput(Resource.COPPER_SHEET, 11f, 27.5f),
                new RecipeThroughput(Resource.SILICA, 11f, 27.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.CIRCUIT_BOARD, 5f, 12.5f)
            )
    )),

    ALT_STEEL_ROTOR(new Recipe(
            "Steel Rotor", true,
            List.of(
                new RecipeThroughput(Resource.STEEL_PIPE, 2f, 10f),
                new RecipeThroughput(Resource.WIRE, 6f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.ROTOR, 1f, 5f)
            )
    )),

    ALT_STEELED_FRAME(new Recipe(
            "Steeled Frame", true,
            List.of(
                new RecipeThroughput(Resource.REINFORCED_IRON_PLATE, 2f, 2f),
                new RecipeThroughput(Resource.STEEL_PIPE, 10f, 10f)
            ),
            List.of(
                new RecipeThroughput(Resource.MODULAR_FRAME, 3f, 3f)
            )
    )),

    ALT_STITCHED_IRON_PLATE(new Recipe(
            "Stitched Iron Plate", true,
            List.of(
                new RecipeThroughput(Resource.IRON_PLATE, 10f, 18.75f),
                new RecipeThroughput(Resource.WIRE, 20f, 37.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.REINFORCED_IRON_PLATE, 3f, 5.625f)
            )
    ));

    private final Recipe recipe;

    AssemblerRecipes(Recipe recipe) {
        this.recipe = recipe;
    }

    @Override
    public Recipe getRecipe() {
        return recipe;
    }

}
