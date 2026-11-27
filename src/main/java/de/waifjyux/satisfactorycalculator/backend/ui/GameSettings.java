package de.waifjyux.satisfactorycalculator.backend.ui;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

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

    public String toJson() {
        return Json.write(this);
    }

    public static GameSettings fromJson(String json) {
        return Json.read(json, GameSettings.class);
    }

}
