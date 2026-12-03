package de.waifjyux.satisfactorycalculator.view;

import de.waifjyux.satisfactorycalculator.backend.resource.Transport;

import java.util.Arrays;
import java.util.function.Consumer;

/**
 * "Which belts / pipes do you have?" (user 2026-12-03, World panel, Auto setup, Lay belts again): a {@link Staircase}
 * of the belt or pipe tiers, under each bar what it carries per minute.
 */
class TierPicker extends Staircase<Transport> {

    TierPicker(String title, boolean fluid, Transport initial, Consumer<Transport> onChange) {
        super(title, Arrays.stream(Transport.values()).filter(t -> t.isFluid() == fluid).toList(),
                Transport::getShortName, t -> Format.number(t.getPerMinute()),
                t -> t.getDisplayName() + ": " + Format.number(t.getPerMinute()) + (fluid ? " m³" : " items") + " / min",
                t -> "up to " + t.getShortName() + " · " + Format.number(t.getPerMinute()) + (fluid ? " m³" : "") + " / min",
                // fluids: only 2 tiers, so bigger steps
                fluid ? 12 : 5, initial, onChange);
        if (fluid) {
            addClassName("pl-tier-picker-fluid");
        }
    }
}
