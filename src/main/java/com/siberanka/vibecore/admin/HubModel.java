package com.siberanka.vibecore.admin;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * What the admin hub shows and what each click does, without any server types.
 * Every action is a VibeCore command run as the viewer, or one of the admin
 * panel actions, so the permission check of that command applies on every
 * click; the buttons only leave out what the viewer could not do anyway.
 */
public final class HubModel {

    public static final int SIZE = 54;
    static final int PER_PAGE = 45;
    private static final int BACK = 45;
    private static final int PREVIOUS = 48;
    private static final int NEXT = 50;
    private static final int CLOSE = 53;
    private static final int INFO = 52;
    /** Buttons whose name key has a one line description under {@code hub.desc}. */
    private static final Set<String> DESCRIBED = Set.of("section.settings", "reload", "diagnostics", "status",
            "shop.hub", "shop.log", "hud.hide", "hud.reset", "hud.who", "hud.reset-player", "hud.element-show",
            "hud.element-hide", "hud.element-toggle", "hud.anim-play", "hud.anim-pause", "hud.anim-restart",
            "hologram.placements", "hologram.wand", "hologram.nearest", "hologram.undo", "pack.status",
            "pack.build", "pack.send-self", "pack.send-player", "pack.send-all", "pack.history", "pack.undo",
            "pack.redo", "setting.pack-send-on-join", "setting.pack-required", "setting.pack-host-enabled",
            "screen.close", "screen.close-player", "editor.new", "editor.history", "editor.undo", "editor.redo",
            "draft.status", "draft.diff", "draft.validate", "draft.apply", "draft.rebase", "draft.discard",
            "draft.menus", "draft.shops", "draft.holograms", "draft.new-menu", "draft.new-shop",
            "draft.new-hologram", "draft.new-badge", "draft.new-screen", "draft.badges", "badge.new", "draft.screens",
            "screen.new");

    public enum Section {
        HOME, MENUS, SHOPS, HUD, ELEMENT, HOLOGRAMS, PLACEMENTS, BADGES, PACK, SCREENS, EDITOR, DRAFT, DRAFT_MENUS,
        DRAFT_SHOPS, DRAFT_HOLOGRAMS, DRAFT_BADGES, DRAFT_SCREENS,
        VARIABLES, SETTINGS, PLAYERS, CONFIRM, DELIVERIES, BEDROCK
    }

    /**
     * @param argument the draft of a draft page, or the command of a player or confirm page
     * @param back     the page the back button returns to, or null
     */
    public record Page(Section section, String argument, int index, Page back) {
        public static final Page HOME = new Page(Section.HOME, "", 0, null);

        public Page open(Section next, String value) {
            return new Page(next, value, 0, this);
        }

        Page turn(int to) {
            return new Page(section, argument, to, back);
        }
    }

    public sealed interface Action {
        /** Shows another hub page. */
        record Open(Page page) implements Action { }

        /** Runs a command and stays in the hub. */
        record Run(String command) implements Action { }

        /** Closes the hub first: the command answers in chat or opens another interface. */
        record Leave(String command) implements Action { }

        /** Asks for a line of chat that replaces {@code {input}} in the command. */
        record Ask(String prompt, String command, String pattern, boolean stay) implements Action { }

        /** An admin panel action: module, setting, locale or reload. */
        record Panel(Map<String, String> arguments) implements Action { }

        record Close() implements Action { }
    }

    /** A message key with its placeholders, or with {@code key} null a literal text. */
    public record Label(String key, List<String> arguments) {
        public static Label of(String key, String... arguments) {
            return new Label(key, List.of(arguments));
        }

        public static Label literal(String text) {
            return new Label(null, List.of(text));
        }
    }

    /** One button; a null action means that click does nothing. */
    public record Button(int slot, String icon, Label name, List<Label> lore, Action left, Action right,
                         Action shift, Action drop) {
    }

    public record Module(String key, String state, boolean enabled) {
    }

    public record Entry(String id, String detail) {
    }

    /** One delivery: its transaction and package, state key, player and time. */
    public record Delivery(String tx, String pkg, String state, String player, String time, String note) { }

    /**
     * The Bedrock pack and bridges; {@code glyphs} is -1 while no pack has been built.
     *
     * @param applied whether Bedrock players receive the current pack
     * @param problem why the last Bedrock build failed, or empty
     */
    public record BedrockStatus(boolean floodgate, boolean geyser, int glyphs, int items, int bytes,
                                String version, boolean applied, boolean copy, String problem) {
        public static final BedrockStatus NONE = new BedrockStatus(false, false, -1, 0, 0, "", false, false, "");
    }

