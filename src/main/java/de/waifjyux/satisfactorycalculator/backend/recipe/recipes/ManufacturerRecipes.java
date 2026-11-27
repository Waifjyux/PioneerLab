package de.waifjyux.satisfactorycalculator.backend.recipe.recipes;

import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.List;

/**
 * All Manufacturer recipes (standard + alternate) of Satisfactory 1.2.
 * Amounts: per craft cycle / per minute at 100% clock speed (fluids in m³).
 */
public enum ManufacturerRecipes implements MachineRecipe {

    ADAPTIVE_CONTROL_UNIT(new Recipe(
            "Adaptive Control Unit", false,
            List.of(
                new RecipeThroughput(Resource.AUTOMATED_WIRING, 5f, 5f),
                new RecipeThroughput(Resource.CIRCUIT_BOARD, 5f, 5f),
                new RecipeThroughput(Resource.HEAVY_MODULAR_FRAME, 1f, 1f),
                new RecipeThroughput(Resource.COMPUTER, 2f, 2f)
            ),
            List.of(
                new RecipeThroughput(Resource.ADAPTIVE_CONTROL_UNIT, 1f, 1f)
            )
    )),

    BALLISTIC_WARP_DRIVE(new Recipe(
            "Ballistic Warp Drive", false,
            List.of(
                new RecipeThroughput(Resource.THERMAL_PROPULSION_ROCKET, 1f, 1f),
                new RecipeThroughput(Resource.SINGULARITY_CELL, 5f, 5f),
                new RecipeThroughput(Resource.SUPERPOSITION_OSCILLATOR, 2f, 2f),
                new RecipeThroughput(Resource.DARK_MATTER_CRYSTAL, 40f, 40f)
            ),
            List.of(
                new RecipeThroughput(Resource.BALLISTIC_WARP_DRIVE, 1f, 1f)
            )
    )),

    COMPUTER(new Recipe(
            "Computer", false,
            List.of(
                new RecipeThroughput(Resource.CIRCUIT_BOARD, 4f, 10f),
                new RecipeThroughput(Resource.CABLE, 8f, 20f),
                new RecipeThroughput(Resource.PLASTIC, 16f, 40f)
            ),
            List.of(
                new RecipeThroughput(Resource.COMPUTER, 1f, 2.5f)
            )
    )),

    CRYSTAL_OSCILLATOR(new Recipe(
            "Crystal Oscillator", false,
            List.of(
                new RecipeThroughput(Resource.QUARTZ_CRYSTAL, 36f, 18f),
                new RecipeThroughput(Resource.CABLE, 28f, 14f),
                new RecipeThroughput(Resource.REINFORCED_IRON_PLATE, 5f, 2.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.CRYSTAL_OSCILLATOR, 2f, 1f)
            )
    )),

    EXPLOSIVE_REBAR(new Recipe(
            "Explosive Rebar", false,
            List.of(
                new RecipeThroughput(Resource.IRON_REBAR, 2f, 10f),
                new RecipeThroughput(Resource.SMOKELESS_POWDER, 2f, 10f),
                new RecipeThroughput(Resource.STEEL_PIPE, 2f, 10f)
            ),
            List.of(
                new RecipeThroughput(Resource.EXPLOSIVE_REBAR, 1f, 5f)
            )
    )),

    GAS_FILTER(new Recipe(
            "Gas Filter", false,
            List.of(
                new RecipeThroughput(Resource.FABRIC, 2f, 15f),
                new RecipeThroughput(Resource.COAL, 4f, 30f),
                new RecipeThroughput(Resource.IRON_PLATE, 2f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.GAS_FILTER, 1f, 7.5f)
            )
    )),

    HEAVY_MODULAR_FRAME(new Recipe(
            "Heavy Modular Frame", false,
            List.of(
                new RecipeThroughput(Resource.MODULAR_FRAME, 5f, 10f),
                new RecipeThroughput(Resource.STEEL_PIPE, 20f, 40f),
                new RecipeThroughput(Resource.ENCASED_INDUSTRIAL_BEAM, 5f, 10f),
                new RecipeThroughput(Resource.SCREW, 120f, 240f)
            ),
            List.of(
                new RecipeThroughput(Resource.HEAVY_MODULAR_FRAME, 1f, 2f)
            )
    )),

