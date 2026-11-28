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
import de.waifjyux.satisfactorycalculator.backend.ui.FactoryMachine;

import java.util.Comparator;
import java.util.List;

/**
 * Bar at the bottom of the screen with the settings of the selected factory, machine or connection.
 * Hidden when nothing is selected. Only rebuilt when the selection changes (keeps the focus in its fields).
 */
class SelectionBar extends Div {

    private final CalculatorState state;
    private final Div transportOverview = new Div();

    SelectionBar(CalculatorState state) {
        this.state = state;
        addClassName("pl-selection");
        transportOverview.addClassName("pl-transport");
        state.addListener(change -> {
            if (change != CalculatorState.Change.DATA) {
                rebuild();
            } else {
                updateTransport();
            }
        });
        rebuild();
    }

    private void rebuild() {
        removeAll();
        if (state.getSelectedMachine() != null) {
            buildMachine(state.getSelectedMachine());
        } else if (state.getSelectedConnection() != null) {
            buildConnection(state.getSelectedConnection());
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
        delete.addThemeVariants(ButtonVariant.LUMO_ERROR, ButtonVariant.LUMO_TERTIARY);
        delete.setTooltipText("Remove (Delete key)");
        return delete;
    }

    // ---------- Factory ----------

    private void buildFactory(Factory factory) {
        TextField name = new TextField();
        name.setPlaceholder("Factory name");
        name.setValue(factory.getName() == null ? "" : factory.getName());
        name.setValueChangeMode(ValueChangeMode.LAZY);
        name.addValueChangeListener(e -> {
            factory.setName(e.getValue());
            state.dataChanged();
        });
        name.setWidth("260px");
        add(title("Factory"), name, deleteButton(() -> deleteFactories(state, List.of(state.getSelectedFactoryIndex()))));
    }

    static void deleteFactories(CalculatorState state, List<Integer> indices) {
        List<Factory> factories = state.getSave().getFactories();
        Runnable delete = () -> {
            state.clearSelection();
            indices.stream().distinct().sorted(Comparator.reverseOrder()).mapToInt(Integer::intValue).forEach(factories::remove);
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
        add(deleteButton(() -> {
            state.getFactory().removeMachine(machine.getId());
            state.dataChanged();
        }));
    }

    static boolean needsQuality(Machines type) {
        return (type.is(MachineResourceExtraction.class) && type != Machines.WATER_EXTRACTOR)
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
            machine.setRecipe(e.getValue());
            removedConnectionsNotice(factory.removeInvalidConnections());
            factory.fitConnections(machine.getId(), state.getSettings());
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
            machine.setExtractedResource(e.getValue());
            removedConnectionsNotice(factory.removeInvalidConnections());
            factory.fitConnections(machine.getId(), state.getSettings());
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
            machine.setNodeQuality(e.getValue());
            state.dataChanged();
        });
        return quality;
    }

