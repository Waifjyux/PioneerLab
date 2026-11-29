package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.ui.BuildCostSummary;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;

import java.util.Collection;
import java.util.Map;

/**
 * "Build cost" of a factory or of the selected machines: one row per kind of building (what those buildings cost
 * together), then the total as a shopping list. Opened from the selection bar.
 */
class BuildCostDialog extends Dialog {

    BuildCostDialog(String title, Collection<FactoryMachine> machines) {
        BuildCostSummary cost = BuildCostSummary.of(machines);
        setHeaderTitle("Build cost – " + title);
        setWidth("640px");
        setMaxWidth("96vw");
        addClassName("pl-cost");

        int buildings = cost.buildings();
        Span intro = new Span("What you need to place " + buildings + (buildings == 1 ? " building" : " buildings")
                + ". Belts, pipes, power poles and foundations are not counted.");
        intro.addClassName("pl-auto-muted");
        add(intro);

        Div steps = new Div();
        steps.addClassName("pl-cost-steps");
        for (BuildCostSummary.Step step : cost.steps()) {
            Span count = new Span(step.buildings() + "×");
            count.addClassName("pl-auto-count");
            Span name = new Span(step.machine().getMachine().getName());
            name.addClassName("pl-cost-machine");
            Div head = new Div(count, name);
            head.addClassName("pl-cost-head");
            Div chips = new Div();
            chips.addClassName("pl-cost-chips");
            step.items().forEach((r, a) -> chips.add(chip(r, a)));
            extras(chips, step.powerShards(), step.somersloops());
            Div row = new Div(head, chips);
            row.addClassName("pl-cost-row");
            steps.add(row);
        }
        add(steps);

        Div total = new Div();
        total.addClassName("pl-cost-total");
        Span totalTitle = new Span("Total");
        totalTitle.addClassName("pl-cost-total-title");
        total.add(totalTitle);
        Div list = new Div();
        list.addClassName("pl-cost-list");
        cost.total().entrySet().stream()
                .sorted(Map.Entry.<Resource, Integer>comparingByValue().reversed())
                .forEach(e -> list.add(line(Icons.image(e.getKey(), 22), e.getKey().getDisplayName(), e.getValue())));
        if (cost.powerShards() > 0) {
            list.add(line(icon(VaadinIcon.FLASH), "Power Shard", cost.powerShards()));
        }
        if (cost.somersloops() > 0) {
            list.add(line(icon(VaadinIcon.CIRCLE), "Somersloop", cost.somersloops()));
        }
        total.add(list);
        add(total);

        Button close = new Button("Close", e -> close());
        getFooter().add(close);
    }

    private static Span chip(Resource resource, int amount) {
        Span chip = new Span(Icons.image(resource, 18), new Span(String.valueOf(amount)));
        chip.addClassName("pl-auto-chip");
        chip.setTitle(amount + " " + resource.getDisplayName());
        return chip;
    }

    private static void extras(Div chips, int shards, int sloops) {
        if (shards > 0) {
            chips.add(extra(VaadinIcon.FLASH, shards, "Power Shard" + (shards > 1 ? "s" : "") + " for the overclock"));
        }
        if (sloops > 0) {
            chips.add(extra(VaadinIcon.CIRCLE, sloops, "Somersloop" + (sloops > 1 ? "s" : "")));
        }
    }

    private static Span extra(VaadinIcon icon, int amount, String text) {
        Span chip = new Span(icon(icon), new Span(String.valueOf(amount)));
        chip.addClassNames("pl-auto-chip", "pl-cost-extra");
        chip.setTitle(amount + " " + text);
        return chip;
    }

    private static Component icon(VaadinIcon icon) {
        Component c = icon.create();
        c.getElement().getClassList().add("pl-cost-icon");
        return c;
    }

    private static Div line(Component icon, String name, int amount) {
        Span n = new Span(name);
        Span a = new Span(String.valueOf(amount));
        a.addClassName("pl-cost-amount");
        Div line = new Div(icon, n, a);
        line.addClassName("pl-cost-line");
        return line;
    }
}
