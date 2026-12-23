package com.siberanka.vibecore.core.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.siberanka.vibecore.core.validation.Problem;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** YAML files may come from third parties, so their size after expanding aliases is bounded too. */
class YamlExpansionTest {

    @TempDir
    Path folder;

    private Object read(String yaml, List<Problem> problems) throws IOException {
        Path file = folder.resolve("file.yml");
        Files.writeString(file, yaml);
        return CoreStateLoader.readYaml(file, "file.yml", problems);
    }

    private static String multiplied(int levels) {
        StringBuilder yaml = new StringBuilder("l0: &l0 {a: 1, b: 2, c: 3}\n");
        for (int level = 1; level <= levels; level++) {
            yaml.append('l').append(level).append(": &l").append(level).append(" {");
            for (int ref = 0; ref < 8; ref++) {
                yaml.append(ref == 0 ? "" : ", ").append('k').append(ref).append(": *l").append(level - 1);
            }
            yaml.append("}\n");
        }
        return yaml.toString();
    }

    @Test
    void multipliedAliasesAreRejected() throws IOException {
        List<Problem> problems = new ArrayList<>();
        assertNull(read(multiplied(6), problems));
        assertFalse(problems.isEmpty());
    }

    @Test
    void multipliedAliasesInsideListsAreRejected() throws IOException {
        StringBuilder yaml = new StringBuilder("l0: &l0 [1, 2, 3, 4, 5, 6, 7, 8]\n");
        for (int level = 1; level <= 9; level++) {
            yaml.append('l').append(level).append(": &l").append(level).append(" [");
            yaml.append(("*l" + (level - 1) + ", ").repeat(7)).append("*l").append(level - 1).append("]\n");
        }
        List<Problem> problems = new ArrayList<>();
        assertNull(read(yaml.toString(), problems));
        assertFalse(problems.isEmpty());
    }

    @Test
    void selfReferencingAliasesAreRejected() throws IOException {
        for (String yaml : List.of("a: &a {b: *a}\n", "a: &a [*a]\n", "&a {b: *a}\n", "? &a [*a]\n: 1\n")) {
            List<Problem> problems = new ArrayList<>();
            assertNull(read(yaml, problems), yaml);
            assertFalse(problems.isEmpty(), yaml);
        }
    }

    @Test
    void serialisedObjectsAreRejected() throws IOException {
        List<Problem> problems = new ArrayList<>();
        assertNull(read("a: {'==': org.bukkit.util.Vector, x: 1, y: 2, z: 3}\n", problems));
        assertFalse(problems.isEmpty());
    }

    @Test
    void ordinaryAliasesStillWork() throws IOException {
        List<Problem> problems = new ArrayList<>();
        assertNotNull(read("base: &base {name: a, lore: [x, y]}\none: *base\ntwo: *base\n", problems),
                problems::toString);
    }

    @Test
    void anEmptyKeyIsAProblemRatherThanAnException() throws IOException {
        List<Problem> problems = new ArrayList<>();
        assertNull(read("'': {a: 1}\n", problems));
        assertFalse(problems.isEmpty());
    }
}
