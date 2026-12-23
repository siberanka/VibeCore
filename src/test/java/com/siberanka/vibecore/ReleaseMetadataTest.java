package com.siberanka.vibecore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Keeps the manifest, the documented permissions and the two version numbers in step with the code. */
class ReleaseMetadataTest {

    private static Set<String> matches(String text, String pattern) {
        Set<String> found = new TreeSet<>();
        var matcher = Pattern.compile(pattern, Pattern.MULTILINE).matcher(text);
        while (matcher.find()) {
            found.add(matcher.group(1));
        }
        return found;
    }

    private static String read(String path) throws IOException {
        return Files.readString(Path.of(path), StandardCharsets.UTF_8);
    }

    @Test
    void everyPermissionUsedIsDeclaredAndDocumented() throws IOException {
        Set<String> used = new TreeSet<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(path -> path.toString().endsWith(".java")).toList()) {
                used.addAll(matches(Files.readString(file), "\"(vibecore\\.[a-z][a-z.]*)\""));
            }
        }
        Set<String> declared = matches(read("src/main/resources/plugin.yml"), "^  (vibecore\\.[a-z.]+):");
        assertTrue(declared.containsAll(used), () -> "undeclared: " + used + " / " + declared);
        String readme = read("README.md");
        assertEquals(List.of(), declared.stream().filter(node -> !readme.contains(node)).toList());
    }

    @Test
    void pluginAndExpansionCarryTheSameVersion() throws IOException {
        String own = "<artifactId>vibecore(?:-placeholderapi)?</artifactId>\\s*<version>([^<]+)</version>";
        Set<String> plugin = matches(read("pom.xml"), own);
        assertEquals(1, plugin.size());
        assertEquals(plugin, matches(read("extensions/placeholderapi/pom.xml"), own));
        assertEquals(plugin, matches(read(
                "extensions/placeholderapi/src/main/java/com/siberanka/vibecore/papi/VibeCoreExpansion.java"),
                "return \"([0-9]+\\.[0-9]+\\.[0-9]+[^\"]*)\";"));
    }
}
