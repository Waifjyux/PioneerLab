package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AttachmentType;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;
import com.vaadin.flow.server.streams.UploadHandler;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.ui.FactorySave;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;
import de.waifjyux.satisfactorycalculator.backend.ui.AppVersion;
import de.waifjyux.satisfactorycalculator.backend.ui.SaveLimits;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings.AltRecipes;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * World panel on the right edge of the screen, slides in on hover: save name, world multipliers, alternate recipes
 * (off / picked ones / all), save / load as json text (copy / paste).
 */
class WorldPanel extends Div {

    // Satisfactory 1.2 Advanced Game Settings values
    private static final List<Float> RECIPE_COST = List.of(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f);
    private static final List<Float> POWER_CONSUMPTION = List.of(0.25f, 0.5f, 0.75f, 1f, 2f, 5f);

    // must be initialized before the selects below
    private final Map<Select<Float>, Function<GameSettings, Float>> getters = new LinkedHashMap<>();
    private final CalculatorState state;
    private final TextField saveName = new TextField("World name");
    private final Select<Float> recipeCost = multiplierSelect("Recipe cost", RECIPE_COST,
            GameSettings::getRecipeCostMultiplier, GameSettings::setRecipeCostMultiplier);
    private final Select<Float> powerConsumption = multiplierSelect("Power consumption", POWER_CONSUMPTION,
            GameSettings::getPowerConsumptionMultiplier, GameSettings::setPowerConsumptionMultiplier);
    private final Select<AltRecipes> altRecipes = new Select<>();
    private final Button pickAlternates = new Button(VaadinIcon.LIST_SELECT.create(), e -> alternatesDialog());
    private boolean updating;

    // every alternate recipe of every machine, sorted by name
    private static final List<AltEntry> ALTERNATES = java.util.Arrays.stream(Machines.values())
            .flatMap(m -> m.getRecipes().stream().filter(r -> r.getRecipe().isAltRecipe()).map(r -> new AltEntry(m, r)))
            .sorted(Comparator.comparing(a -> a.recipe().getRecipe().name()))
            .toList();

    record AltEntry(Machines machine, MachineRecipe recipe) {
        String key() {
            return GameSettings.key(recipe);
        }
    }

    WorldPanel(CalculatorState state) {
        this.state = state;
        addClassName("pl-drawer");
        addClassName("pl-drawer-right");

        Div tab = new Div(new Span("World"));
        tab.addClassName("pl-drawer-tab");

        saveName.setValueChangeMode(ValueChangeMode.LAZY);
        saveName.setWidthFull();
        saveName.setMaxLength(SaveLimits.MAX_NAME);
        saveName.addValueChangeListener(e -> {
            if (!updating) {
                state.getSave().setName(e.getValue());
                state.dataChanged();
            }
        });

        altRecipes.setLabel("Alternate recipes");
        altRecipes.setItems(AltRecipes.values());
        altRecipes.setItemLabelGenerator(mode -> switch (mode) {
            case NONE -> "Off";
            case SELECTED -> "Only picked ones";
            case ALL -> "All";
        });
        altRecipes.setWidthFull();
        altRecipes.addValueChangeListener(e -> {
            if (!updating && e.getValue() != null) {
                state.getSettings().setAltRecipes(e.getValue());
                state.dataChanged();
                if (e.getValue() == AltRecipes.SELECTED && state.getSettings().getSelectedAltRecipes().isEmpty()) {
                    alternatesDialog();
                }
            }
            updatePickButton();
        });
        pickAlternates.setWidthFull();

        com.vaadin.flow.component.html.Anchor privacy = new com.vaadin.flow.component.html.Anchor("privacy", "Privacy");
        privacy.setTarget(com.vaadin.flow.component.html.AnchorTarget.BLANK);
        com.vaadin.flow.component.html.Anchor legal = new com.vaadin.flow.component.html.Anchor("legal-notice", "Legal notice");
        legal.setTarget(com.vaadin.flow.component.html.AnchorTarget.BLANK);
        Div links = new Div(privacy, legal);
        links.addClassName("pl-world-links");

        Div content = new Div(saveName, recipeCost, powerConsumption, altRecipes, pickAlternates, buttons(), links);
        content.addClassName("pl-drawer-content");
        add(tab, content);

        state.addListener(this, change -> {
            if (change == CalculatorState.Change.SAVE) {
                load();
            }
        });
        load();
    }

