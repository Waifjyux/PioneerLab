package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.grid.GridVariant;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.recipe.MachineRecipe;
import de.waifjyux.satisfactorycalculator.backend.ui.GameSettings;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * List of all alternate recipes with check boxes + search, like the hard drive unlocks in the game. Used by the World
 * drawer and the Auto setup dialog (both edit the picked alternates of the world).
 */
final class AlternatesPicker {

    // every alternate recipe of every machine, sorted by name
    static final List<AltEntry> ALTERNATES = Arrays.stream(Machines.values())
            .flatMap(m -> m.getRecipes().stream().filter(r -> r.getRecipe().isAltRecipe()).map(r -> new AltEntry(m, r)))
            .sorted(Comparator.comparing(a -> a.recipe().getRecipe().name()))
            .toList();

    record AltEntry(Machines machine, MachineRecipe recipe) {
        String key() {
            return GameSettings.key(recipe);
        }
    }

    private AlternatesPicker() {
    }

    /**
     * Opens the picker with the given keys checked, {@code onDone} gets the new keys (not called on Cancel).
     */
    static void open(Set<String> initial, Consumer<Set<String>> onDone) {
        Set<String> picked = new HashSet<>(initial);

        Grid<AltEntry> grid = new Grid<>();
        grid.setSelectionMode(Grid.SelectionMode.MULTI);
        grid.addThemeVariants(GridVariant.LUMO_COMPACT, GridVariant.LUMO_ROW_STRIPES);
        grid.addComponentColumn(entry -> SelectionBar.recipeItem(entry.recipe())).setHeader("Recipe").setFlexGrow(3);
        grid.addColumn(entry -> entry.machine().getMachine().getName()).setHeader("Machine").setAutoWidth(true).setFlexGrow(0);
        grid.setItems(ALTERNATES);
        ALTERNATES.stream().filter(a -> picked.contains(a.key())).forEach(grid::select);
        grid.setWidth("720px");
        grid.setMaxWidth("100%");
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
            String text = e.getValue().trim().toLowerCase(Locale.ROOT);
            filtering[0] = true;
            grid.setItems(ALTERNATES.stream().filter(a -> text.isEmpty() || matches(a, text)).toList());
            grid.getListDataView().getItems().filter(a -> picked.contains(a.key())).forEach(grid::select);
            filtering[0] = false;
        });

        Span hint = new Span("Tick the alternates you have unlocked with hard drives in your game.");
        hint.addClassName("pl-auto-muted");
        Dialog dialog = new Dialog();
        dialog.setHeaderTitle("Alternate recipes");
        Div content = new Div(hint, search, grid);
        content.addClassName("pl-alt-picker");
        dialog.add(content);
        Button done = new Button("Done", ev -> {
            onDone.accept(new TreeSet<>(picked));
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
        if (entry.recipe().getRecipe().name().toLowerCase(Locale.ROOT).contains(text)
                || entry.machine().getMachine().getName().toLowerCase(Locale.ROOT).contains(text)) {
            return true;
        }
        return Stream.concat(entry.recipe().getRecipe().inputs().stream(), entry.recipe().getRecipe().outputs().stream())
                .anyMatch(t -> t.resource().getDisplayName().toLowerCase(Locale.ROOT).contains(text));
    }

}
