package com.siberanka.vibecore;

import java.util.Map;
import java.util.LinkedHashMap;
import java.nio.file.Path;
import com.siberanka.vibecore.variable.VariableFile;
import com.siberanka.vibecore.variable.VariableDefinition;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.pack.Coverage;
import com.siberanka.vibecore.editor.EditorModule;
import com.siberanka.vibecore.editor.DesignEditor;
import com.siberanka.vibecore.admin.AdminHub;
import com.siberanka.vibecore.admin.HubTheme;
import com.siberanka.vibecore.admin.AdminPanel;
import com.siberanka.vibecore.runtime.ChatInput;
import com.siberanka.vibecore.badge.BadgeModule;
import com.siberanka.vibecore.bedrock.Bedrock;
import com.siberanka.vibecore.bedrock.BedrockModule;
import com.siberanka.vibecore.bedrock.GeyserProbe;
import com.siberanka.vibecore.pack.BedrockPacks;
import com.siberanka.vibecore.command.VibeCoreCommand;
import com.siberanka.vibecore.core.config.ActiveState;
import com.siberanka.vibecore.core.config.CoreSettings;
import com.siberanka.vibecore.core.config.CoreState;
import com.siberanka.vibecore.core.config.CoreStateLoader;
import com.siberanka.vibecore.core.diagnostic.Diagnostics;
import com.siberanka.vibecore.core.module.ModuleId;
import com.siberanka.vibecore.core.module.ModuleRegistry;
import com.siberanka.vibecore.core.module.ModuleState;
import com.siberanka.vibecore.core.task.BoundedWorkers;
import com.siberanka.vibecore.core.task.TaskTracker;
import com.siberanka.vibecore.core.text.MessageCatalog;
import com.siberanka.vibecore.core.text.Messages;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.cursor.CursorModule;
import com.siberanka.vibecore.delivery.DeliveryService;
import com.siberanka.vibecore.hologram.HologramModule;
import com.siberanka.vibecore.hud.HudModule;
import com.siberanka.vibecore.integration.placeholder.PlaceholderApi;
import com.siberanka.vibecore.integration.placeholder.PlaceholderValues;
import com.siberanka.vibecore.menu.MenuModule;
import com.siberanka.vibecore.pack.GlyphIndex;
import com.siberanka.vibecore.pack.GlyphMigration;
import com.siberanka.vibecore.pack.PackModule;
import com.siberanka.vibecore.runtime.ModuleContext;
import com.siberanka.vibecore.runtime.VariableService;
import com.siberanka.vibecore.runtime.ViewerText;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Plugin entry point: owns the core services and their lifecycle. */
public final class VibeCorePlugin extends JavaPlugin {

    private static final int PROBLEMS_SHOWN_IN_CHAT = 8;

    private final AtomicBoolean reloading = new AtomicBoolean();
    private CoreStateLoader loader;
    private ActiveState<CoreState> state;
    private ModuleRegistry modules;
    private TaskTracker tasks;
    private BoundedWorkers workers;
    private Diagnostics diagnostics;
    private volatile PlaceholderValues placeholderValues;
    private Messages messages;
    private VariableService variables;
    private AdminPanel panel;
    private AdminHub hub;
    private DeliveryService deliveries;

