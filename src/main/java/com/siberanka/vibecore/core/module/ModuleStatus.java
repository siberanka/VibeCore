package com.siberanka.vibecore.core.module;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Snapshot of a module's state and the reason for it. */
public record ModuleStatus(ModuleId id, ModuleState state, boolean experimental, String reason) {

    public ModuleStatus {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(reason, "reason");
    }

    private static final Map<String, String> REASONS = Map.of(
            "running", "running",
            "disabled in configuration", "disabled",
            "not available in this build", "not-available",
            "stopped", "stopped",
            "not configured", "not-configured",
            "variables are not loaded", "no-variables",
            "Floodgate is not installed on this server", "no-floodgate");
    private static final List<String> FAILURES = List.of("start-up failed: ");

    /** The message of the reason, so it can be shown in the reader's language. */
    public Optional<String> reasonKey() {
        if (FAILURES.stream().anyMatch(reason::startsWith)) {
            return Optional.of("status.reason.start-failed");
        }
        return Optional.ofNullable(REASONS.get(reason)).map(key -> "status.reason." + key);
    }

    /** What follows the fixed part of a failure reason: the kind of error. */
    public String reasonDetail() {
        return FAILURES.stream().filter(reason::startsWith).map(prefix -> reason.substring(prefix.length()))
                .findFirst().orElse("");
    }
}
