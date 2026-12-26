package com.siberanka.vibecore.editor;

import com.siberanka.vibecore.core.io.AtomicFiles;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.pack.Coverage;
import com.siberanka.vibecore.pack.DesignHistory;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.TreeMap;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The one way editor changes reach the live design: validate, apply with a
 * recorded revision, reload, and put the previous revision back when the
 * reload refuses a file. Call it from one thread.
 */
public final class DesignEditor {

    private static final long MAX_AUDIT_BYTES = 1024 * 1024;

    /** How an apply or a restore ended. */
    public enum Status { APPLIED, UNCHANGED, CONFLICT, INVALID, COMMANDS, ADMIN, CONFIRM, ROLLED_BACK, NO_REVISION }

    /**
     * @param details  file paths for a conflict or refused commands
     * @param problems why the files are invalid or were refused by the reload
     * @param token    to repeat with an apply that needs confirmation
     */
    public record Outcome(Status status, List<String> details, List<Problem> problems, String token, int revision) {
        static Outcome of(Status status) {
            return new Outcome(status, List.of(), List.of(), "", 0);
        }

        static Outcome files(Status status, List<String> details) {
            return new Outcome(status, details, List.of(), "", 0);
        }

        static Outcome problems(Status status, List<Problem> problems) {
            return new Outcome(status, List.of(), problems, "", 0);
        }
    }

    private final Path data;
    private final Path work;
    private final DraftStore drafts;
    private final DesignHistory history;
    private final Function<Path, List<Problem>> validator;
    private final Supplier<List<Problem>> reload;
    private final BooleanSupplier commandsAllowed;

    /**
     * @param validator problems of a folder laid out like the data folder
     * @param reload    reloads the live files and returns what was refused
     */
    public DesignEditor(Path dataFolder, Function<Path, List<Problem>> validator, Supplier<List<Problem>> reload,
                        BooleanSupplier commandsAllowed) {
        this.data = dataFolder.toAbsolutePath().normalize();
        this.work = data.resolve("data").resolve("editor");
        this.drafts = new DraftStore(data);
        this.history = new DesignHistory(data, "data/editor/history", Coverage.DESIGN);
        this.validator = validator;
        this.reload = reload;
        this.commandsAllowed = commandsAllowed;
    }

    /** Whether {@code editor.allow-command-effects} is on. */
    public boolean commandsAllowed() {
        return commandsAllowed.getAsBoolean();
    }

    public DraftStore drafts() {
        return drafts;
    }

    public DesignHistory history() {
        return history;
    }

    public List<DesignDiff.File> diff(String draft) throws IOException {
        Map<String, byte[]> live = history.files();
        return drafts.changes(draft).stream()
                .map(change -> DesignDiff.of(change.path(), live.get(change.path()), change.content())).toList();
    }

    /** The live files with the draft's changes applied. */
    private Map<String, byte[]> candidate(Map<String, byte[]> live, List<DraftStore.Change> changes) {
        Map<String, byte[]> files = new TreeMap<>(live);
        for (DraftStore.Change change : changes) {
            if (change.content() == null) {
                files.remove(change.path());
            } else {
                files.put(change.path(), change.content());
            }
        }
        return files;
    }

    public List<Problem> validate(String draft) throws IOException {
        return check(candidate(history.files(), drafts.changes(draft)));
    }

    private List<Problem> check(Map<String, byte[]> files) throws IOException {
        Path shadow = work.resolve("check");
        DraftStore.deleteTree(shadow);
        try {
            Files.createDirectories(shadow);
            for (Map.Entry<String, byte[]> file : files.entrySet()) {
                DraftStore.copy(shadow, file.getKey(), file.getValue());
            }
            return validator.apply(shadow);
        } finally {
            DraftStore.deleteTree(shadow);
        }
    }

    /**
     * Applies a draft and removes it. Sensitive changes and removed files need
     * the token of a first attempt, which holds only for that exact content.
     *
     * @param admin whether the actor may change command effects
     */
    public Outcome apply(String draft, String token, String actor, boolean admin) throws IOException {
        Map<String, byte[]> live = history.files();
        List<DraftStore.Change> changes = drafts.changes(draft);
        if (changes.isEmpty()) {
            return Outcome.of(Status.UNCHANGED);
        }
        List<String> conflicts = drafts.conflicts(draft, live);
        if (!conflicts.isEmpty()) {
            return audit(actor, "apply " + draft, Outcome.files(Status.CONFLICT, conflicts));
        }
        Map<String, byte[]> candidate = candidate(live, changes);
        List<Problem> problems = check(candidate);
        if (!problems.isEmpty()) {
            return audit(actor, "apply " + draft, Outcome.problems(Status.INVALID, problems));
        }
        Outcome refusal = guard(live, candidate, admin);
        if (refusal != null) {
            return audit(actor, "apply " + draft, refusal);
        }
        StringBuilder content = new StringBuilder();
        List<String> look = new ArrayList<>();
        for (DraftStore.Change change : changes) {
            content.append(change.path()).append(' ')
                    .append(change.content() == null ? "-" : DraftStore.hash(change.content())).append('\n');
            DesignDiff.File diff = DesignDiff.of(change.path(), live.get(change.path()), change.content());
            if (change.content() == null || !diff.sensitive().isEmpty()) {
                look.add(change.path());
            }
        }
        String expected = DraftStore.hash(content.toString().getBytes(StandardCharsets.UTF_8)).substring(0, 8);
        if (!look.isEmpty() && !expected.equals(token)) {
            return new Outcome(Status.CONFIRM, look, List.of(), expected, 0);
        }

        history.record(history.capture());
        int previous = currentRevision();
        write(changes);
        history.record(history.capture());
        int applied = currentRevision();
        List<Problem> refused = reload.get();
        if (!refused.isEmpty()) {
            history.revert(previous);
            reload.get();
            return audit(actor, "apply " + draft, Outcome.problems(Status.ROLLED_BACK, refused));
        }
        drafts.delete(draft);
        return audit(actor, "apply " + draft + " " + content.toString().strip().replace('\n', ';'),
                new Outcome(Status.APPLIED, changes.stream().map(DraftStore.Change::path).toList(), List.of(), "",
                        applied));
    }

