package de.waifjyux.satisfactorycalculator.backend.ui;

import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.resource.Transport;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Set;
import java.util.TreeSet;

/**
 * Game settings of a save (Satisfactory 1.2, Creative Mode / Advanced Game Settings). 1 = default.
 */
@Getter
@Setter
@NoArgsConstructor
public class GameSettings {

    // Recipe Parts Cost Multiplier: scales the inputs of all recipes (0.25, 0.5, 0.75, 1, 1.25, 1.5, 1.75, 2)
    private float recipeCostMultiplier = 1f;

    // Power Consumption Multiplier: scales the power consumption of all consumers (0.25, 0.5, 0.75, 1, 2, 5)
    private float powerConsumptionMultiplier = 1f;

    // Space Elevator Deliverable Cost Multiplier (0.25 - 2, 5, 10, 25, 50, 100), not used in calculations yet
    private float spaceElevatorCostMultiplier = 1f;

    // Which alternate recipes can be chosen (in game they are unlocked with hard drives). Off by default: PioneerLab
    // is made for first-time pioneers, who have not unlocked any alternates yet
    private AltRecipes altRecipes = AltRecipes.NONE;

    // Alternate recipes that are unlocked when altRecipes = SELECTED, keys from key(recipe)
    private Set<String> selectedAltRecipes = new TreeSet<>();

    // fastest belt / pipe the player has unlocked (null = all): the logistics mode splits lines that need more
    // (user 2026-12-03: set once in the world, used by Auto setup and Lay belts again)
    private Transport maxBelt;
    private Transport maxPipe;

    // best miner the player can build (null = Miner Mk.1, like old saves): what Auto setup starts with
    // (user 2026-12-03, World -> Your progress)
    private Machines miner;

    public Machines minerTier() {
        return miner == Machines.MINER_MK2 || miner == Machines.MINER_MK3 ? miner : Machines.MINER_MK1;
    }

    public Transport beltLimit() {
        return maxBelt == null ? Transport.BELT_MK6 : maxBelt;
    }

    public Transport pipeLimit() {
        return maxPipe == null ? Transport.PIPE_MK2 : maxPipe;
    }

    public enum AltRecipes {
        NONE, SELECTED, ALL
    }

    // true if the recipe can be chosen: normal recipes / fuels always, alternates depending on altRecipes
    public boolean isAllowed(MachineRecipe recipe) {
        if (!recipe.getRecipe().isAltRecipe()) {
            return true;
        }
        return switch (altRecipes) {
            case NONE -> false;
            case ALL -> true;
            case SELECTED -> selectedAltRecipes.contains(key(recipe));
        };
    }

    // unique name of a recipe over all machines, e.g. "ConstructorRecipes.ALT_CAST_SCREWS"
    public static String key(MachineRecipe recipe) {
        Enum<?> constant = (Enum<?>) recipe;
        return constant.getDeclaringClass().getSimpleName() + "." + constant.name();
    }

    public String toJson() {
        return Json.write(this);
    }

    public static GameSettings fromJson(String json) {
        return Json.read(json, GameSettings.class);
    }

}
