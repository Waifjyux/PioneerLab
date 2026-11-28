package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.NumberField;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.planner.PlanBuilder;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner.Plan;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner.Source;
import de.waifjyux.satisfactorycalculator.backend.planner.ProductionPlanner.Step;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;

import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * "I need 40 Modular Frames / min": plans the whole chain, every step can get another recipe (base / the allowed
 * alternates) or be a factory input (then nothing above it is built). Build puts the machines into the factory.
 * Kept simple: only item + amount + result are visible, recipes / stages and options are folded away.
 */
class AutoSetupDialog extends Dialog {

    private final Factory factory;
    private final GameSettings settings;
    private final Consumer<Plan> onBuild;

    private final ComboBox<Resource> target = new ComboBox<>("Make");
    private final NumberField amount = new NumberField("Per minute");
    private final Select<Boolean> exactClock = new Select<>();
    private final Select<Machines> miner = new Select<>();
    private final Select<ResourceQuality> quality = new Select<>();
    private final Checkbox useExisting = new Checkbox("Use machines already in the factory");
    private final Grid<Step> grid = new Grid<>();
    private final Div summary = new Div();
    private final Details chain = new Details();
    private final Button build = new Button("Build", VaadinIcon.HAMMER.create());

    private final Map<Resource, Source> sources = new EnumMap<>(Resource.class);
    private final Set<Resource> asInput = EnumSet.noneOf(Resource.class);
    private Plan plan;

    AutoSetupDialog(Factory factory, GameSettings settings, Consumer<Plan> onBuild) {
        this.factory = factory;
        this.settings = settings;
        this.onBuild = onBuild;
        setHeaderTitle("Auto setup – " + (factory.getName() == null || factory.getName().isBlank() ? "Factory" : factory.getName()));
        setWidth("860px");
        setMaxWidth("96vw");
        addClassName("pl-auto-setup");

        // only items that can be made in a machine (raw resources would just be a miner)
        target.setItems(Arrays.stream(Resource.values())
                .filter(r -> ProductionPlanner.options(r, settings).stream().anyMatch(s -> !s.isExtractor()))
                .sorted(Comparator.comparing(Resource::getDisplayName))
                .toList());
        target.setItemLabelGenerator(Resource::getDisplayName);
        target.setRenderer(new ComponentRenderer<>(r -> {
            Span item = new Span(Icons.image(r, 20), new Span(r.getDisplayName()));
            item.addClassName("pl-resource-item");
            return item;
        }));
        target.setPlaceholder("Pick an item…");
        target.setWidth("280px");
        target.addValueChangeListener(e -> {
            sources.clear();
            asInput.clear();
            if (e.getValue() != null) {
                target.setPrefixComponent(Icons.image(e.getValue(), 20));
            }
            replan();
        });

        amount.setValue(10d);
        amount.setMin(0.01);
        amount.setMax(de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits.MAX_AMOUNT);
        amount.setSuffixComponent(new Span("/min"));
        amount.setWidth("140px");
        amount.addValueChangeListener(e -> replan());

        exactClock.setLabel("Machines");
        exactClock.setItems(true, false);
        exactClock.setItemLabelGenerator(exact -> exact ? "Exact clock speed (nothing extra)" : "Whole machines at 100 %");
        exactClock.setValue(true);
        exactClock.setWidth("260px");
        exactClock.addValueChangeListener(e -> replan());

        miner.setLabel("Miner");
        miner.setItems(Machines.MINER_MK1, Machines.MINER_MK2, Machines.MINER_MK3);
        miner.setItemLabelGenerator(m -> m.getMachine().getName());
        miner.setValue(Machines.MINER_MK1);
        miner.setWidth("140px");
        miner.addValueChangeListener(e -> replan());

        quality.setLabel("Nodes");
        quality.setItems(ResourceQuality.values());
        quality.setItemLabelGenerator(Format::quality);
        quality.setValue(ResourceQuality.NORMAL);
        quality.setWidth("130px");
        quality.addValueChangeListener(e -> replan());

        useExisting.setValue(true);
        useExisting.addValueChangeListener(e -> replan());

        Div main = new Div(target, amount);
        main.addClassName("pl-auto-options");

        grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_NO_BORDER);
        grid.addComponentColumn(this::buildToggle).setHeader("Build").setWidth("64px").setFlexGrow(0);
        grid.addComponentColumn(AutoSetupDialog::item).setHeader("Item").setWidth("220px").setFlexGrow(0);
        grid.addComponentColumn(this::sourceField).setHeader("Recipe").setFlexGrow(1);
        grid.addComponentColumn(AutoSetupDialog::machines).setHeader("Machines").setWidth("210px").setFlexGrow(0);
        grid.setAllRowsVisible(true);
        chain.setSummaryText("Recipes and stages");
        chain.add(new Span("Pick another recipe for a step, or uncheck Build: then it comes into the factory from "
                + "outside and nothing above it is built."), grid);
        chain.addClassName("pl-auto-section");

