package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.contextmenu.ContextMenu;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.NumberField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.data.value.ValueChangeMode;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineQualityPowerProduction;
import de.waifjyux.satisfactorycalculator.backend.machine.MachineResourceExtraction;
import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.recipe.Recipe;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
import de.waifjyux.satisfactorycalculator.backend.resource.ResourceQuality;
import de.waifjyux.satisfactorycalculator.backend.ui.Connection;
import de.waifjyux.satisfactorycalculator.backend.ui.Factory;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryLink;
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;

import java.util.Comparator;
import java.util.List;

/**
 * Bar at the bottom of the screen with the settings of the selected factory, machine or connection.
 * Hidden when nothing is selected. Only rebuilt when the selection changes (keeps the focus in its fields).
 */
class SelectionBar extends Div {

    private final CalculatorState state;
    private final Div transportOverview = new Div();
    private boolean shownEmptyFactory;           // the factory bar shows Auto setup (empty) or Connect to ports
    private boolean shownPorts;                  // ... and Remove ports when there are port belts
    private boolean shownCanConnect;             // ... Connect to ports only when something is still free
    private final java.util.function.IntConsumer autoSetup;
    private final Runnable duplicate;

    SelectionBar(CalculatorState state, java.util.function.IntConsumer autoSetup, Runnable duplicate) {
        this.state = state;
        this.autoSetup = autoSetup;
        this.duplicate = duplicate;
        addClassName("pl-selection");
        transportOverview.addClassName("pl-transport");
        state.addListener(this, change -> {
            // a factory that got its first machine (or lost its last one) switches Auto setup / Connect to ports
            // (or got / lost its port belts: Remove ports)
            boolean factoryChanged = change == CalculatorState.Change.DATA && state.isFactorySelected()
                    && state.getSelectedMachine() == null && state.getSelectedConnection() == null && state.getSelectedLink() == null
                    && (shownEmptyFactory != state.getFactory().getMachines().isEmpty() || shownPorts != state.getFactory().hasPorts()
                        || shownCanConnect != state.getFactory().canConnectPorts(state.getSettings()));
            if (change != CalculatorState.Change.DATA || factoryChanged) {
                rebuild();
            } else {
                updateTransport();
                updateBalanceHint();
            }
        });
        rebuild();
    }

    private void rebuild() {
        removeAll();
        balanceAuto = null;
        if (state.isMultiSelection()) {
            buildMachines(state.getSelectedMachines());
        } else if (state.getSelectedMachine() != null) {
            buildMachine(state.getSelectedMachine());
        } else if (state.getSelectedConnection() != null) {
            buildConnection(state.getSelectedConnection());
        } else if (state.getSelectedLink() != null) {
            buildLink(state.getSelectedLink());
        } else if (state.isFactorySelected()) {
            buildFactory(state.getFactory());
        }
        setVisible(getChildren().findAny().isPresent());
    }

    private static Span title(String text) {
        Span title = new Span(text);
        title.addClassName("pl-selection-title");
        return title;
    }

    private Button deleteButton(Runnable action) {
        Button delete = new Button(VaadinIcon.TRASH.create(), e -> action.run());
        delete.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        delete.setTooltipText("Remove (Delete key)");
        return delete;
    }

    // ---------- Factory ----------

