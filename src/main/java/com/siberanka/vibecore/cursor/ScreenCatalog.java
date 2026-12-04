package com.siberanka.vibecore.cursor;

import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.menu.MenuCatalog;
import com.siberanka.vibecore.project.DefinitionFiles;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.variable.VariableDefinition;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;

record ScreenCatalog(Map<Identifier, ScreenDefinition> screens) {
    ScreenCatalog {
        screens = Map.copyOf(screens);
    }

    static Result<ScreenCatalog> load(Path directory, Predicate<String> materialExists, Set<String> commands,
                                      Map<Identifier, VariableDefinition> variables) {
        List<Problem> problems = new ArrayList<>();
        Map<Identifier, ScreenDefinition> screens = new TreeMap<>();
        var documents = DefinitionFiles.read(directory.resolve("screens"), "screens", problems);
        if (documents.isEmpty()) {
            return problems.isEmpty() ? Result.accepted(new ScreenCatalog(screens)) : Result.rejected(problems);
        }
        // Menu IDs are checked against files even when the menu module is disabled.
        Set<Identifier> menus = DefinitionFiles.read(directory.resolve("menus"), "menus", new ArrayList<>()).keySet();
        for (var entry : documents.entrySet()) {
            var parsed = ScreenParser.parse(entry.getKey(), entry.getValue());
            problems.addAll(DefinitionFiles.label("screens", entry.getKey(), parsed.problems()));
            if (!parsed.isAccepted()) {
                continue;
            }
            ScreenDefinition screen = parsed.orThrow();
            String file = "screens/" + screen.id().path() + ".yml";
            for (ScreenDefinition.Element element : screen.elements()) {
                problems.addAll(MenuCatalog.checkReferences(file + " [" + element.key() + "]",
                        Arrays.asList(element.visible(), element.enabled()), element.click(),
                        variables, menus, materialExists, commands));
            }
            screens.put(screen.id(), screen);
        }
        return problems.isEmpty() ? Result.accepted(new ScreenCatalog(screens)) : Result.rejected(problems);
    }
}
