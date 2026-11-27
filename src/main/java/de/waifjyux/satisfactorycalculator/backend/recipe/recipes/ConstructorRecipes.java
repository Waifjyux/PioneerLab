package de.waifjyux.satisfactorycalculator.backend.recipe.recipes;

import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe.RecipeThroughput;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.List;

/**
 * All Constructor recipes (standard + alternate) of Satisfactory 1.2.
 * Amounts: per craft cycle / per minute at 100% clock speed (fluids in m³).
 */
public enum ConstructorRecipes implements MachineRecipe {

    ALIEN_DNA_CAPSULE(new Recipe(
            "Alien DNA Capsule", false,
            List.of(
                new RecipeThroughput(Resource.ALIEN_PROTEIN, 1f, 10f)
            ),
            List.of(
                new RecipeThroughput(Resource.ALIEN_DNA_CAPSULE, 1f, 10f)
            )
    )),

    ALUMINUM_CASING(new Recipe(
            "Aluminum Casing", false,
            List.of(
                new RecipeThroughput(Resource.ALUMINUM_INGOT, 3f, 90f)
            ),
            List.of(
                new RecipeThroughput(Resource.ALUMINUM_CASING, 2f, 60f)
            )
    )),

    BIOMASS_ALIEN_PROTEIN(new Recipe(
            "Biomass (Alien Protein)", false,
            List.of(
                new RecipeThroughput(Resource.ALIEN_PROTEIN, 1f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.BIOMASS, 100f, 1500f)
            )
    )),

    BIOMASS_LEAVES(new Recipe(
            "Biomass (Leaves)", false,
            List.of(
                new RecipeThroughput(Resource.LEAVES, 10f, 120f)
            ),
            List.of(
                new RecipeThroughput(Resource.BIOMASS, 5f, 60f)
            )
    )),

    BIOMASS_MYCELIA(new Recipe(
            "Biomass (Mycelia)", false,
            List.of(
                new RecipeThroughput(Resource.MYCELIA, 1f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.BIOMASS, 10f, 150f)
            )
    )),

    BIOMASS_WOOD(new Recipe(
            "Biomass (Wood)", false,
            List.of(
                new RecipeThroughput(Resource.WOOD, 4f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.BIOMASS, 20f, 300f)
            )
    )),

    CABLE(new Recipe(
            "Cable", false,
            List.of(
                new RecipeThroughput(Resource.WIRE, 2f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.CABLE, 1f, 30f)
            )
    )),

    CONCRETE(new Recipe(
            "Concrete", false,
            List.of(
                new RecipeThroughput(Resource.LIMESTONE, 3f, 45f)
            ),
            List.of(
                new RecipeThroughput(Resource.CONCRETE, 1f, 15f)
            )
    )),

    COPPER_POWDER(new Recipe(
            "Copper Powder", false,
            List.of(
                new RecipeThroughput(Resource.COPPER_INGOT, 30f, 300f)
            ),
            List.of(
                new RecipeThroughput(Resource.COPPER_POWDER, 5f, 50f)
            )
    )),

    COPPER_SHEET(new Recipe(
            "Copper Sheet", false,
            List.of(
                new RecipeThroughput(Resource.COPPER_INGOT, 2f, 20f)
            ),
            List.of(
                new RecipeThroughput(Resource.COPPER_SHEET, 1f, 10f)
            )
    )),

    EMPTY_CANISTER(new Recipe(
            "Empty Canister", false,
            List.of(
                new RecipeThroughput(Resource.PLASTIC, 2f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.EMPTY_CANISTER, 4f, 60f)
            )
    )),

    EMPTY_FLUID_TANK(new Recipe(
            "Empty Fluid Tank", false,
            List.of(
                new RecipeThroughput(Resource.ALUMINUM_INGOT, 1f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.EMPTY_FLUID_TANK, 1f, 60f)
            )
    )),

    FICSITE_TRIGON(new Recipe(
            "Ficsite Trigon", false,
            List.of(
                new RecipeThroughput(Resource.FICSITE_INGOT, 1f, 10f)
            ),
            List.of(
                new RecipeThroughput(Resource.FICSITE_TRIGON, 3f, 30f)
            )
    )),

