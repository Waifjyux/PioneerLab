package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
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
import de.waifjyux.satisfactorycalculator.backend.recipe.GeneratorFuel;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings.AltRecipes;
import de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits;

import java.math.BigDecimal;
import java.util.ArrayList;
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
import java.util.stream.Collectors;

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

    private Seg<Boolean> powerMode;        // set in the constructor after the amount field (its listener reads it)
    private final ComboBox<Resource> target = new ComboBox<>("Make");
    private final ComboBox<Source> fuel = new ComboBox<>("Burn");
    private final NumberField amount = new NumberField("Per minute");
    // the amount field is shared, each mode keeps its own value
    private double itemAmount = 10;
    private double megawatts = 300;
    private final Seg<AltRecipes> alternates;
    private final Button editPicked = new Button();
    private final Span altHint = new Span();
    private final Seg<Machines> miner;
    private final Seg<ResourceQuality> quality;
    private final Seg<Boolean> exactClock;
    // logistics mode: highest belt / pipe the player has (stored in the factory when it is built)
    private final de.waifjyux.satisfactorycalculator.backend.resource.Transport[] maxBelt = {
            de.waifjyux.satisfactorycalculator.backend.resource.Transport.BELT_MK6};
    private final de.waifjyux.satisfactorycalculator.backend.resource.Transport[] maxPipe = {
            de.waifjyux.satisfactorycalculator.backend.resource.Transport.PIPE_MK2};
    private final java.util.function.BiConsumer<de.waifjyux.satisfactorycalculator.backend.resource.Transport, de.waifjyux.satisfactorycalculator.backend.resource.Transport> saveTiers;
    private final Checkbox useExisting = new Checkbox("Use what machines already in the factory make");
    // "Planned for your game": summary chips, a click opens the option cards (user 2026-12-03: the options looked
    // confusing, a first-time pioneer has to understand them at first sight)
    private final Div chips = new Div();
    private final Div cards = new Div();
    private final Button change = new Button("Change");
    private final Span minerHint = hint();
    private final Span qualityHint = hint();
    private final Span clockHint = hint();
    private final Div list = new Div();
    private final Div totals = new Div();
    private final Button build = new Button("Build", VaadinIcon.HAMMER.create());

    private final Map<Resource, Source> sources = new EnumMap<>(Resource.class);
    private final Set<Resource> asInput = EnumSet.noneOf(Resource.class);
    // what happens with a left over item: missing = it goes out of the factory
    private final Map<Resource, Source> process = new EnumMap<>(Resource.class);
    private final Set<Resource> sink = EnumSet.noneOf(Resource.class);
    private final Set<Resource> reuse = EnumSet.noneOf(Resource.class);
    // left overs the user picked something for (else a reusable one is used in the factory by default)
    private final Set<Resource> decided = EnumSet.noneOf(Resource.class);
    private Plan plan;

    /**
     * Choice for a left over item: send it out (nothing set), use it in the chain itself, AWESOME Sink or a recipe /
     * generator that uses it up.
     */
    private record Use(Kind kind, Source source) {
        enum Kind { OUT, REUSE, SINK, PROCESS }

        static final Use OUT = new Use(Kind.OUT, null);
        static final Use REUSE = new Use(Kind.REUSE, null);
        static final Use SINK = new Use(Kind.SINK, null);
    }

    AutoSetupDialog(Factory factory, GameSettings worldSettings, Consumer<Set<String>> savePicked,
                    java.util.function.BiConsumer<de.waifjyux.satisfactorycalculator.backend.resource.Transport, de.waifjyux.satisfactorycalculator.backend.resource.Transport> saveTiers, Consumer<Plan> onBuild) {
        this.factory = factory;
        this.saveTiers = saveTiers;
        maxBelt[0] = worldSettings.beltLimit();
        maxPipe[0] = worldSettings.pipeLimit();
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
            process.clear();
            sink.clear();
            reuse.clear();
            decided.clear();
            target.setPrefixComponent(e.getValue() == null ? null : Icons.image(e.getValue(), 20));
            replan();
        });

        // ---- or power: generators + fuel ----
        fuel.setItems(ProductionPlanner.powerOptions());
        fuel.setItemLabelGenerator(AutoSetupDialog::fuelLabel);
        fuel.setRenderer(new ComponentRenderer<>(s -> {
            Span name = new Span(fuelLabel(s));
            Span machine = new Span(s.machine().getMachine().getName() + " · "
                    + Format.power(s.machine().as(de.waifjyux.satisfactorycalculator.backend.machine.MachinePowerConsumption.class)
                    .getPowerConsumption()) + " each");
            machine.addClassName("pl-auto-muted");
            Span item = new Span(Icons.image(fuelItem(s), 20), new Div(name, machine));
            item.addClassName("pl-resource-item");
            return item;
        }));
        fuel.getStyle().set("--vaadin-combo-box-overlay-width", "360px");
        fuel.setWidth("320px");
        fuel.setMaxWidth("100%");
        fuel.setValue(ProductionPlanner.powerOptions().getFirst());   // Coal in Coal-Powered Generators
        fuel.setPrefixComponent(Icons.image(fuelItem(fuel.getValue()), 20));
        fuel.setTooltipText("What the generators burn");
        fuel.addValueChangeListener(e -> {
            if (e.getValue() == null) {
                return;
            }
            sources.clear();
            asInput.clear();
            process.clear();
            sink.clear();
            reuse.clear();
            decided.clear();
            fuel.setPrefixComponent(Icons.image(fuelItem(e.getValue()), 20));
            replan();
        });
        fuel.setVisible(false);

        amount.setValue(itemAmount);
        // min 0 (not 0.01): the +/- buttons step from min, with 0.01 they went 10 -> 10.01; 0 is caught in replan
        amount.setMin(0);
        amount.setMax(SaveLimits.MAX_AMOUNT);
        amount.setStepButtonsVisible(true);
        amount.setSuffixComponent(new Span("/min"));
        amount.setWidth("160px");
        amount.addValueChangeListener(e -> {
            if (e.getValue() != null) {
                if (powerMode.value) {
                    megawatts = e.getValue();
                } else {
                    itemAmount = e.getValue();
                }
            }
            replan();
        });

        powerMode = new Seg<>("I need", List.of(false, true), power -> power ? "Power" : "Items", false, power -> {
            target.setVisible(!power);
            fuel.setVisible(power);
            amount.setLabel(power ? "Power" : "Per minute");
            amount.setSuffixComponent(new Span(power ? "MW" : "/min"));
            sources.clear();
            asInput.clear();
            process.clear();
            sink.clear();
            reuse.clear();
            decided.clear();
            amount.setValue(power ? megawatts : itemAmount);       // replans
            replan();
        });
        powerMode.row.setTitle("Items: a chain that makes an item. Power: generators and everything that makes their fuel.");

        Div make = new Div(target, fuel, amount);
        make.addClassName("pl-auto-make");

        // ---- planned for your game: what the player has (summary chips + option cards) ----
        alternates = new Seg<>("", List.of(AltRecipes.NONE, AltRecipes.SELECTED, AltRecipes.ALL),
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
        altHint.addClassName("pl-auto-card-hint");
        miner = new Seg<>("", List.of(Machines.MINER_MK1, Machines.MINER_MK2, Machines.MINER_MK3),
                m -> m.getMachine().getName().replace("Miner ", ""), settings.minerTier(), m -> replan());
        quality = new Seg<>("", List.of(ResourceQuality.values()), Format::quality, ResourceQuality.NORMAL,
                q -> replan());
        exactClock = new Seg<>("", List.of(true, false),
                exact -> exact ? "Exact" : "Round up", true, e -> replan());
        useExisting.setValue(true);
        useExisting.addValueChangeListener(e -> replan());
        cards.add(card("Miners", "Which miner can you build?", miner.row, minerHint),
                card("Ore nodes", "How pure are the nodes you mine?", quality.row, qualityHint),
                card("Machines", "Exact numbers or round up?", exactClock.row, clockHint),
                card("Alternate recipes", "Have you unlocked alternates with hard drives?", alternates.row, altHint));
        if (factory.isLogisticsMode()) {
            TierPicker belts = new TierPicker("Belts", false, maxBelt[0], t -> {
                maxBelt[0] = t;
                saveTiers.accept(maxBelt[0], maxPipe[0]);
                updateOptionTexts();
            });
            TierPicker pipes = new TierPicker("Pipes", true, maxPipe[0], t -> {
                maxPipe[0] = t;
                saveTiers.accept(maxBelt[0], maxPipe[0]);
                updateOptionTexts();
            });
            Span tiersHint = hint();
            tiersHint.setText("Lines that need a faster belt are split into several. Saved for your whole world.");
            Div tiers = new Div(belts, pipes);
            tiers.addClassName("pl-auto-tiers");
            Div card = card("Belts and pipes", "What is the fastest you can build?", tiers, tiersHint);
            card.addClassName("pl-auto-card-wide");
            cards.add(card);
        }
        if (!factory.getMachines().isEmpty()) {
            Span existingHint = hint();
            existingHint.setText("Machines that are already here and have something left feed the new ones first.");
            cards.add(card("This factory", "Use what is already built?", useExisting, existingHint));
        }
        cards.addClassName("pl-auto-cards");
        cards.setVisible(false);
        chips.addClassName("pl-auto-chips");
        change.setIcon(VaadinIcon.SLIDERS.create());
        change.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_SMALL);
        change.addClassName("pl-auto-change");
        change.addClickListener(e -> toggleCards());
        Span setupTitle = new Span("Planned for your game");
        setupTitle.addClassName("pl-auto-setup-title");
        Div setupHead = new Div(setupTitle, chips, change);
        setupHead.addClassName("pl-auto-setup-head");
        Div setupBox = new Div(setupHead, cards);
        setupBox.addClassName("pl-auto-setup-box");

        list.addClassName("pl-auto-list");
        totals.addClassName("pl-auto-totals");
        Div kind = new Div(powerMode.row);
        kind.addClassName("pl-auto-kind");
        add(kind, make, setupBox, list, totals);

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

    de.waifjyux.satisfactorycalculator.backend.resource.Transport maxBelt() {
        return maxBelt[0];
    }

    de.waifjyux.satisfactorycalculator.backend.resource.Transport maxPipe() {
        return maxPipe[0];
    }

    private static String fuelLabel(Source source) {
        return source.recipe().getRecipe().name();
    }

    private static Resource fuelItem(Source source) {
        return source.recipe().getRecipe().inputs().getFirst().resource();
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
        process.values().removeIf(s -> !settings.isAllowed(s.recipe()));
        updateOptionTexts();
        list.removeAll();
        totals.removeAll();
        boolean power = powerMode.value;
        Resource item = power ? null : target.getValue();
        Source burn = power ? fuel.getValue() : null;
        Double perMinute = amount.getValue();
        if ((power ? burn == null : item == null) || perMinute == null || perMinute <= 0
                || perMinute > SaveLimits.MAX_AMOUNT) {
            plan = null;
            Span empty = new Span(power
                    ? burn == null ? "Pick what the generators burn. PioneerLab plans the generators and everything "
                    + "that makes their fuel and water." : "Enter how many megawatts you need."
                    : item == null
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
        // default for left overs (user 2026-11-30): use them in this factory when possible; every round can make
        // other left overs reusable, so a few rounds
        for (int round = 0; round < 4; round++) {
            plan = ProductionPlanner.plan(new ProductionPlanner.Request(item, power ? 0 : perMinute.floatValue(), settings,
                    sources, asInput, miner.value, quality.value, exactClock.value, existing, process, sink, reuse,
                    power ? new ProductionPlanner.Power(burn, perMinute.floatValue()) : null));
            Set<Resource> more = EnumSet.noneOf(Resource.class);
            plan.reusable().stream().filter(r -> !decided.contains(r) && !reuse.contains(r)
                    && !process.containsKey(r) && !sink.contains(r)).forEach(more::add);
            if (more.isEmpty()) {
                break;
            }
            reuse.addAll(more);
        }

        // like in the factory: brought in + ore on top, the item at the bottom
        List<Step> steps = plan.steps().stream()
                .sorted(Comparator.comparing((Step s) -> !s.isInput()).thenComparingInt(Step::depth))
                .toList();
        Span head = new Span("Build plan");
        head.addClassName("pl-auto-list-title");
        Span sub = new Span("from the ore at the top to " + (power ? "the generators" : item.getDisplayName())
                + " at the bottom");
        sub.addClassName("pl-auto-muted");
        Div title = new Div(head, sub);
        title.addClassName("pl-auto-list-head");
        list.add(title);
        steps.forEach(s -> list.add(row(s)));
        if (plan.generators() != null) {
            list.add(generatorRow(plan.generators()));
        }
        if (!plan.offered().isEmpty()) {
            Span leftHead = new Span("Left over");
            leftHead.addClassName("pl-auto-list-title");
            Span leftSub = new Span("choose what happens with it");
            leftSub.addClassName("pl-auto-muted");
            Div leftTitle = new Div(leftHead, leftSub);
            leftTitle.addClassName("pl-auto-list-head");
            leftTitle.addClassName("pl-auto-left-head");
            list.add(leftTitle);
            plan.offered().forEach((r, v) -> list.add(leftoverRow(r, v)));
        }
        updateTotals();
    }

    private void updateOptionTexts() {
        boolean picked = settings.getAltRecipes() == AltRecipes.SELECTED;
        editPicked.setVisible(picked);
        editPicked.setText("Edit list (" + settings.getSelectedAltRecipes().size() + ")");
        altHint.setText(switch (settings.getAltRecipes()) {
            case NONE -> "Only the normal recipes. Right if you have not found any hard drives yet.";
            case SELECTED -> "Only the alternates you unlocked. Pick one per step in the build plan below.";
            case ALL -> "Every alternate can be picked per step in the build plan below.";
        });
        minerHint.setText(switch (miner.value) {
            case MINER_MK2 -> "Mines twice as fast as the Mk.1.";
            case MINER_MK3 -> "Mines four times as fast as the Mk.1.";
            default -> "The first miner of the game.";
        });
        qualityHint.setText(switch (quality.value) {
            case IMPURE -> "Half as much ore as a normal node.";
            case PURE -> "Twice as much ore as a normal node.";
            default -> "Most nodes are normal. Look at a node in the game to see it.";
        });
        clockHint.setText(exactClock.value
                ? "Nothing is wasted: some machines run a bit slower (clock speed)."
                : "Easiest to build: every machine at 100 %, a bit more is made.");
        chips.removeAll();
        chips.add(chip("Miner", miner.value.getMachine().getName().replace("Miner ", "")),
                chip("Nodes", Format.quality(quality.value)),
                chip("Machines", exactClock.value ? "Exact" : "Round up"),
                chip("Alternates", switch (settings.getAltRecipes()) {
                    case NONE -> "Off";
                    case SELECTED -> settings.getSelectedAltRecipes().size() + " unlocked";
                    case ALL -> "All";
                }));
        if (factory.isLogisticsMode()) {
            chips.add(chip("Belts", "up to " + maxBelt[0].getShortName()), chip("Pipes", "up to " + maxPipe[0].getShortName()));
        }
    }

    // a summary chip "Miner  Mk.1", a click opens the options
    private Component chip(String label, String value) {
        Span name = new Span(label);
        name.addClassName("pl-auto-chip-label");
        Span text = new Span(value);
        text.addClassName("pl-auto-chip-value");
        Span chip = new Span(name, text);
        chip.addClassName("pl-auto-setting");
        chip.addClickListener(e -> {
            if (!cards.isVisible()) {
                toggleCards();
            }
        });
        return chip;
    }

    private void toggleCards() {
        cards.setVisible(!cards.isVisible());
        change.setText(cards.isVisible() ? "Done" : "Change");
        change.setIcon(cards.isVisible() ? VaadinIcon.CHECK.create() : VaadinIcon.SLIDERS.create());
    }

    // one option: title, a plain question, the choice and what the chosen one means
    private static Div card(String title, String question, Component choice, Span meaning) {
        Span name = new Span(title);
        name.addClassName("pl-auto-card-title");
        Span ask = new Span(question);
        ask.addClassName("pl-auto-card-question");
        Div card = new Div(name, ask, choice, meaning);
        card.addClassName("pl-auto-card");
        return card;
    }

    private static Span hint() {
        Span span = new Span();
        span.addClassName("pl-auto-card-hint");
        return span;
    }

    // ---------- One step ----------

    private Component row(Step step) {
        boolean isTarget = step.item() == plan.request().target();
        boolean canBuild = step.options() != null && !step.options().isEmpty();

        // item + amount
        Span name = new Span(step.item().getDisplayName());
        name.addClassName("pl-auto-row-name");
        Span perMinute = new Span(Format.perMinute(step.item(), step.amountPerMinute())
                + (step.fromExisting() > 0.001f ? " · " + Format.number(step.fromExisting()) + " from existing" : "")
                + (step.fromLeftover() > 0.001f ? " · " + Format.number(step.fromLeftover()) + " from left overs" : ""));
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

    // the generators of a power target: last row, like the target item
    private Component generatorRow(ProductionPlanner.Processing generators) {
        Span name = new Span("Power");
        name.addClassName("pl-auto-row-name");
        Span made = new Span(Format.power(generators.quantity() * generators.clockSpeed()
                * plan.request().power().perGenerator()) + " · burns " + Format.perMinute(generators.uses(),
                generators.inputs().get(generators.uses())) + " " + generators.uses().getDisplayName());
        made.addClassName("pl-auto-muted");
        Div text = new Div(name, made);
        text.addClassName("pl-auto-row-text");
        Div item = new Div(Icons.image(generators.uses(), 28), text);
        item.addClassName("pl-auto-row-item");

        Span count = new Span(generators.quantity() + "\u00d7");
        count.addClassName("pl-auto-count");
        Div machines = new Div(count, new Span(generators.source().machine().getMachine().getName()));
        if (Math.abs(generators.clockSpeed() - 1f) > 0.000001f) {
            Span clock = new Span("@ " + percent(generators.clockSpeed()));
            clock.addClassName("pl-auto-clock");
            clock.setTitle("Clock speed of each generator");
            machines.add(clock);
        }
        machines.addClassName("pl-auto-row-machines");
        Span recipe = new Span();
        recipe.addClassName("pl-auto-row-recipe");
        Span toggle = new Span();
        toggle.addClassName("pl-auto-row-toggle");
        Div row = new Div(item, machines, recipe, toggle);
        row.addClassName("pl-auto-row");
        row.addClassName("pl-auto-row-target");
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

    // ---------- Left overs ----------

    private Component leftoverRow(Resource resource, float amount) {
        Span name = new Span(resource.getDisplayName());
        name.addClassName("pl-auto-row-name");
        Span perMinute = new Span(Format.perMinute(resource, amount));
        perMinute.addClassName("pl-auto-muted");
        Div text = new Div(name, perMinute);
        text.addClassName("pl-auto-row-text");
        Div item = new Div(Icons.image(resource, 28), text);
        item.addClassName("pl-auto-row-item");

        // the machines that use it up + what they make
        Component machines;
        ProductionPlanner.Processing used = plan.processing().stream().filter(p -> p.uses() == resource).findFirst()
                .orElse(null);
        if (used != null) {
            Span count = new Span(used.quantity() + "\u00d7");
            count.addClassName("pl-auto-count");
            Div box = new Div(count, new Span(used.source().machine().getMachine().getName()));
            if (Math.abs(used.clockSpeed() - 1f) > 0.000001f) {
                Span clock = new Span("@ " + percent(used.clockSpeed()));
                clock.addClassName("pl-auto-clock");
                clock.setTitle("Clock speed of each machine: they use exactly what is left");
                box.add(clock);
            }
            String makes = used.outputs().entrySet().stream()
                    .map(e -> Format.perMinute(e.getKey(), e.getValue()) + " " + e.getKey().getDisplayName())
                    .collect(Collectors.joining(", "));
            Span result = new Span(makes.isEmpty() ? "makes power" : "makes " + makes);
            result.addClassName("pl-auto-muted");
            result.addClassName("pl-auto-left-makes");
            machines = new Div(box, result);
        } else if (plan.reused().containsKey(resource)) {
            float rest = plan.leftovers().getOrDefault(resource, 0f);
            machines = muted(Format.perMinute(resource, plan.reused().get(resource)) + " used in this factory"
                    + (rest > 0.001f ? ", " + Format.perMinute(resource, rest) + " not needed, goes out" : ""));
        } else if (reuse.contains(resource)) {
            machines = muted("can not be used here, goes out of the factory");
        } else if (plan.sunk().containsKey(resource)) {
            machines = muted("into the AWESOME Sink");
        } else if (process.containsKey(resource)) {
            machines = muted("too little to run a machine, goes out of the factory");
        } else {
            machines = muted("goes out of the factory");
        }
        machines.getElement().getClassList().add("pl-auto-row-machines");

        Component choice = useField(resource);
        choice.getElement().getClassList().add("pl-auto-row-recipe");
        Span empty = new Span();
        empty.addClassName("pl-auto-row-toggle");

        Div row = new Div(item, machines, choice, empty);
        row.addClassName("pl-auto-row");
        row.addClassName("pl-auto-row-left");
        return row;
    }

    private Component useField(Resource resource) {
        List<Use> options = new ArrayList<>();
        if (plan.reusable().contains(resource)) {
            options.add(Use.REUSE);
        }
        options.add(Use.OUT);
        if (!resource.isFluid()) {
            options.add(Use.SINK);
        }
        ProductionPlanner.processOptions(resource, settings).forEach(s -> options.add(new Use(Use.Kind.PROCESS, s)));
        ComboBox<Use> field = new ComboBox<>();
        field.setItems(options);
        field.setItemLabelGenerator(this::useLabel);
        field.setRenderer(new ComponentRenderer<>(this::useItem));
        field.getStyle().set("--vaadin-combo-box-overlay-width", "460px");
        field.setWidthFull();
        field.setTooltipText("What happens with the " + resource.getDisplayName());
        Source chosen = process.get(resource);
        field.setValue(chosen != null
                ? options.stream().filter(u -> chosen.equals(u.source())).findFirst().orElse(Use.OUT)
                : reuse.contains(resource) && options.contains(Use.REUSE) ? Use.REUSE
                : sink.contains(resource) && options.contains(Use.SINK) ? Use.SINK : Use.OUT);
        long uses = options.stream().filter(u -> u.source() != null).count();
        if (uses > 0) {
            field.setHelperText(uses == 1 ? "1 recipe can use it" : uses + " recipes can use it");
        }
        field.addValueChangeListener(e -> {
            if (!e.isFromClient() || e.getValue() == null) {
                return;
            }
            process.remove(resource);
            sink.remove(resource);
            reuse.remove(resource);
            decided.add(resource);
            switch (e.getValue().kind()) {
                case REUSE -> reuse.add(resource);
                case SINK -> sink.add(resource);
                case PROCESS -> process.put(resource, e.getValue().source());
                case OUT -> {
                }
            }
            replan();
        });
        return field;
    }

    private String useLabel(Use use) {
        switch (use.kind()) {
            case OUT -> {
                return "Send it out of the factory";
            }
            case REUSE -> {
                return "Use it in this factory";
            }
            case SINK -> {
                return "AWESOME Sink";
            }
            case PROCESS -> {
            }
        }
        String machine = use.source().machine().getMachine().getName();
        return use.source().recipe() instanceof GeneratorFuel
                ? "Burn it in a " + machine : use.source().name() + " (" + machine + ")";
    }

    private Component useItem(Use use) {
        if (use.source() == null || use.source().recipe() instanceof GeneratorFuel) {
            Span name = new Span(useLabel(use));
            name.addClassName("pl-recipe-name");
            Span hint = new Span(switch (use.kind()) {
                case OUT -> "Output port: bring it to another factory or decide later";
                case REUSE -> "The chain needs it too: less of it is made or brought in";
                case SINK -> "Destroys it and gives FICSIT coupons";
                case PROCESS -> "Makes power";
            });
            hint.addClassName("pl-auto-muted");
            return new Div(name, hint);
        }
        return sourceItem(use.source());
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
        float made = scratch.getPowerProduction(settings);
        if (made > 0.001f) {
            totals.add(part(VaadinIcon.BOLT, Format.power(made) + " made"));
        }
        if (plan.generators() != null) {
            // the miners / extractors / refineries of the fuel use some of it: what is left for the other factories
            Component net = part(VaadinIcon.PLUG, Format.power(made - Math.abs(power)) + " left for your other factories");
            net.getElement().setAttribute("title", "Made by the generators minus what the machines for the fuel use");
            totals.add(net);
        }
        if (!plan.inputs().isEmpty()) {
            totals.add(amounts("Brought in", plan.inputs()));
        }
        if (!plan.leftovers().isEmpty()) {
            totals.add(amounts("Goes out", plan.leftovers()));
        }
        if (!plan.sunk().isEmpty()) {
            totals.add(amounts("Sunk", plan.sunk()));
        }
        build.setText(buildings == 0 ? "Build" : "Build " + buildings + (buildings == 1 ? " building" : " buildings"));
        build.setEnabled(plan.generators() != null || plan.steps().stream().anyMatch(s -> s.quantity() > 0));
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
            name.setVisible(!label.isEmpty());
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
