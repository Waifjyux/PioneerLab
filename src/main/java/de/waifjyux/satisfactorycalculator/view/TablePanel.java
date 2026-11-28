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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Drawer at the bottom edge ("Table", slides up on hover like Build / World): overview of the whole world.
 * Resources = made / used per minute over all factories (+ in which factories), Factories = power, buildings and
 * what each factory needs from outside / has left. A click on a factory row selects it.
 */
class TablePanel extends Div {

    private static final float EPSILON = 0.001f;

    private final CalculatorState state;
    private final Grid<ResourceRow> resources = new Grid<>();
    private final Grid<FactoryRow> factories = new Grid<>();

    record ResourceRow(Resource resource, float made, float used, String madeIn, String usedIn) {
        float net() {
            return made - used;
        }
    }

    record FactoryRow(int index, String name, float power, int buildings, String needs, String left) {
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
                .setWidth("130px").setFlexGrow(0).setComparator(ResourceRow::net);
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
        factories.addColumn(FactoryRow::needs).setHeader("Needs from outside").setFlexGrow(1);
        factories.addColumn(FactoryRow::left).setHeader("Has left").setFlexGrow(1);
        factories.setEmptyStateText("No factories yet");
        factories.setSizeFull();
        factories.addItemClickListener(e -> state.selectFactory(e.getItem().index()));

        TabSheet sheet = new TabSheet();
        sheet.add("Resources", resources);
        sheet.add("Factories", factories);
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
            factoryRows.add(new FactoryRow(i, name, factory.getPowerBalance(settings), buildings, list(needs), list(left)));
        }
        Set<Resource> all = new LinkedHashSet<>(made.keySet());
        all.addAll(used.keySet());
        resources.setItems(all.stream()
                .map(r -> new ResourceRow(r, made.getOrDefault(r, 0f), used.getOrDefault(r, 0f),
                        String.join(", ", madeIn.getOrDefault(r, Set.of())), String.join(", ", usedIn.getOrDefault(r, Set.of()))))
                .sorted(Comparator.comparing((ResourceRow r) -> r.net() >= -EPSILON).thenComparing(r -> r.resource().getDisplayName()))
                .toList());
        factories.setItems(factoryRows);
    }

    private static Map<Resource, Float> sum(Map<Resource, Float> a, Map<Resource, Float> b) {
        Map<Resource, Float> result = new EnumMap<>(Resource.class);
        a.forEach((r, v) -> result.merge(r, v, Float::sum));
        b.forEach((r, v) -> result.merge(r, v, Float::sum));
        return result;
    }

    private static String list(Map<Resource, Float> amounts) {
        return amounts.entrySet().stream()
                .filter(e -> e.getValue() > EPSILON)
                .sorted(Map.Entry.<Resource, Float>comparingByValue(Comparator.reverseOrder()))
                .map(e -> Format.number(e.getValue()) + (e.getKey().isFluid() ? " m³ " : " ") + e.getKey().getDisplayName())
                .collect(Collectors.joining(", "));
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
        float net = row.net();
        Span span = new Span((net > EPSILON ? "+" : "") + Format.perMinute(row.resource(), Math.abs(net) < EPSILON ? 0 : net));
        span.addClassName(net < -EPSILON ? "pl-net-missing" : net > EPSILON ? "pl-net-left" : "pl-net-even");
        return span;
    }

    private static Component powerCell(FactoryRow row) {
        Span span = new Span((row.power() > 0 ? "+" : "") + Format.power(row.power()));
        span.addClassName(row.power() < 0 ? "pl-net-missing" : "pl-net-left");
        return span;
    }

}