    // For now (dev) a save is a json string to copy / paste, files come later
    private Div buttons() {
        Button save = new Button("Save", VaadinIcon.DOWNLOAD.create(), e -> saveDialog());
        save.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        save.setWidthFull();

        Button load = new Button("Load", VaadinIcon.UPLOAD.create(), e -> loadDialog());
        load.setWidthFull();

        Button newSave = new Button("New world", VaadinIcon.FILE_ADD.create(), e -> ConfirmDialogs.confirm(
                "Start a new world?", state.isPlanTogether()
                        ? "The world is emptied for everybody in the session (Undo brings it back)."
                        : "Everything that is not saved (copied) is lost.", "New world",
                () -> state.setSave(new FactorySave(state.isPlanTogether() ? state.getSave().getName() : "My save"))));
        newSave.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        newSave.setWidthFull();

        Div buttons = new Div(save, load, newSave);
        buttons.addClassName("pl-drawer-buttons");
        return buttons;
    }

    private void saveDialog() {
        String json = state.getSave().toJson();
        TextArea text = new TextArea();
        text.setValue(json);
        text.setReadOnly(true);
        text.setWidth("640px");
        text.setHeight("360px");
        text.addClassName("pl-json");

        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Save");
        Span hint = new Span("Download your world as a file or copy the text. Load it again with World → Load.");
        hint.addClassName("pl-dialog-hint");
        Div body = new Div(hint, text);
        body.addClassName("pl-dialog-body");
        dialog.add(body);
        Button copy = new Button("Copy text", VaadinIcon.COPY.create(), e -> {
            text.getElement().executeJs("return navigator.clipboard.writeText($0)", json)
                    .then(ok -> Notifications.success("Copied"), error -> Notifications.error("Copy failed, select the text and press Ctrl+C"));
        });
        // the file is made from the save at the moment of the click
        String fileName = fileName(state.getSave().getName());
        Anchor download = new Anchor(DownloadHandler.fromInputStream(event -> {
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            return new DownloadResponse(new ByteArrayInputStream(bytes), fileName, "application/json", bytes.length);
        }), AttachmentType.DOWNLOAD, "");
        Button downloadButton = new Button("Download file", VaadinIcon.DOWNLOAD.create());
        downloadButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        download.add(downloadButton);
        dialog.getFooter().add(new Button("Close", e -> dialog.close()), copy, download);
        dialog.open();
        text.getElement().executeJs("setTimeout(() => this.inputElement.select(), 100)");
    }

    private void loadDialog() {
        TextArea text = new TextArea();
        text.setPlaceholder("Paste a save here");
        text.setMaxLength(SaveLimits.MAX_SAVE_TEXT);
        text.setWidth("640px");
        text.setHeight("360px");
        text.addClassName("pl-json");

        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Load");

        // a .json file from "Download file" (read in memory, at most the size of a pasted save)
        Upload upload = new Upload(UploadHandler.inMemory((metadata, bytes) -> {
            if (loadJson(new String(bytes, StandardCharsets.UTF_8))) {
                dialog.close();
            }
        }));
        upload.setAcceptedFileTypes(".json", "application/json", "text/plain");
        upload.setMaxFiles(1);
        upload.setMaxFileSize(SaveLimits.MAX_SAVE_TEXT);
        upload.setDropLabel(new Span("Drop a PioneerLab file here"));
        upload.setUploadButton(new Button("Upload file", VaadinIcon.UPLOAD.create()));
        upload.addFileRejectedListener(e -> Notifications.error("Only PioneerLab .json files up to 2 MB"));
        upload.setWidthFull();
        Span or = new Span("or paste the text:");
        or.addClassName("pl-dialog-hint");
        Div body = new Div(upload, or, text);
        body.addClassName("pl-dialog-body");
        dialog.add(body);
        Button load = new Button("Load", VaadinIcon.UPLOAD.create(), e -> {
            if (loadJson(text.getValue())) {
                dialog.close();
            }
        });
        load.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        dialog.getFooter().add(new Button("Cancel", e -> dialog.close()), load);
        dialog.open();
        text.focus();
    }