    /** A step through the editor history; returns the revision it moved to. */
    public interface Step {
        OptionalInt apply(DesignHistory history) throws IOException;
    }

    /** Restores a revision with the same checks as an apply. */
    public Outcome restore(Step step, String actor, String label, boolean admin) throws IOException {
        history.record(history.capture());
        int previous = currentRevision();
        Map<String, byte[]> before = history.files();
        OptionalInt moved = step.apply(history);
        if (moved.isEmpty()) {
            return Outcome.of(Status.NO_REVISION);
        }
        Outcome refusal = guard(before, history.files(), admin);
        if (refusal != null) {
            history.revert(previous);
            return audit(actor, label, refusal);
        }
        List<Problem> refused = reload.get();
        if (!refused.isEmpty()) {
            history.revert(previous);
            reload.get();
            return audit(actor, label, Outcome.problems(Status.ROLLED_BACK, refused));
        }
        return audit(actor, label, new Outcome(Status.APPLIED, List.of(), List.of(), "", moved.getAsInt()));
    }

    /** Why a change that bears on command effects may not happen, or null when it may. */
    private Outcome guard(Map<String, byte[]> before, Map<String, byte[]> after, boolean admin) {
        List<String> files = CommandGuard.affected(before, after);
        if (files.isEmpty() || admin && commandsAllowed.getAsBoolean()) {
            return null;
        }
        return Outcome.files(commandsAllowed.getAsBoolean() ? Status.ADMIN : Status.COMMANDS, files);
    }

    private int currentRevision() throws IOException {
        return history.revisions().stream().filter(DesignHistory.Revision::current)
                .mapToInt(DesignHistory.Revision::number).findFirst().orElse(0);
    }

    /** Writes every change or none: the old files are kept in a journal until all are written. */
    private void write(List<DraftStore.Change> changes) throws IOException {
        Path journal = work.resolve("journal");
        DraftStore.deleteTree(journal);
        StringBuilder manifest = new StringBuilder();
        for (DraftStore.Change change : changes) {
            Path live = AtomicFiles.resolveContained(data, change.path());
            boolean existed = Files.isRegularFile(live, LinkOption.NOFOLLOW_LINKS);
            if (existed) {
                AtomicFiles.write(AtomicFiles.resolveContained(journal.resolve("files"), change.path()),
                        Files.readAllBytes(live));
            }
            manifest.append(existed ? "1 " : "0 ").append(change.path()).append('\n');
        }
        // the journal counts from here on
        AtomicFiles.writeString(journal.resolve("manifest"), manifest.toString());
        try {
            for (DraftStore.Change change : changes) {
                Path live = AtomicFiles.resolveContained(data, change.path());
                if (change.content() == null) {
                    Files.deleteIfExists(live);
                } else {
                    AtomicFiles.write(live, change.content());
                }
            }
        } catch (IOException failure) {
            recover(data);
            throw failure;
        }
        Files.delete(journal.resolve("manifest"));
        DraftStore.deleteTree(journal);
    }

    /**
     * Puts back the files of an apply that did not finish, for example after a
     * crash; run it before anything reads the design files.
     *
     * @return the number of files restored
     */
    public static int recover(Path dataFolder) throws IOException {
        Path data = dataFolder.toAbsolutePath().normalize();
        Path journal = data.resolve("data").resolve("editor").resolve("journal");
        Path manifest = journal.resolve("manifest");
        int restored = 0;
        if (Files.isRegularFile(manifest, LinkOption.NOFOLLOW_LINKS)) {
            for (String line : Files.readString(manifest).split("\n")) {
                if (line.length() < 3 || !Coverage.DESIGN.covers(line.substring(2))) {
                    continue;
                }
                String path = line.substring(2);
                Path live = AtomicFiles.resolveContained(data, path);
                if (line.startsWith("1 ")) {
                    AtomicFiles.write(live, Files.readAllBytes(
                            AtomicFiles.resolveContained(journal.resolve("files"), path)));
                } else {
                    Files.deleteIfExists(live);
                }
                restored++;
            }
            Files.delete(manifest);
        }
        DraftStore.deleteTree(journal);
        return restored;
    }

    /** Appends one line to {@code data/editor-audit.log}. */
    public void note(String actor, String action) {
        try {
            Path log = data.resolve("data").resolve("editor-audit.log");
            Files.createDirectories(log.getParent());
            if (Files.exists(log, LinkOption.NOFOLLOW_LINKS) && Files.size(log) > MAX_AUDIT_BYTES) {
                Files.move(log, log.resolveSibling("editor-audit.log.1"), StandardCopyOption.REPLACE_EXISTING);
            }
            String line = Instant.now().truncatedTo(ChronoUnit.SECONDS) + " " + actor + " "
                    + action.replaceAll("[\\p{Cntrl}]", " ") + "\n";
            Files.writeString(log, line, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException failure) {
            java.util.logging.Logger.getLogger("VibeCore").warning("Editor audit log not written: "
                    + failure.getClass().getSimpleName());
        }
    }

    private Outcome audit(String actor, String action, Outcome outcome) {
        note(actor, action + " -> " + outcome.status() + (outcome.revision() > 0 ? " r" + outcome.revision() : ""));
        return outcome;
    }
}