    /** What the server holds at the moment a page is built. */
    public interface Data {
        List<Module> modules();

        boolean running(String module);

        /** Ids of one kind: menus, shops, huds, elements, popups, designs, badges, screens, drafts, players. */
        List<String> ids(String kind);

        List<Entry> placements();

        /** Recent store deliveries, newest first. */
        default List<Delivery> deliveries() {
            return List.of();
        }

        /** The plugin version. */
        default String version() {
            return "?";
        }

        /** The server's name and version. */
        default String server() {
            return "?";
        }

        boolean setting(String key);

        default BedrockStatus bedrockStatus() {
            return BedrockStatus.NONE;
        }

        String locale();
    }

    private final Data data;
    private Page current;
    private final Predicate<String> has;
    private final List<Button> buttons = new ArrayList<>();

    private HubModel(Data data, Predicate<String> has) {
        this.data = data;
        this.has = has;
    }

    /** The buttons of a page; an empty list when the viewer may not see the hub at all. */
    public static List<Button> build(Page page, Data data, Predicate<String> has) {
        if (!has.test(AdminAction.PANEL) || !allowed(page.section(), has)) {
            return List.of();
        }
        HubModel model = new HubModel(data, has);
        model.current = page;
        model.page(page);
        if (page.section() != Section.HOME) {
            model.header();
        }
        if (page.back() != null) {
            model.button(BACK, "arrow", Label.of("hub.back"), new Action.Open(page.back()));
        }
        model.button(CLOSE, "barrier", Label.of("hub.close"), new Action.Close());
        return List.copyOf(model.buttons);
    }

    /** Whether the viewer may look at a section; its actions are checked again by their commands. */
    public static boolean allowed(Section section, Predicate<String> has) {
        return switch (section) {
            case HOME, PLAYERS, CONFIRM -> true;
            case MENUS -> has.test("vibecore.menu.list");
            case SHOPS -> has.test("vibecore.shop.list");
            case HUD -> has.test("vibecore.hud.others") || has.test("vibecore.popup");
            case ELEMENT -> has.test("vibecore.hud.element") || has.test("vibecore.hud.animation");
            case HOLOGRAMS, PLACEMENTS -> has.test("vibecore.hologram");
            case BADGES -> has.test("vibecore.badge");
            case PACK, BEDROCK -> has.test("vibecore.pack.status");
            case SCREENS -> has.test("vibecore.screen.list");
            case EDITOR, DRAFT, DRAFT_MENUS, DRAFT_SHOPS, DRAFT_HOLOGRAMS, DRAFT_BADGES, DRAFT_SCREENS -> has.test("vibecore.editor.use");
            case VARIABLES -> has.test("vibecore.variables");
            case SETTINGS -> has.test("vibecore.admin.settings");
            case DELIVERIES -> has.test("vibecore.deliver.view");
        };
    }

    private void page(Page page) {
        switch (page.section()) {
            case HOME -> home(page);
            case MENUS -> menus(page);
            case SHOPS -> shops(page);
            case HUD -> huds(page);
            case ELEMENT -> element(page);
            case HOLOGRAMS -> holograms(page);
            case PLACEMENTS -> placements(page);
            case BADGES -> badges(page);
            case PACK -> pack(page);
            case SCREENS -> screens(page);
            case EDITOR -> editor(page);
            case DRAFT -> draft(page);
            case DRAFT_MENUS -> draftMenus(page);
            case DRAFT_SHOPS -> draftFiles(page, "shop", "shops", "emerald");
            case DRAFT_HOLOGRAMS -> draftFiles(page, "hologram", "designs", "end_crystal");
            case DRAFT_BADGES -> draftFiles(page, "badge", "badges", "name_tag");
            case DRAFT_SCREENS -> draftFiles(page, "screen", "screens", "compass");
            case SETTINGS -> settings();
            case DELIVERIES -> deliveries(page);
            case BEDROCK -> bedrock();
            case VARIABLES -> variables(page);
            case PLAYERS -> players(page);
            case CONFIRM -> {
                button(20, "lime_concrete", Label.of("hub.confirm.yes"), new Action.Run(page.argument()));
                add(24, "red_concrete", Label.of("hub.confirm.no"), List.of(), new Action.Open(page.back()), null,
                        null, null);
                add(4, "paper", Label.literal("/" + page.argument()), lore("hub.confirm.question"), null, null,
                        null, null);
            }
        }
    }

