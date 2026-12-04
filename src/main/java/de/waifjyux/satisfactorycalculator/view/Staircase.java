package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * "What have you unlocked?" as a little staircase (World panel, Auto setup, Lay belts again): one bar per tier, growing
 * with the tier, every tier up to the chosen one is lit, under each bar its short name and a number (what it carries /
 * mines per minute). A click picks the highest unlocked tier. Css {@code .pl-tier-*}.
 */
class Staircase<T> extends Div {

    private final List<T> tiers;
    private final Map<T, Div> steps = new LinkedHashMap<>();
    private final Span summary = new Span();
    private final Function<T, String> summaryText;
    private T value;
    private T minimum;

    // shortName = "Mk.2", rate = the number under it, tooltip = whole text, summary = text next to the title;
    // stepPx = how much each bar is higher than the one before
    Staircase(String title, List<T> tiers, Function<T, String> shortName, Function<T, String> rate,
              Function<T, String> tooltip, Function<T, String> summaryText, int stepPx, T initial, Consumer<T> onChange) {
        this.tiers = tiers;
        this.summaryText = summaryText;
        addClassName("pl-tier-picker");
        Span name = new Span(title);
        name.addClassName("pl-tier-picker-title");
        summary.addClassName("pl-tier-picker-sub");
        Div head = new Div(name, summary);
        head.addClassName("pl-tier-picker-head");

        Div ladder = new Div();
        ladder.addClassName("pl-tier-ladder");
        for (int i = 0; i < tiers.size(); i++) {
            T t = tiers.get(i);
            Div bar = new Div();
            bar.addClassName("pl-tier-bar");
            bar.getStyle().set("height", (10 + (i + 1) * stepPx) + "px");
            Span mk = new Span(shortName.apply(t));
            mk.addClassName("pl-tier-mk");
            Span amount = new Span(rate.apply(t));
            amount.addClassName("pl-tier-rate");
            Div step = new Div(bar, mk, amount);
            step.addClassName("pl-tier-step");
            step.getElement().setAttribute("title", tooltip.apply(t));
            step.getElement().setAttribute("role", "button");
            step.getElement().setAttribute("tabindex", "0");
            step.addClickListener(e -> {
                if (t != value && !below(t)) {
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

    void setValue(T tier) {
        value = tier;
        int index = tiers.indexOf(tier);
        steps.forEach((t, step) -> {
            step.getElement().getClassList().set("pl-tier-on", tiers.indexOf(t) <= index);
            step.getElement().getClassList().set("pl-tier-top", t == tier);
        });
        summary.setText(summaryText.apply(tier));
    }

    // tiers below the minimum are greyed out and can not be picked (too small for a factory, logistics switch)
    void setMinimum(T min) {
        minimum = min;
        steps.forEach((t, step) -> {
            step.getElement().getClassList().set("pl-tier-off", below(t));
            step.getElement().setAttribute("aria-disabled", below(t) ? "true" : "false");
        });
    }

    private boolean below(T tier) {
        return minimum != null && tiers.indexOf(tier) < tiers.indexOf(minimum);
    }

    T getValue() {
        return value;
    }
}