    HIGH_SPEED_CONNECTOR(new Recipe(
            "High-Speed Connector", false,
            List.of(
                new RecipeThroughput(Resource.QUICKWIRE, 56f, 210f),
                new RecipeThroughput(Resource.CABLE, 10f, 37.5f),
                new RecipeThroughput(Resource.CIRCUIT_BOARD, 1f, 3.75f)
            ),
            List.of(
                new RecipeThroughput(Resource.HIGH_SPEED_CONNECTOR, 1f, 3.75f)
            )
    )),

    IODINE_INFUSED_FILTER(new Recipe(
            "Iodine-Infused Filter", false,
            List.of(
                new RecipeThroughput(Resource.GAS_FILTER, 1f, 3.75f),
                new RecipeThroughput(Resource.QUICKWIRE, 8f, 30f),
                new RecipeThroughput(Resource.ALUMINUM_CASING, 1f, 3.75f)
            ),
            List.of(
                new RecipeThroughput(Resource.IODINE_INFUSED_FILTER, 1f, 3.75f)
            )
    )),

    MODULAR_ENGINE(new Recipe(
            "Modular Engine", false,
            List.of(
                new RecipeThroughput(Resource.MOTOR, 2f, 2f),
                new RecipeThroughput(Resource.RUBBER, 15f, 15f),
                new RecipeThroughput(Resource.SMART_PLATING, 2f, 2f)
            ),
            List.of(
                new RecipeThroughput(Resource.MODULAR_ENGINE, 1f, 1f)
            )
    )),

    NUKE_NOBELISK(new Recipe(
            "Nuke Nobelisk", false,
            List.of(
                new RecipeThroughput(Resource.NOBELISK, 5f, 2.5f),
                new RecipeThroughput(Resource.ENCASED_URANIUM_CELL, 20f, 10f),
                new RecipeThroughput(Resource.SMOKELESS_POWDER, 10f, 5f),
                new RecipeThroughput(Resource.AI_LIMITER, 6f, 3f)
            ),
            List.of(
                new RecipeThroughput(Resource.NUKE_NOBELISK, 1f, 0.5f)
            )
    )),

    PLUTONIUM_FUEL_ROD(new Recipe(
            "Plutonium Fuel Rod", false,
            List.of(
                new RecipeThroughput(Resource.ENCASED_PLUTONIUM_CELL, 30f, 7.5f),
                new RecipeThroughput(Resource.STEEL_BEAM, 18f, 4.5f),
                new RecipeThroughput(Resource.ELECTROMAGNETIC_CONTROL_ROD, 6f, 1.5f),
                new RecipeThroughput(Resource.HEAT_SINK, 10f, 2.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.PLUTONIUM_FUEL_ROD, 1f, 0.25f)
            )
    )),

    RADIO_CONTROL_UNIT(new Recipe(
            "Radio Control Unit", false,
            List.of(
                new RecipeThroughput(Resource.ALUMINUM_CASING, 32f, 40f),
                new RecipeThroughput(Resource.CRYSTAL_OSCILLATOR, 1f, 1.25f),
                new RecipeThroughput(Resource.COMPUTER, 2f, 2.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.RADIO_CONTROL_UNIT, 2f, 2.5f)
            )
    )),