    /**
     * The home page in groups: interfaces and world on top, the system below,
     * each module tile with a state pane under it, and the server's footer.
     */
    private void home(Page page) {
        record Tile(int slot, String icon, Section section, String module) { }
        List<Tile> tiles = List.of(
                new Tile(10, "chest", Section.MENUS, "menu"), new Tile(11, "emerald", Section.SHOPS, "menu"),
                new Tile(12, "clock", Section.HUD, "hud"), new Tile(13, "compass", Section.SCREENS, "cursor"),
                new Tile(15, "end_crystal", Section.HOLOGRAMS, "hologram"),
                new Tile(16, "name_tag", Section.BADGES, "badge"), new Tile(28, "painting", Section.PACK, "pack"),
                new Tile(29, "writable_book", Section.EDITOR, "editor"),
                new Tile(32, "repeater", Section.VARIABLES, ""));
        header();
        if (allowed(Section.DELIVERIES, has)) {
            add(33, "chest_minecart", Label.of("hub.section.deliveries"), lore("hub.desc.section-deliveries"),
                    new Action.Open(page.open(Section.DELIVERIES, "")), null, null, null);
        }
        Map<String, Module> modules = new LinkedHashMap<>();
        data.modules().forEach(module -> modules.put(module.key(), module));
        for (Tile tile : tiles) {
            Module module = modules.get(tile.module());
            boolean visible = allowed(tile.section(), has);
            if (module != null) {
                statePane(tile.slot() + 9, module);
            }
            if (!visible) {
                continue;
            }
            boolean running = tile.module().isEmpty() || data.running(tile.module());
            boolean may = module != null && maySwitch(module.key());
            List<Label> lore = new ArrayList<>();
            lore.add(Label.of("hub.desc.section-" + key(tile.section())));
            lore.add(Label.of(running ? "hub.open" : "hub.module-off"));
            if (may) {
                lore.add(Label.of("hub.hint.shift-switch"));
            }
            add(tile.slot(), tile.icon(), Label.of("hub.section." + key(tile.section())), lore,
                    running ? new Action.Open(page.open(tile.section(), "")) : null, null,
                    may ? panel("module-toggle", "module", module.key()) : null, null);
        }
        Module bedrock = modules.get("bedrock");
        if (bedrock != null) {
            boolean may = maySwitch(bedrock.key());
            List<Label> lore = new ArrayList<>(lore("hub.desc.section-bedrock"));
            boolean visible = allowed(Section.BEDROCK, has);
            if (visible) {
                lore.add(Label.of("hub.open"));
            }
            if (may) {
                lore.add(Label.of("hub.hint.shift-switch"));
            }
            add(30, "ender_pearl", Label.of("hub.section.bedrock"), lore,
                    visible ? new Action.Open(page.open(Section.BEDROCK, "")) : null, null,
                    may ? panel("module-toggle", "module", bedrock.key()) : null, null);
            statePane(39, bedrock);
        }
        if (allowed(Section.SETTINGS, has)) {
            button(46, "comparator", Label.of("hub.section.settings"),
                    new Action.Open(page.open(Section.SETTINGS, "")));
        }
        if (has.test("vibecore.admin.reload")) {
            button(47, "redstone", Label.of("hub.reload"), panel("reload"));
        }
        if (has.test("vibecore.admin.diagnostics")) {
            button(48, "spyglass", Label.of("hub.diagnostics"), leave("vibecore diagnostics"));
        }
        if (has.test("vibecore.admin.status")) {
            button(49, "book", Label.of("hub.status"), leave("vibecore status"));
        }
    }

    private boolean edits() {
        return data.running("editor") && has.test("vibecore.editor.use") && has.test("vibecore.editor.edit");
    }

    private void badges(Page page) {
        boolean edit = edits();
        entries(page, "badge", data.ids("badges"), "name_tag", (slot, id) -> {
            List<Label> lore = new ArrayList<>(lore("hub.badge.preview"));
            Action drop = null;
            if (edit) {
                lore.add(Label.of("hub.click.edit-badge"));
                drop = leave("vibecore editor badge hub " + id);
            }
            add(slot, "name_tag", Label.literal(id), lore, leave("vibecore badge preview " + id), null, null, drop);
        });
        if (edit) {
            button(46, "anvil", Label.of("hub.badge.new"), new Action.Ask("hub.draft.badge-prompt",
                    "vibecore editor badge hub {input}", "[a-z0-9_]{1,24}", false));
        }
    }

