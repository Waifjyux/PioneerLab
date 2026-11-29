package de.waifjyux.satisfactorycalculator.view;

import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.server.VaadinSession;
import de.waifjyux.satisfactorycalculator.backend.machine.Machines;
import de.waifjyux.satisfactorycalculator.backend.resource.Resource;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pictures for resources and machines in two styles, chosen per visitor in the settings menu
 * ({@link CalculatorState#isGamePictures()}):
 * <ul>
 * <li>drawn (default): resources get a drawn sprite, the shape comes from the kind of part (ore, ingot, plate, rod,
 * screw, wire, gear, chip, drop, gas, canister, ...), the color from the material (iron, copper, ...). Parts without a
 * matching shape get a hexagon with their initials. Machines are drawn by the client (machine-icons.tsx).</li>
 * <li>game pictures: the official item icons and the transparent building renders of the build menu from
 * META-INF/resources/icons/official/resources/&lt;RESOURCE&gt;.png and .../machines/&lt;MACHINE&gt;.png. They are game
 * assets and not in the repo, scripts/fetch-official-icons.sh downloads them (the Dockerfile runs it). Missing
 * pictures fall back to the drawn ones; without any the setting is not offered.</li>
 * </ul>
 */
final class Icons {

    private static final String OFFICIAL = "icons/official/";
    private static final Map<Resource, String> DRAWN_URLS = new EnumMap<>(Resource.class);
    private static final Map<Resource, String> OFFICIAL_URLS = new EnumMap<>(Resource.class);

    static {
        for (Resource resource : Resource.values()) {
            String file = OFFICIAL + "resources/" + resource.name() + ".png";
            if (exists(file)) {
                OFFICIAL_URLS.put(resource, file);
            }
        }
    }

    // machines with a game picture (the client draws an icon for all others)
    private static final List<String> OFFICIAL_MACHINES = Arrays.stream(Machines.values())
            .map(Machines::name)
            .filter(name -> exists(OFFICIAL + "machines/" + name + ".png"))
            .toList();

    // true if the game pictures are installed on this server (otherwise the setting is not offered)
    static boolean gamePicturesAvailable() {
        return !OFFICIAL_URLS.isEmpty();
    }

    // machine names that have a game picture in the style of this visitor (empty = all drawn)
    static List<String> machineImages() {
        return gamePictures() ? OFFICIAL_MACHINES : List.of();
    }

    // first match wins (checked against the lower case display name)
    private static final String[][] COLORS = {
            {"reinforced iron", "#7b8a9e"}, {"iron", "#8d9db3"}, {"copper", "#d9793a"}, {"wire", "#d9793a"},
            {"cable", "#3a3f48"}, {"caterium", "#e0b73a"}, {"quickwire", "#e0b73a"}, {"coal", "#2f3136"},
            {"petroleum coke", "#3b3540"}, {"steel", "#5f6a78"}, {"limestone", "#d8cfb0"}, {"concrete", "#b9b3a2"},
            {"quartz", "#e8b7d8"}, {"silica", "#e3cde6"}, {"crystal", "#e8b7d8"}, {"sulfuric", "#e6d43a"},
            {"sulfur", "#e6d43a"}, {"bauxite", "#b5553a"}, {"alumina", "#d6e0ea"}, {"aluminum", "#bcc6d0"},
            {"uranium", "#5ccf3a"}, {"plutonium", "#3ac0a0"}, {"non-fissile", "#3ac0a0"}, {"nuclear", "#5ccf3a"},
            {"plastic", "#5fb3e8"}, {"rubber", "#4a505b"}, {"polymer", "#4a6ae0"}, {"heavy oil", "#5a2a5a"},
            {"crude oil", "#1c1c20"}, {"turbofuel", "#e0603a"}, {"fuel", "#e09a3a"}, {"water", "#3a8ee6"},
            {"nitrogen", "#8fd0d0"}, {"nitric", "#d8e07a"}, {"sam", "#a05ae0"}, {"reanimated", "#a05ae0"},
            {"ficsite", "#e0a020"}, {"diamond", "#9fe8ff"}, {"time crystal", "#7a9aff"}, {"dark matter", "#5020a0"},
            {"singularity", "#3a2070"}, {"ionized", "#e05090"}, {"rocket", "#e05050"}, {"excited photonic", "#f0e0ff"},
            {"leaves", "#5a9a3a"}, {"wood", "#8a6a3a"}, {"mycelia", "#8a7aa0"}, {"biomass", "#5a8a3a"},
            {"solid biofuel", "#6a8a3a"}, {"liquid biofuel", "#7aa03a"}, {"battery", "#d0d03a"},
            {"computer", "#3aa060"}, {"circuit", "#3aa060"}, {"motor", "#c07a3a"}, {"rotor", "#a0a8b0"},
            {"stator", "#a0a8b0"}, {"screw", "#9aa4b0"}, {"rod", "#8d9db3"}, {"plate", "#8d9db3"},
            {"beacon", "#e0a020"}, {"filter", "#c0c040"}, {"packaged", "#6a7a8a"}, {"empty", "#7a8490"},
            {"fabric", "#d0a0c0"}, {"supercomputer", "#3a80a0"}, {"radio", "#a0a0a0"}, {"heat sink", "#c0c8d0"},
            {"cooling", "#7ac0e0"}, {"turbo", "#e06a3a"}, {"modular", "#a08a6a"}, {"frame", "#a08a6a"},
            {"pulse", "#40c0e0"}, {"ammo", "#a0a040"}, {"rebar", "#909090"}, {"nobelisk", "#c04040"},
    };

    static String url(Resource resource) {
        String official = gamePictures() ? OFFICIAL_URLS.get(resource) : null;
        return official != null ? official : drawnUrl(resource);
    }

    static synchronized String drawnUrl(Resource resource) {
        return DRAWN_URLS.computeIfAbsent(resource, Icons::create);
    }

    // style of the current visitor (outside of a request, e.g. in tests: drawn)
    private static boolean gamePictures() {
        return CalculatorState.gamePicturesOfSession();
    }

    static Image image(Resource resource, int size) {
        Image image = new Image(url(resource), resource.getDisplayName());
        image.setWidth(size + "px");
        image.setHeight(size + "px");
        image.addClassName("pl-res-icon");
        return image;
    }

    private static String create(Resource resource) {
        String color = color(resource);
        String light = shade(color, 1.35);
        String dark = shade(color, 0.6);
        // dark materials (coal, oil, cable) get a light outline so they are visible on the dark background
        String outline = luminance(color) < 70 ? "rgba(255,255,255,0.55)" : "rgba(0,0,0,0.5)";
        Shape shape = shape(resource);
        String body = shape.svg.formatted(color, light, dark);
        if (shape == Shape.BOX) {
            body += "<text x='16' y='20' font-family='Arial,sans-serif' font-size='10' font-weight='700' "
                    + "text-anchor='middle' stroke='none' fill='" + (dark(color) ? "#ffffff" : "#1a1d22") + "'>"
                    + initials(resource) + "</text>";
        }
        String svg = "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 32 32'><g stroke='" + outline
                + "' stroke-width='1' stroke-linejoin='round'>" + body + "</g></svg>";
        return "data:image/svg+xml;base64," + Base64.getEncoder().encodeToString(svg.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Drawn sprites, 32 × 32, %1$s = material color, %2$s = lighter, %3$s = darker.
     */
    enum Shape {
        ORE("<polygon points='4,20 9,9 18,4 27,10 29,21 19,28 9,27' fill='%1$s'/>"
                + "<polygon points='9,9 18,4 17,15' fill='%2$s' stroke='none'/>"
                + "<polygon points='17,15 27,10 29,21 19,28' fill='%3$s' stroke='none'/>"
                + "<polygon points='4,20 9,9 17,15' fill='%2$s' stroke='none' opacity='0.5'/>"),
        INGOT("<polygon points='3,24 29,24 25,13 7,13' fill='%1$s'/>"
                + "<polygon points='7,13 25,13 22,8 10,8' fill='%2$s'/>"
                + "<polygon points='25,13 29,24 27,24 23,13' fill='%3$s' stroke='none'/>"),
        PLATE("<polygon points='3,20 18,27 29,19 14,12' fill='%3$s'/>"
                + "<polygon points='3,16 18,23 29,15 14,8' fill='%1$s'/>"
                + "<polygon points='7,16 14,11 18,13 11,18' fill='%2$s' stroke='none' opacity='0.6'/>"),
        ROD("<line x1='5' y1='21' x2='21' y2='5' stroke='%1$s' stroke-width='4' stroke-linecap='round'/>"
                + "<line x1='9' y1='25' x2='25' y2='9' stroke='%1$s' stroke-width='4' stroke-linecap='round'/>"
                + "<line x1='13' y1='29' x2='29' y2='13' stroke='%1$s' stroke-width='4' stroke-linecap='round'/>"
                + "<circle cx='21' cy='5' r='2' fill='%2$s' stroke='none'/><circle cx='25' cy='9' r='2' fill='%2$s' stroke='none'/>"
                + "<circle cx='29' cy='13' r='2' fill='%2$s' stroke='none'/>"),
        PIPE("<line x1='7' y1='25' x2='22' y2='10' stroke='%1$s' stroke-width='10'/>"
                + "<ellipse cx='23.5' cy='8.5' rx='6.5' ry='4' transform='rotate(-45 23.5 8.5)' fill='%2$s'/>"
                + "<ellipse cx='23.5' cy='8.5' rx='3.5' ry='2' transform='rotate(-45 23.5 8.5)' fill='%3$s'/>"),
        BEAM("<polygon points='5,5 27,5 27,10 19,10 19,22 27,22 27,27 5,27 5,22 13,22 13,10 5,10' fill='%1$s'/>"
                + "<rect x='5' y='5' width='22' height='2' fill='%2$s' stroke='none'/>"
                + "<rect x='16' y='10' width='3' height='12' fill='%3$s' stroke='none'/>"),
        SCREW("<rect x='13' y='10' width='6' height='19' rx='2' fill='%1$s'/>"
                + "<path d='M13 14 L19 12 M13 18 L19 16 M13 22 L19 20 M13 26 L19 24' stroke='%3$s' stroke-width='1.5'/>"
                + "<rect x='7' y='3' width='18' height='7' rx='2' fill='%2$s'/>"
                + "<rect x='14.5' y='4' width='3' height='5' fill='%3$s' stroke='none'/>"),
        COIL("<rect x='6' y='6' width='20' height='20' rx='4' fill='%3$s'/>"
                + "<path d='M6 10 H26 M6 14 H26 M6 18 H26 M6 22 H26' stroke='%2$s' stroke-width='2.4'/>"
                + "<rect x='4' y='4' width='24' height='3' rx='1.5' fill='%1$s'/>"
                + "<rect x='4' y='25' width='24' height='3' rx='1.5' fill='%1$s'/>"),
        GEM("<polygon points='16,3 27,11 16,29 5,11' fill='%1$s'/>"
                + "<polygon points='5,11 16,3 16,11' fill='%2$s' stroke='none'/>"
                + "<polygon points='16,11 27,11 16,29' fill='%3$s' stroke='none'/>"),
        PILE("<path d='M3 27 Q8 9 16 7 Q24 9 29 27 Z' fill='%1$s'/>"
                + "<path d='M10 16 Q13 10 17 10' fill='none' stroke='%2$s' stroke-width='2.5' stroke-linecap='round'/>"
                + "<circle cx='22' cy='21' r='1.5' fill='%3$s' stroke='none'/><circle cx='12' cy='23' r='1.5' fill='%3$s' stroke='none'/>"),
        BLOCK("<polygon points='16,4 28,10 16,16 4,10' fill='%2$s'/>"
                + "<polygon points='4,10 16,16 16,29 4,23' fill='%1$s'/>"
                + "<polygon points='16,16 28,10 28,23 16,29' fill='%3$s'/>"),
        FRAME("<rect x='5' y='5' width='22' height='22' rx='2' fill='none' stroke='%1$s' stroke-width='5'/>"
                + "<path d='M7.5 7.5 L24.5 24.5' stroke='%3$s' stroke-width='3'/>"
                + "<circle cx='7.5' cy='7.5' r='2' fill='%2$s' stroke='none'/><circle cx='24.5' cy='24.5' r='2' fill='%2$s' stroke='none'/>"
                + "<circle cx='24.5' cy='7.5' r='2' fill='%2$s' stroke='none'/><circle cx='7.5' cy='24.5' r='2' fill='%2$s' stroke='none'/>"),
        GEAR("<path d='M14 3h4l1 4 3 1.3 3.5-2.2 2.8 2.8-2.2 3.5 1.3 3 4 1v4l-4 1-1.3 3 2.2 3.5-2.8 2.8-3.5-2.2-3 1.3-1 4h-4"
                + "l-1-4-3-1.3-3.5 2.2-2.8-2.8 2.2-3.5-1.3-3-4-1v-4l4-1 1.3-3-2.2-3.5 2.8-2.8 3.5 2.2 3-1.3z' fill='%1$s'/>"
                + "<circle cx='16' cy='16' r='6' fill='%3$s'/><circle cx='16' cy='16' r='2.5' fill='#1a1d22'/>"),
        BATTERY("<rect x='12' y='3' width='8' height='4' rx='1' fill='%3$s'/>"
                + "<rect x='7' y='6' width='18' height='23' rx='3' fill='%1$s'/>"
                + "<polygon points='17,10 11,18 15.5,18 14,25 21,16 16.5,16' fill='%2$s' stroke='none'/>"),
        CHIP("<path d='M11 3v4M16 3v4M21 3v4M11 25v4M16 25v4M21 25v4M3 11h4M3 16h4M3 21h4M25 11h4M25 16h4M25 21h4' "
                + "stroke='%2$s' stroke-width='2'/>"
                + "<rect x='7' y='7' width='18' height='18' rx='3' fill='%1$s'/>"
                + "<rect x='12' y='12' width='8' height='8' rx='1' fill='%3$s'/>"),
        FINS("<rect x='3' y='23' width='26' height='6' rx='1.5' fill='%3$s'/>"
                + "<rect x='4' y='5' width='3.5' height='18' fill='%1$s'/><rect x='10' y='5' width='3.5' height='18' fill='%1$s'/>"
                + "<rect x='16' y='5' width='3.5' height='18' fill='%1$s'/><rect x='22' y='5' width='3.5' height='18' fill='%1$s'/>"),
        LEAF("<path d='M5 27 C5 13 13 5 28 4 C27 19 19 27 5 27 Z' fill='%1$s'/>"
                + "<path d='M5 27 L22 10 M12 20 L12 14 M16 16 L20 16' fill='none' stroke='%3$s' stroke-width='1.8' stroke-linecap='round'/>"),
        DROP("<path d='M16 3 C13 9 6 15 6 20.5 A10 10 0 0 0 26 20.5 C26 15 19 9 16 3 Z' fill='%1$s'/>"
                + "<path d='M11 20 A5 5 0 0 0 15 25' fill='none' stroke='%2$s' stroke-width='2.2' stroke-linecap='round'/>"),
        GAS("<circle cx='11' cy='18' r='7' fill='%1$s'/><circle cx='20' cy='13' r='8' fill='%1$s'/>"
                + "<circle cx='22' cy='21' r='6' fill='%1$s'/><circle cx='18' cy='11' r='3' fill='%2$s' stroke='none'/>"),
        CANISTER("<rect x='13' y='2' width='6' height='4' rx='1' fill='#5b6370'/>"
                + "<rect x='7' y='5' width='18' height='25' rx='4' fill='#8a93a0'/>"
                + "<rect x='7' y='12' width='18' height='11' fill='%1$s'/>"
                + "<rect x='9' y='7' width='3' height='4' rx='1' fill='#c4cbd4' stroke='none'/>"),
        FUEL_ROD("<rect x='10' y='2' width='12' height='28' rx='3' fill='%1$s'/>"
                + "<rect x='10' y='7' width='12' height='3' fill='%3$s'/><rect x='10' y='22' width='12' height='3' fill='%3$s'/>"
                + "<rect x='13' y='11' width='2.5' height='10' rx='1' fill='%2$s' stroke='none'/>"),
        CELL("<rect x='5' y='5' width='22' height='22' rx='5' fill='#6a7380'/>"
                + "<circle cx='16' cy='16' r='7' fill='%1$s'/><circle cx='14' cy='14' r='2.5' fill='%2$s' stroke='none'/>"),
        BARREL("<rect x='7' y='3' width='18' height='26' rx='4' fill='%1$s'/>"
                + "<rect x='7' y='9' width='18' height='2.5' fill='%3$s'/><rect x='7' y='21' width='18' height='2.5' fill='%3$s'/>"
                + "<circle cx='16' cy='16' r='3' fill='#1a1d22' stroke='none'/>"),
        BULLET("<path d='M7 28V14Q7 8 10 5Q13 8 13 14V28Z' fill='%1$s'/><path d='M19 28V14Q19 8 22 5Q25 8 25 14V28Z' fill='%1$s'/>"
                + "<rect x='7' y='20' width='6' height='8' fill='%3$s'/><rect x='19' y='20' width='6' height='8' fill='%3$s'/>"),
        BOMB("<circle cx='15' cy='19' r='10' fill='%1$s'/>"
                + "<path d='M21 11 L25 6' stroke='#c4cbd4' stroke-width='2.5' stroke-linecap='round'/>"
                + "<circle cx='26' cy='5' r='2' fill='#f2a33a' stroke='none'/><circle cx='11' cy='15' r='3' fill='%2$s' stroke='none'/>"),
        ROCKET("<path d='M16 2 C22 7 23 15 21 23 H11 C9 15 10 7 16 2 Z' fill='%1$s'/>"
                + "<path d='M11 17 L6 25 L11 24 Z M21 17 L26 25 L21 24 Z' fill='%3$s'/>"
                + "<circle cx='16' cy='12' r='3' fill='%2$s'/><path d='M13 24 L16 30 L19 24 Z' fill='#f2a33a'/>"),
        FILTER("<circle cx='16' cy='16' r='12' fill='%3$s'/><circle cx='16' cy='16' r='8' fill='%1$s'/>"
                + "<path d='M10 13 H22 M10 16 H22 M10 19 H22 M13 10 V22 M16 8 V24 M19 10 V22' stroke='%3$s' stroke-width='1'/>"),
        BOX("<polygon points='16,2 28,9 28,23 16,30 4,23 4,9' fill='%1$s'/>");

        final String svg;

        Shape(String svg) {
            this.svg = svg;
        }
    }

    // first match wins (checked against the lower case display name), fluids: drop / gas
    private static final Object[][] SHAPES = {
            {"packaged", Shape.CANISTER}, {"empty canister", Shape.CANISTER}, {"empty fluid tank", Shape.CANISTER},
            {"pressure conversion", Shape.BLOCK}, {"fuel rod", Shape.FUEL_ROD}, {"control rod", Shape.FUEL_ROD},
            {"cell", Shape.CELL}, {"waste", Shape.BARREL}, {"pellet", Shape.CELL}, {"non-fissile", Shape.PILE},
            {"ingot", Shape.INGOT}, {"scrap", Shape.ORE}, {"ore", Shape.ORE}, {"limestone", Shape.ORE},
            {"compacted coal", Shape.BLOCK}, {"coal", Shape.ORE}, {"raw quartz", Shape.ORE}, {"sulfur", Shape.ORE},
            {"bauxite", Shape.ORE}, {"petroleum coke", Shape.PILE}, {"crystal", Shape.GEM}, {"diamond", Shape.GEM},
            {"trigon", Shape.GEM}, {"shard", Shape.GEM}, {"slug", Shape.GEM}, {"ficsonium", Shape.GEM},
            {"powder", Shape.PILE}, {"concrete", Shape.PILE}, {"silica", Shape.PILE}, {"pasta", Shape.PILE},
            {"resin", Shape.BLOCK}, {"plastic", Shape.BLOCK}, {"rubber", Shape.BLOCK},
            {"sheet", Shape.PLATE}, {"plating", Shape.PLATE}, {"plate", Shape.PLATE}, {"casing", Shape.FINS},
            {"rebar", Shape.ROD}, {"rod", Shape.ROD}, {"pipe", Shape.PIPE}, {"beam", Shape.BEAM},
            {"screw", Shape.SCREW}, {"wir", Shape.COIL}, {"cable", Shape.COIL}, {"frame", Shape.FRAME},
            {"rotor", Shape.GEAR}, {"stator", Shape.GEAR}, {"motor", Shape.GEAR}, {"engine", Shape.GEAR},
            {"battery", Shape.BATTERY}, {"heat sink", Shape.FINS}, {"cooling", Shape.FINS},
            {"circuit", Shape.CHIP}, {"computer", Shape.CHIP}, {"processor", Shape.CHIP}, {"limiter", Shape.CHIP},
            {"connector", Shape.CHIP}, {"server", Shape.CHIP}, {"control unit", Shape.CHIP}, {"oscillator", Shape.CHIP},
            {"director", Shape.CHIP}, {"filter", Shape.FILTER}, {"ammo", Shape.BULLET}, {"nobelisk", Shape.BOMB},
            {"rocket", Shape.ROCKET}, {"warp drive", Shape.ROCKET},
            {"leaves", Shape.LEAF}, {"wood", Shape.LEAF}, {"mycelia", Shape.LEAF}, {"biomass", Shape.LEAF},
            {"biofuel", Shape.LEAF}, {"fabric", Shape.LEAF}, {"remains", Shape.LEAF}, {"protein", Shape.LEAF},
            {"dna", Shape.LEAF},
    };

    static Shape shape(Resource resource) {
        String name = resource.getDisplayName().toLowerCase(Locale.ROOT);
        if (resource.isFluid()) {
            return name.contains("gas") || name.contains("photonic") ? Shape.GAS : Shape.DROP;
        }
        if (name.equals("uranium") || name.equals("sam")) {
            return Shape.ORE;
        }
        for (Object[] entry : SHAPES) {
            if (name.contains((String) entry[0])) {
                return (Shape) entry[1];
            }
        }
        return Shape.BOX;
    }

    // lighter (factor > 1, mixed with white) or darker (< 1) version of a color
    private static String shade(String hex, double factor) {
        StringBuilder out = new StringBuilder("#");
        for (int i = 1; i < 7; i += 2) {
            int v = Integer.parseInt(hex.substring(i, i + 2), 16);
            long s = factor >= 1 ? Math.round(v + (255 - v) * (factor - 1)) : Math.round(v * factor);
            out.append(String.format("%02x", Math.max(0, Math.min(255, s))));
        }
        return out.toString();
    }

    private static double luminance(String hex) {
        int r = Integer.parseInt(hex.substring(1, 3), 16);
        int g = Integer.parseInt(hex.substring(3, 5), 16);
        int b = Integer.parseInt(hex.substring(5, 7), 16);
        return 0.299 * r + 0.587 * g + 0.114 * b;
    }

    // "Iron Plate" -> "IP", "Coal" -> "Co", "Reinforced Iron Plate" -> "RI"
    private static String initials(Resource resource) {
        String[] words = Arrays.stream(resource.getDisplayName().split("[\\s-]+"))
                .filter(w -> !w.isEmpty() && Character.isLetterOrDigit(w.charAt(0)))
                .filter(w -> !w.equalsIgnoreCase("of") && !w.equalsIgnoreCase("the"))
                .toArray(String[]::new);
        if (words.length == 0) {
            return "?";
        }
        if (words.length == 1) {
            String w = words[0];
            return w.length() == 1 ? w.toUpperCase(Locale.ROOT) : w.substring(0, 1).toUpperCase(Locale.ROOT) + w.substring(1, 2).toLowerCase(Locale.ROOT);
        }
        return (words[0].substring(0, 1) + words[1].substring(0, 1)).toUpperCase(Locale.ROOT);
    }

    // pipe color of a fluid: the color of the material, very dark ones (crude oil) a bit lighter so the pipe stays
    // visible on the dark grid; null for items (belts keep their look)
    static String pipeColor(Resource resource) {
        if (!resource.isFluid()) {
            return null;
        }
        String c = color(resource);
        return luminance(c) < 60 ? shade(c, 1.3) : c;
    }

    private static String color(Resource resource) {
        String name = resource.getDisplayName().toLowerCase(Locale.ROOT);
        for (String[] entry : COLORS) {
            if (name.contains(entry[0])) {
                return entry[1];
            }
        }
        // stable color from the name for everything else
        float hue = Math.floorMod(resource.name().hashCode(), 360);
        java.awt.Color c = java.awt.Color.getHSBColor(hue / 360f, 0.45f, 0.75f);
        return String.format("#%02x%02x%02x", c.getRed(), c.getGreen(), c.getBlue());
    }

    private static boolean dark(String hex) {
        int r = Integer.parseInt(hex.substring(1, 3), 16);
        int g = Integer.parseInt(hex.substring(3, 5), 16);
        int b = Integer.parseInt(hex.substring(5, 7), 16);
        return 0.299 * r + 0.587 * g + 0.114 * b < 150;
    }

    private static boolean exists(String path) {
        return Icons.class.getResource("/META-INF/resources/" + path) != null;
    }

    private Icons() {
    }

}
