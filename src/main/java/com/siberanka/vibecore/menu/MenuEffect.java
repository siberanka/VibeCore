package com.siberanka.vibecore.menu;

import com.siberanka.vibecore.admin.AdminAction;
import com.siberanka.vibecore.shop.ShopCurrency;
import com.siberanka.vibecore.admin.PanelTags;
import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.LogicParser;
import com.siberanka.vibecore.project.Identifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Effects a menu chain may emit, performed only after the chain committed.
 *
 * <pre>
 * emit: {type: message, text: "&lt;green&gt;Bought &lt;var:coins&gt;"}
 * emit: {type: sound, sound: entity.experience_orb.pickup, volume: 1, pitch: 1.2}
 * emit: {type: open, menu: shop/page-2}
 * emit: {type: close}
 * emit: {type: connect, server: lobby}         # send through a BungeeCord or Velocity proxy
 * emit: {type: link, url: "https://store.example.com", text: "&lt;green&gt;Open the store"}   # clickable chat link
 * emit: {type: refresh}
 * emit: {type: money-take, amount: 10.5}        # needs an economy provider
 * emit: {type: money-give, amount: 10}
 * emit: {type: item-take, material: diamond, amount: 3}   # plain items only
 * emit: {type: item-give, material: diamond, amount: 3}
 * emit: {type: open, menu: shop/main, page: return}   # reopen on the page this menu was opened from; or page: 3
 * emit: {type: page, to: next}                 # next, previous, first or last
 * emit: {type: quota, key: "vibecore-generated:shop/farm/wheat/stock", amount: 1, times: quantity}   # shop limits and stock only
 * emit: {type: shop-trade, shop: farm, entry: wheat, kind: buy}   # records the transaction in data/transactions.log
 * emit: {type: quantity, add: 16}              # or set: 1; bounded by the menu's max-quantity
 * emit: {type: money-take, amount: 10, times: quantity}   # amount times the session quantity
 * emit: {type: sell-all, material: wheat, amount: 16, price: 8, max: 2304}   # sells every plain item up to max
 * emit: {type: command, as: console, run: "give <player> diamond 1"}   # see CommandTemplate
 * emit: {type: hud-element, element: health, do: toggle}     # show, hide or toggle for the player
 * emit: {type: hud-animation, element: logo, do: pause}      # play, pause or restart
 * emit: {type: input, var: nick, prompt: "<yellow>Type a name", timeout: 30}   # chat input, then reopen
 * </pre>
 */
public final class MenuEffect {

    private static final Map<String, Set<String>> ARGUMENTS = Map.ofEntries(
            Map.entry("admin", Set.of("action", "module", "setting", "value")),
            Map.entry("message", Set.of("text")),
            Map.entry("sound", Set.of("sound", "volume", "pitch")),
            Map.entry("open", Set.of("menu", "page")),
            Map.entry("close", Set.of()),
            Map.entry("connect", Set.of("server")),
            Map.entry("link", Set.of("url", "text")),
            Map.entry("refresh", Set.of()),
            Map.entry("money-take", Set.of("amount", "times", "currency")),
            Map.entry("money-give", Set.of("amount", "times", "currency")),
            Map.entry("item-take", Set.of("material", "amount", "times")),
            Map.entry("item-give", Set.of("material", "amount", "times")),
            Map.entry("sell-all", Set.of("material", "amount", "price", "max", "currency")),
            Map.entry("page", Set.of("to")),
            Map.entry("quota", Set.of("key", "amount", "times")),
            Map.entry("shop-trade", Set.of("shop", "entry", "kind", "currency")),
            Map.entry("quantity", Set.of("add", "set")),
            Map.entry("command", Set.of("as", "run")),
            Map.entry("input", Set.of("var", "prompt", "timeout")),
            Map.entry("hud-element", Set.of("element", "do")),
            Map.entry("hud-animation", Set.of("element", "do")));

    /** Effects performed together with the variable changes, all or none. */
    public static final Set<String> TRANSACTIONAL = Set.of("money-take", "money-give", "item-take", "item-give",
            "sell-all", "quota");

    /** Largest amount of one material a single effect or sale may move. */
    public static final int MAX_ITEMS = 2304;
    public static final Set<String> PAGE_TARGETS = Set.of("next", "previous", "first", "last");

    private MenuEffect() {
    }

    /** Checks every emit in the chain, including nested branches. */
    public static List<Problem> validate(String path, List<Action> chain) {
        return validate(path, chain, ARGUMENTS.keySet());
    }

    /** Validates the shared syntax and restricts effects to those supported by the caller. */
    public static List<Problem> validate(String path, List<Action> chain, Set<String> supported) {
        List<Problem> problems = new ArrayList<>();
        walk(path, chain, supported, problems);
        return problems;
    }