    HATCHER_PROTEIN(new Recipe(
            "Hatcher Protein", false,
            List.of(
                new RecipeThroughput(Resource.HATCHER_REMAINS, 1f, 20f)
            ),
            List.of(
                new RecipeThroughput(Resource.ALIEN_PROTEIN, 1f, 20f)
            )
    )),

    HOG_PROTEIN(new Recipe(
            "Hog Protein", false,
            List.of(
                new RecipeThroughput(Resource.HOG_REMAINS, 1f, 20f)
            ),
            List.of(
                new RecipeThroughput(Resource.ALIEN_PROTEIN, 1f, 20f)
            )
    )),

    IRON_PLATE(new Recipe(
            "Iron Plate", false,
            List.of(
                new RecipeThroughput(Resource.IRON_INGOT, 3f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.IRON_PLATE, 2f, 20f)
            )
    )),

    IRON_REBAR(new Recipe(
            "Iron Rebar", false,
            List.of(
                new RecipeThroughput(Resource.IRON_ROD, 1f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.IRON_REBAR, 1f, 15f)
            )
    )),

    IRON_ROD(new Recipe(
            "Iron Rod", false,
            List.of(
                new RecipeThroughput(Resource.IRON_INGOT, 1f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.IRON_ROD, 1f, 15f)
            )
    )),

    POWER_SHARD_1(new Recipe(
            "Power Shard (1)", false,
            List.of(
                new RecipeThroughput(Resource.BLUE_POWER_SLUG, 1f, 7.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.POWER_SHARD, 1f, 7.5f)
            )
    )),

    POWER_SHARD_2(new Recipe(
            "Power Shard (2)", false,
            List.of(
                new RecipeThroughput(Resource.YELLOW_POWER_SLUG, 1f, 5f)
            ),
            List.of(
                new RecipeThroughput(Resource.POWER_SHARD, 2f, 10f)
            )
    )),

    POWER_SHARD_5(new Recipe(
            "Power Shard (5)", false,
            List.of(
                new RecipeThroughput(Resource.PURPLE_POWER_SLUG, 1f, 2.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.POWER_SHARD, 5f, 12.5f)
            )
    )),

    QUARTZ_CRYSTAL(new Recipe(
            "Quartz Crystal", false,
            List.of(
                new RecipeThroughput(Resource.RAW_QUARTZ, 5f, 37.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.QUARTZ_CRYSTAL, 3f, 22.5f)
            )
    )),

    QUICKWIRE(new Recipe(
            "Quickwire", false,
            List.of(
                new RecipeThroughput(Resource.CATERIUM_INGOT, 1f, 12f)
            ),
            List.of(
                new RecipeThroughput(Resource.QUICKWIRE, 5f, 60f)
            )
    )),

    REANIMATED_SAM(new Recipe(
            "Reanimated SAM", false,
            List.of(
                new RecipeThroughput(Resource.SAM, 4f, 120f)
            ),
            List.of(
                new RecipeThroughput(Resource.REANIMATED_SAM, 1f, 30f)
            )
    )),

    SCREWS(new Recipe(
            "Screws", false,
            List.of(
                new RecipeThroughput(Resource.IRON_ROD, 1f, 10f)
            ),
            List.of(
                new RecipeThroughput(Resource.SCREW, 4f, 40f)
            )
    )),

    SILICA(new Recipe(
            "Silica", false,
            List.of(
                new RecipeThroughput(Resource.RAW_QUARTZ, 3f, 22.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.SILICA, 5f, 37.5f)
            )
    )),

    SOLID_BIOFUEL(new Recipe(
            "Solid Biofuel", false,
            List.of(
                new RecipeThroughput(Resource.BIOMASS, 8f, 120f)
            ),
            List.of(
                new RecipeThroughput(Resource.SOLID_BIOFUEL, 4f, 60f)
            )
    )),

    SPITTER_PROTEIN(new Recipe(
            "Spitter Protein", false,
            List.of(
                new RecipeThroughput(Resource.SPITTER_REMAINS, 1f, 20f)
            ),
            List.of(
                new RecipeThroughput(Resource.ALIEN_PROTEIN, 1f, 20f)
            )
    )),

    STEEL_BEAM(new Recipe(
            "Steel Beam", false,
            List.of(
                new RecipeThroughput(Resource.STEEL_INGOT, 4f, 60f)
            ),
            List.of(
                new RecipeThroughput(Resource.STEEL_BEAM, 1f, 15f)
            )
    )),

