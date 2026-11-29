package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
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
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings.AltRecipes;
import de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * "I need 10 Modular Frames / min": plans the whole chain and shows it as one list (ore on top, the item at the
 * bottom, like it is built in the factory). Every step can get another recipe or be brought in from outside (then
 * nothing above it is built). Alternate recipes: off / the ones picked in the world / all, only for this plan; the
 * picked list itself belongs to the world. Miner tier, node quality and clock mode are folded away.
 */
class AutoSetupDialog extends Dialog {

    private final Factory factory;
    private final GameSettings settings;          // copy of the world settings, altRecipes chosen in this dialog
    private final Consumer<Plan> onBuild;
    private final Consumer<Set<String>> savePicked;

    private final ComboBox<Resource> target = new ComboBox<>("Make");
    private final NumberField amount = new NumberField("Per minute");
    private final Seg<AltRecipes> alternates;
    private final Button editPicked = new Button();
    private final Span altHint = new Span();
    private final Seg<Machines> miner;
    private final Seg<ResourceQuality> quality;
    private final Seg<Boolean> exactClock;
    private final Checkbox useExisting = new Checkbox("Use what machines already in the factory make");
    private final Details more = new Details();
    private final Div list = new Div();
    private final Div totals = new Div();
    private final Button build = new Button("Build", VaadinIcon.HAMMER.create());

    private final Map<Resource, Source> sources = new EnumMap<>(Resource.class);
    private final Set<Resource> asInput = EnumSet.noneOf(Resource.class);
    private Plan plan;