    private static void walk(String path, List<Action> chain, Set<String> supported, List<Problem> problems) {
        for (int index = 0; index < chain.size(); index++) {
            String at = path + "[" + index + "]";
            switch (chain.get(index)) {
                case Action.Emit emit -> {
                    if (!ARGUMENTS.containsKey(emit.type()) || supported.contains(emit.type())) {
                        check(at + ".emit", emit, problems);
                    } else {
                        problems.add(new Problem(at + ".emit.type", "unknown-effect",
                                "unsupported effect '" + emit.type() + "'"));
                    }
                }
                case Action.If branch -> {
                    walk(at + ".if.then", branch.then(), supported, problems);
                    walk(at + ".if.else", branch.otherwise(), supported, problems);
                }
                default -> {
                }
            }
        }
    }

    private static void check(String path, Action.Emit emit, List<Problem> problems) {
        Set<String> allowed = ARGUMENTS.get(emit.type());
        if (allowed == null) {
            problems.add(new Problem(path + ".type", "unknown-effect", "use message, sound, open, close, refresh,"
                    + " connect, link, page, quantity, money-take, money-give, item-take, item-give, sell-all, command, input, hud-element, hud-animation or admin"));
            return;
        }
        for (String name : emit.arguments().keySet()) {
            if (!allowed.contains(name)) {
                problems.add(new Problem(path + "." + name, "unknown-key", "not an argument of " + emit.type()));
            }
        }
        Map<String, String> arguments = emit.arguments();
        switch (emit.type()) {
            case "admin" -> problems.addAll(AdminAction.parse(path, arguments).problems());
            case "message" -> {
                PanelTags.validate(path + ".text",
                        arguments.getOrDefault("text", ""), problems);
                if (arguments.getOrDefault("text", "").isEmpty()) {
                    problems.add(new Problem(path + ".text", "missing", "a message needs text"));
                }
            }
            case "sound" -> {
                String sound = arguments.getOrDefault("sound", "");
                if (!sound.matches("([a-z0-9_.-]+:)?[a-z0-9_./-]+")) {
                    problems.add(new Problem(path + ".sound", "format", "expected a sound key such as ui.button.click"));
                }
                range(path + ".volume", arguments.get("volume"), 0, 4, problems);
                range(path + ".pitch", arguments.get("pitch"), 0.5, 2, problems);
            }
            case "connect" -> {
                if (!arguments.getOrDefault("server", "").matches("[A-Za-z0-9_.-]{1,64}")) {
                    problems.add(new Problem(path + ".server", "format", "expected a server name of the proxy"));
                }
            }
            case "link" -> {
                if (!webAddress(arguments.getOrDefault("url", ""))) {
                    problems.add(new Problem(path + ".url", "format",
                            "expected a fixed https:// address without a user name"));
                }
                PanelTags.validate(path + ".text", arguments.getOrDefault("text", ""), problems);
                if (arguments.getOrDefault("text", "").isEmpty()) {
                    problems.add(new Problem(path + ".text", "missing", "a link needs text"));
                }
            }
            case "input" -> {
                if (!Identifier.parse(path + ".var", arguments.get("var")).isAccepted()) {
                    problems.add(new Problem(path + ".var", "format", "expected a variable identifier"));
                }
                if (arguments.getOrDefault("prompt", "").isEmpty()) {
                    problems.add(new Problem(path + ".prompt", "missing", "an input needs a prompt"));
                }
                range(path + ".timeout", arguments.getOrDefault("timeout", "30"), 5, 300, problems);
            }
            case "command" -> {
                if (!Set.of("console", "player").contains(arguments.getOrDefault("as", ""))) {
                    problems.add(new Problem(path + ".as", "format", "expected console or player"));
                }
                problems.addAll(CommandTemplate.parse(path + ".run", arguments.get("run")).problems());
            }
            case "hud-element", "hud-animation" -> {
                if (!arguments.getOrDefault("element", "").matches("[a-z0-9_]{1,24}")) {
                    problems.add(new Problem(path + ".element", "format", "expected the name of a HUD element"));
                }
                Set<String> actions = emit.type().equals("hud-element") ? Set.of("show", "hide", "toggle")
                        : Set.of("play", "pause", "restart");
                if (!actions.contains(arguments.getOrDefault("do", ""))) {
                    problems.add(new Problem(path + ".do", "format", "use one of " + new java.util.TreeSet<>(actions)));
                }
            }
            case "page" -> {
                if (!PAGE_TARGETS.contains(arguments.getOrDefault("to", ""))) {
                    problems.add(new Problem(path + ".to", "format", "use next, previous, first or last"));
                }
            }
            case "quantity" -> {
                boolean add = arguments.containsKey("add");
                boolean set = arguments.containsKey("set");
                if (add == set) {
                    problems.add(new Problem(path, "quantity", "set exactly one of add or set"));
                } else {
                    String value = arguments.get(add ? "add" : "set");
                    if (!value.matches("-?[0-9]{1,3}")) {
                        problems.add(new Problem(path + (add ? ".add" : ".set"), "type", "expected a whole number"));
                    } else {
                        range(path + (add ? ".add" : ".set"), value, add ? -64 : 1, 64, problems);
                    }
                }
            }
            case "sell-all" -> {
                currency(path, arguments, problems);
                if (!arguments.getOrDefault("material", "").matches("[a-z0-9_]{1,64}")) {
                    problems.add(new Problem(path + ".material", "format", "expected a lower-case material key"));
                }
                if (!arguments.getOrDefault("amount", "").matches("[0-9]{1,2}")) {
                    problems.add(new Problem(path + ".amount", "type", "expected the bundle size, a whole number"));
                } else {
                    range(path + ".amount", arguments.get("amount"), 1, 64, problems);
                }
                if (LogicParser.parseMoney(arguments.get("price")) == null) {
                    problems.add(new Problem(path + ".price", "range",
                            "expected a positive price with at most two decimals"));
                }
                String max = arguments.getOrDefault("max", Integer.toString(MAX_ITEMS));
                if (!max.matches("[0-9]{1,4}")) {
                    problems.add(new Problem(path + ".max", "type", "expected a whole number"));
                } else {
                    range(path + ".max", max, 1, MAX_ITEMS, problems);
                }
            }
            case "money-take", "money-give" -> {
                currency(path, arguments, problems);
                if (arguments.containsKey("times") && !arguments.get("times").equals("quantity")) {
                    problems.add(new Problem(path + ".times", "format", "only 'quantity' is allowed"));
                }
                if (LogicParser.parseMoney(arguments.get("amount")) == null) {
                    problems.add(new Problem(path + ".amount", "range",
                            "expected a positive amount with at most two decimals"));
                }
            }
            case "item-take", "item-give" -> {
                if (arguments.containsKey("times") && !arguments.get("times").equals("quantity")) {
                    problems.add(new Problem(path + ".times", "format", "only 'quantity' is allowed"));
                }
                if (!arguments.getOrDefault("material", "").matches("[a-z0-9_]{1,64}")) {
                    problems.add(new Problem(path + ".material", "format", "expected a lower-case material key"));
                }
                range(path + ".amount", arguments.getOrDefault("amount", "1"), 1, 2304, problems);
                if (!arguments.getOrDefault("amount", "1").matches("[0-9]{1,4}")) {
                    problems.add(new Problem(path + ".amount", "type", "expected a whole number"));
                }
            }
            case "open" -> {
                if (!Identifier.parse(path + ".menu", arguments.get("menu")).isAccepted()) {
                    problems.add(new Problem(path + ".menu", "format", "expected a menu identifier"));
                }
                String page = arguments.get("page");
                if (page != null && !page.equals("return") && !page.matches("[1-9][0-9]{0,2}")) {
                    problems.add(new Problem(path + ".page", "format", "expected return or a page number from 1"));
                }
            }
            case "quota" -> {
                if (arguments.containsKey("times") && !arguments.get("times").equals("quantity")) {
                    problems.add(new Problem(path + ".times", "format", "only 'quantity' is allowed"));
                }
                String key = arguments.get("key");
                if (key == null || !Identifier.parse(path + ".key", key).isAccepted()
                        || !com.siberanka.vibecore.variable.VariableStore.isGenerated(Identifier.parse("key", key).orThrow())) {
                    problems.add(new Problem(path + ".key", "format", "expected the key of a shop limit or stock"));
                }
                range(path + ".amount", arguments.getOrDefault("amount", "1"), 1, 1_000_000, problems);
                if (!arguments.getOrDefault("amount", "1").matches("[0-9]{1,7}")) {
                    problems.add(new Problem(path + ".amount", "type", "expected a whole number"));
                }
            }
            case "shop-trade" -> {
                currency(path, arguments, problems);
                if (!arguments.getOrDefault("shop", "").matches("[a-z0-9_./-]{1,100}")) {
                    problems.add(new Problem(path + ".shop", "format", "expected a shop path"));
                }
                if (!arguments.getOrDefault("entry", "").matches("[a-z0-9_-]{1,32}")) {
                    problems.add(new Problem(path + ".entry", "format", "expected an entry key"));
                }
                if (!Set.of("buy", "sell", "sell-all").contains(arguments.getOrDefault("kind", ""))) {
                    problems.add(new Problem(path + ".kind", "format", "use buy, sell or sell-all"));
                }
            }
            default -> {
            }
        }
    }

    /** Only plain https addresses: what a player is offered to open is exactly what the file says. */
    private static boolean webAddress(String url) {
        if (url.length() > 256 || !url.startsWith("https://")) {
            return false;
        }
        try {
            java.net.URI address = new java.net.URI(url);
            return address.getHost() != null && address.getRawUserInfo() == null;
        } catch (java.net.URISyntaxException invalid) {
            return false;
        }
    }

    private static void range(String path, String raw, double min, double max, List<Problem> problems) {
        if (raw == null) {
            return;
        }
        try {
            double value = Double.parseDouble(raw);
            if (value >= min && value <= max) {
                return;
            }
        } catch (NumberFormatException ignored) {
            // reported below
        }
        problems.add(new Problem(path, "range", "must be a number from " + min + " to " + max));
    }

    public static float number(String raw, float fallback) {
        return raw == null ? fallback : Float.parseFloat(raw);
    }

    private static void currency(String path, Map<String, String> arguments, List<Problem> problems) {
        String currency = arguments.get("currency");
        if (currency != null && !ShopCurrency.validId(currency)) {
            problems.add(new Problem(path + ".currency", "format", "expected a currency id"));
        }
    }

}