    /** The plugin and server versions, at the top of the home page and at the foot of the others. */
    private void header() {
        // a full bottom row keeps its buttons
        if (buttons.stream().anyMatch(button -> button.slot() == INFO) && current.section() != Section.HOME) {
            return;
        }
        add(current.section() == Section.HOME ? 4 : INFO, "nether_star",
                Label.of("hub.info.name", "version", data.version()),
                List.of(Label.of("hub.info.server", "server", data.server()),
                        Label.of("hub.info.modules", "enabled",
                                Long.toString(data.modules().stream().filter(Module::enabled).count()),
                                "total", Integer.toString(data.modules().size()))),
                null, null, null, null);
    }

    private boolean maySwitch(String module) {
        return has.test("vibecore.admin.modules") && AdminAction.mayManage(module, has);
    }

    private void statePane(int slot, Module module) {
        boolean may = maySwitch(module.key());
        String color = module.enabled() ? "lime" : module.state().equals("disabled") ? "gray" : "red";
        add(slot, color + "_stained_glass_pane", Label.of("hub.module.name", "module", module.key()),
                List.of(Label.of("hub.module.state-" + module.state()),
                        Label.of(may ? "hub.module.toggle" : "hub.module.locked")),
                may ? panel("module-toggle", "module", module.key()) : null, null, null, null);
    }

    private void menus(Page page) {
        entries(page, "menu", data.ids("menus"), "chest", (slot, id) -> {
            List<Label> lore = new ArrayList<>(lore("hub.click.open-self"));
            Action right = null;
            if (has.test("vibecore.menu.open.others")) {
                lore.add(Label.of("hub.click.open-player"));
                right = pick(page, "vibecore menu open " + id + " {player}");
            }
            Action shift = null;
            if (data.running("editor") && has.test("vibecore.editor.edit")) {
                lore.add(Label.of("hub.click.edit-layout"));
                shift = leave("vibecore editor menu hub " + id);
            }
            add(slot, "chest", Label.literal(id), lore, leave("vibecore menu open " + id), right, shift, null);
        });
    }

    private void shops(Page page) {
        entries(page, "shop", data.ids("shops"), "emerald", (slot, id) -> {
            List<Label> lore = new ArrayList<>(lore("hub.click.open-self"));
            Action right = null;
            if (has.test("vibecore.shop.open.others")) {
                lore.add(Label.of("hub.click.open-player"));
                right = pick(page, "vibecore shop open " + id + " {player}");
            }
            Action shift = null;
            if (has.test("vibecore.shop.export")) {
                lore.add(Label.of("hub.click.export"));
                shift = new Action.Run("vibecore shop export " + id);
            }
            Action drop = null;
            if (data.running("editor") && has.test("vibecore.editor.edit")) {
                lore.add(Label.of("hub.click.edit-entries"));
                drop = leave("vibecore editor shop hub " + id);
            }
            add(slot, "emerald", Label.literal(id), lore, leave("vibecore shop open " + id), right, shift, drop);
        });
        button(46, "ender_chest", Label.of("hub.shop.hub"), leave("vibecore shop"));
        if (has.test("vibecore.shop.log")) {
            button(47, "book", Label.of("hub.shop.log"), leave("vibecore shop log"));
        }
    }

    private void huds(Page page) {
        List<String> ids = new ArrayList<>(data.ids("huds").stream().map(id -> "hud " + id).toList());
        if (has.test("vibecore.hud.element") || has.test("vibecore.hud.animation")) {
            data.ids("elements").forEach(id -> ids.add("element " + id));
        }
        if (has.test("vibecore.popup")) {
            data.ids("popups").forEach(id -> ids.add("popup " + id));
        }
        entries(page, "hud", ids, "clock", (slot, entry) -> {
            String id = entry.substring(entry.indexOf(' ') + 1);
            if (entry.startsWith("hud ")) {
                List<Label> lore = new ArrayList<>(lore("hub.click.show-self"));
                Action right = null;
                if (has.test("vibecore.hud.others")) {
                    lore.add(Label.of("hub.click.show-player"));
                    right = pick(page, "vibecore hud show " + id + " {player}");
                }
                add(slot, "clock", Label.literal(id), lore, new Action.Run("vibecore hud show " + id), right,
                        null, null);
            } else if (entry.startsWith("element ")) {
                add(slot, "item_frame", Label.literal(id), lore("hub.open"),
                        new Action.Open(page.open(Section.ELEMENT, id)), null, null, null);
            } else {
                List<Label> lore = new ArrayList<>(lore("hub.click.send-player"));
                Action shift = null;
                if (has.test("vibecore.popup.all")) {
                    lore.add(Label.of("hub.click.send-all"));
                    shift = confirm(page, "vibecore popup " + id + " *");
                }
                add(slot, "paper", Label.literal(id), lore,
                        pick(page, "vibecore popup " + id + " {player}"), null, shift, null);
            }
        });
        button(46, "gray_dye", Label.of("hub.hud.hide"), new Action.Run("vibecore hud hide"));
        button(47, "lime_dye", Label.of("hub.hud.reset"), new Action.Run("vibecore hud reset"));
        button(49, "spyglass", Label.of("hub.hud.who"), leave("vibecore hud who"));
        if (has.test("vibecore.hud.others")) {
            button(51, "player_head", Label.of("hub.hud.reset-player"),
                    pick(page, "vibecore hud reset {player}"));
        }
    }

