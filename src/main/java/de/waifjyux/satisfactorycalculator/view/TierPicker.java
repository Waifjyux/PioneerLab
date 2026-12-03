package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import de.waifjyux.satisfactorycalculator.backend.resource.Transport;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * "Which belts / pipes do you have?" as a little staircase (user 2026-12-03, World panel, Auto setup, Lay belts
 * again): one bar per tier, growing with the speed, every tier up to the chosen one is lit (unlocked), under each bar
 * Mk.x and what it carries per minute. A click picks the fastest unlocked tier.
 */
class TierPicker extends Div {

    private final boolean fluid;
    private final Map<Transport, Div> steps = new LinkedHashMap<>();
    private final Span summary = new Span();
    private Transport value;

    TierPicker(String title, boolean fluid, Transport initial, Consumer<Transport> onChange) {
        this.fluid = fluid;
        addClassName("pl-tier-picker");
        if (fluid) {
            addClassName("pl-tier-picker-fluid");
        }
        Span name = new Span(title);
        name.addClassName("pl-tier-picker-title");
        summary.addClassName("pl-tier-picker-sub");
        Div head = new Div(name, summary);
        head.addClassName("pl-tier-picker-head");

        Div ladder = new Div();
        ladder.addClassName("pl-tier-ladder");
        List<Transport> tiers = Arrays.stream(Transport.values()).filter(t -> t.isFluid() == fluid).toList();
        for (int i = 0; i < tiers.size(); i++) {
            Transport t = tiers.get(i);
            Div bar = new Div();
            bar.addClassName("pl-tier-bar");
            // height grows with the tier (fluids: only 2 tiers, so bigger steps)
            bar.getStyle().set("height", (10 + (i + 1) * (fluid ? 12 : 5)) + "px");
            Span mk = new Span(t.getShortName());
            mk.addClassName("pl-tier-mk");
            Span rate = new Span(Format.number(t.getPerMinute()));
            rate.addClassName("pl-tier-rate");
            Div step = new Div(bar, mk, rate);
            step.addClassName("pl-tier-step");
            step.getElement().setAttribute("title", t.getDisplayName() + ": " + Format.number(t.getPerMinute())
                    + (fluid ? " m³" : " items") + " / min");
            step.getElement().setAttribute("role", "button");
            step.getElement().setAttribute("tabindex", "0");
            step.addClickListener(e -> {
                if (t != value) {
                    setValue(t);
                    onChange.accept(t);
                }
            });
            steps.put(t, step);
            ladder.add(step);
        }
        add(head, ladder);
        setValue(initial);
    }

    void setValue(Transport tier) {
        value = tier;
        steps.forEach((t, step) -> {
            step.getElement().getClassList().set("pl-tier-on", t.ordinal() <= tier.ordinal());
            step.getElement().getClassList().set("pl-tier-top", t == tier);
        });
        summary.setText("up to " + tier.getShortName() + " · " + Format.number(tier.getPerMinute())
                + (fluid ? " m³" : "") + " / min");
    }

    Transport getValue() {
        return value;
    }
}