    AutoSetupDialog(Factory factory, GameSettings worldSettings, Consumer<Set<String>> savePicked, Consumer<Plan> onBuild) {
        this.factory = factory;
        this.settings = GameSettings.fromJson(worldSettings.toJson());
        this.onBuild = onBuild;
        this.savePicked = savePicked;
        setHeaderTitle("Auto setup – " + (factory.getName() == null || factory.getName().isBlank() ? "Factory" : factory.getName()));
        setWidth("880px");
        setMaxWidth("96vw");
        addClassName("pl-auto-setup");

        // ---- what to make ----
        // only items that can be made in a machine (raw resources would just be a miner); with all alternates, so
        // the list does not change when the alternates choice changes
        GameSettings all = GameSettings.fromJson(settings.toJson());
        all.setAltRecipes(AltRecipes.ALL);
        target.setItems(Arrays.stream(Resource.values())
                .filter(r -> ProductionPlanner.options(r, all).stream().anyMatch(s -> !s.isExtractor()))
                .sorted(Comparator.comparing(Resource::getDisplayName))
                .toList());
        target.setItemLabelGenerator(Resource::getDisplayName);
        target.setRenderer(new ComponentRenderer<>(r -> {
            Span item = new Span(Icons.image(r, 20), new Span(r.getDisplayName()));
            item.addClassName("pl-resource-item");
            return item;
        }));
        target.setPlaceholder("Pick an item…");
        target.setWidth("320px");
        target.setMaxWidth("100%");
        target.addValueChangeListener(e -> {
            sources.clear();
            asInput.clear();
            target.setPrefixComponent(e.getValue() == null ? null : Icons.image(e.getValue(), 20));
            replan();
        });

        amount.setValue(10d);
        // min 0 (not 0.01): the +/- buttons step from min, with 0.01 they went 10 -> 10.01; 0 is caught in replan
        amount.setMin(0);
        amount.setMax(SaveLimits.MAX_AMOUNT);
        amount.setStepButtonsVisible(true);
        amount.setSuffixComponent(new Span("/min"));
        amount.setWidth("160px");
        amount.addValueChangeListener(e -> replan());

        Div make = new Div(target, amount);
        make.addClassName("pl-auto-make");

        // ---- alternate recipes ----
        alternates = new Seg<>("Alternate recipes", List.of(AltRecipes.NONE, AltRecipes.SELECTED, AltRecipes.ALL),
                mode -> switch (mode) {
                    case NONE -> "Off";
                    case SELECTED -> "My unlocked";
                    case ALL -> "All";
                }, settings.getAltRecipes(), mode -> {
                    settings.setAltRecipes(mode);
                    if (mode == AltRecipes.SELECTED && settings.getSelectedAltRecipes().isEmpty()) {
                        pickAlternates();
                    }
                    replan();
                });
        editPicked.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        editPicked.setIcon(VaadinIcon.LIST_SELECT.create());
        editPicked.addClickListener(e -> pickAlternates());
        alternates.row.add(editPicked);
        altHint.addClassName("pl-auto-hint");
        Div altBox = new Div(alternates.row, altHint);
        altBox.addClassName("pl-auto-alt");

        // ---- more options (folded) ----
        miner = new Seg<>("Miner", List.of(Machines.MINER_MK1, Machines.MINER_MK2, Machines.MINER_MK3),
                m -> m.getMachine().getName().replace("Miner ", ""), Machines.MINER_MK1, m -> replan());
        quality = new Seg<>("Nodes", List.of(ResourceQuality.values()), Format::quality, ResourceQuality.NORMAL,
                q -> replan());
        exactClock = new Seg<>("Machines", List.of(true, false),
                exact -> exact ? "Adjust clock speed" : "Whole machines at 100 %", true, e -> replan());
        exactClock.row.setTitle("Adjust clock speed: some machines run slower, nothing extra is made. "
                + "Whole machines: easier to build, a bit more is made.");
        useExisting.setValue(true);
        useExisting.addValueChangeListener(e -> replan());
        useExisting.setVisible(!factory.getMachines().isEmpty());
        Div moreFields = new Div(miner.row, quality.row, exactClock.row, useExisting);
        moreFields.addClassName("pl-auto-more");
        more.add(moreFields);
        more.addClassName("pl-auto-section");

        list.addClassName("pl-auto-list");
        totals.addClassName("pl-auto-totals");
        add(make, altBox, more, list, totals);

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

    private void pickAlternates() {
        AlternatesPicker.open(settings.getSelectedAltRecipes(), picked -> {
            settings.setSelectedAltRecipes(picked);
            savePicked.accept(picked);
            replan();
        });
    }

    // ---------- Planning ----------

    private void replan() {
        // a recipe picked for a step that is no longer allowed (alternates turned off) goes back to the default
        sources.values().removeIf(s -> s.recipe() != null && !settings.isAllowed(s.recipe()));
        updateOptionTexts();
        list.removeAll();
        totals.removeAll();
        Resource item = target.getValue();
        Double perMinute = amount.getValue();
        if (item == null || perMinute == null || perMinute <= 0 || perMinute > SaveLimits.MAX_AMOUNT) {
            plan = null;
            Span empty = new Span(item == null
                    ? "Pick what you want to make. PioneerLab plans everything it needs, from the ore to the item, "
                    + "and builds it into the factory."
                    : "Enter how much you want per minute.");
            empty.addClassName("pl-auto-empty");
            list.add(empty);
            build.setText("Build");
            build.setEnabled(false);
            return;
        }
        Map<Resource, Float> existing = useExisting.isVisible() && useExisting.getValue()
                ? PlanBuilder.existingSupply(factory, settings) : Map.of();
        plan = ProductionPlanner.plan(new ProductionPlanner.Request(item, perMinute.floatValue(), settings, sources,
                asInput, miner.value, quality.value, exactClock.value, existing));

        // like in the factory: brought in + ore on top, the item at the bottom
        List<Step> steps = plan.steps().stream()
                .sorted(Comparator.comparing((Step s) -> !s.isInput()).thenComparingInt(Step::depth))
                .toList();
        Span head = new Span("Build plan");
        head.addClassName("pl-auto-list-title");
        Span sub = new Span("from the ore at the top to " + item.getDisplayName() + " at the bottom");
        sub.addClassName("pl-auto-muted");
        Div title = new Div(head, sub);
        title.addClassName("pl-auto-list-head");
        list.add(title);
        steps.forEach(s -> list.add(row(s)));
        updateTotals();
    }

    private void updateOptionTexts() {
        boolean picked = settings.getAltRecipes() == AltRecipes.SELECTED;
        editPicked.setVisible(picked);
        editPicked.setText("Edit list (" + settings.getSelectedAltRecipes().size() + ")");
        altHint.setText(switch (settings.getAltRecipes()) {
            case NONE -> "Only the normal recipes. Good if you have not found any hard drives yet.";
            case SELECTED -> "The alternates you unlocked with hard drives. Pick one per step in the list below.";
            case ALL -> "Every alternate can be picked per step in the list below.";
        });
        more.setSummaryText("More options: " + miner.value.getMachine().getName() + ", "
                + Format.quality(quality.value).toLowerCase(java.util.Locale.ROOT) + " nodes, "
                + (exactClock.value ? "adjust clock speed" : "whole machines at 100 %"));
    }

    // ---------- One step ----------

    private Component row(Step step) {
        boolean isTarget = step.item() == plan.request().target();
        boolean canBuild = step.options() != null && !step.options().isEmpty();

        // item + amount
        Span name = new Span(step.item().getDisplayName());
        name.addClassName("pl-auto-row-name");
        Span perMinute = new Span(Format.perMinute(step.item(), step.amountPerMinute())
                + (step.fromExisting() > 0.001f ? " · " + Format.number(step.fromExisting()) + " from existing" : ""));
        perMinute.addClassName("pl-auto-muted");
        Div text = new Div(name, perMinute);
        text.addClassName("pl-auto-row-text");
        Div item = new Div(Icons.image(step.item(), 28), text);
        item.addClassName("pl-auto-row-item");

        // machines
        Component machines;
        if (step.isInput()) {
            machines = muted(canBuild ? "comes from outside" : "comes from outside (can not be made)");
        } else if (step.quantity() == 0) {
            machines = muted("from existing machines");
        } else {
            Span count = new Span(step.quantity() + "×");
            count.addClassName("pl-auto-count");
            Span machine = new Span(step.source().machine().getMachine().getName());
            Div box = new Div(count, machine);
            if (Math.abs(step.clockSpeed() - 1f) > 0.000001f) {
                Span clock = new Span("@ " + percent(step.clockSpeed()));
                clock.addClassName("pl-auto-clock");
                clock.setTitle("Clock speed of each machine");
                box.add(clock);
            }
            machines = box;
        }
        ((Component) machines).getElement().getClassList().add("pl-auto-row-machines");

        // recipe: a choice only when there is one
        Component recipe;
        if (step.isInput() || step.options().size() < 2) {
            recipe = new Span();
        } else {
            recipe = sourceField(step);
        }
        recipe.getElement().getClassList().add("pl-auto-row-recipe");

        // bring in / make here
        Component toggle;
        if (isTarget || !canBuild) {
            toggle = new Span();
        } else {
            Button b = new Button(step.isInput() ? "Make here" : "Bring in");
            b.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
            b.setTooltipText(step.isInput()
                    ? "Build the machines for " + step.item().getDisplayName() + " in this factory"
                    : "Do not build it here: " + step.item().getDisplayName()
                    + " comes into the factory from outside (e.g. from another factory). Nothing above it is built.");
            b.addClickListener(e -> {
                if (step.isInput()) {
                    asInput.remove(step.item());
                } else {
                    asInput.add(step.item());
                }
                replan();
            });
            toggle = b;
        }
        toggle.getElement().getClassList().add("pl-auto-row-toggle");

        Div row = new Div(item, machines, recipe, toggle);
        row.addClassName("pl-auto-row");
        if (step.isInput()) {
            row.addClassName("pl-auto-row-input");
        }
        if (isTarget) {
            row.addClassName("pl-auto-row-target");
        }
        return row;
    }

    private static Span muted(String text) {
        Span span = new Span(text);
        span.addClassName("pl-auto-muted");
        return span;
    }

    private Component sourceField(Step step) {
        List<Source> options = step.options();
        ComboBox<Source> field = new ComboBox<>();
        field.setItems(options);
        field.setItemLabelGenerator(this::label);
        field.setRenderer(new ComponentRenderer<>(this::sourceItem));
        field.getStyle().set("--vaadin-combo-box-overlay-width", "460px");
        field.setWidthFull();
        field.setTooltipText("Recipe");
        // the plan uses the chosen miner tier, the list has one entry for "extractor"
        field.setValue(step.source().isExtractor()
                ? options.stream().filter(Source::isExtractor).findFirst().orElse(step.source())
                : step.source());
        long alternatesCount = options.stream().filter(s -> s.recipe() != null && s.recipe().getRecipe().isAltRecipe()).count();
        if (alternatesCount > 0) {
            field.setHelperText(alternatesCount == 1 ? "1 alternate" : alternatesCount + " alternates");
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
        return source.isExtractor() ? "Mine it (" + extractorName(source) + ")" : source.name();
    }

    private String extractorName(Source source) {
        Machines machine = source.machine().name().startsWith("MINER") ? miner.value : source.machine();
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

    // ---------- Totals ----------

    private void updateTotals() {
        // power of the new machines: built into a scratch factory
        Factory scratch = new Factory("plan", 0, 0);
        PlanBuilder.build(scratch, plan);
        int buildings = scratch.getMachines().stream().mapToInt(m -> m.getQuantity()).sum();
        float power = scratch.getPowerConsumption(settings);
        totals.add(part(VaadinIcon.COGS, buildings + (buildings == 1 ? " building" : " buildings")),
                part(VaadinIcon.BOLT, Format.power(Math.abs(power)) + " power"));
        if (!plan.inputs().isEmpty()) {
            totals.add(amounts("Brought in", plan.inputs()));
        }
        if (!plan.leftovers().isEmpty()) {
            totals.add(amounts("Left over", plan.leftovers()));
        }
        build.setText(buildings == 0 ? "Build" : "Build " + buildings + (buildings == 1 ? " building" : " buildings"));
        build.setEnabled(plan.steps().stream().anyMatch(s -> s.quantity() > 0));
    }

    private static Component part(VaadinIcon icon, String text) {
        Span span = new Span(icon.create(), new Span(text));
        span.addClassName("pl-auto-part");
        return span;
    }

    private static Component amounts(String label, Map<Resource, Float> amounts) {
        Span name = new Span(label);
        name.addClassName("pl-auto-muted");
        Div box = new Div(name);
        box.addClassName("pl-auto-part");
        new LinkedHashMap<>(amounts).forEach((r, v) -> {
            Span chip = new Span(Icons.image(r, 18), new Span(Format.perMinute(r, v)));
            chip.addClassName("pl-auto-chip");
            chip.setTitle(r.getDisplayName());
            box.add(chip);
        });
        return box;
    }

    // 4 decimals like the game, without trailing zeros
    private static String percent(float clock) {
        return BigDecimal.valueOf(Math.round(clock * 1_000_000d) / 10_000d).stripTrailingZeros().toPlainString() + " %";
    }

    // ---------- Button group ----------

    /** A label + buttons side by side, the chosen one in orange (like the settings menu). */
    private static final class Seg<T> {
        final Div row = new Div();
        T value;

        Seg(String label, List<T> values, Function<T, String> text, T initial, Consumer<T> onChange) {
            value = initial;
            Span name = new Span(label);
            name.addClassName("pl-auto-seg-label");
            Div group = new Div();
            group.addClassName("pl-seg-group");
            Map<T, Button> buttons = new LinkedHashMap<>();
            Runnable mark = () -> buttons.forEach((v, b) -> b.getElement().getClassList().set("pl-seg-active", v.equals(value)));
            for (T v : values) {
                Button b = new Button(text.apply(v));
                b.addClassName("pl-seg");
                b.addThemeVariants(ButtonVariant.LUMO_SMALL);
                b.addClickListener(e -> {
                    if (!v.equals(value)) {
                        value = v;
                        mark.run();
                        onChange.accept(v);
                    }
                });
                buttons.put(v, b);
                group.add(b);
            }
            mark.run();
            row.add(name, group);
            row.addClassName("pl-auto-seg");
        }
    }

}