    SAM_FLUCTUATOR(new Recipe(
            "SAM Fluctuator", false,
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 6f, 60f),
                new RecipeThroughput(Resource.WIRE, 5f, 50f),
                new RecipeThroughput(Resource.STEEL_PIPE, 3f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.SAM_FLUCTUATOR, 1f, 10f)
            )
    )),

    SINGULARITY_CELL(new Recipe(
            "Singularity Cell", false,
            List.of(
                new RecipeThroughput(Resource.NUCLEAR_PASTA, 1f, 1f),
                new RecipeThroughput(Resource.DARK_MATTER_CRYSTAL, 20f, 20f),
                new RecipeThroughput(Resource.IRON_PLATE, 100f, 100f),
                new RecipeThroughput(Resource.CONCRETE, 200f, 200f)
            ),
            List.of(
                new RecipeThroughput(Resource.SINGULARITY_CELL, 10f, 10f)
            )
    )),

    SUPERCOMPUTER(new Recipe(
            "Supercomputer", false,
            List.of(
                new RecipeThroughput(Resource.COMPUTER, 4f, 7.5f),
                new RecipeThroughput(Resource.AI_LIMITER, 2f, 3.75f),
                new RecipeThroughput(Resource.HIGH_SPEED_CONNECTOR, 3f, 5.625f),
                new RecipeThroughput(Resource.PLASTIC, 28f, 52.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.SUPERCOMPUTER, 1f, 1.875f)
            )
    )),

    THERMAL_PROPULSION_ROCKET(new Recipe(
            "Thermal Propulsion Rocket", false,
            List.of(
                new RecipeThroughput(Resource.MODULAR_ENGINE, 5f, 2.5f),
                new RecipeThroughput(Resource.TURBO_MOTOR, 2f, 1f),
                new RecipeThroughput(Resource.COOLING_SYSTEM, 6f, 3f),
                new RecipeThroughput(Resource.FUSED_MODULAR_FRAME, 2f, 1f)
            ),
            List.of(
                new RecipeThroughput(Resource.THERMAL_PROPULSION_ROCKET, 2f, 1f)
            )
    )),

    TURBO_MOTOR(new Recipe(
            "Turbo Motor", false,
            List.of(
                new RecipeThroughput(Resource.COOLING_SYSTEM, 4f, 7.5f),
                new RecipeThroughput(Resource.RADIO_CONTROL_UNIT, 2f, 3.75f),
                new RecipeThroughput(Resource.MOTOR, 4f, 7.5f),
                new RecipeThroughput(Resource.RUBBER, 24f, 45f)
            ),
            List.of(
                new RecipeThroughput(Resource.TURBO_MOTOR, 1f, 1.875f)
            )
    )),

    TURBO_RIFLE_AMMO(new Recipe(
            "Turbo Rifle Ammo", false,
            List.of(
                new RecipeThroughput(Resource.RIFLE_AMMO, 25f, 125f),
                new RecipeThroughput(Resource.ALUMINUM_CASING, 3f, 15f),
                new RecipeThroughput(Resource.PACKAGED_TURBOFUEL, 3f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.TURBO_RIFLE_AMMO, 50f, 250f)
            )
    )),

    URANIUM_FUEL_ROD(new Recipe(
            "Uranium Fuel Rod", false,
            List.of(
                new RecipeThroughput(Resource.ENCASED_URANIUM_CELL, 50f, 20f),
                new RecipeThroughput(Resource.ENCASED_INDUSTRIAL_BEAM, 3f, 1.2f),
                new RecipeThroughput(Resource.ELECTROMAGNETIC_CONTROL_ROD, 5f, 2f)
            ),
            List.of(
                new RecipeThroughput(Resource.URANIUM_FUEL_ROD, 1f, 0.4f)
            )
    )),

    ALT_AUTOMATED_SPEED_WIRING(new Recipe(
            "Automated Speed Wiring", true,
            List.of(
                new RecipeThroughput(Resource.STATOR, 2f, 3.75f),
                new RecipeThroughput(Resource.WIRE, 40f, 75f),
                new RecipeThroughput(Resource.HIGH_SPEED_CONNECTOR, 1f, 1.875f)
            ),
            List.of(
                new RecipeThroughput(Resource.AUTOMATED_WIRING, 4f, 7.5f)
            )
    )),

    ALT_CATERIUM_COMPUTER(new Recipe(
            "Caterium Computer", true,
            List.of(
                new RecipeThroughput(Resource.CIRCUIT_BOARD, 4f, 15f),
                new RecipeThroughput(Resource.QUICKWIRE, 14f, 52.5f),
                new RecipeThroughput(Resource.RUBBER, 6f, 22.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.COMPUTER, 1f, 3.75f)
            )
    )),

    ALT_CLASSIC_BATTERY(new Recipe(
            "Classic Battery", true,
            List.of(
                new RecipeThroughput(Resource.SULFUR, 6f, 45f),
                new RecipeThroughput(Resource.ALCLAD_ALUMINUM_SHEET, 7f, 52.5f),
                new RecipeThroughput(Resource.PLASTIC, 8f, 60f),
                new RecipeThroughput(Resource.WIRE, 12f, 90f)
            ),
            List.of(
                new RecipeThroughput(Resource.BATTERY, 4f, 30f)
            )
    )),

    ALT_FLEXIBLE_FRAMEWORK(new Recipe(
            "Flexible Framework", true,
            List.of(
                new RecipeThroughput(Resource.MODULAR_FRAME, 1f, 3.75f),
                new RecipeThroughput(Resource.STEEL_BEAM, 6f, 22.5f),
                new RecipeThroughput(Resource.RUBBER, 8f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.VERSATILE_FRAMEWORK, 2f, 7.5f)
            )
    )),

    ALT_HEAVY_ENCASED_FRAME(new Recipe(
            "Heavy Encased Frame", true,
            List.of(
                new RecipeThroughput(Resource.MODULAR_FRAME, 8f, 7.5f),
                new RecipeThroughput(Resource.ENCASED_INDUSTRIAL_BEAM, 10f, 9.375f),
                new RecipeThroughput(Resource.STEEL_PIPE, 36f, 33.75f),
                new RecipeThroughput(Resource.CONCRETE, 22f, 20.625f)
            ),
            List.of(
                new RecipeThroughput(Resource.HEAVY_MODULAR_FRAME, 3f, 2.8125f)
            )
    )),

    ALT_HEAVY_FLEXIBLE_FRAME(new Recipe(
            "Heavy Flexible Frame", true,
            List.of(
                new RecipeThroughput(Resource.MODULAR_FRAME, 5f, 18.75f),
                new RecipeThroughput(Resource.ENCASED_INDUSTRIAL_BEAM, 3f, 11.25f),
                new RecipeThroughput(Resource.RUBBER, 20f, 75f),
                new RecipeThroughput(Resource.SCREW, 104f, 390f)
            ),
            List.of(
                new RecipeThroughput(Resource.HEAVY_MODULAR_FRAME, 1f, 3.75f)
            )
    )),

    ALT_INFUSED_URANIUM_CELL(new Recipe(
            "Infused Uranium Cell", true,
            List.of(
                new RecipeThroughput(Resource.URANIUM, 5f, 25f),
                new RecipeThroughput(Resource.SILICA, 3f, 15f),
                new RecipeThroughput(Resource.SULFUR, 5f, 25f),
                new RecipeThroughput(Resource.QUICKWIRE, 15f, 75f)
            ),
            List.of(
                new RecipeThroughput(Resource.ENCASED_URANIUM_CELL, 4f, 20f)
            )
    )),

    ALT_INSULATED_CRYSTAL_OSCILLATOR(new Recipe(
            "Insulated Crystal Oscillator", true,
            List.of(
                new RecipeThroughput(Resource.QUARTZ_CRYSTAL, 10f, 18.75f),
                new RecipeThroughput(Resource.RUBBER, 7f, 13.125f),
                new RecipeThroughput(Resource.AI_LIMITER, 1f, 1.875f)
            ),
            List.of(
                new RecipeThroughput(Resource.CRYSTAL_OSCILLATOR, 1f, 1.875f)
            )
    )),

    ALT_PLASTIC_SMART_PLATING(new Recipe(
            "Plastic Smart Plating", true,
            List.of(
                new RecipeThroughput(Resource.REINFORCED_IRON_PLATE, 1f, 2.5f),
                new RecipeThroughput(Resource.ROTOR, 1f, 2.5f),
                new RecipeThroughput(Resource.PLASTIC, 3f, 7.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.SMART_PLATING, 2f, 5f)
            )
    )),

    ALT_RADIO_CONNECTION_UNIT(new Recipe(
            "Radio Connection Unit", true,
            List.of(
                new RecipeThroughput(Resource.HEAT_SINK, 4f, 15f),
                new RecipeThroughput(Resource.HIGH_SPEED_CONNECTOR, 2f, 7.5f),
                new RecipeThroughput(Resource.QUARTZ_CRYSTAL, 12f, 45f)
            ),
            List.of(
                new RecipeThroughput(Resource.RADIO_CONTROL_UNIT, 1f, 3.75f)
            )
    )),

    ALT_RADIO_CONTROL_SYSTEM(new Recipe(
            "Radio Control System", true,
            List.of(
                new RecipeThroughput(Resource.CRYSTAL_OSCILLATOR, 1f, 1.5f),
                new RecipeThroughput(Resource.CIRCUIT_BOARD, 10f, 15f),
                new RecipeThroughput(Resource.ALUMINUM_CASING, 60f, 90f),
                new RecipeThroughput(Resource.RUBBER, 30f, 45f)
            ),
            List.of(
                new RecipeThroughput(Resource.RADIO_CONTROL_UNIT, 3f, 4.5f)
            )
    )),

    ALT_RIGOR_MOTOR(new Recipe(
            "Rigor Motor", true,
            List.of(
                new RecipeThroughput(Resource.ROTOR, 3f, 3.75f),
                new RecipeThroughput(Resource.STATOR, 3f, 3.75f),
                new RecipeThroughput(Resource.CRYSTAL_OSCILLATOR, 1f, 1.25f)
            ),
            List.of(
                new RecipeThroughput(Resource.MOTOR, 6f, 7.5f)
            )
    )),

    ALT_SILICON_HIGH_SPEED_CONNECTOR(new Recipe(
            "Silicon High-Speed Connector", true,
            List.of(
                new RecipeThroughput(Resource.QUICKWIRE, 60f, 90f),
                new RecipeThroughput(Resource.SILICA, 25f, 37.5f),
                new RecipeThroughput(Resource.CIRCUIT_BOARD, 2f, 3f)
            ),
            List.of(
                new RecipeThroughput(Resource.HIGH_SPEED_CONNECTOR, 2f, 3f)
            )
    )),

    ALT_SUPER_STATE_COMPUTER(new Recipe(
            "Super-State Computer", true,
            List.of(
                new RecipeThroughput(Resource.COMPUTER, 3f, 7.2f),
                new RecipeThroughput(Resource.ELECTROMAGNETIC_CONTROL_ROD, 1f, 2.4f),
                new RecipeThroughput(Resource.BATTERY, 10f, 24f),
                new RecipeThroughput(Resource.WIRE, 25f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.SUPERCOMPUTER, 1f, 2.4f)
            )
    )),

    ALT_TURBO_ELECTRIC_MOTOR(new Recipe(
            "Turbo Electric Motor", true,
            List.of(
                new RecipeThroughput(Resource.MOTOR, 7f, 6.5625f),
                new RecipeThroughput(Resource.RADIO_CONTROL_UNIT, 9f, 8.4375f),
                new RecipeThroughput(Resource.ELECTROMAGNETIC_CONTROL_ROD, 5f, 4.6875f),
                new RecipeThroughput(Resource.ROTOR, 7f, 6.5625f)
            ),
            List.of(
                new RecipeThroughput(Resource.TURBO_MOTOR, 3f, 2.8125f)
            )
    )),

    ALT_TURBO_PRESSURE_MOTOR(new Recipe(
            "Turbo Pressure Motor", true,
            List.of(
                new RecipeThroughput(Resource.MOTOR, 4f, 7.5f),
                new RecipeThroughput(Resource.PRESSURE_CONVERSION_CUBE, 1f, 1.875f),
                new RecipeThroughput(Resource.PACKAGED_NITROGEN_GAS, 24f, 45f),
                new RecipeThroughput(Resource.STATOR, 8f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.TURBO_MOTOR, 2f, 3.75f)
            )
    )),

    ALT_URANIUM_FUEL_UNIT(new Recipe(
            "Uranium Fuel Unit", true,
            List.of(
                new RecipeThroughput(Resource.ENCASED_URANIUM_CELL, 100f, 20f),
                new RecipeThroughput(Resource.ELECTROMAGNETIC_CONTROL_ROD, 10f, 2f),
                new RecipeThroughput(Resource.CRYSTAL_OSCILLATOR, 3f, 0.6f),
                new RecipeThroughput(Resource.ROTOR, 10f, 2f)
            ),
            List.of(
                new RecipeThroughput(Resource.URANIUM_FUEL_ROD, 3f, 0.6f)
            )
    ));

    private final Recipe recipe;

    ManufacturerRecipes(Recipe recipe) {
        this.recipe = recipe;
    }

    @Override
    public Recipe getRecipe() {
        return recipe;
    }

}
