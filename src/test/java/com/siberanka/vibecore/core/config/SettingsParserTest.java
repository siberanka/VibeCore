package com.siberanka.vibecore.core.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SettingsParserTest {
    @Test
    void readsTheChatInputWindowAndItsBounds() {
        var document = new java.util.HashMap<String, Object>(valid());
        assertEquals(1500, SettingsParser.parse(document).orThrow().inputGraceMillis());
        document.put("chat-input", java.util.Map.of("grace-millis", 0));
        assertEquals(0, SettingsParser.parse(document).orThrow().inputGraceMillis());
        document.put("chat-input", java.util.Map.of("grace-millis", 60_000));
        assertFalse(SettingsParser.parse(document).isAccepted());
        document.put("chat-input", java.util.Map.of("window", 5));
        assertFalse(SettingsParser.parse(document).isAccepted());
    }


    private static Map<String, Object> valid() {
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("config-version", 1);
        document.put("locale", "tr");
        document.put("modules", Map.of("menu", true, "hud", false));
        document.put("workers", Map.of("threads", 3, "queue-capacity", 32));
        return document;
    }

    private static Set<String> codes(Result<?> result) {
        return Set.copyOf(result.problems().stream().map(Problem::code).toList());
    }

    @Test
    void acceptsCompleteDocument() {
        CoreSettings settings = SettingsParser.parse(valid()).orThrow();
        assertEquals("tr", settings.defaultLocale());
        assertEquals(Set.of(ModuleId.MENU), settings.enabledModules());
        assertEquals(new CoreSettings.WorkerSettings(3, 32), settings.workers());
    }

    @Test
    void reportsEveryProblemInOnePass() {
        Map<String, Object> document = valid();
        document.put("locale", "de");
        document.put("modules", Map.of("menu", "yes", "typo", true));
        document.put("workers", Map.of("threads", 0, "queue-capacity", 1.5));
        document.put("unexpected", 1);

        Result<CoreSettings> result = SettingsParser.parse(document);

        assertFalse(result.isAccepted());
        List<String> paths = result.problems().stream().map(Problem::path).toList();
        assertTrue(paths.containsAll(List.of("locale", "modules.menu", "modules.typo",
                "workers.threads", "workers.queue-capacity", "unexpected")), paths.toString());
    }

    @Test
    void rejectsMissingAndFutureVersions() {
        Map<String, Object> missing = valid();
        missing.remove("config-version");
        assertTrue(codes(SettingsParser.parse(missing)).contains("missing"));

        Map<String, Object> future = valid();
        future.put("config-version", CoreSettings.CURRENT_VERSION + 1);
        assertTrue(codes(SettingsParser.parse(future)).contains("future-version"));
    }

    @Test
    void commandAllowListRefusesOperatorCommands() {
        Map<String, Object> document = valid();
        document.put("actions", Map.of("allowed-commands", List.of("Give", "eco")));
        assertEquals(Set.of("give", "eco"), SettingsParser.parse(document).orThrow().allowedCommands());

        document.put("actions", Map.of("allowed-commands", List.of("give", "op", "bad command")));
        assertEquals(Set.of("forbidden", "format"), codes(SettingsParser.parse(document)));
    }

    @Test
    void packDeliveryNeedsHttpsAndAnExplicitPolicy() {
        Map<String, Object> document = valid();
        document.put("pack", Map.of("url", "https://cdn.example.org/vibecore.zip", "send-on-join", true,
                "on-decline", "kick"));
        CoreSettings.PackDelivery delivery = SettingsParser.parse(document).orThrow().packDelivery();
        assertTrue(delivery.sendOnJoin());
        assertTrue(delivery.kickOnDecline());
        assertFalse(delivery.required());

        document.put("pack", Map.of("url", "http://insecure.example/pack.zip", "on-decline", "ban"));
        assertEquals(Set.of("format"), codes(SettingsParser.parse(document)));
        assertEquals(2, SettingsParser.parse(document).problems().size());
    }

    @Test
    void packHostIsOffByDefaultAndValidated() {
        CoreSettings.PackHost off = SettingsParser.parse(valid()).orThrow().packDelivery().host();
        assertFalse(off.enabled());
        assertEquals(CoreSettings.PackHost.OFF, off);

        Map<String, Object> document = valid();
        document.put("pack", Map.of("host", Map.of("enabled", true, "bind", "127.0.0.1", "port", 9000,
                "public-url", "http://play.example.com:9000/", "requests-per-minute", 10, "max-concurrent", 2,
                "request-timeout-seconds", 30)));
        CoreSettings.PackHost host = SettingsParser.parse(document).orThrow().packDelivery().host();
        assertEquals(new CoreSettings.PackHost(true, "127.0.0.1", 9000, "http://play.example.com:9000", 10, 2, 30), host);

        document.put("pack", Map.of("host", Map.of("enabled", true)));
        assertEquals(Set.of("missing"), codes(SettingsParser.parse(document)));

        document.put("pack", Map.of("host", Map.of("enabled", true, "port", 80, "bind", "example.com",
                "public-url", "ftp://x.example", "requests-per-minute", 0, "max-concurrent", 100,
                "request-timeout-seconds", 1, "extra", 1)));
        Result<CoreSettings> bad = SettingsParser.parse(document);
        assertEquals(Set.of("range", "format", "scheme", "unknown-key"), codes(bad));
        assertEquals(7, bad.problems().size());
    }

    @Test
    void rejectedCandidateKeepsActiveState() {
        CoreSettings first = SettingsParser.parse(valid()).orThrow();
        ActiveState<CoreSettings> state = new ActiveState<>(first);

        Map<String, Object> broken = valid();
        broken.put("workers", Map.of("threads", 99));
        state.offer(SettingsParser.parse(broken));

        assertEquals(first, state.get());
        assertEquals(1, state.revision().revision());

        Map<String, Object> changed = valid();
        changed.put("locale", "en");
        state.offer(SettingsParser.parse(changed));
        assertEquals("en", state.get().defaultLocale());
        assertEquals(2, state.revision().revision());
    }

    @Test
    void shopTimeZoneDefaultsToTheSystemZoneAndAcceptsZoneNames() {
        assertEquals(java.time.ZoneId.systemDefault(), SettingsParser.parse(valid()).orThrow().shop().zone());
        Map<String, Object> document = valid();
        document.put("shop", Map.of("timezone", "Europe/Istanbul"));
        assertEquals(java.time.ZoneId.of("Europe/Istanbul"), SettingsParser.parse(document).orThrow().shop().zone());
        document.put("shop", Map.of("timezone", "UTC+03:00"));
        assertEquals(java.time.ZoneId.of("UTC+03:00"), SettingsParser.parse(document).orThrow().shop().zone());
        document.put("shop", Map.of("timezone", "system"));
        assertEquals(java.time.ZoneId.systemDefault(), SettingsParser.parse(document).orThrow().shop().zone());
    }

    @Test
    void shopTimeZoneProblemsAreReportedWithPaths() {
        Map<String, Object> document = valid();
        document.put("shop", Map.of("timezone", "Mars/Olympus"));
        Result<CoreSettings> result = SettingsParser.parse(document);
        assertFalse(result.isAccepted());
        assertEquals("shop.timezone", result.problems().getFirst().path());
        document.put("shop", Map.of("timezone", "UTC", "extra", 1));
        assertFalse(SettingsParser.parse(document).isAccepted());
    }
}
