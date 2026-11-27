package de.waifjyux.satisfactorycalculator.backend.ui;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Root of the save tree: FactorySave -> Factory -> FactoryMachine / Connection.
 * Can be stored as json text or json file.
 */
@Getter
@Setter
@NoArgsConstructor
public class FactorySave {

    private String name;
    private GameSettings settings = new GameSettings();
    private List<Factory> factories = new ArrayList<>();

    public FactorySave(String name) {
        this.name = name;
    }

    public Factory addFactory(String name, int gridX, int gridY) {
        Factory factory = new Factory(name, gridX, gridY);
        factories.add(factory);
        return factory;
    }

    // MW over all factories, positive = more production than consumption
    @JsonIgnore
    public float getPowerBalance() {
        return (float) factories.stream().mapToDouble(factory -> factory.getPowerBalance(settings)).sum();
    }

    // ---------- Json ----------

    public String toJson() {
        return Json.write(this);
    }

    public static FactorySave fromJson(String json) {
        return Json.read(json, FactorySave.class);
    }

    public void save(Path file) throws IOException {
        Files.writeString(file, toJson(), StandardCharsets.UTF_8);
    }

    public static FactorySave load(Path file) throws IOException {
        return fromJson(Files.readString(file, StandardCharsets.UTF_8));
    }

}
