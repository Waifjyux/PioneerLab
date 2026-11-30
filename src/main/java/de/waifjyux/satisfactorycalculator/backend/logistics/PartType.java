package de.waifjyux.satisfactorycalculator.backend.logistics;

import lombok.Getter;

import java.util.List;

/**
 * Logistics parts of the logistics mode. Sides: L(eft), T(op), R(ight), B(ottom). A line runs from left to right:
 * a splitter takes the line on the left and gives it on (right) and to the machine below (bottom) / above (top),
 * a merger takes the line (left) plus a machine above (top) / below (bottom) and gives it on to the right.
 * Behaviour like in the game: a splitter shares evenly between its outputs, what one output can not take goes to the
 * others; a merger takes evenly from its inputs. The smart splitter set to overflow (like in the game) first fills
 * the machines above / below and only sends on (right) what they can not take - needed when the line ends at the
 * output port (with a normal splitter the port would take half of everything). The pipeline junction (simplified: no
 * pressure, no head lift) takes from its inputs evenly and fills the machine below first, the rest flows on.
 */
@Getter
public enum PartType {

    SPLITTER("Conveyor Splitter", false, List.of("L"), List.of("T", "R", "B"), List.of()),
    OVERFLOW_SPLITTER("Smart Splitter (overflow)", false, List.of("L"), List.of("T", "R", "B"), List.of("T", "B")),
    MERGER("Conveyor Merger", false, List.of("L", "T", "B"), List.of("R"), List.of()),
    JUNCTION("Pipeline Junction", true, List.of("L", "T"), List.of("R", "B"), List.of("B"));

    private final String displayName;
    private final boolean fluid;
    private final List<String> inputs;
    private final List<String> outputs;
    // outputs that are filled first, the others get what is left (overflow)
    private final List<String> priority;

    PartType(String displayName, boolean fluid, List<String> inputs, List<String> outputs, List<String> priority) {
        this.displayName = displayName;
        this.fluid = fluid;
        this.inputs = inputs;
        this.outputs = outputs;
        this.priority = priority;
    }

}
