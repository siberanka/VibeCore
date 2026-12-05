package com.siberanka.vibecore.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class ConfigLineEditorTest {
    @Test
    void preservesCommentsIndentationAndCrlfWithUnicode() {
        String source = "# 👋\r\nmodules:\r\n    menu: false  # keep\r\npack:\r\n    host:\r\n      enabled: false\r\n";
        var edit = ConfigLineEditor.edit(source, List.of("modules", "menu"), true, before -> "true");
        assertEquals(source.replace("menu: false", "menu: true"), edit.content());
        assertEquals("false", edit.before());
        assertEquals("true", edit.after());
    }

    @Test
    void editsOnlyExactNestedPathAndPreservesLf() {
        String source = "modules:\n  enabled: false\npack:\n  enabled: false\n  host:\n    enabled: false  # keep";
        var edit = ConfigLineEditor.edit(source, List.of("pack", "host", "enabled"), true, before -> "true");
        assertEquals(source.replace("    enabled: false", "    enabled: true"), edit.content());
    }

    @Test
    void editsTopLevelLocale() {
        assertEquals("locale: tr # default\n", ConfigLineEditor.edit("locale: en # default\n",
                List.of("locale"), false, old -> "tr").content());
    }

    @Test
    void refusesMissingDuplicateNonBooleanAndAmbiguousAssignments() {
        for (String yaml : List.of("modules:\n  hud: false", "modules:\n  menu: false\n  'menu': true",
                "modules:\n  menu: false\nmodules:\n  menu: true", "modules:\n  menu: a-string",
                "modules:\n  menu: 'false'", "modules: {menu: false}", "modules:\n  menu:\n    false",
                "other: &defaults {menu: false}\nmodules:\n  <<: *defaults\n  menu: true",
                "modules: &modules\n  menu: true\nother: *modules")) {
            assertThrows(IllegalArgumentException.class,
                    () -> ConfigLineEditor.edit(yaml, List.of("modules", "menu"), true, old -> "true"), yaml);
        }
    }
}
