package com.siberanka.vibecore.cursor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.variable.VariableDefinition;
import com.siberanka.vibecore.variable.VariableFile;
import com.siberanka.vibecore.variable.VariableScope;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ScreenCatalogTest {
    @TempDir
    Path directory;

    @Test
    void loadsTheBundledExampleWithItsSessionCounter() throws IOException {
        copy("variables.yml");
        copy("menus/example.yml");
        copy("screens/example.yml");
        Map<Identifier, VariableDefinition> variables = VariableFile.load(directory.resolve("variables.yml")).orThrow()
                .stream().collect(Collectors.toMap(VariableDefinition::key, definition -> definition));
        var catalog = ScreenCatalog.load(directory, key -> true, Set.of(), variables);
        assertTrue(catalog.isAccepted(), catalog.problems().toString());
        assertEquals(3, catalog.orThrow().screens().get(new Identifier("vibecore", "example")).elements().size());
        assertEquals(VariableScope.PERSISTENT_PLAYER, variables.get(new Identifier("vibecore", "example/clicks")).scope());
    }

    @Test
    void reportsReferencesAndSchemaErrorsAcrossFiles() throws IOException {
        Path folder = Files.createDirectory(directory.resolve("screens"));
        Files.writeString(folder.resolve("invalid.yml"), "schema-version: 99\n");
        Files.writeString(folder.resolve("refs.yml"), """
                schema-version: 1
                width: 2
                height: 2
                distance: 2
                elements:
                  - key: front
                    x: 0
                    y: 0
                    width: 1
                    height: 1
                    text: Test
                    click:
                      - add: {var: missing, amount: 1}
                      - emit: {type: open, menu: missing}
                      - emit: {type: command, as: console, run: "give <player> diamond 1"}
                """);
        var catalog = ScreenCatalog.load(directory, key -> true, Set.of(), Map.of());
        assertTrue(catalog.problems().stream().anyMatch(problem -> problem.path().startsWith("screens/invalid.yml")));
        List<String> referenceCodes = catalog.problems().stream()
                .filter(problem -> problem.path().startsWith("screens/refs.yml")).map(Problem::code).toList();
        assertTrue(referenceCodes.containsAll(Set.of("not-allowed", "unknown-menu", "unknown-variable")));
    }

    private void copy(String resource) throws IOException {
        Path target = directory.resolve(resource);
        Files.createDirectories(target.getParent());
        try (InputStream stream = Objects.requireNonNull(getClass().getClassLoader().getResourceAsStream(resource))) {
            Files.copy(stream, target);
        }
    }
}
