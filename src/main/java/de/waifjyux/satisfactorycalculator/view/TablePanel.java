package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.grid.ColumnTextAlign;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.tabs.TabSheet;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Drawer at the bottom edge ("Table", slides up on hover like Build / World): overview of the whole world.
 * Resources = made / used per minute over all factories (+ in which factories), Factories = power, buildings and
 * what each factory needs from outside / has left (one line, a click on it shows one resource per line). A click on
 * a factory row selects it.
 */
class TablePanel extends Div {

    private final CalculatorState state;
    private final Grid<ResourceRow> resources = new Grid<>();
    private final Grid<FactoryRow> factories = new Grid<>();
    // factory rows whose needs / has left are folded open (one resource per line), kept over updates
    private final Set<Integer> expanded = new HashSet<>();

    // order = index of the first factory that makes it (else uses it), the net resources are sorted by it
    record ResourceRow(Resource resource, float made, float used, String madeIn, String usedIn, int order) {
        float net() {
            return made - used;
        }

        // 0 when the difference is only rounding (exact clock speeds)
        boolean even() {
            return Math.abs(net()) <= Factory.tolerance(Math.max(made, used));
        }
    }

    record FactoryRow(int index, String name, float power, int buildings, Map<Resource, Float> needs, Map<Resource, Float> left) {
    }

    TablePanel(CalculatorState state) {
        this.state = state;
        addClassName("pl-drawer");
        addClassName("pl-drawer-bottom");

        Div tab = new Div(new Span("Table"));
        tab.addClassName("pl-drawer-tab");

        resources.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
        resources.addComponentColumn(r -> resourceCell(r.resource())).setHeader("Resource").setWidth("220px")
                .setFlexGrow(0).setComparator(r -> r.resource().getDisplayName());
        resources.addColumn(r -> Format.perMinute(r.resource(), r.made())).setHeader("Made").setTextAlign(ColumnTextAlign.END)
                .setWidth("120px").setFlexGrow(0).setComparator(ResourceRow::made);
        resources.addColumn(r -> Format.perMinute(r.resource(), r.used())).setHeader("Used").setTextAlign(ColumnTextAlign.END)
                .setWidth("120px").setFlexGrow(0).setComparator(ResourceRow::used);
        resources.addComponentColumn(TablePanel::netCell).setHeader("Net").setTextAlign(ColumnTextAlign.END)
                .setWidth("130px").setFlexGrow(0).setComparator(r -> r.even() ? 0f : r.net());
        resources.addColumn(ResourceRow::madeIn).setHeader("Made in").setFlexGrow(1);
        resources.addColumn(ResourceRow::usedIn).setHeader("Used in").setFlexGrow(1);
        resources.setEmptyStateText("Nothing is made yet");
        resources.setSizeFull();

        factories.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
        factories.addColumn(FactoryRow::name).setHeader("Factory").setWidth("200px").setFlexGrow(0)
                .setComparator(FactoryRow::name);
        factories.addComponentColumn(TablePanel::powerCell).setHeader("Power").setTextAlign(ColumnTextAlign.END)
                .setWidth("130px").setFlexGrow(0).setComparator(FactoryRow::power);
        factories.addColumn(FactoryRow::buildings).setHeader("Buildings").setTextAlign(ColumnTextAlign.END)
                .setWidth("110px").setFlexGrow(0).setComparator(FactoryRow::buildings);
        factories.addComponentColumn(r -> amountsCell(r, r.needs())).setHeader("Needs from outside").setFlexGrow(1);
        factories.addComponentColumn(r -> amountsCell(r, r.left())).setHeader("Has left").setFlexGrow(1);
        factories.setEmptyStateText("No factories yet");
        factories.setSizeFull();
        factories.addItemClickListener(e -> state.selectFactory(e.getItem().index()));

        TabSheet sheet = new TabSheet();
        sheet.add("Factories", factories);
        sheet.add("Resources", resources);
        sheet.setSizeFull();

        Div content = new Div(sheet);
        content.addClassName("pl-drawer-content");
        add(tab, content);

        state.addListener(this, change -> {
            if (change != CalculatorState.Change.SELECTION) {
                update();
            }
        });
        update();
    }