    /** Everything that can be done with one element, for oneself or a chosen player. */
    private void element(Page page) {
        String name = page.argument();
        boolean others = has.test("vibecore.hud.others");
        int slot = 10;
        if (has.test("vibecore.hud.element")) {
            for (var choice : List.of(Map.entry("show", "lime_dye"), Map.entry("hide", "gray_dye"),
                    Map.entry("toggle", "lever"))) {
                elementButton(page, slot++, choice.getValue(), "element", choice.getKey(), name, others);
            }
        }
        if (has.test("vibecore.hud.animation")) {
            slot = 28;
            for (var choice : List.of(Map.entry("play", "lime_concrete"), Map.entry("pause", "yellow_concrete"),
                    Map.entry("restart", "clock"))) {
                elementButton(page, slot++, choice.getValue(), "anim", choice.getKey(), name, others);
            }
        }
    }

    private void elementButton(Page page, int slot, String icon, String kind, String action, String name,
                               boolean others) {
        String command = "vibecore hud " + kind + " " + action + " " + name;
        List<Label> lore = new ArrayList<>(lore("hub.click.self"));
        Action right = null;
        if (others) {
            lore.add(Label.of("hub.click.for-player"));
            right = pick(page, command + " {player}");
        }
        add(slot, icon, Label.of("hub.hud." + kind + "-" + action), lore, new Action.Run(command), right, null, null);
    }

    private void holograms(Page page) {
        entries(page, "design", data.ids("designs"), "end_crystal", (slot, id) -> {
            List<Label> lore = new ArrayList<>(lore("hub.click.place"));
            Action drop = null;
            if (data.running("editor") && has.test("vibecore.editor.edit")) {
                lore.add(Label.of("hub.click.edit-lines"));
                drop = leave("vibecore editor hologram hub " + id);
            }
            add(slot, "end_crystal", Label.literal(id), lore, new Action.Run("vibecore hologram place " + id), null,
                    null, drop);
        });
        button(46, "armor_stand", Label.of("hub.hologram.placements"),
                new Action.Open(page.open(Section.PLACEMENTS, "")));
        if (has.test("vibecore.hologram.wand")) {
            button(47, "blaze_rod", Label.of("hub.hologram.wand"), leave("vibecore hologram wand"));
        }
        button(49, "compass", Label.of("hub.hologram.nearest"), leave("vibecore hologram nearest"));
        button(51, "feather", Label.of("hub.hologram.undo"), new Action.Run("vibecore hologram undo"));
        if (edits()) {
            button(52, "anvil", Label.of("hub.draft.new-hologram"), new Action.Ask("hub.draft.hologram-prompt",
                    "vibecore editor hologram hub {input}", "[a-z0-9_-]{1,48}", false));
        }
    }

    private void placements(Page page) {
        List<Entry> placed = data.placements();
        Map<String, Entry> byId = new LinkedHashMap<>();
        placed.forEach(entry -> byId.put(entry.id(), entry));
        entries(page, "placement", List.copyOf(byId.keySet()), "armor_stand", (slot, id) -> add(slot, "armor_stand",
                Label.literal(id), List.of(Label.literal(byId.get(id).detail()), Label.of("hub.click.teleport"),
                        Label.of("hub.click.move-here"), Label.of("hub.click.remove")),
                leave("vibecore hologram tp " + id), new Action.Run("vibecore hologram move " + id), null,
                confirm(page, "vibecore hologram remove " + id)));
    }

