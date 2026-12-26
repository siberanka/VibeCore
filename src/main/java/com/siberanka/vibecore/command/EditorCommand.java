package com.siberanka.vibecore.command;

import com.siberanka.vibecore.VibeCorePlugin;
import com.siberanka.vibecore.core.io.AtomicFiles;
import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.text.Messages;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.editor.MenuFile;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.editor.DesignCode;
import com.siberanka.vibecore.editor.ImportBuffer;
import com.siberanka.vibecore.editor.WebEditorFiles;
import com.siberanka.vibecore.editor.DesignDiff;
import com.siberanka.vibecore.editor.DesignEditor;
import com.siberanka.vibecore.editor.DraftStore;
import com.siberanka.vibecore.editor.EditorModule;
import com.siberanka.vibecore.pack.DesignHistory;
import java.io.IOException;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** {@code /vibecore editor}: drafts, their diff and apply, and the editor history. */
final class EditorCommand {

    static final String USE = "vibecore.editor.use";
    private static final String EDIT = "vibecore.editor.edit";
    private static final String APPLY = "vibecore.editor.apply";
    private static final String ADMIN = "vibecore.editor.admin";

    private static final int PROBLEMS_SHOWN = 8;
    private static final int LINES_SHOWN = 8;
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    /** What each action needs besides {@link #USE}. */
    private static final Map<String, String> ACTIONS = Map.ofEntries(Map.entry("drafts", USE),
            Map.entry("new", EDIT), Map.entry("status", USE), Map.entry("diff", USE), Map.entry("validate", USE),
            Map.entry("apply", APPLY), Map.entry("rebase", EDIT), Map.entry("discard", EDIT),
            Map.entry("history", USE), Map.entry("undo", APPLY), Map.entry("redo", APPLY),
            Map.entry("revert", APPLY), Map.entry("menu", EDIT), Map.entry("title", EDIT),
            Map.entry("rows", EDIT), Map.entry("shop", EDIT), Map.entry("hologram", EDIT),
            Map.entry("badge", EDIT), Map.entry("screen", EDIT), Map.entry("import", EDIT),
            Map.entry("inbox", EDIT));

    private final VibeCorePlugin plugin;
    private final Messages messages;
    private final ImportBuffer parts = new ImportBuffer(System::currentTimeMillis);

    EditorCommand(VibeCorePlugin plugin, Messages messages) {
        this.plugin = plugin;
        this.messages = messages;
    }

    void execute(CommandSender sender, String[] args) {
        Optional<EditorModule> module = plugin.modules().running(ModuleId.EDITOR, EditorModule.class);
        if (module.isEmpty()) {
            messages.send(sender, "editor.disabled");
            return;
        }
        String action = args.length == 0 ? "drafts" : args[0].toLowerCase(Locale.ROOT);
        String needed = ACTIONS.get(action);
        if (needed == null) {
            messages.send(sender, "editor.usage");
            return;
        }
        if (!sender.hasPermission(needed)) {
            messages.send(sender, "command.no-permission");
            return;
        }
        DesignEditor editor = module.get().editor();
        try {
            switch (action) {
                case "drafts" -> {
                    List<String> names = editor.drafts().names();
                    messages.send(sender, "editor.drafts", "list", names.isEmpty() ? "-" : String.join(", ", names));
                }
                case "history" -> history(sender, editor);
                case "undo" -> restore(sender, editor, DesignHistory::undo, "undo");
                case "redo" -> restore(sender, editor, DesignHistory::redo, "redo");
                case "revert" -> {
                    if (args.length != 2 || !args[1].matches("r?[0-9]{1,8}")) {
                        messages.send(sender, "editor.usage");
                        return;
                    }
                    int number = Integer.parseInt(args[1].replace("r", ""));
                    restore(sender, editor, history -> history.revert(number), "revert " + number);
                }
                case "menu", "title", "rows" -> menu(sender, module.get(), action, args);
                case "shop", "hologram", "badge", "screen" -> form(sender, module.get(), action, args);
                case "import" -> importCode(sender, editor, args);
                case "inbox" -> {
                    List<String> files = web().inbox();
                    messages.send(sender, "editor.import.inbox",
                            "list", files.isEmpty() ? "-" : String.join(", ", files));
                }
                default -> draft(sender, editor, action, args);
            }
        } catch (IOException | IllegalArgumentException failure) {
            plugin.getLogger().log(Level.WARNING, "Editor command failed", failure);
            messages.send(sender, "editor.failed");
        }
    }

    private WebEditorFiles web() {
        return new WebEditorFiles(plugin.getDataFolder().toPath());
    }