    private void update() {
        FactorySave save = state.getSave();
        GameSettings settings = save.getSettings();
        Map<Resource, Float> made = new EnumMap<>(Resource.class);
        Map<Resource, Float> used = new EnumMap<>(Resource.class);
        Map<Resource, Set<String>> madeIn = new EnumMap<>(Resource.class);
        Map<Resource, Set<String>> usedIn = new EnumMap<>(Resource.class);
        List<FactoryRow> factoryRows = new ArrayList<>();
        List<Factory> list = save.getFactories();
        for (int i = 0; i < list.size(); i++) {
            Factory factory = list.get(i);
            String name = name(factory, i);
            factory.getProduced(settings).forEach((r, a) -> {
                made.merge(r, a, Float::sum);
                madeIn.computeIfAbsent(r, k -> new LinkedHashSet<>()).add(name);
            });
            factory.getConsumed(settings).forEach((r, a) -> {
                used.merge(r, a, Float::sum);
                usedIn.computeIfAbsent(r, k -> new LinkedHashSet<>()).add(name);
            });
            // from outside = what is at the input port + what machines still miss; left = output port + leftovers
            Map<Resource, Float> needs = sum(factory.getPortInputs(), factory.getInputs(settings));
            Map<Resource, Float> left = sum(factory.getPortOutputs(), factory.getOutputs(settings));
            int buildings = factory.getMachines().stream().mapToInt(FactoryMachine::getQuantity).sum();
            factoryRows.add(new FactoryRow(i, name, factory.getPowerBalance(settings), buildings, needs, left));
        }
        Set<Resource> all = new LinkedHashSet<>(made.keySet());
        all.addAll(used.keySet());
        List<String> names = factoryRows.stream().map(FactoryRow::name).toList();
        // missing / left over on top (by factory, missing first), balanced ones below (by name)
        resources.setItems(all.stream()
                .map(r -> {
                    Set<String> in = madeIn.getOrDefault(r, usedIn.getOrDefault(r, Set.of()));
                    int order = in.isEmpty() ? Integer.MAX_VALUE : names.indexOf(in.iterator().next());
                    return new ResourceRow(r, made.getOrDefault(r, 0f), used.getOrDefault(r, 0f),
                            String.join(", ", madeIn.getOrDefault(r, Set.of())), String.join(", ", usedIn.getOrDefault(r, Set.of())), order);
                })
                .sorted(Comparator.comparing(ResourceRow::even)
                        .thenComparing((ResourceRow r) -> r.even() ? 0 : r.order())
                        .thenComparing(r -> !r.even() && r.net() > 0)
                        .thenComparing(r -> r.resource().getDisplayName()))
                .toList());
        expanded.removeIf(i -> i >= list.size());
        factories.setItems(factoryRows);
    }

    private static Map<Resource, Float> sum(Map<Resource, Float> a, Map<Resource, Float> b) {
        Map<Resource, Float> result = new EnumMap<>(Resource.class);
        a.forEach((r, v) -> result.merge(r, v, Float::sum));
        b.forEach((r, v) -> result.merge(r, v, Float::sum));
        return result;
    }

    // resources with icon, biggest first: one line (cut) or, folded open, one per line. A click toggles the row
    // (both columns)
    private Component amountsCell(FactoryRow row, Map<Resource, Float> amounts) {
        Div cell = new Div();
        cell.addClassName("pl-amounts");
        List<Map.Entry<Resource, Float>> entries = amounts.entrySet().stream()
                .filter(e -> e.getValue() > Factory.tolerance(e.getValue()))
                .sorted(Map.Entry.<Resource, Float>comparingByValue(Comparator.reverseOrder()))
                .toList();
        if (entries.isEmpty()) {
            return cell;
        }
        boolean open = expanded.contains(row.index());
        if (open) {
            cell.addClassName("pl-open");
        }
        Span toggle = new Span(open ? "▾" : "▸");
        toggle.addClassName("pl-amounts-toggle");
        Div list = new Div();
        list.addClassName("pl-amounts-list");
        for (Map.Entry<Resource, Float> e : entries) {
            Resource r = e.getKey();
            Span item = new Span(Icons.image(r, 16),
                    new Span(Format.number(e.getValue()) + (r.isFluid() ? " m³ " : " ") + r.getDisplayName()));
            item.addClassName("pl-resource-item");
            list.add(item);
        }
        cell.add(toggle, list);
        cell.getElement().setAttribute("title", open ? "Click to fold" : "Click to show one per line");
        cell.addClickListener(e -> {
            if (!expanded.remove(row.index())) {
                expanded.add(row.index());
            }
            factories.getDataProvider().refreshItem(row);
        });
        return cell;
    }

    private static String name(Factory factory, int index) {
        return factory.getName() == null || factory.getName().isBlank() ? "Factory " + (index + 1) : factory.getName();
    }

    private static Component resourceCell(Resource resource) {
        Span item = new Span(Icons.image(resource, 20), new Span(resource.getDisplayName()));
        item.addClassName("pl-resource-item");
        return item;
    }

    // missing (more used than made) orange, left over green, balanced plain
    private static Component netCell(ResourceRow row) {
        float net = row.even() ? 0 : row.net();
        Span span = new Span((net > 0 ? "+" : "") + Format.perMinute(row.resource(), net));
        span.addClassName(net < 0 ? "pl-net-missing" : net > 0 ? "pl-net-left" : "pl-net-even");
        return span;
    }

    private static Component powerCell(FactoryRow row) {
        Span span = new Span((row.power() > 0 ? "+" : "") + Format.power(row.power()));
        span.addClassName(row.power() < 0 ? "pl-net-missing" : "pl-net-left");
        return span;
    }

}