    STEEL_PIPE(new Recipe(
            "Steel Pipe", false,
            List.of(
                new RecipeThroughput(Resource.STEEL_INGOT, 3f, 30f)
            ),
            List.of(
                new RecipeThroughput(Resource.STEEL_PIPE, 2f, 20f)
            )
    )),

    STINGER_PROTEIN(new Recipe(
            "Stinger Protein", false,
            List.of(
                new RecipeThroughput(Resource.STINGER_REMAINS, 1f, 20f)
            ),
            List.of(
                new RecipeThroughput(Resource.ALIEN_PROTEIN, 1f, 20f)
            )
    )),

    WIRE(new Recipe(
            "Wire", false,
            List.of(
                new RecipeThroughput(Resource.COPPER_INGOT, 1f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.WIRE, 2f, 30f)
            )
    )),

    ALT_ALUMINUM_BEAM(new Recipe(
            "Aluminum Beam", true,
            List.of(
                new RecipeThroughput(Resource.ALUMINUM_INGOT, 3f, 22.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.STEEL_BEAM, 3f, 22.5f)
            )
    )),

    ALT_ALUMINUM_ROD(new Recipe(
            "Aluminum Rod", true,
            List.of(
                new RecipeThroughput(Resource.ALUMINUM_INGOT, 1f, 7.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.IRON_ROD, 7f, 52.5f)
            )
    )),

    ALT_BIOCOAL(new Recipe(
            "Biocoal", true,
            List.of(
                new RecipeThroughput(Resource.BIOMASS, 5f, 37.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.COAL, 6f, 45f)
            )
    )),

    ALT_CAST_SCREWS(new Recipe(
            "Cast Screws", true,
            List.of(
                new RecipeThroughput(Resource.IRON_INGOT, 5f, 12.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.SCREW, 20f, 50f)
            )
    )),

    ALT_CATERIUM_WIRE(new Recipe(
            "Caterium Wire", true,
            List.of(
                new RecipeThroughput(Resource.CATERIUM_INGOT, 1f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.WIRE, 8f, 120f)
            )
    )),

    ALT_CHARCOAL(new Recipe(
            "Charcoal", true,
            List.of(
                new RecipeThroughput(Resource.WOOD, 1f, 15f)
            ),
            List.of(
                new RecipeThroughput(Resource.COAL, 10f, 150f)
            )
    )),

    ALT_IRON_PIPE(new Recipe(
            "Iron Pipe", true,
            List.of(
                new RecipeThroughput(Resource.IRON_INGOT, 20f, 100f)
            ),
            List.of(
                new RecipeThroughput(Resource.STEEL_PIPE, 5f, 25f)
            )
    )),

    ALT_IRON_WIRE(new Recipe(
            "Iron Wire", true,
            List.of(
                new RecipeThroughput(Resource.IRON_INGOT, 5f, 12.5f)
            ),
            List.of(
                new RecipeThroughput(Resource.WIRE, 9f, 22.5f)
            )
    )),

    ALT_STEEL_CANISTER(new Recipe(
            "Steel Canister", true,
            List.of(
                new RecipeThroughput(Resource.STEEL_INGOT, 4f, 40f)
            ),
            List.of(
                new RecipeThroughput(Resource.EMPTY_CANISTER, 4f, 40f)
            )
    )),

    ALT_STEEL_ROD(new Recipe(
            "Steel Rod", true,
            List.of(
                new RecipeThroughput(Resource.STEEL_INGOT, 1f, 12f)
            ),
            List.of(
                new RecipeThroughput(Resource.IRON_ROD, 4f, 48f)
            )
    )),

    ALT_STEEL_SCREWS(new Recipe(
            "Steel Screws", true,
            List.of(
                new RecipeThroughput(Resource.STEEL_BEAM, 1f, 5f)
            ),
            List.of(
                new RecipeThroughput(Resource.SCREW, 52f, 260f)
            )
    ));

    private final Recipe recipe;

    ConstructorRecipes(Recipe recipe) {
        this.recipe = recipe;
    }

    @Override
    public Recipe getRecipe() {
        return recipe;
    }

}