    @Override
    public void onEnable() {
        // pack content changes the pack hash, so examples of it are only written on a first install
        boolean firstInstall = !new File(getDataFolder(), "config.yml").exists();
        saveDefaultConfig();
        getServer().getMessenger().registerOutgoingPluginChannel(this,
                com.siberanka.vibecore.menu.MenuModule.PROXY_CHANNEL);
        for (String resource : List.of("variables.yml", "menus/example.yml", "menus/paged.yml",
                "shops/example.yml", "shops/hub.yml", "huds/example.yml", "popups/example.yml",
                "holograms/example.yml", "holograms/animated.yml", "holograms/keyframes.yml",
                "holograms/media.yml", "screens/example.yml",
                "screens/admin.yml", "stores.yml")) {
            saveIfMissing(resource);
        }
        if (firstInstall) {
            List.of("assets/pack.yml", "badges/vip.yml", "badges/mvp.yml", "badges/staff.yml")
                    .forEach(this::saveIfMissing);
        }
        installWebEditor();
        // before anything reads the design files
        recoverEditor();
        // before anything reads the files that may contain glyph characters
        moveGlyphs();
        loader = new CoreStateLoader(getDataFolder().toPath(), this::getResource);

        Result<CoreState> initial = loader.load();
        if (!initial.isAccepted()) {
            logProblems("Configuration rejected; starting with built-in defaults and every module off",
                    initial.problems());
            initial = loader.loadDefaults();
            if (!initial.isAccepted()) {
                logProblems("Bundled defaults are invalid; VibeCore cannot start", initial.problems());
                getServer().getPluginManager().disablePlugin(this);
                return;
            }
        }
        state = new ActiveState<>(initial.orThrow());

        CoreSettings.WorkerSettings workerSettings = state.get().settings().workers();
        workers = new BoundedWorkers("VibeCore", workerSettings.threads(), workerSettings.queueCapacity(), getLogger());
        tasks = new TaskTracker(this);
        modules = new ModuleRegistry(getLogger());
        messages = new Messages(this::catalog, () -> state.get().settings().defaultLocale());
        variables = new VariableService(this, tasks, workers);
        startVariables();
        GlyphIndex glyphs = new GlyphIndex();
        panel = new AdminPanel(this, messages, loader);
        Bedrock bedrock = new Bedrock(getLogger());
        BedrockPacks bedrockPacks = new BedrockPacks(getDataFolder().toPath(), getLogger(),
                () -> state.get().settings().bedrock(), new GeyserProbe(this::geyserLoader));
        bedrock.packApplied(bedrockPacks::applied);
        ViewerText text = new ViewerText(variables, glyphs, new PlaceholderApi(getServer()), panel,
                viewer -> bedrock.lacksGlyphs(viewer) || glyphs.lacksPack(viewer));
        var chatInput = new ChatInput(this, tasks, messages, () -> state.get().settings().inputGraceMillis());
        getServer().getPluginManager().registerEvents(chatInput, this);
        HubTheme theme = new HubTheme(glyphs, bedrock::player);
        hub = new AdminHub(this, messages, chatInput, theme, bedrock, bedrockPacks);
        getServer().getPluginManager().registerEvents(hub, this);
        ModuleContext context = new ModuleContext(this, tasks, workers, messages, variables, text, glyphs, panel, chatInput,
                () -> state.get().settings().shop().currencies(), bedrock,
                () -> modules.running(ModuleId.HUD, HudModule.class), theme);
        modules.register(new MenuModule(context, () -> state.get().settings().allowedCommands(),
                () -> state.get().settings().shop().zone(), () -> state.get().settings().shop().currencies()));
        modules.register(new CursorModule(context, () -> state.get().settings().allowedCommands(),
                () -> modules.running(ModuleId.MENU, MenuModule.class)));
        modules.register(new HudModule(context));
        modules.register(new HologramModule(context));
        modules.register(new BadgeModule(context));
        modules.register(new PackModule(this, tasks, workers, glyphs, messages,
                () -> state.get().settings().packDelivery(), bedrock::player, bedrockPacks));
        modules.register(new BedrockModule(this, bedrock));
        DesignEditor editor = new DesignEditor(getDataFolder().toPath(), this::validateDesign, this::reloadDesign,
                () -> state.get().settings().editorCommandEffects());
        modules.register(new EditorModule(context, editor,
                () -> modules.running(ModuleId.CURSOR, CursorModule.class),
                () -> modules.running(ModuleId.HOLOGRAM, HologramModule.class)));
        modules.apply(state.get().settings().enabledModules());
        placeholderValues = new PlaceholderValues(
                variables::store, glyphs,
                () -> modules.running(ModuleId.BADGE, BadgeModule.class).map(BadgeModule::catalog),
                bedrock::lacksGlyphs);
        deliveries = new DeliveryService(this, messages);
        deliveries.start();
        diagnostics = new Diagnostics(getPluginMeta().getVersion(), getServer(), state, modules, workers, tasks);

        PluginCommand command = Objects.requireNonNull(getCommand("vibecore"), "vibecore command missing");
        VibeCoreCommand executor = new VibeCoreCommand(this, messages);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    /** The class loader of an enabled Geyser plugin on this server, or null. */
    private ClassLoader geyserLoader() {
        var geyser = getServer().getPluginManager().getPlugin("Geyser-Spigot");
        return geyser == null || !geyser.isEnabled() ? null : geyser.getClass().getClassLoader();
    }

    /** Writes the offline editor page; it is opened from disk and never served. */
    private void installWebEditor() {
        try (var page = getResource("web-editor/index.html")) {
            new com.siberanka.vibecore.editor.WebEditorFiles(getDataFolder().toPath()).install(page);
        } catch (IOException failure) {
            getLogger().log(Level.WARNING, "The web editor page could not be written", failure);
        }
    }

    private void recoverEditor() {
        try {
            int restored = DesignEditor.recover(getDataFolder().toPath());
            if (restored > 0) {
                getLogger().warning("An editor apply did not finish; " + restored + " file(s) were put back.");
            }
        } catch (IOException failure) {
            getLogger().log(Level.SEVERE, "An unfinished editor apply could not be undone; check data/editor/journal",
                    failure);
        }
    }

    /** Problems the design files in {@code candidate}, laid out like the data folder, would have. */
    private List<Problem> validateDesign(Path candidate) {
        Result<List<VariableDefinition>> declared = VariableFile.load(candidate.resolve(VariableFile.NAME));
        if (!declared.isAccepted()) {
            return declared.problems();
        }
        Map<Identifier, VariableDefinition> known = new LinkedHashMap<>();
        declared.orThrow().forEach(variable -> known.put(variable.key(), variable));
        return modules.validate(candidate, known);
    }

    /** Reloads variables and running modules after the editor changed files; returns refused design files. */
    private List<Problem> reloadDesign() {
        List<Problem> problems = new ArrayList<>(
                variables.running() ? variables.reload().problems() : startVariables());
        problems.addAll(modules.reloadRunning());
        List<Problem> refused = problems.stream()
                .filter(problem -> problem.detail().startsWith("reload failed")
                        || Coverage.DESIGN.areas().stream().anyMatch(area ->
                                problem.path().startsWith(area.path().split("/")[0])))
                .toList();
        if (!problems.isEmpty()) {
            logProblems("Problems after an editor change", problems);
        }
        return refused;
    }

    private void moveGlyphs() {
        try {
            GlyphMigration.run(getDataFolder().toPath()).ifPresent(moved -> getLogger().info(
                    "Moved " + moved.characters() + " glyph character(s) to U+E200 and above and updated "
                            + moved.files() + " file(s); the pack is rebuilt. Old files are in data/, the old and new "
                            + "characters in data/glyph-migration-e200.txt. Update other plugins that stored them."));
        } catch (IOException | IllegalStateException failure) {
            getLogger().log(java.util.logging.Level.SEVERE, "Glyph characters could not be moved; the old registry "
                    + "is unchanged and the pack module will not start until a restart succeeds", failure);
        }
    }

    private void saveIfMissing(String resource) {
        if (!new File(getDataFolder(), resource).exists()) {
            saveResource(resource, false);
        }
    }

    @Override
    public void onDisable() {
        placeholderValues = null;
        if (hub != null) {
            hub.closeAll();
        }
        if (modules != null) {
            modules.stopAll();
        }
        if (variables != null) {
            variables.stop();
        }
        if (tasks != null) {
            tasks.cancelAll();
        }
        if (workers != null) {
            workers.close();
        }
    }

    /**
     * Stable lookup used by the separately distributed PlaceholderAPI
     * expansion (and any other plugin) to read {@code %vibecore_<params>%}
     * values without linking against VibeCore. Safe to call from any thread.
     *
     * @param player the player to resolve for, or null for server-wide values only
     * @param params the text after {@code vibecore_}, such as {@code var_example/clicks}
     * @return the value, or null when the placeholder is unknown or VibeCore is not running
     */
    public String placeholder(OfflinePlayer player, String params) {
        PlaceholderValues values = placeholderValues;
        if (values == null) {
            return null;
        }
        return values.resolve(player == null ? null : player.getUniqueId(), params).orElse(null);
    }

    public boolean reloading() {
        return reloading.get();
    }

    public VariableService variables() {
        return variables;
    }

    public AdminHub hub() {
        return hub;
    }

    public DeliveryService deliveries() {
        return deliveries;
    }

    public AdminPanel panel() {
        return panel;
    }

    public void reload(CommandSender sender) {
        reload(sender, loader::load, target -> { });
    }

    /**
     * Validates configuration and messages on a worker, then activates the
     * candidate on the main thread only if the whole candidate was accepted.
     */
    public void reload(CommandSender sender, Supplier<Result<CoreState>> load,
                       Consumer<CommandSender> applied) {
        if (!reloading.compareAndSet(false, true)) {
            messages.send(sender, "reload.in-progress");
            return;
        }
        UUID requester = sender instanceof Player player ? player.getUniqueId() : null;
        messages.send(sender, "reload.started");
        var submitted = workers.trySubmit(load::get);
        if (submitted.isEmpty()) {
            reloading.set(false);
            messages.send(sender, "command.busy");
            return;
        }
        submitted.get().whenComplete((candidate, failure) -> tasks.runOnMain(() -> {
            CommandSender target = requester == null ? sender : getServer().getPlayer(requester);
            Result<CoreState> result = failure == null ? candidate
                    : Result.rejected("reload", "failure", "unexpected " + failure.getClass().getSimpleName());
            try {
                if (failure != null) {
                    getLogger().log(Level.SEVERE, "Reload failed unexpectedly", failure);
                }
                applyReload(result, target);
            } finally {
                reloading.set(false);
            }
            if (result.isAccepted() && target != null) {
                applied.accept(target);
            }
        }));
    }

    private void applyReload(Result<CoreState> candidate, CommandSender target) {
        CoreSettings previous = state.get().settings();
        state.offer(candidate);
        if (!candidate.isAccepted()) {
            logProblems("Reload rejected; previous configuration stays active", candidate.problems());
            if (target != null) {
                List<Problem> problems = candidate.problems();
                messages.send(target, "reload.rejected", "count", Integer.toString(problems.size()));
                problems.stream().limit(PROBLEMS_SHOWN_IN_CHAT).forEach(problem ->
                        messages.sendLine(target, "reload.problem", "problem", problem.toString()));
                if (problems.size() > PROBLEMS_SHOWN_IN_CHAT) {
                    messages.sendLine(target, "reload.more",
                            "count", Integer.toString(problems.size() - PROBLEMS_SHOWN_IN_CHAT));
                }
            }
            return;
        }
        CoreSettings current = state.get().settings();
        List<Problem> moduleProblems = new ArrayList<>();
        if (variables.running()) {
            moduleProblems.addAll(variables.reload().problems());
        } else {
            moduleProblems.addAll(startVariables());
        }
        boolean retry = modules.statuses().stream().anyMatch(status ->
                (status.state() == ModuleState.FAILED || status.state() == ModuleState.UNSUPPORTED)
                        && current.enabledModules().contains(status.id()));
        if (!current.enabledModules().equals(previous.enabledModules()) || retry) {
            modules.apply(current.enabledModules());
        } else {
            moduleProblems.addAll(modules.reloadRunning());
        }
        moduleProblems.addAll(deliveries.reload());
        if (!moduleProblems.isEmpty()) {
            logProblems("Some files were rejected; their previous state stays active", moduleProblems);
        }
        if (target != null) {
            messages.send(target, "reload.success", "revision", Long.toString(state.revision().revision()));
            if (!moduleProblems.isEmpty()) {
                messages.send(target, "reload.module-rejected", "count", Integer.toString(moduleProblems.size()));
                moduleProblems.stream().limit(PROBLEMS_SHOWN_IN_CHAT).forEach(problem ->
                        messages.sendLine(target, "reload.problem", "problem", problem.toString()));
            }
            if (!current.workers().equals(previous.workers())) {
                messages.send(target, "reload.restart-required");
            }
        }
    }

    /** Loads variables; problems are logged and leave modules that need variables unsupported. */
    private List<Problem> startVariables() {
        try {
            List<Problem> problems = variables.start();
            if (!problems.isEmpty()) {
                logProblems("Variables not loaded; menus stay unavailable until this is fixed", problems);
            }
            return problems;
        } catch (IOException failure) {
            getLogger().log(Level.SEVERE, "Variables could not be read", failure);
            return List.of(new Problem("data/variables.txt", "unreadable", "stored variables could not be read"));
        }
    }

    private void logProblems(String headline, List<Problem> problems) {
        getLogger().warning(headline + ":");
        for (Problem problem : problems) {
            getLogger().warning("  " + problem);
        }
    }

    public ActiveState<CoreState> state() {
        return state;
    }

    public MessageCatalog catalog() {
        return state.get().messages();
    }

    public ModuleRegistry modules() {
        return modules;
    }

    public Diagnostics diagnostics() {
        return diagnostics;
    }
}
