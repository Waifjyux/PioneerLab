package de.waifjyux.satisfactorycalculator.backend.ui;

import com.fasterxml.jackson.annotation.JsonIgnore;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;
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
 * Root of the save tree: FactorySave -> Factory -> FactoryMachine / Connection, plus links between factories.
 * Can be stored as json text or json file.
 */
@Getter
@Setter
@NoArgsConstructor
public class FactorySave {

    private String name;
    // PioneerLab version that wrote the save (AppVersion, set by toJson), checked on load; null = older than 0.1.0
    private String version;
    private GameSettings settings = new GameSettings();
    private List<Factory> factories = new ArrayList<>();
    private List<FactoryLink> links = new ArrayList<>();

    private static final float EPSILON = 0.001f;

    public FactorySave(String name) {
        this.name = name;
    }

    // a new world of a player: starts like a new game (user 2026-12-04: Miner Mk.1, belts and pipes Mk.1 unlocked);
    // old saves without tiers keep "everything" (null)
    public static FactorySave newWorld(String name) {
        FactorySave save = new FactorySave(name);
        save.settings.setMaxBelt(de.waifjyux.satisfactorycalculator.backend.resource.Transport.BELT_MK1);
        save.settings.setMaxPipe(de.waifjyux.satisfactorycalculator.backend.resource.Transport.PIPE_MK1);
        return save;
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

    // ---------- Links between factories ----------

    // what a factory still has left of a resource for other factories (output port minus outgoing links)
    public float getLeft(int factory, Resource resource) {
        return factories.get(factory).getPortOutputs().getOrDefault(resource, 0f) - linked(factory, resource, true);
    }

    // what a factory still needs of a resource from other factories (input port minus incoming links)
    public float getMissing(int factory, Resource resource) {
        return factories.get(factory).getPortInputs().getOrDefault(resource, 0f) - linked(factory, resource, false);
    }

    // sum of the links of a factory for a resource (outgoing or incoming)
    public float linked(int factory, Resource resource, boolean outgoing) {
        return (float) links.stream()
                .filter(l -> l.resource() == resource && (outgoing ? l.fromFactory() : l.toFactory()) == factory)
                .mapToDouble(FactoryLink::amountPerMinute).sum();
    }

    // null if the link is possible, otherwise a message for the user
    public String checkLink(int from, int to, Resource resource) {
        if (from == to) {
            return "A factory can not be linked to itself";
        }
        if (from < 0 || to < 0 || from >= factories.size() || to >= factories.size()) {
            return "Factory does not exist";
        }
        if (!factories.get(from).getPortOutputs().containsKey(resource)) {
            return name(from) + " has no " + resource.getDisplayName() + " at its output port";
        }
        if (!factories.get(to).getPortInputs().containsKey(resource)) {
            return name(to) + " has no " + resource.getDisplayName() + " at its input port";
        }
        if (findLink(from, to, resource) != null) {
            return "These factories are already linked with " + resource.getDisplayName();
        }
        return null;
    }

    // links two factories with min(what the source has left, what the target still needs)
    public FactoryLink link(int from, int to, Resource resource) {
        String problem = checkLink(from, to, resource);
        if (problem != null) {
            throw new IllegalArgumentException(problem);
        }
        float left = getLeft(from, resource);
        float missing = getMissing(to, resource);
        if (left <= EPSILON) {
            throw new IllegalArgumentException(name(from) + " has no " + resource.getDisplayName()
                    + " left, all of it already goes to other factories");
        }
        if (missing <= EPSILON) {
            throw new IllegalArgumentException(name(to) + " already gets all the " + resource.getDisplayName() + " it needs");
        }
        FactoryLink link = new FactoryLink(from, to, resource, Math.min(left, missing));
        links.add(link);
        return link;
    }

    public FactoryLink findLink(int from, int to, Resource resource) {
        return links.stream().filter(l -> l.fromFactory() == from && l.toFactory() == to && l.resource() == resource)
                .findFirst().orElse(null);
    }

    public FactoryLink setLinkAmount(FactoryLink link, float amountPerMinute) {
        if (amountPerMinute <= 0) {
            throw new IllegalArgumentException("The amount of a link must be greater than 0");
        }
        int index = links.indexOf(link);
        if (index < 0) {
            throw new IllegalArgumentException("Link does not exist");
        }
        FactoryLink changed = new FactoryLink(link.fromFactory(), link.toFactory(), link.resource(), amountPerMinute);
        links.set(index, changed);
        return changed;
    }

    public void unlink(FactoryLink link) {
        links.remove(link);
    }

    // removes a factory with its links, the links of the factories after it get the new index
    public void removeFactory(int index) {
        factories.remove(index);
        List<FactoryLink> kept = new ArrayList<>();
        for (FactoryLink l : links) {
            if (l.fromFactory() == index || l.toFactory() == index) {
                continue;
            }
            kept.add(new FactoryLink(l.fromFactory() > index ? l.fromFactory() - 1 : l.fromFactory(),
                    l.toFactory() > index ? l.toFactory() - 1 : l.toFactory(), l.resource(), l.amountPerMinute()));
        }
        links = kept;
    }

    // links whose resource the source no longer makes / the target no longer needs (after changes in a factory)
    public int removeInvalidLinks() {
        int before = links.size();
        links.removeIf(l -> l.fromFactory() >= factories.size() || l.toFactory() >= factories.size()
                || !factories.get(l.fromFactory()).getPortOutputs().containsKey(l.resource())
                || !factories.get(l.toFactory()).getPortInputs().containsKey(l.resource()));
        return before - links.size();
    }

    private String name(int factory) {
        String name = factories.get(factory).getName();
        return name == null || name.isBlank() ? "Factory " + (factory + 1) : name;
    }

    // ---------- Json ----------

    // always written with the version of this PioneerLab
    public String toJson() {
        version = AppVersion.CURRENT;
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