    private void pack(Page page) {
        button(4, "painting", Label.of("hub.pack.status"), leave("vibecore pack status"));
        if (has.test("vibecore.pack.build")) {
            button(19, "anvil", Label.of("hub.pack.build"), new Action.Run("vibecore pack build"));
        }
        if (has.test("vibecore.pack.send")) {
            button(20, "hopper", Label.of("hub.pack.send-self"), new Action.Run("vibecore pack send"));
            add(21, "player_head", Label.of("hub.pack.send-player"), List.of(),
                    pick(page, "vibecore pack send {player}"), null, null, null);
            if (has.test("vibecore.pack.send.all")) {
                button(22, "beacon", Label.of("hub.pack.send-all"), confirm(page, "vibecore pack send *"));
            }
        }
        if (has.test("vibecore.pack.history")) {
            button(23, "book", Label.of("hub.pack.history"), leave("vibecore pack history"));
            button(24, "feather", Label.of("hub.pack.undo"), confirm(page, "vibecore pack undo"));
            button(25, "spectral_arrow", Label.of("hub.pack.redo"), confirm(page, "vibecore pack redo"));
        }
        if (has.test("vibecore.admin.settings")) {
            packSettings(38);
        }
    }

    private void packSettings(int first) {
        int slot = first;
        for (String setting : AdminAction.SETTINGS) {
            boolean on = data.setting(setting);
            add(slot, on ? "lime_dye" : "gray_dye", Label.of("hub.setting." + setting.replace('.', '-')),
                    lore(on ? "hub.setting.on" : "hub.setting.off"), panel("setting-toggle", "setting", setting),
                    null, null, null);
            slot += 2;
        }
    }

    private void screens(Page page) {
        boolean edit = edits();
        entries(page, "screen", data.ids("screens"), "compass", (slot, id) -> {
            List<Label> lore = new ArrayList<>(lore("hub.click.open-self"));
            Action right = null;
            if (has.test("vibecore.screen.open.others")) {
                lore.add(Label.of("hub.click.open-player"));
                right = pick(page, "vibecore screen open " + id + " {player}");
            }
            Action drop = null;
            if (edit) {
                lore.add(Label.of("hub.click.edit-screen"));
                drop = leave("vibecore editor screen hub " + id);
            }
            add(slot, "compass", Label.literal(id), lore, leave("vibecore screen open " + id), right, null, drop);
        });
        if (edit) {
            button(52, "anvil", Label.of("hub.screen.new"), new Action.Ask("hub.draft.screen-prompt",
                    "vibecore editor screen hub {input}", "[a-z0-9_-]{1,48}", false));
        }
        button(46, "barrier", Label.of("hub.screen.close"), new Action.Run("vibecore screen close"));
        if (has.test("vibecore.screen.close.others")) {
            button(47, "player_head", Label.of("hub.screen.close-player"),
                    pick(page, "vibecore screen close {player}"));
        }
    }

    private void editor(Page page) {
        entries(page, "draft", data.ids("drafts"), "writable_book", (slot, name) -> add(slot, "writable_book",
                Label.literal(name), lore("hub.open"), new Action.Open(page.open(Section.DRAFT, name)), null,
                null, null));
        if (has.test("vibecore.editor.edit")) {
            button(46, "anvil", Label.of("hub.editor.new"), new Action.Ask("hub.editor.name-prompt",
                    "vibecore editor new {input}", "[a-z0-9_-]{1,32}", true));
        }
        button(47, "clock", Label.of("hub.editor.history"), leave("vibecore editor history"));
        if (has.test("vibecore.editor.apply")) {
            button(49, "feather", Label.of("hub.editor.undo"), leave("vibecore editor undo"));
            button(51, "spectral_arrow", Label.of("hub.editor.redo"), leave("vibecore editor redo"));
        }
    }

    private void draft(Page page) {
        String name = page.argument();
        add(4, "writable_book", Label.literal(name), List.of(), null, null, null, null);
        button(19, "paper", Label.of("hub.draft.status"), leave("vibecore editor status " + name));
        button(20, "map", Label.of("hub.draft.diff"), leave("vibecore editor diff " + name));
        button(21, "spyglass", Label.of("hub.draft.validate"), leave("vibecore editor validate " + name));
        if (has.test("vibecore.editor.apply")) {
            button(23, "lime_concrete", Label.of("hub.draft.apply"), leave("vibecore editor apply " + name));
        }
        if (has.test("vibecore.editor.edit")) {
            button(24, "repeater", Label.of("hub.draft.rebase"), new Action.Run("vibecore editor rebase " + name));
            button(25, "lava_bucket", Label.of("hub.draft.discard"),
                    confirm(page.back(), "vibecore editor discard " + name));
            button(30, "chest", Label.of("hub.draft.menus"),
                    new Action.Open(page.open(Section.DRAFT_MENUS, name)));
            button(31, "emerald", Label.of("hub.draft.shops"),
                    new Action.Open(page.open(Section.DRAFT_SHOPS, name)));
            button(32, "end_crystal", Label.of("hub.draft.holograms"),
                    new Action.Open(page.open(Section.DRAFT_HOLOGRAMS, name)));
            button(33, "name_tag", Label.of("hub.draft.badges"),
                    new Action.Open(page.open(Section.DRAFT_BADGES, name)));
            button(34, "compass", Label.of("hub.draft.screens"),
                    new Action.Open(page.open(Section.DRAFT_SCREENS, name)));
        }
    }