    // "Iron and Copper" -> "pioneerlab-iron-and-copper.json"
    static String fileName(String worldName) {
        String name = worldName == null ? "" : worldName.toLowerCase(java.util.Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
        return "pioneerlab-" + (name.isEmpty() ? "world" : name) + ".json";
    }

    private boolean loadJson(String json) {
        if (json == null || json.isBlank()) {
            Notifications.error("Upload a file or paste a save first");
            return false;
        }
        if (json.length() > SaveLimits.MAX_SAVE_TEXT) {
            Notifications.error("This save is too big");
            return false;
        }
        try {
            FactorySave loaded = FactorySave.fromJson(json.trim());
            String tooBig = SaveLimits.problem(loaded);
            if (tooBig != null) {
                Notifications.error("Can not load this save: " + tooBig);
                return false;
            }
            String versionWarning = AppVersion.mismatch(loaded.getVersion());
            state.setSave(loaded);
            Notifications.success("\"" + state.getSave().getName() + "\" loaded");
            if (versionWarning != null) {
                Notifications.warning(versionWarning);
            }
            return true;
        } catch (RuntimeException ex) {
            Notifications.error("This is not a valid PioneerLab save");
            return false;
        }
    }

    private Select<Float> multiplierSelect(String label, List<Float> values,
                                           Function<GameSettings, Float> getter, BiConsumer<GameSettings, Float> setter) {
        Select<Float> select = new Select<>();
        select.setLabel(label);
        select.setItems(values);
        select.setItemLabelGenerator(v -> "× " + Format.number(v));
        select.setWidthFull();
        select.addValueChangeListener(e -> {
            if (!updating && e.getValue() != null) {
                setter.accept(state.getSettings(), e.getValue());
                state.dataChanged();
            }
        });
        getters.put(select, getter);
        return select;
    }

    private void load() {
        updating = true;
        saveName.setValue(state.getSave().getName() == null ? "" : state.getSave().getName());
        getters.forEach((select, getter) -> select.setValue(getter.apply(state.getSettings())));
        altRecipes.setValue(state.getSettings().getAltRecipes());
        updating = false;
        updatePickButton();
    }

    private void updatePickButton() {
        pickAlternates.setVisible(state.getSettings().getAltRecipes() == AltRecipes.SELECTED);
        pickAlternates.setText("Pick alternates (" + state.getSettings().getSelectedAltRecipes().size() + " of "
                + ALTERNATES.size() + ")");
    }

    // list of all alternate recipes with check boxes + search, like the hard drive unlocks in the game
    private void alternatesDialog() {
        Set<String> picked = new HashSet<>(state.getSettings().getSelectedAltRecipes());

        Grid<AltEntry> grid = new Grid<>();
        grid.setSelectionMode(Grid.SelectionMode.MULTI);
        grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
        grid.addComponentColumn(entry -> SelectionBar.recipeItem(entry.recipe())).setHeader("Recipe").setFlexGrow(3);
        grid.addColumn(entry -> entry.machine().getMachine().getName()).setHeader("Machine").setAutoWidth(true).setFlexGrow(0);
        grid.setItems(ALTERNATES);
        ALTERNATES.stream().filter(a -> picked.contains(a.key())).forEach(grid::select);
        grid.setWidth("720px");
        grid.setHeight("480px");

        TextField search = new TextField();
        search.setPlaceholder("Search recipe, part or machine");
        search.setPrefixComponent(VaadinIcon.SEARCH.create());
        search.setClearButtonVisible(true);
        search.setWidthFull();
        search.setValueChangeMode(ValueChangeMode.EAGER);

        Span count = new Span();
        Runnable updateCount = () -> count.setText(picked.size() + " of " + ALTERNATES.size() + " picked");
        updateCount.run();

        // the grid only knows the visible rows, the picked keys are kept in the set
        boolean[] filtering = {false};
        grid.addSelectionListener(e -> {
            if (filtering[0]) {
                return;
            }
            grid.getListDataView().getItems().forEach(a -> {
                if (e.getAllSelectedItems().contains(a)) {
                    picked.add(a.key());
                } else {
                    picked.remove(a.key());
                }
            });
            updateCount.run();
        });
        search.addValueChangeListener(e -> {
            String text = e.getValue().trim().toLowerCase(java.util.Locale.ROOT);
            filtering[0] = true;
            grid.setItems(ALTERNATES.stream().filter(a -> text.isEmpty() || matches(a, text)).toList());
            grid.getListDataView().getItems().filter(a -> picked.contains(a.key())).forEach(grid::select);
            filtering[0] = false;
        });

        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Alternate recipes");
        dialog.add(new Div(search, grid));
        Button done = new Button("Done", ev -> {
            state.getSettings().setSelectedAltRecipes(new java.util.TreeSet<>(picked));
            state.dataChanged();
            updatePickButton();
            dialog.close();
        });
        done.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button all = new Button("All", ev -> {
            ALTERNATES.forEach(a -> picked.add(a.key()));
            grid.asMultiSelect().select(grid.getListDataView().getItems().toList());
            updateCount.run();
        });
        Button none = new Button("None", ev -> {
            picked.clear();
            grid.deselectAll();
            updateCount.run();
        });
        all.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        none.addThemeVariants(ButtonVariant.LUMO_TERTIARY);
        count.addClassName("pl-dialog-count");
        dialog.getFooter().add(count, all, none, new Button("Cancel", ev -> dialog.close()), done);
        dialog.open();
        search.focus();
    }

    private static boolean matches(AltEntry entry, String text) {
        if (entry.recipe().getRecipe().name().toLowerCase(java.util.Locale.ROOT).contains(text)
                || entry.machine().getMachine().getName().toLowerCase(java.util.Locale.ROOT).contains(text)) {
            return true;
        }
        return java.util.stream.Stream.concat(entry.recipe().getRecipe().inputs().stream(), entry.recipe().getRecipe().outputs().stream())
                .anyMatch(t -> t.resource().getDisplayName().toLowerCase(java.util.Locale.ROOT).contains(text));
    }

}
