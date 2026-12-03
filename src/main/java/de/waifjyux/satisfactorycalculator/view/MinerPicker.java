package de.waifjyux.satisfactorycalculator.view;

import de.waifjyux.satisfactorycalculator.backend.machine.MachineResourceExtraction;
import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;

import java.util.List;
import java.util.function.Consumer;

/**
 * "Which miners can you build?" (World panel, user 2026-12-03): a {@link Staircase} of Miner Mk.1 - Mk.3, under each
 * bar the ore per minute on a normal node. Auto setup starts with the miner picked here.
 */
class MinerPicker extends Staircase<Machines> {

    static final List<Machines> MINERS = List.of(Machines.MINER_MK1, Machines.MINER_MK2, Machines.MINER_MK3);

    MinerPicker(String title, Machines initial, Consumer<Machines> onChange) {
        super(title, MINERS, MinerPicker::shortName, m -> Format.number(normalNode(m)),
                m -> m.getMachine().getName() + ": " + Format.number(normalNode(m)) + " ore / min on a normal node",
                m -> "up to " + shortName(m) + " · " + Format.number(normalNode(m)) + " / min",
                8, initial, onChange);
        addClassName("pl-tier-picker-miner");
    }

    static String shortName(Machines miner) {
        return miner.getMachine().getName().replace("Miner ", "");
    }

    // iron ore on a normal node (the same for every ore)
    private static float normalNode(Machines miner) {
        return miner.as(MachineResourceExtraction.class).getExtractionPerMinute(Resource.IRON_ORE, ResourceQuality.NORMAL);
    }
}