    private NumberField clockField(FactoryMachine machine) {
        NumberField clock = new NumberField();
        clock.setSuffixComponent(new Span("%"));
        clock.setMin(FactoryMachine.MIN_CLOCK_SPEED * 100);
        clock.setMax(FactoryMachine.MAX_CLOCK_SPEED * 100);
        clock.setWidth("110px");
        clock.setTooltipText("Clock speed 1 – 250 %");
        clock.setValue((double) Math.round(machine.getClockSpeed() * 10000) / 100);
        clock.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            Double value = e.getValue();
            if (value == null || value < clock.getMin() || value > clock.getMax()) {
                Notifications.error("Clock speed must be between 1 and 250 %");
                clock.setValue((double) Math.round(machine.getClockSpeed() * 10000) / 100);
                return;
            }
            machine.setClockSpeed((float) (value / 100));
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
                sloops.setValue(machine.getSomersloops());
                return;
            }
            machine.setSomersloops(value);
            state.dataChanged();
        });
        return sloops;
    }

    // "Auto" menu: number of machines so everything that comes in is used (or everything that is needed is made),
    // either with the current clock speed or rounded up + clock speed lowered to fit exactly
    private Component balanceButton(FactoryMachine machine, IntegerField quantity, NumberField clock) {
        Button auto = new Button("Auto", VaadinIcon.SCALE.create());
        auto.setTooltipText("Balance the number of machines with what comes in");
        ContextMenu menu = new ContextMenu(auto);
        menu.setOpenOnClick(true);
        menu.addItem("Machines (keep clock speed)", e -> balance(machine, quantity, clock, false));
        menu.addItem("Machines + exact clock speed", e -> balance(machine, quantity, clock, true));
        return auto;
    }

    private void balance(FactoryMachine machine, IntegerField quantity, NumberField clock, boolean fitClock) {
        try {
            int before = machine.getQuantity();
            float clockBefore = machine.getClockSpeed();
            int after = state.getFactory().balance(machine.getId(), state.getSettings(), fitClock);
            quantity.setValue(after);
            clock.setValue((double) Math.round(machine.getClockSpeed() * 10000) / 100);
            String text = before == after ? after + " machine" + (after == 1 ? "" : "s") : before + " → " + after + " machines";
            if (fitClock && Math.abs(clockBefore - machine.getClockSpeed()) > 0.00001f) {
                text += " at " + clock.getValue() + " %";
            }
            Notifications.info(text);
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
                quantity.setValue(machine.getQuantity());
                return;
            }
            machine.setQuantity(value);
            state.dataChanged();
        });
        return quantity;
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
        amount.setWidth("150px");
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
            state.replaceSelectedConnection(factory.setConnectionAmount(current, value.floatValue()));
            state.dataChanged();
        });

        Button max = new Button("Max", e -> {
            Connection current = state.getSelectedConnection();
            float best = Math.min(current.amountPerMinute()
                            + factory.getSuggestedAmount(current.fromMachineId(), current.toMachineId(), resource, state.getSettings()),
                    maxWithoutThis(factory, current));
            if (best <= 0) {
                Notifications.error("There is nothing left to send");
                return;
            }
            state.replaceSelectedConnection(factory.setConnectionAmount(current, best));
            amount.setValue(round(best));
            state.dataChanged();
        });
        max.setTooltipText("As much as possible");
        max.addThemeVariants(ButtonVariant.LUMO_TERTIARY);

        add(title(resource.getDisplayName()), amount, max, deleteButton(() -> {
            factory.disconnect(state.getSelectedConnection());
            state.dataChanged();
        }), transportOverview);
        updateTransport();
    }

    // "Mk.1 2× 75 %" per belt / pipe tier, the smallest tier where one is enough is highlighted
    private void updateTransport() {
        transportOverview.removeAll();
        Connection c = state.getSelectedConnection();
        if (c == null) {
            return;
        }
        Span label = new Span(c.resource().isFluid() ? "Pipes" : "Belts");
        label.addClassName("pl-transport-label");
        transportOverview.add(label);
        for (FactoryGraph.TransportRow row : CalculatorView.transport(c.resource(), c.amountPerMinute())) {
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

    // max. amount of the connection if the source / target are over-connected: what is possible without this connection
    private float maxWithoutThis(Factory factory, Connection c) {
        FactoryMachine from = factory.getMachine(c.fromMachineId());
        FactoryMachine to = factory.getMachine(c.toMachineId());
        float left = from.getOutputsPerMinute(state.getSettings()).getOrDefault(c.resource(), 0f)
                - (factory.getOutgoing(from.getId(), c.resource()) - c.amountPerMinute());
        if (to.isAcceptingAnyItem()) {
            return left;
        }
        float missing = to.getInputsPerMinute(state.getSettings()).getOrDefault(c.resource(), 0f)
                - (factory.getIncoming(to.getId(), c.resource()) - c.amountPerMinute());
        return Math.min(left, missing);
    }

    private static double round(float value) {
        return Math.round(value * 100) / 100d;
    }

}
