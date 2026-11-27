package de.waifjyux.satisfactorycalculator.backend.recipe;

import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.util.List;

public record Recipe(
    String name,
    boolean isAltRecipe,
    List<RecipeThroughput> inputs,
    List<RecipeThroughput> outputs
) {

    // amount = per craft cycle (float because a few fluid amounts are fractional, e.g. Battery: 2.5 m³ Sulfuric Acid)
    public record RecipeThroughput(Resource resource, float amount, float amountPerMinute) {
    }

}