    /**
     * {@code import [draft] <code>}, {@code import [draft] part i/n <chunk>} and {@code import [draft] file <name>}.
     * The result is only ever a draft: it goes live through the normal review and apply.
     */
    private void importCode(CommandSender sender, DesignEditor editor, String[] args) throws IOException {
        int next = 1;
        String draft = null;
        if (args.length > 1 && !args[1].startsWith("VC") && !args[1].equals("part") && !args[1].equals("file")) {
            draft = args[1].toLowerCase(Locale.ROOT);
            next = 2;
            if (!DraftStore.validName(draft)) {
                messages.send(sender, "editor.name");
                return;
            }
        }
        if (args.length <= next) {
            messages.send(sender, "editor.import.usage");
            return;
        }
        try {
            if (args[next].equals("file")) {
                if (args.length != next + 2) {
                    messages.send(sender, "editor.import.usage");
                    return;
                }
                WebEditorFiles web = web();
                if (into(sender, editor, draft, web.read(args[next + 1]))) {
                    web.done(args[next + 1]);
                }
            } else if (args[next].equals("part")) {
                if (args.length < next + 3 || !args[next + 1].matches("[0-9]{1,3}/[0-9]{1,3}")) {
                    messages.send(sender, "editor.import.usage");
                    return;
                }
                String[] of = args[next + 1].split("/");
                String key = owner(sender);
                String code = parts.add(key, Integer.parseInt(of[0]), Integer.parseInt(of[1]),
                        String.join("", Arrays.copyOfRange(args, next + 2, args.length)));
                if (code == null) {
                    messages.send(sender, "editor.import.part", "part", of[0], "total", of[1],
                            "count", Integer.toString(parts.received(key)));
                } else {
                    into(sender, editor, draft, DesignCode.decode(code));
                }
            } else {
                into(sender, editor, draft, DesignCode.decode(String.join("",
                        Arrays.copyOfRange(args, next, args.length))));
            }
        } catch (DesignCode.Refused refused) {
            messages.send(sender, "editor.import.refused", "reason", refused.getMessage());
        }
    }

    private boolean into(CommandSender sender, DesignEditor editor, String draft, Map<String, byte[]> files)
            throws IOException {
        DraftStore drafts = editor.drafts();
        String name = draft == null ? WebEditorFiles.freeDraft(drafts) : draft;
        if (!drafts.exists(name)) {
            if (drafts.names().size() >= DraftStore.MAX_DRAFTS) {
                messages.send(sender, "editor.import.full");
                return false;
            }
            drafts.create(name, owner(sender));
        } else if (!mayChange(sender, drafts, name)) {
            messages.send(sender, "editor.owner");
            return false;
        }
        for (Map.Entry<String, byte[]> file : files.entrySet()) {
            drafts.write(name, file.getKey(), file.getValue());
        }
        editor.note(actor(sender), "import " + name + " " + String.join(",", files.keySet()));
        messages.send(sender, "editor.import.done", "draft", name, "files", String.join(", ", files.keySet()));
        return true;
    }

    private void draft(CommandSender sender, DesignEditor editor, String action, String[] args) throws IOException {
        if (args.length < 2) {
            messages.send(sender, "editor.usage");
            return;
        }
        String name = args[1].toLowerCase(Locale.ROOT);
        DraftStore drafts = editor.drafts();
        if (!DraftStore.validName(name)) {
            messages.send(sender, "editor.name");
            return;
        }
        if (action.equals("new")) {
            if (drafts.exists(name)) {
                messages.send(sender, "editor.exists", "draft", name);
                return;
            }
            drafts.create(name, owner(sender));
            editor.note(actor(sender), "new " + name);
            messages.send(sender, "editor.created", "draft", name);
            return;
        }
        if (!drafts.exists(name)) {
            messages.send(sender, "editor.unknown", "draft", name);
            return;
        }
        boolean changes = action.equals("apply") || action.equals("rebase") || action.equals("discard");
        if (changes && !mayChange(sender, drafts, name)) {
            messages.send(sender, "editor.owner");
            return;
        }
        switch (action) {
            case "status" -> report(sender, editor, name, false);
            case "diff" -> report(sender, editor, name, true);
            case "validate" -> {
                List<Problem> problems = editor.validate(name);
                if (problems.isEmpty()) {
                    messages.send(sender, "editor.valid", "draft", name);
                } else {
                    messages.send(sender, "editor.invalid", "count", Integer.toString(problems.size()));
                    problems(sender, problems);
                }
            }
            case "discard" -> {
                drafts.delete(name);
                editor.note(actor(sender), "discard " + name);
                messages.send(sender, "editor.discarded", "draft", name);
            }
            case "rebase" -> {
                drafts.rebase(name);
                editor.note(actor(sender), "rebase " + name);
                messages.send(sender, "editor.rebased", "draft", name);
            }
            default -> {
                if (plugin.reloading()) {
                    messages.send(sender, "editor.busy");
                    return;
                }
                outcome(sender, editor.apply(name, args.length > 2 ? args[2] : "", actor(sender),
                        sender.hasPermission(ADMIN)), name);
            }
        }
    }