        Div optionFields = new Div(exactClock, miner, quality, useExisting);
        optionFields.addClassName("pl-auto-options");
        Details options = new Details("Options", optionFields);
        options.addClassName("pl-auto-section");

        summary.addClassName("pl-auto-summary");
        add(main, summary, chain, options);

        build.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        build.addClickListener(e -> {
            if (plan != null) {
                onBuild.accept(plan);
                close();
            }
        });
        getFooter().add(new Button("Cancel", e -> close()), build);
        replan();
    }

    // ---------- Planning ----------

    private void replan() {
        Resource item = target.getValue();
        Double perMinute = amount.getValue();
        if (item == null || perMinute == null || perMinute <= 0
                || perMinute > de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits.MAX_AMOUNT) {
            plan = null;
            grid.setItems(List.of());
            summary.removeAll();
            summary.add(new Span("Pick what you want to make and how much per minute."));
            build.setEnabled(false);
            return;
        }
        Map<Resource, Float> existing = useExisting.getValue() ? PlanBuilder.existingSupply(factory, settings) : Map.of();
        plan = ProductionPlanner.plan(new ProductionPlanner.Request(item, perMinute.floatValue(), settings, sources,
                asInput, miner.getValue(), quality.getValue(), exactClock.getValue(), existing));
        // top: what is made, below the steps before it, factory inputs at the end
        grid.setItems(plan.steps().stream()
                .sorted(Comparator.comparing((Step s) -> s.isInput()).thenComparing(s -> -s.depth()))
                .toList());
        build.setEnabled(plan.steps().stream().anyMatch(s -> s.quantity() > 0));
        long changed = sources.size() + asInput.size();
        chain.setSummaryText("Recipes and stages – " + plan.steps().size() + " steps"
                + (changed == 0 ? ", base recipes" : ", " + changed + " changed"));
        updateSummary();
    }

    private void updateSummary() {
        summary.removeAll();
        // power of the new machines: built into a scratch factory
        Factory scratch = new Factory("plan", 0, 0);
        PlanBuilder.build(scratch, plan);
        int buildings = scratch.getMachines().stream().mapToInt(m -> m.getQuantity()).sum();
        float power = scratch.getPowerConsumption(settings);
        Div flow = new Div();
        flow.addClassName("pl-auto-flow");
        plan.steps().stream()
                .filter(s -> s.quantity() > 0)
                .sorted(Comparator.comparingInt(Step::depth))
                .forEach(s -> {
                    if (flow.getChildren().findAny().isPresent()) {
                        Span arrow = new Span("→");
                        arrow.addClassName("pl-recipe-arrow");
                        flow.add(arrow);
                    }
                    Span stepChip = new Span(Icons.image(s.item(), 18), new Span(s.quantity() + "× "
                            + s.source().machine().getMachine().getName()));
                    stepChip.addClassName("pl-auto-chip");
                    stepChip.setTitle(s.item().getDisplayName());
                    flow.add(stepChip);
                });
        summary.add(flow, part(VaadinIcon.COGS, buildings + " buildings"), part(VaadinIcon.BOLT, Format.power(Math.abs(power))));
        if (!plan.inputs().isEmpty()) {
            summary.add(part(VaadinIcon.ARROW_DOWN, "Needs " + list(plan.inputs())));
        }
        if (!plan.leftovers().isEmpty()) {
            summary.add(part(VaadinIcon.ARROW_UP, "Leftover " + list(plan.leftovers())));
        }
    }

    private static Component part(VaadinIcon icon, String text) {
        Span span = new Span(icon.create(), new Span(text));
        span.addClassName("pl-auto-part");
        return span;
    }

    private static String list(Map<Resource, Float> amounts) {
        return amounts.entrySet().stream()
                .map(e -> Format.number(e.getValue()) + (e.getKey().isFluid() ? " m³ " : " ") + e.getKey().getDisplayName())
                .collect(Collectors.joining(", ")) + " per minute";
    }

    // ---------- Columns ----------

    // unchecked = factory input, nothing above it is planned; the target is always built
    private Component buildToggle(Step step) {
        Checkbox box = new Checkbox(!step.isInput());
        boolean canBuild = step.options() != null && !step.options().isEmpty();
        box.setEnabled(step.item() != plan.request().target() && canBuild);
        box.setTooltipText(canBuild ? "Unchecked: comes into the factory from outside" : "Can not be made in a machine");
        box.addValueChangeListener(e -> {
            if (e.getValue()) {
                asInput.remove(step.item());
            } else {
                asInput.add(step.item());
            }
            replan();
        });
        return box;
    }

    private static Component item(Step step) {
        Span name = new Span(step.item().getDisplayName());
        Span amount = new Span(Format.perMinute(step.item(), step.amountPerMinute())
                + (step.fromExisting() > 0.001f ? " · " + Format.number(step.fromExisting()) + " from existing" : ""));
        amount.addClassName("pl-auto-muted");
        Div text = new Div(name, amount);
        text.addClassName("pl-auto-item-text");
        Span item = new Span(Icons.image(step.item(), 22), text);
        item.addClassName("pl-resource-item");
        return item;
    }

    private Component sourceField(Step step) {
        if (step.isInput()) {
            Span input = new Span(step.options() == null || step.options().isEmpty() ? "Factory input (no recipe)" : "Factory input");
            input.addClassName("pl-auto-muted");
            return input;
        }
        List<Source> options = step.options();
        ComboBox<Source> field = new ComboBox<>();
        field.setItems(options);
        field.setItemLabelGenerator(this::label);
        field.setRenderer(new ComponentRenderer<>(this::sourceItem));
        field.getStyle().set("--vaadin-combo-box-overlay-width", "460px");
        field.setWidthFull();
        // the plan uses the chosen miner tier, the list has one entry for "extractor"
        field.setValue(step.source().isExtractor()
                ? options.stream().filter(Source::isExtractor).findFirst().orElse(step.source())
                : step.source());
        if (options.size() < 2) {
            field.setReadOnly(true);
        }
        field.addValueChangeListener(e -> {
            if (e.isFromClient() && e.getValue() != null) {
                sources.put(step.item(), e.getValue());
                replan();
            }
        });
        return field;
    }

    private String label(Source source) {
        return source.isExtractor() ? "Extract (" + extractorName(source) + ")" : source.name();
    }

    private String extractorName(Source source) {
        Machines machine = source.machine().name().startsWith("MINER") ? miner.getValue() : source.machine();
        return machine.getMachine().getName();
    }

    private Component sourceItem(Source source) {
        if (!source.isExtractor()) {
            Component item = SelectionBar.recipeItem(source.recipe());
            Span machine = new Span(source.machine().getMachine().getName());
            machine.addClassName("pl-auto-muted");
            return new Div(item, machine);
        }
        Span item = new Span(label(source));
        item.addClassName("pl-recipe-name");
        return item;
    }

    private static Component machines(Step step) {
        String text;
        if (step.isInput()) {
            text = "–";
        } else if (step.quantity() == 0) {
            text = "existing machines";
        } else {
            text = step.quantity() + " × " + step.source().machine().getMachine().getName()
                    + (Math.abs(step.clockSpeed() - 1f) > 0.000001f ? " @ " + percent(step.clockSpeed()) : "");
        }
        Span span = new Span(text);
        if (step.isInput() || step.quantity() == 0) {
            span.addClassName("pl-auto-muted");
        }
        return span;
    }

    // 4 decimals like the game, without trailing zeros
    private static String percent(float clock) {
        return java.math.BigDecimal.valueOf(Math.round(clock * 1_000_000d) / 10_000d).stripTrailingZeros().toPlainString() + " %";
    }

}
