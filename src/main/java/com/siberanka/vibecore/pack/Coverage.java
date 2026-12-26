package com.siberanka.vibecore.pack;

import java.util.ArrayList;
import java.util.List;

/**
 * The files a design history covers: a list of areas, each a folder ending in
 * {@code /} with a file suffix, or one exact file.
 */
public record Coverage(List<Area> areas) {

    /** One covered folder or file; {@code suffix} is empty for an exact file. */
    public record Area(String path, String suffix) {
        boolean covers(String name) {
            return path.endsWith("/") ? name.startsWith(path) && name.endsWith(suffix) : name.equals(path);
        }
    }

    /** The pack design, which is all that revisions without a coverage entry held. */
    public static final Coverage PACK = new Coverage(List.of(new Area("badges/", ".yml"),
            new Area("assets/pack.yml", ""), new Area("assets/images/", ".png"), new Area("assets/images/", ".gif")));

    /** Every design file the editor works on. */
    public static final Coverage DESIGN = new Coverage(List.of(new Area("menus/", ".yml"), new Area("shops/", ".yml"),
            new Area("huds/", ".yml"), new Area("popups/", ".yml"), new Area("screens/", ".yml"),
            new Area("holograms/", ".yml"), new Area("badges/", ".yml"), new Area("variables.yml", ""),
            new Area("assets/pack.yml", ""), new Area("assets/images/", ".png"), new Area("assets/images/", ".gif")));

    public Coverage {
        areas = List.copyOf(areas);
    }

    public boolean covers(String name) {
        return areas.stream().anyMatch(area -> area.covers(name));
    }

    /** The top-level folders and files to look through. */
    List<String> roots() {
        return areas.stream().map(area -> area.path().split("/")[0]).distinct().toList();
    }

    String text() {
        StringBuilder text = new StringBuilder();
        areas.forEach(area -> text.append(area.path()).append(' ').append(area.suffix()).append('\n'));
        return text.toString();
    }

    static Coverage parse(String text) {
        List<Area> areas = new ArrayList<>();
        for (String line : text.split("\n")) {
            int space = line.indexOf(' ');
            if (space > 0) {
                areas.add(new Area(line.substring(0, space), line.substring(space + 1)));
            }
        }
        return new Coverage(areas);
    }
}