    private void menu(CommandSender sender, EditorModule module, String action, String[] args) throws IOException {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "editor.player-only");
            return;
        }
        DraftStore drafts = module.editor().drafts();
        try {
            if (action.equals("menu")) {
                if (args.length < 3 || args.length > 4) {
                    messages.send(sender, "editor.usage");
                    return;
                }
                String name = args[1].toLowerCase(Locale.ROOT);
                Result<Identifier> menu = Identifier.parse("menu", args[2].toLowerCase(Locale.ROOT));
                if (!DraftStore.validName(name) || !menu.isAccepted()) {
                    messages.send(sender, "editor.name");
                    return;
                }
                if (!drafts.exists(name)) {
                    drafts.create(name, owner(sender));
                    module.editor().note(actor(sender), "new " + name);
                } else if (!mayChange(sender, drafts, name)) {
                    messages.send(sender, "editor.owner");
                    return;
                }
                int rows = args.length == 4 && args[3].matches("[1-6]") ? Integer.parseInt(args[3]) : 0;
                if (!module.chest().open(player, name, menu.orThrow(), rows)) {
                    messages.send(sender, "editor.menu-missing", "menu", menu.orThrow().path(), "draft", name);
                }
                return;
            }
            String draft = module.chest().draftOf(player);
            if (args.length < 2 || draft == null || !drafts.exists(draft) || !mayChange(sender, drafts, draft)) {
                messages.send(sender, "editor.menu-first");
                return;
            }
            String value = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
            if (action.equals("rows") && !value.matches("[1-6]")) {
                messages.send(sender, "editor.usage");
                return;
            }
            module.chest().edit(player, draft, action.equals("rows")
                    ? text -> MenuFile.rows(text, Integer.parseInt(value)) : text -> MenuFile.title(text, value));
        } catch (MenuFile.Refused refused) {
            messages.send(sender, "editor.menu-refused", "reason",
                    messages.reason(messages.localeOf(sender), refused.getMessage()));
        }
    }

    /** The shop and hologram forms of a draft, which is created when there is none of that name. */
    private void form(CommandSender sender, EditorModule module, String action, String[] args) throws IOException {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "editor.player-only");
            return;
        }
        if (args.length != 3) {
            messages.send(sender, "editor.usage");
            return;
        }
        String name = args[1].toLowerCase(Locale.ROOT);
        String target = args[2].toLowerCase(Locale.ROOT).replaceFirst("^vibecore:(shops/)?", "");
        DraftStore drafts = module.editor().drafts();
        if (!DraftStore.validName(name) || !target.matches("[a-z0-9_-]{1,48}")) {
            messages.send(sender, "editor.name");
            return;
        }
        if (!drafts.exists(name)) {
            drafts.create(name, owner(sender));
            module.editor().note(actor(sender), "new " + name);
        } else if (!mayChange(sender, drafts, name)) {
            messages.send(sender, "editor.owner");
            return;
        }
        if (action.equals("badge")) {
            if (!module.forms().badge(player, name, target)) {
                messages.send(sender, "editor.badge-name");
            }
        } else if (action.equals("screen")) {
            module.forms().screen(player, name, target);
        } else if (action.equals("shop")) {
            module.forms().shop(player, name, target);
        } else {
            module.forms().hologram(player, name, target);
        }
    }

    private void restore(CommandSender sender, DesignEditor editor, DesignEditor.Step step, String label)
            throws IOException {
        if (plugin.reloading()) {
            messages.send(sender, "editor.busy");
            return;
        }
        outcome(sender, editor.restore(step, actor(sender), label, sender.hasPermission(ADMIN)), "");
    }

    private void outcome(CommandSender sender, DesignEditor.Outcome outcome, String draft) {
        String files = String.join(", ", outcome.details());
        switch (outcome.status()) {
            case APPLIED -> messages.send(sender, "editor.applied", "revision", Integer.toString(outcome.revision()));
            case UNCHANGED -> messages.send(sender, "editor.nothing-to-apply");
            case NO_REVISION -> messages.send(sender, "editor.no-revision");
            case CONFLICT -> messages.send(sender, "editor.conflict", "files", files, "draft", draft);
            case COMMANDS -> messages.send(sender, "editor.commands", "files", files);
            case ADMIN -> messages.send(sender, "editor.commands-admin", "files", files);
            case INVALID -> {
                messages.send(sender, "editor.invalid", "count", Integer.toString(outcome.problems().size()));
                problems(sender, outcome.problems());
            }
            case ROLLED_BACK -> {
                messages.send(sender, "editor.rolled-back");
                problems(sender, outcome.problems());
            }
            case CONFIRM -> {
                messages.send(sender, "editor.confirm", "files", files);
                sender.sendMessage(messages.render(messages.localeOf(sender), "editor.confirm-button",
                        "draft", draft, "token", outcome.token()).clickEvent(ClickEvent.runCommand(
                        "/vibecore editor apply " + draft + " " + outcome.token())));
            }
        }
    }

    private void problems(CommandSender sender, List<Problem> problems) {
        problems.stream().limit(PROBLEMS_SHOWN).forEach(problem ->
                messages.sendLine(sender, "editor.problem", "problem", problem.toString()));
        if (problems.size() > PROBLEMS_SHOWN) {
            messages.sendLine(sender, "reload.more", "count", Integer.toString(problems.size() - PROBLEMS_SHOWN));
        }
    }

    /** The changed files; with {@code lines}, also their diff, shortened in chat and whole in a file. */
    private void report(CommandSender sender, DesignEditor editor, String name, boolean lines) throws IOException {
        List<DesignDiff.File> files = editor.diff(name);
        if (files.isEmpty()) {
            messages.send(sender, "editor.unchanged", "draft", name);
            return;
        }
        messages.send(sender, "editor.changes", "draft", name, "count", Integer.toString(files.size()));
        StringBuilder whole = new StringBuilder();
        for (DesignDiff.File file : files) {
            messages.sendLine(sender, "editor.change", "file", file.path(), "kind", file.kind(),
                    "added", Integer.toString(file.added()), "removed", Integer.toString(file.removed()));
            file.sensitive().stream().limit(LINES_SHOWN).forEach(line ->
                    messages.sendLine(sender, "editor.sensitive", "line", line));
            if (lines) {
                file.lines().stream().limit(LINES_SHOWN).forEach(line ->
                        messages.sendLine(sender, "editor.diff-line", "line", line));
                whole.append("=== ").append(file.path()).append(" (").append(file.kind()).append(")\n");
                file.lines().forEach(line -> whole.append(line).append('\n'));
            }
        }
        if (lines) {
            String target = "data/editor/diff-" + name + ".txt";
            AtomicFiles.writeString(plugin.getDataFolder().toPath().resolve(Path.of(target)), whole.toString());
            messages.sendLine(sender, "editor.diff-file", "file", target);
        }
    }

    private void history(CommandSender sender, DesignEditor editor) throws IOException {
        List<DesignHistory.Revision> revisions = editor.history().revisions();
        messages.send(sender, "editor.history");
        String current = plugin.catalog().template(messages.localeOf(sender), "editor.current");
        revisions.stream().limit(10).forEach(revision -> messages.sendLine(sender, "editor.revision",
                "number", Integer.toString(revision.number()), "time", TIME.format(revision.time()),
                "size", Long.toString(Math.max(1, revision.bytes() / 1024)),
                "current", revision.current() ? current : ""));
    }

    private static boolean mayChange(CommandSender sender, DraftStore drafts, String name) throws IOException {
        return !(sender instanceof Player) || sender.hasPermission(ADMIN) || drafts.owner(name).equals(owner(sender));
    }

    private static String owner(CommandSender sender) {
        return sender instanceof Player player ? player.getUniqueId().toString() : "console";
    }

    private static String actor(CommandSender sender) {
        return sender instanceof Player player ? player.getName() + "(" + player.getUniqueId() + ")" : "console";
    }

    List<String> complete(CommandSender sender, String[] args) {
        List<String> matches = new ArrayList<>();
        Optional<EditorModule> module = plugin.modules().running(ModuleId.EDITOR, EditorModule.class);
        if (module.isEmpty()) {
            return matches;
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        if (args.length == 1) {
            ACTIONS.keySet().stream().filter(action -> action.startsWith(typed)
                    && sender.hasPermission(ACTIONS.get(action))).sorted().forEach(matches::add);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("import") && args[1].equals("file")
                && sender.hasPermission(EDIT)) {
            try {
                web().inbox().stream().filter(name -> name.toLowerCase(Locale.ROOT).startsWith(typed))
                        .forEach(matches::add);
            } catch (IOException ignored) {
                return matches;
            }
        } else if (args.length == 2) {
            if (args[0].equalsIgnoreCase("import") && "file".startsWith(typed)) {
                matches.add("file");
            }
            try {
                module.get().editor().drafts().names().stream().filter(name -> name.startsWith(typed))
                        .forEach(matches::add);
            } catch (IOException ignored) {
                return matches;
            }
        }
        return matches;
    }
}