    private void draftMenus(Page page) {
        String draft = page.argument();
        entries(page, "menu", data.ids("menus"), "chest",
                (slot, id) -> add(slot, "chest", Label.literal(id), lore("hub.click.edit-layout-open"),
                        leave("vibecore editor menu " + draft + " " + id), null, null, null));
        button(46, "anvil", Label.of("hub.draft.new-menu"), new Action.Ask("hub.draft.menu-prompt",
                "vibecore editor menu " + draft + " {input} 3", "[a-z0-9_-]{1,48}", false));
    }

    /** The live shops or hologram designs, to change in the draft, and a button for a new one. */
    private void draftFiles(Page page, String action, String kind, String icon) {
        String command = "vibecore editor " + action + " " + page.argument() + " ";
        entries(page, action, data.ids(kind), icon, (slot, id) -> add(slot, icon, Label.literal(id),
                lore("hub.click.edit-draft"), leave(command + id), null, null, null));
        button(46, "anvil", Label.of("hub.draft.new-" + action), new Action.Ask("hub.draft." + action + "-prompt",
                command + "{input}", action.equals("badge") ? "[a-z0-9_]{1,24}" : "[a-z0-9_-]{1,48}", false));
    }

    private void variables(Page page) {
        entries(page, "variable", data.ids("variables"), "repeater", (slot, id) -> add(slot, "repeater",
                Label.literal(id), lore("hub.click.variable"), new Action.Ask("hub.variable.prompt",
                        "vibecore var set " + id + " - {input}", ".{1,128}", true), leave("vibecore var get " + id),
                null, confirm(page, "vibecore var reset " + id)));
    }

    private void bedrock() {
        BedrockStatus status = data.bedrockStatus();
        List<Label> pack = new ArrayList<>();
        if (status.glyphs() < 0) {
            pack.add(Label.of("hub.bedrock.not-built"));
        } else {
            pack.add(Label.of("hub.bedrock.contents", "glyphs", Integer.toString(status.glyphs()),
                    "items", Integer.toString(status.items()), "size", Integer.toString(status.bytes() / 1024)));
            pack.add(Label.of("hub.bedrock.version", "version", status.version()));
        }
        if (!status.problem().isEmpty()) {
            pack.add(Label.of("hub.bedrock.problem", "problem", status.problem()));
        }
        add(20, status.glyphs() < 0 ? "gray_dye" : "lime_dye", Label.of("hub.bedrock.pack"), pack, null, null, null,
                null);
        add(22, "ender_pearl", Label.of("hub.bedrock.bridges"), List.of(
                Label.of(status.floodgate() ? "hub.bedrock.floodgate-on" : "hub.bedrock.floodgate-off"),
                Label.of(status.geyser() ? "hub.bedrock.geyser-on" : "hub.bedrock.geyser-off")),
                null, null, null, null);
        add(24, "hopper", Label.of("hub.bedrock.install"), List.of(
                Label.of("hub.bedrock.folder"),
                Label.of(status.copy() ? "hub.bedrock.copy-on" : "hub.bedrock.copy-off"),
                Label.of(status.applied() ? "hub.bedrock.applied" : "hub.bedrock.not-applied")),
                null, null, null, null);
        if (data.running("pack") && has.test("vibecore.pack.build")) {
            button(31, "anvil", Label.of("hub.bedrock.rebuild"), panel("pack-build"));
        }
    }