    private void buildFactory(Factory factory) {
        TextField name = new TextField();
        name.setPlaceholder("Factory name");
        name.setMaxLength(de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits.MAX_NAME);
        shownEmptyFactory = factory.getMachines().isEmpty();
        shownPorts = factory.hasPorts();
        shownCanConnect = factory.canConnectPorts(state.getSettings());
        name.setValue(factory.getName() == null ? "" : factory.getName());
        name.setValueChangeMode(ValueChangeMode.LAZY);
        name.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            state.getFactory().setName(e.getValue());
            state.dataChanged();
        });
        name.setWidth("260px");
        add(title("Factory"), name);
        if (factory.getMachines().isEmpty()) {
            // only for an empty factory, it builds a whole chain
            Button auto = new Button("Auto setup", VaadinIcon.MAGIC.create(), e -> autoSetup.accept(state.getSelectedFactoryIndex()));
            auto.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
            auto.setTooltipText("Plan and build a production chain, e.g. 40 Modular Frames per minute");
            add(auto);
        } else {
            // nothing goes to the factory ports by itself, only when asked for; the button is only there when
            // a machine still misses something or has something left (gone again once everything is connected)
            if (shownCanConnect) {
                Button ports = new Button("Connect to ports", VaadinIcon.CONNECT.create(), e -> {
                    int changed = state.getFactory().connectPorts(state.getSettings());
                    if (changed == 0) {
                        Notifications.info("Nothing is missing or left over");
                    } else {
                        Notifications.success(changed + " belt" + (changed > 1 ? "s" : "") + " to the factory ports");
                    }
                    state.dataChanged();
                });
                ports.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
                ports.setTooltipText("Everything machines still miss comes from the input port (top), everything left over "
                        + "goes to the output port (bottom). Only now, later changes are not connected by themselves.");
                add(ports);
            }
            // next to Connect to ports (the opposite action), also when everything is connected already
            if (shownPorts) {
                Button unlink = new Button("Remove ports", VaadinIcon.UNLINK.create(), e -> {
                    int removed = state.getFactory().removePorts();
                    Notifications.success(removed + " port belt" + (removed > 1 ? "s" : "") + " removed");
                    state.dataChanged();
                });
                unlink.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
                unlink.setTooltipText("Removes every belt to / from the factory ports (input and output)");
                add(unlink);
            }
        }
        Div tools = tools();
        if (!factory.getMachines().isEmpty()) {
            tools.add(buildCostButton(() -> {
                Factory live = state.getFactory();
                return new BuildCostDialog(live.getName() == null || live.getName().isBlank() ? "Factory" : live.getName(),
                        live.getMachines());
            }));
        }
        tools.add(deleteButton(() -> deleteFactories(state, List.of(state.getSelectedFactoryIndex()))));
        add(tools);
    }

    static void deleteFactories(CalculatorState state, List<Integer> indices) {
        List<Factory> factories = state.getSave().getFactories();
        Runnable delete = () -> {
            state.clearSelection();
            // removeFactory also removes their links and fixes the indices of the others
            indices.stream().distinct().sorted(Comparator.reverseOrder()).mapToInt(Integer::intValue)
                    .forEach(state.getSave()::removeFactory);
            state.dataChanged();
        };
        boolean hasMachines = indices.stream().anyMatch(i -> !factories.get(i).getMachines().isEmpty());
        if (hasMachines) {
            ConfirmDialogs.confirm("Remove factory?", "The factory and all machines in it are removed.", "Remove", delete);
        } else {
            delete.run();
        }
    }

    // ---------- Machine ----------

    private void buildMachine(FactoryMachine machine) {
        Machines type = machine.getMachine();
        add(title(type.getMachine().getName()));
        if (type.hasRecipes()) {
            add(recipeField(machine));
        }
        if (type.is(MachineResourceExtraction.class)) {
            add(resourceField(machine));
        }
        if (needsQuality(type)) {
            add(qualityField(machine));
        }
        NumberField clock = clockField(machine);
        add(clock);
        if (type.getSomersloopSlots() > 0) {
            add(somersloopField(machine));
        }
        IntegerField quantity = quantityField(machine);
        add(quantity);
        add(balanceButton(machine, quantity, clock));
        Div tools = tools();
        tools.add(duplicateButton(), buildCostButton(() -> new BuildCostDialog(
                live(machine).getQuantity() + "× " + type.getMachine().getName(), List.of(live(machine)))),
                deleteButton(() -> {
                    state.getFactory().removeMachine(machine.getId());
                    state.dataChanged();
                }));
        add(tools);
    }

    // ---------- Several machines ----------

    // "5 machines: 3× Constructor, 2× Smelter" + Duplicate + Delete; moving: drag one of them, all follow
    private void buildMachines(List<FactoryMachine> machines) {
        int buildings = machines.stream().mapToInt(FactoryMachine::getQuantity).sum();
        Span summary = new Span(machines.stream()
                .collect(java.util.stream.Collectors.groupingBy(m -> m.getMachine().getMachine().getName(),
                        java.util.LinkedHashMap::new, java.util.stream.Collectors.counting()))
                .entrySet().stream().map(e -> e.getValue() + "× " + e.getKey())
                .collect(java.util.stream.Collectors.joining(", ")));
        summary.addClassName("pl-selection-summary");
        Span hint = new Span("Drag one to move all");
        hint.addClassName("pl-selection-hint");
        add(title(machines.size() + " machines"), summary);
        if (buildings > machines.size()) {
            Span count = new Span("(" + buildings + " buildings)");
            count.addClassName("pl-selection-hint");
            add(count);
        }
        Div tools = tools();
        tools.add(duplicateButton(), buildCostButton(() -> new BuildCostDialog(
                state.getSelectedMachines().size() + " machines", state.getSelectedMachines())), deleteButton(() -> {
            machines.forEach(m -> state.getFactory().removeMachine(m.getId()));
            state.dataChanged();
        }));
        add(hint, tools);
    }

    // ---------- Tools: small icon buttons at the right end of every bar (duplicate, build cost, ports, delete) ----------
    // the settings of what is selected stay in front, the tools look the same in every bar (less clutter)

    private static Div tools() {
        Div tools = new Div();
        tools.addClassName("pl-bar-tools");
        return tools;
    }

    private static Button tool(VaadinIcon icon, String tooltip, Runnable action) {
        Button button = new Button(icon.create(), e -> action.run());
        button.addThemeVariants(ButtonVariant.LUMO_TERTIARY, ButtonVariant.LUMO_ICON);
        button.setTooltipText(tooltip);
        button.setAriaLabel(tooltip);
        return button;
    }

    // what the machines cost to build, as a dialog (built when clicked, so it shows the current machines)
    private static Button buildCostButton(java.util.function.Supplier<BuildCostDialog> dialog) {
        return tool(VaadinIcon.HAMMER, "Build cost: which parts you need to place these buildings", () -> dialog.get().open());
    }

    private Button duplicateButton() {
        return tool(VaadinIcon.COPY_O, "Duplicate with the belts between them, next to the original (Ctrl+D)", duplicate);
    }

    static boolean needsQuality(Machines type) {
        return (type.is(MachineResourceExtraction.class) && type.as(MachineResourceExtraction.class).needsNodeQuality())
                || type.is(MachineQualityPowerProduction.class);
    }

    private static boolean isFuel(Machines type) {
        return type.getRecipeType().getSimpleName().endsWith("Fuels");
    }

    // only the recipes that fit the connections of the machine (what goes in and out) are offered
    private Component recipeField(FactoryMachine machine) {
        Factory factory = state.getFactory();
        List<MachineRecipe> recipes = new java.util.ArrayList<>(factory.getMatchingRecipes(machine.getId(), state.getSettings()));
        // a chosen alternate recipe stays, even if alternates were turned off afterwards
        if (machine.getRecipe() != null && !recipes.contains(machine.getRecipe())) {
            recipes.addFirst(machine.getRecipe());
        }
        ComboBox<MachineRecipe> recipe = new ComboBox<>();
        recipe.setPlaceholder(isFuel(machine.getMachine()) ? "Pick a fuel…" : "Pick a recipe…");
        recipe.setItems(recipes);
        recipe.setItemLabelGenerator(Format::recipeName);
        recipe.setRenderer(new ComponentRenderer<>(SelectionBar::recipeItem));
        recipe.getStyle().set("--vaadin-combo-box-overlay-width", "420px");
        recipe.setWidth("230px");
        if (recipes.size() < machine.getMachine().getRecipes().size()) {
            recipe.setTooltipText(recipes.size() + " of " + machine.getMachine().getRecipes().size()
                    + " recipes fit the connections");
        }
        recipe.setValue(machine.getRecipe());
        recipe.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            live(machine).setRecipe(e.getValue());
            removedConnectionsNotice(state.getFactory().removeInvalidConnections());
            state.getFactory().fitConnections(machine.getId(), state.getSettings());
            state.dataChanged();
        });
        return recipe;
    }

    // name + "[icon] 30 → [icon] 30" per minute
    static Component recipeItem(MachineRecipe recipe) {
        Div item = new Div();
        item.addClassName("pl-recipe-item");
        Span name = new Span(Format.recipeName(recipe));
        name.addClassName("pl-recipe-name");
        Div flow = new Div();
        flow.addClassName("pl-recipe-flow");
        recipe.getRecipe().inputs().forEach(t -> flow.add(throughput(t)));
        Span arrow = new Span("→");
        arrow.addClassName("pl-recipe-arrow");
        flow.add(arrow);
        recipe.getRecipe().outputs().forEach(t -> flow.add(throughput(t)));
        item.add(name, flow);
        return item;
    }

    private static Component throughput(Recipe.RecipeThroughput t) {
        Span amount = new Span(Format.number(t.amountPerMinute()));
        Span part = new Span(Icons.image(t.resource(), 18), amount);
        part.addClassName("pl-throughput");
        part.setTitle(t.resource().getDisplayName());
        return part;
    }

    private Component resourceField(FactoryMachine machine) {
        Factory factory = state.getFactory();
        ComboBox<Resource> resource = new ComboBox<>();
        resource.setPlaceholder("Pick a resource…");
        resource.setItems(factory.getMatchingResources(machine.getId()));
        resource.setItemLabelGenerator(Resource::getDisplayName);
        resource.setRenderer(new ComponentRenderer<>(r -> {
            Span item = new Span(Icons.image(r, 20), new Span(r.getDisplayName()));
            item.addClassName("pl-resource-item");
            return item;
        }));
        resource.setWidth("200px");
        resource.setValue(machine.getExtractedResource());
        resource.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            live(machine).setExtractedResource(e.getValue());
            removedConnectionsNotice(state.getFactory().removeInvalidConnections());
            state.getFactory().fitConnections(machine.getId(), state.getSettings());
            state.dataChanged();
        });
        return resource;
    }

    private Component qualityField(FactoryMachine machine) {
        Select<ResourceQuality> quality = new Select<>();
        quality.setItems(ResourceQuality.values());
        quality.setItemLabelGenerator(Format::quality);
        quality.setTooltipText(machine.getMachine() == Machines.GEOTHERMAL_GENERATOR ? "Geyser purity" : "Node purity");
        quality.setWidth("120px");
        quality.setValue(machine.getNodeQuality());
        quality.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            live(machine).setNodeQuality(e.getValue());
            state.dataChanged();
        });
        return quality;
    }

    private NumberField clockField(FactoryMachine machine) {
        NumberField clock = new NumberField();
        clock.setSuffixComponent(new Span("%"));
        clock.setMin(FactoryMachine.MIN_CLOCK_SPEED * 100);
        clock.setMax(FactoryMachine.MAX_CLOCK_SPEED * 100);
        clock.setStepButtonsVisible(true);
        clock.setWidth("150px");
        clock.setTooltipText("Clock speed 1 – 250 %");
        clock.setValue(clockPercent(machine));
        clock.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            Double value = e.getValue();
            if (value == null || value < clock.getMin() || value > clock.getMax()) {
                Notifications.error("Clock speed must be between 1 and 250 %");
                clock.setValue(clockPercent(live(machine)));
                return;
            }
            live(machine).setClockSpeed((float) (value / 100));
            state.dataChanged();
        });
        return clock;
    }

    private Component somersloopField(FactoryMachine machine) {
        int slots = machine.getMachine().getSomersloopSlots();
        IntegerField sloops = new IntegerField();
        sloops.setMin(0);
        sloops.setMax(slots);
        sloops.setStepButtonsVisible(true);
        sloops.setPrefixComponent(new Span("Sloops"));
        sloops.setWidth("170px");
        sloops.setTooltipText("Somersloops 0 – " + slots);
        sloops.setValue(machine.getSomersloops());
        sloops.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            Integer value = e.getValue();
            if (value == null || value < 0 || value > slots) {
                Notifications.error("This machine has " + slots + " somersloop slots");
                sloops.setValue(live(machine).getSomersloops());
                return;
            }
            live(machine).setSomersloops(value);
            state.dataChanged();
        });
        return sloops;
    }

    // "Auto" menu: number of machines so everything that comes in is used (or everything that is needed is made),
    // either with the current clock speed or rounded up + clock speed lowered to fit exactly
    private Component balanceButton(FactoryMachine machine, IntegerField quantity, NumberField clock) {
        Button auto = new Button("Auto", VaadinIcon.SCALE.create());
        auto.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        ContextMenu menu = new ContextMenu(auto);
        menu.setOpenOnClick(true);
        balanceItems = List.of(
                menu.addItem("Machines + adjust clock speed", e -> balance(live(machine), quantity, clock, true)).getElement(),
                menu.addItem("Machines (keep clock speed)", e -> balance(live(machine), quantity, clock, false)).getElement());
        balanceAuto = auto;
        balanceMachine = machine;
        updateBalanceHint();
        return auto;
    }

    private Button balanceAuto;
    private List<com.vaadin.flow.dom.Element> balanceItems = List.of();
    private FactoryMachine balanceMachine;

    // Tooltip of "Auto" = what it balances from; the graph highlights those machines while the mouse is on the button
    // or the menu (data-pl-highlight, handled in factory-graph.tsx). Updated after every change.
    private void updateBalanceHint() {
        if (balanceAuto == null || state.getSelectedMachine() == null
                || balanceMachine.getId() != state.getSelectedMachine().getId()) {
            return;
        }
        balanceMachine = state.getSelectedMachine();
        String tip;
        String highlight = "";
        try {
            Factory.BalanceSource source = state.getFactory().balanceSource(balanceMachine.getId(), state.getSettings(),
                    state.lastClickedNeighbour(balanceMachine.getId()));
            List<Integer> machines = source.machineIds().stream().filter(id -> id != Factory.PORT).toList();
            String from = machines.stream().map(id -> state.getFactory().getMachine(id))
                    .map(m -> m.getQuantity() + "× " + m.getMachine().getMachine().getName())
                    .collect(java.util.stream.Collectors.joining(", "));
            if (machines.size() < source.machineIds().size()) {
                String port = source.outputs() ? "the output port" : "the input port";
                from = from.isEmpty() ? port : from + ", " + port;
            }
            tip = "Balancing from: " + from + " (" + source.resource().getDisplayName() + ")\n"
                    + (source.outputs() ? "Makes everything it needs." : "Uses everything it sends.")
                    + " Other connections adjust to that.\n"
                    + "To balance from another connected machine, click that one first, then this one.";
            highlight = machines.stream().map(id -> "m:" + state.getSelectedFactoryIndex() + ":" + id)
                    .collect(java.util.stream.Collectors.joining(","));
        } catch (IllegalArgumentException ex) {
            tip = ex.getMessage();
        }
        balanceAuto.setTooltipText(tip);
        balanceAuto.getElement().setAttribute("data-pl-highlight", highlight);
        for (com.vaadin.flow.dom.Element item : balanceItems) {
            item.setAttribute("data-pl-highlight", highlight);
        }
    }

    private void balance(FactoryMachine machine, IntegerField quantity, NumberField clock, boolean fitClock) {
        try {
            int before = machine.getQuantity();
            float clockBefore = machine.getClockSpeed();
            int after = state.getFactory().balance(machine.getId(), state.getSettings(), fitClock,
                    state.lastClickedNeighbour(machine.getId()));
            quantity.setValue(after);
            clock.setValue(clockPercent(machine));
            String text = before == after ? after + " machine" + (after == 1 ? "" : "s") : before + " → " + after + " machines";
            if (fitClock && Math.abs(clockBefore - machine.getClockSpeed()) > 0.00001f) {
                text += " at " + clock.getValue() + " %";
            }
            Notifications.success(text);
            state.dataChanged();
        } catch (IllegalArgumentException ex) {
            Notifications.error(ex.getMessage());
        }
    }

    private IntegerField quantityField(FactoryMachine machine) {
        IntegerField quantity = new IntegerField();
        quantity.setMin(1);
        quantity.setStepButtonsVisible(true);
        quantity.setPrefixComponent(new Span("Machines"));
        quantity.setWidth("195px");
        quantity.setTooltipText("Number of machines");
        quantity.setValue(machine.getQuantity());
        quantity.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            Integer value = e.getValue();
            if (value == null || value < 1) {
                Notifications.error("At least 1 machine");
                quantity.setValue(live(machine).getQuantity());
                return;
            }
            live(machine).setQuantity(value);
            state.dataChanged();
        });
        return quantity;
    }

    // the machine as it is in the world now: in Plan together the world is loaded again when somebody else changes
    // something, the bar is only built again when this machine changed (so typing is not interrupted)
    private FactoryMachine live(FactoryMachine machine) {
        FactoryMachine selected = state.getSelectedMachine();
        return selected != null && selected.getId() == machine.getId() ? selected : machine;
    }

    private static void removedConnectionsNotice(int removed) {
        if (removed > 0) {
            Notifications.info(removed == 1 ? "1 connection was removed because it no longer fits"
                    : removed + " connections were removed because they no longer fit");
        }
    }

    // what the user still has to choose before the machine does anything, null if complete
    static String missingSetting(FactoryMachine machine) {
        Machines type = machine.getMachine();
        // the Alien Power Augmenter also works without fuel
        if (type.hasRecipes() && machine.getRecipe() == null && type != Machines.ALIEN_POWER_AUGMENTER) {
            return isFuel(type) ? "Pick a fuel" : "Pick a recipe";
        }
        if (type.is(MachineResourceExtraction.class) && machine.getExtractedResource() == null) {
            return "Pick a resource";
        }
        if (needsQuality(type) && machine.getNodeQuality() == null) {
            return "Pick the node purity";
        }
        return null;
    }

    // recipe / fuel / extracted resource for the machine box
    static String describe(FactoryMachine machine) {
        if (machine.getRecipe() != null) {
            return Format.recipeName(machine.getRecipe());
        }
        if (machine.getExtractedResource() != null) {
            String quality = needsQuality(machine.getMachine()) && machine.getNodeQuality() != null
                    ? " (" + Format.quality(machine.getNodeQuality()) + ")" : "";
            return machine.getExtractedResource().getDisplayName() + quality;
        }
        if (machine.getNodeQuality() != null) {
            return Format.quality(machine.getNodeQuality()) + " geyser";
        }
        return "";
    }

    // ---------- Connection ----------

    private void buildConnection(Connection connection) {
        Factory factory = state.getFactory();
        Resource resource = connection.resource();

        NumberField amount = new NumberField();
        amount.setSuffixComponent(new Span(Format.unit(resource)));
        amount.setMin(0.01);
        amount.setMax(de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits.MAX_AMOUNT);
        amount.setStepButtonsVisible(true);
        amount.setWidth("190px");
        amount.setValue(round(connection.amountPerMinute()));
        amount.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            Double value = e.getValue();
            Connection current = state.getSelectedConnection();
            if (value == null || value <= 0) {
                Notifications.error("The amount must be greater than 0");
                amount.setValue(round(current.amountPerMinute()));
                return;
            }
            // the other belts of the same output share what is left, more than produced is allowed (shown red)
            state.replaceSelectedConnection(state.getFactory().changeConnectionAmount(current, value.floatValue(), state.getSettings()));
            state.dataChanged();
        });

        Button max = new Button("Max", e -> {
            Connection current = state.getSelectedConnection();
            float best = maxAmount(state.getFactory(), current);
            if (best <= 0.0001f) {
                Notifications.error("There is nothing left to send, all of it already goes to other machines");
                return;
            }
            state.replaceSelectedConnection(state.getFactory().setConnectionAmount(current, best));
            amount.setValue(round(best));
            state.dataChanged();
        });
        max.setTooltipText("Everything the source has left, also if the target needs less");
        max.addThemeVariants(ButtonVariant.LUMO_TERTIARY);

        Div tools = tools();
        tools.add(deleteButton(() -> {
            state.getFactory().disconnect(state.getSelectedConnection());
            state.dataChanged();
        }));
        add(title(resource.getDisplayName()), amount, max, tools, transportOverview);
        updateTransport();
    }

    // ---------- Link between two factories ----------

    private void buildLink(FactoryLink link) {
        FactorySave save = state.getSave();
        Resource resource = link.resource();
        Span route = new Span(factoryName(link.fromFactory()) + " → " + factoryName(link.toFactory()));
        route.addClassName("pl-link-route");

        NumberField amount = new NumberField();
        amount.setSuffixComponent(new Span(Format.unit(resource)));
        amount.setMin(0.01);
        amount.setMax(de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits.MAX_AMOUNT);
        amount.setStepButtonsVisible(true);
        amount.setWidth("190px");
        amount.setValue(round(link.amountPerMinute()));
        amount.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            Double value = e.getValue();
            FactoryLink current = state.getSelectedLink();
            if (value == null || value <= 0) {
                Notifications.error("The amount must be greater than 0");
                amount.setValue(round(current.amountPerMinute()));
                return;
            }
            // more than left / needed is allowed (shown as a hint)
            state.replaceSelectedLink(state.getSave().setLinkAmount(current, value.floatValue()));
            state.dataChanged();
        });

        Button max = new Button("Max", e -> {
            FactoryLink current = state.getSelectedLink();
            float best = current.amountPerMinute() + state.getSave().getLeft(current.fromFactory(), resource);
            if (best <= 0.0001f) {
                Notifications.error("There is nothing left to send");
                return;
            }
            state.replaceSelectedLink(state.getSave().setLinkAmount(current, best));
            amount.setValue(round(best));
            state.dataChanged();
        });
        max.setTooltipText("Everything the factory has left, also if the other one needs less");
        max.addThemeVariants(ButtonVariant.LUMO_TERTIARY);

        Div tools = tools();
        tools.add(deleteButton(() -> {
            state.getSave().unlink(state.getSelectedLink());
            state.dataChanged();
        }));
        add(title(resource.getDisplayName()), route, amount, max, tools, transportOverview);
        updateTransport();
    }

    private String factoryName(int index) {
        String name = state.getSave().getFactories().get(index).getName();
        return name == null || name.isBlank() ? "Factory " + (index + 1) : name;
    }

    // "Mk.1 2× 75 %" per belt / pipe tier, the smallest tier where one is enough is highlighted
    private void updateTransport() {
        transportOverview.removeAll();
        Connection c = state.getSelectedConnection();
        FactoryLink l = state.getSelectedLink();
        if (c == null && l == null) {
            return;
        }
        Resource resource = c != null ? c.resource() : l.resource();
        float amountPerMinute = c != null ? c.amountPerMinute() : l.amountPerMinute();
        Span label = new Span(resource.isFluid() ? "Pipes" : "Belts");
        label.addClassName("pl-transport-label");
        transportOverview.add(label);
        for (FactoryGraph.TransportRow row : CalculatorView.transport(resource, amountPerMinute)) {
            Span name = new Span(row.name());
            name.addClassName("pl-transport-name");
            Span count = new Span(row.count() + "×");
            Span load = new Span(row.utilization());
            load.addClassName("pl-transport-load");
            Span cell = new Span(name, count, load);
            cell.addClassName("pl-transport-cell");
            if (row.best()) {
                cell.addClassName("pl-best");
            }
            transportOverview.add(cell);
        }
    }

    // everything the source can still put on this belt (what the other belts do not take). The target may get more
    // than it needs (some players build like that, shown as a hint). Open source: what the target needs.
    private float maxAmount(Factory factory, Connection c) {
        if (c.fromMachineId() == Factory.PORT) {
            // from the input port: what the machine still needs
            FactoryMachine to = factory.getMachine(c.toMachineId());
            return to.getInputsPerMinute(state.getSettings()).getOrDefault(c.resource(), 0f)
                    - (factory.getIncoming(to.getId(), c.resource()) - c.amountPerMinute());
        }
        FactoryMachine from = factory.getMachine(c.fromMachineId());
        FactoryMachine to = c.toMachineId() == Factory.PORT ? null : factory.getMachine(c.toMachineId());
        if (!from.isOpen() || to == null) {
            return from.getOutputsPerMinute(state.getSettings()).getOrDefault(c.resource(), 0f)
                    - (factory.getOutgoing(from.getId(), c.resource()) - c.amountPerMinute());
        }
        return to.getInputsPerMinute(state.getSettings()).getOrDefault(c.resource(), 0f)
                - (factory.getIncoming(to.getId(), c.resource()) - c.amountPerMinute());
    }

    // clock speed in percent with 4 decimals like the game (e.g. 93.3333)
    private static double clockPercent(FactoryMachine machine) {
        return Math.round(machine.getClockSpeed() * 1_000_000d) / 10_000d;
    }

    private static double round(float value) {
        return Math.round(value * 100) / 100d;
    }

}