    /** Read only: what was delivered and what still waits. Refunds stay a console command. */
    private void deliveries(Page page) {
        List<Delivery> recent = data.deliveries();
        Map<String, Delivery> byId = new LinkedHashMap<>();
        recent.forEach(delivery -> byId.put(delivery.tx() + " " + delivery.pkg(), delivery));
        entries(page, "delivery", List.copyOf(byId.keySet()), "paper", (slot, id) -> {
            Delivery delivery = byId.get(id);
            boolean waits = delivery.state().equals("queued") || delivery.state().equals("refund-queued");
            add(slot, waits ? "clock" : "paper", Label.literal(delivery.pkg()), List.of(
                    Label.of("hub.delivery.state." + delivery.state()),
                    Label.of("hub.delivery.player", "player", delivery.player()),
                    Label.of("hub.delivery.tx", "tx", delivery.tx()),
                    Label.of("hub.delivery.time", "time", delivery.time()),
                    Label.of("hub.delivery.note", "note", delivery.note().isEmpty() ? "-" : delivery.note())),
                    null, null, null, null);
        });
    }

    private void settings() {
        for (String locale : AdminAction.LOCALES) {
            boolean current = data.locale().equals(locale);
            add(locale.equals("en") ? 20 : 24, current ? "lime_banner" : "white_banner",
                    Label.of("hub.locale." + locale), current ? lore("hub.locale.current") : List.of(),
                    panel("locale", "value", locale), null, null, null);
        }
        packSettings(29);
    }

    private void players(Page page) {
        entries(page, "player", data.ids("players"), "player_head", (slot, name) -> add(slot, "player_head",
                Label.literal(name), List.of(), new Action.Run(page.argument().replace("{player}", name)), null,
                null, null));
    }

    private interface Renderer {
        void add(int slot, String id);
    }

    private void entries(Page page, String kind, List<String> ids, String icon, Renderer renderer) {
        int pages = Math.max(1, (ids.size() + PER_PAGE - 1) / PER_PAGE);
        int index = Math.max(0, Math.min(page.index(), pages - 1));
        if (ids.isEmpty()) {
            add(22, "cobweb", Label.of("hub.empty"), List.of(), null, null, null, null);
        }
        int slot = 0;
        for (String id : ids.subList(index * PER_PAGE, Math.min(ids.size(), (index + 1) * PER_PAGE))) {
            renderer.add(slot++, id);
            Button added = buttons.removeLast();
            List<Label> lore = new ArrayList<>(added.lore());
            lore.addFirst(Label.of("hub.desc.entry-" + kind));
            buttons.add(new Button(added.slot(), added.icon(), added.name(), List.copyOf(lore), added.left(),
                    added.right(), added.shift(), added.drop()));
        }
        if (index > 0) {
            button(PREVIOUS, "spectral_arrow", Label.of("hub.previous"), new Action.Open(page.turn(index - 1)));
        }
        if (index < pages - 1) {
            button(NEXT, "tipped_arrow", Label.of("hub.next"), new Action.Open(page.turn(index + 1)));
        }
    }

    /** The player list, which runs the command for the chosen player and returns to {@code page}. */
    private static Action pick(Page page, String command) {
        return new Action.Open(page.open(Section.PLAYERS, command));
    }

    private static Action confirm(Page page, String command) {
        return new Action.Open(page.open(Section.CONFIRM, command));
    }

    private static Action leave(String command) {
        return new Action.Leave(command);
    }

    private static Action panel(String action, String... argument) {
        Map<String, String> arguments = new LinkedHashMap<>();
        arguments.put("action", action);
        if (argument.length == 2) {
            arguments.put(argument[0], argument[1]);
        }
        return new Action.Panel(arguments);
    }

    private static String key(Section section) {
        return section.name().toLowerCase(java.util.Locale.ROOT);
    }

    private static List<Label> lore(String key) {
        return List.of(Label.of(key));
    }

    private void button(int slot, String icon, Label name, Action action) {
        add(slot, icon, name, List.of(), action, null, null, null);
    }

    /** Adds a button, with its description and a hint for every click that its lore does not explain yet. */
    private void add(int slot, String icon, Label name, List<Label> lore, Action left, Action right,
                     Action shift, Action drop) {
        List<Label> lines = new ArrayList<>(lore);
        String key = name.key() == null || !name.key().startsWith("hub.") ? "" : name.key().substring(4);
        if (DESCRIBED.contains(key)) {
            lines.addFirst(Label.of("hub.desc." + key.replace('.', '-')));
        }
        boolean explained = lines.stream().map(Label::key).anyMatch(line -> line != null
                && (line.startsWith("hub.click.") || line.equals("hub.open") || line.equals("hub.module.toggle")));
        if (!explained) {
            if (left != null) {
                lines.add(Label.of("hub.hint.left"));
            }
            if (right != null) {
                lines.add(Label.of("hub.hint.right"));
            }
        }
        buttons.add(new Button(slot, icon, name, List.copyOf(lines), left, right, shift, drop));
    }
}
