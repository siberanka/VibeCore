package com.siberanka.vibecore.menu;

import com.siberanka.vibecore.core.validation.Problem;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.Operand;
import com.siberanka.vibecore.pack.PackSource;
import com.siberanka.vibecore.project.DefinitionFiles;
import com.siberanka.vibecore.project.Identifier;
import com.siberanka.vibecore.shop.ShopCatalog;
import com.siberanka.vibecore.shop.ShopCurrency;
import com.siberanka.vibecore.variable.VariableDefinition;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * Every menu of the data folder, validated together and against the declared
 * variables: a menu that refers to an unknown variable or opens an unknown menu
 * rejects the whole candidate.
 *
 * <p>Menus live in {@code menus/}; the file {@code menus/shop/main.yml} becomes
 * {@code vibecore:shop/main}. Variables are declared in {@code variables.yml}.
 */
public record MenuCatalog(Map<Identifier, MenuDefinition> menus, ShopCatalog shopCatalog,
                          Map<String, ShopCurrency> currencies) {
    public MenuCatalog(Map<Identifier, MenuDefinition> menus, ShopCatalog shopCatalog) {
        this(menus, shopCatalog, Map.of());
    }

    public MenuCatalog {
        currencies = Map.copyOf(currencies);
        menus = Map.copyOf(menus);
        shopCatalog = shopCatalog == null ? ShopCatalog.empty() : shopCatalog;
    }

    public MenuCatalog(Map<Identifier, MenuDefinition> menus) {
        this(menus, ShopCatalog.empty());
    }

    public Optional<MenuDefinition> menu(Identifier id) {
        return Optional.ofNullable(menus.get(id));
    }

    public static Result<MenuCatalog> load(Path dataFolder, Predicate<String> materialExists,
                                           Set<String> allowedCommands,
                                           Map<Identifier, VariableDefinition> variables) {
        return load(dataFolder, materialExists, allowedCommands, variables, name -> false);
    }

    public static Result<MenuCatalog> load(Path dataFolder, Predicate<String> materialExists,
                                           Set<String> allowedCommands,
                                           Map<Identifier, VariableDefinition> variables,
                                           Predicate<String> commandTaken) {
        return load(dataFolder, materialExists, key -> 64, allowedCommands, variables, commandTaken);
    }

    /**
     * @param commandTaken whether the server already has a command of that name that is not a menu command
     */
    public static Result<MenuCatalog> load(Path dataFolder, Predicate<String> materialExists,
                                           ToIntFunction<String> maxStack, Set<String> allowedCommands,
                                           Map<Identifier, VariableDefinition> variables,
                                           Predicate<String> commandTaken) {
        return load(dataFolder, materialExists, maxStack, allowedCommands, variables, commandTaken, Map.of());
    }

    public static Result<MenuCatalog> load(Path dataFolder, Predicate<String> materialExists,
                                           ToIntFunction<String> maxStack, Set<String> allowedCommands,
                                           Map<Identifier, VariableDefinition> variables, Predicate<String> commandTaken,
                                           Map<String, ShopCurrency> currencies) {
        List<Problem> problems = new ArrayList<>();
        ShopCurrency.validate(currencies, variables, materialExists, problems);
        TreeMap<Identifier, MenuDefinition> menus = new TreeMap<>();
        for (var entry : DefinitionFiles.read(dataFolder.resolve("menus"), "menus", problems).entrySet()) {
            Result<MenuDefinition> menu = MenuParser.parse(entry.getKey(), entry.getValue(), materialExists);
            problems.addAll(DefinitionFiles.label("menus", entry.getKey(), menu.problems()));
            if (menu.isAccepted()) {
                menus.put(entry.getKey(), menu.orThrow());
            }
        }
        ShopCatalog shops = ShopCatalog.load(dataFolder, materialExists, maxStack, currencies, problems);
        for (var generated : shops.documents().entrySet()) {
            Identifier owner = shops.owners().get(generated.getKey());
            Result<MenuDefinition> menu = MenuParser.parse(generated.getKey(), generated.getValue(), materialExists);
            problems.addAll(DefinitionFiles.label(ShopCatalog.FOLDER, owner, menu.problems()));
            if (menus.containsKey(generated.getKey())) {
                problems.add(new Problem(label(generated.getKey(), shops), "duplicate-id", "the menu id "
                        + generated.getKey() + " is already used by a file in menus/"));
            } else if (menu.isAccepted()) {
                menus.put(generated.getKey(), menu.orThrow());
            }
        }
        Set<Identifier> quotaKeys = new HashSet<>();
        shops.quotas().forEach(spec -> quotaKeys.add(spec.key()));
        for (MenuDefinition menu : menus.values()) {
            checkReferences(label(menu.id(), shops), menu, variables, menus.keySet(), materialExists, allowedCommands,
                    quotaKeys, currencies, problems);
        }
        checkPackReferences(dataFolder, menus.values(), shops, problems);
        Map<Identifier, List<String>> declared = new TreeMap<>();
        menus.values().forEach(menu -> declared.put(menu.id(), menu.openCommands()));
        problems.addAll(OpenCommandNames.conflicts(declared, commandTaken, id -> label(id, shops)));
        if (!problems.isEmpty()) {
            return Result.rejected(problems);
        }
        return Result.accepted(new MenuCatalog(menus, shops, currencies));
    }

    /** Backgrounds and bare item ids must exist in {@code assets/pack.yml}, which is only read when used. */
    private static void checkPackReferences(Path dataFolder, Collection<MenuDefinition> menus, ShopCatalog shops,
                                            List<Problem> problems) {
        if (menus.stream().allMatch(menu -> menu.background() == null && menu.packItems().isEmpty())) {
            return;
        }
        Result<PackSource> loaded = PackSource.load(dataFolder);
        if (!loaded.isAccepted()) {
            problems.addAll(loaded.problems());
            return;
        }
        PackSource pack = loaded.orThrow();
        for (MenuDefinition menu : menus) {
            if (menu.background() != null && !pack.backgrounds().containsKey(menu.background())) {
                problems.add(new Problem(label(menu.id(), shops) + ": background", "unknown-background",
                        "'" + menu.background() + "' is not a background in assets/pack.yml"));
            }
            menu.packItems().stream().sorted()
                    .filter(item -> !item.equals(PackSource.INVISIBLE_ITEM) && !pack.items().containsKey(item))
                    .forEach(item -> problems.add(new Problem(label(menu.id(), shops) + ": model", "unknown-pack-item",
                            "'" + item + "' is not an item in assets/pack.yml")));
        }
    }

    /** File a menu came from: a shop file for generated menus, a menu file otherwise. */
    private static String label(Identifier id, ShopCatalog shops) {
        Identifier owner = shops.owners().get(id);
        return owner != null ? ShopCatalog.FOLDER + "/" + owner.path() + ".yml" : "menus/" + id.path() + ".yml";
    }

    /** Identifiers and keys a menu refers to. */
    private record Refs(Set<Identifier> variables, Set<Identifier> menus, Set<String> materials,
                        List<CommandTemplate> commands, Set<Identifier> inputs, Set<Identifier> quotas,
                        Set<String> currencies, Set<Identifier> writes, Set<String> payments) {
        Refs() {
            this(new HashSet<>(), new HashSet<>(), new HashSet<>(), new ArrayList<>(), new HashSet<>(),
                    new HashSet<>(), new HashSet<>(), new HashSet<>(), new HashSet<>());
        }
    }

    private static void checkReferences(String label, MenuDefinition menu, Map<Identifier, VariableDefinition> variables,
                                        Set<Identifier> menus, Predicate<String> materialExists,
                                        Set<String> allowedCommands, Set<Identifier> quotaKeys,
                                        Map<String, ShopCurrency> currencies, List<Problem> problems) {
        Refs refs = new Refs();
        collect(menu.openCondition(), refs);
        collectChain(label, menu.onOpen(), refs, currencies, problems);
        collectChain(label, menu.onClose(), refs, currencies, problems);
        List<MenuItem> all = new ArrayList<>(menu.items());
        if (menu.pages() != null) {
            all.addAll(menu.pages().entries());
        }
        for (MenuItem item : all) {
            collect(item.visible(), refs);
            item.states().forEach(state -> collect(state.when(), refs));
            for (ClickChannel channel : EnumSet.allOf(ClickChannel.class)) {
                collectChain(label, item.actionsFor(channel), refs, currencies, problems);
            }
        }
        checkReferences(label, refs, variables, menus, materialExists, allowedCommands, quotaKeys, problems);
        checkCurrencies(label, refs, currencies.keySet(), problems);
    }

    private static void checkCurrencies(String label, Refs refs, Set<String> declared, List<Problem> problems) {
        refs.currencies().stream().filter(id -> !id.equals(ShopCurrency.DEFAULT_ID) && !declared.contains(id))
                .sorted().forEach(id -> problems.add(
                        new Problem(label, "unknown-currency", id + " is not declared in config.yml")));
    }

    private static void collectChain(String label, List<Action> chain, Refs refs,
                                     Map<String, ShopCurrency> currencies, List<Problem> problems) {
        refs.writes().clear();
        refs.payments().clear();
        collect(chain, refs);
        for (String id : refs.payments()) {
            ShopCurrency currency = currencies.get(id);
            if (currency != null && currency.backing() instanceof ShopCurrency.Variable variable
                    && refs.writes().contains(variable.key())) {
                problems.add(new Problem(label, "currency-write", "an action chain cannot trade in " + id
                        + " and write directly to its balance " + variable.key()));
            }
        }
    }

    /** Validates references in a chain and its surrounding conditions using menu action rules. */
    public static List<Problem> checkReferences(String label, List<Condition> conditions, List<Action> chain,
                                                Map<Identifier, VariableDefinition> variables, Set<Identifier> menus,
                                                Predicate<String> materialExists, Set<String> allowedCommands,
                                                Set<String> currencies) {
        Refs refs = new Refs();
        conditions.forEach(condition -> collect(condition, refs));
        collect(chain, refs);
        List<Problem> problems = new ArrayList<>();
        checkReferences(label, refs, variables, menus, materialExists, allowedCommands, Set.of(), problems);
        checkCurrencies(label, refs, currencies, problems);
        return problems;
    }

    private static void checkReferences(String label, Refs refs, Map<Identifier, VariableDefinition> variables,
                                        Set<Identifier> menus, Predicate<String> materialExists,
                                        Set<String> allowedCommands, Set<Identifier> quotaKeys,
                                        List<Problem> problems) {
        refs.quotas().stream().filter(key -> !quotaKeys.contains(key)).sorted().forEach(key ->
                problems.add(new Problem(label, "unknown-quota", key + " is not the limit or stock of a shop entry")));
        refs.variables().stream().filter(key -> !variables.containsKey(key)).sorted().forEach(key ->
                problems.add(new Problem(label, "unknown-variable", key + " is not declared in variables.yml")));
        refs.menus().stream().filter(key -> !menus.contains(key)).sorted().forEach(key ->
                problems.add(new Problem(label, "unknown-menu", "opens " + key + ", which is not a valid menu")));
        refs.materials().stream().filter(key -> !materialExists.test(key)).sorted().forEach(key ->
                problems.add(new Problem(label, "unknown-material", "'" + key + "' is not an item here")));
        for (Identifier key : refs.inputs()) {
            VariableDefinition definition = variables.get(key);
            if (definition == null) {
                problems.add(new Problem(label, "unknown-variable", key + " is not declared in variables.yml"));
            } else if (definition.scope() == com.siberanka.vibecore.variable.VariableScope.SESSION
                    || definition.scope() == com.siberanka.vibecore.variable.VariableScope.PERSISTENT_GLOBAL) {
                problems.add(new Problem(label, "scope", key
                        + " must be an online-player or persistent-player variable to receive chat input"));
            }
        }
        for (CommandTemplate command : refs.commands()) {
            command.checkAllowed(label, allowedCommands).ifPresent(problems::add);
            for (Identifier key : command.variables()) {
                VariableDefinition definition = variables.get(key);
                if (definition == null) {
                    problems.add(new Problem(label, "unknown-variable", key + " is not declared in variables.yml"));
                } else if (definition.type() == com.siberanka.vibecore.variable.VariableType.TEXT) {
                    problems.add(new Problem(label, "type", key + " is text and cannot be inserted into a command"));
                }
            }
        }
    }

    private static void collect(List<Action> chain, Refs refs) {
        for (Action action : chain) {
            switch (action) {
                case Action.SetVariable set -> {
                    refs.variables().add(set.key());
                    refs.writes().add(set.key());
                    collect(set.value(), refs);
                }
                case Action.AddVariable add -> write(refs, add.key());
                case Action.ToggleVariable toggle -> write(refs, toggle.key());
                case Action.ResetVariable reset -> write(refs, reset.key());
                case Action.Cooldown cooldown -> write(refs, cooldown.key());
                case Action.If branch -> {
                    collect(branch.condition(), refs);
                    collect(branch.then(), refs);
                    collect(branch.otherwise(), refs);
                }
                case Action.Emit emit -> {
                    String currency = emit.arguments().get("currency");
                    if (currency != null) {
                        refs.currencies().add(currency);
                        if (emit.type().startsWith("money-") || emit.type().equals("sell-all")) {
                            refs.payments().add(currency);
                        }
                    }
                    if (emit.type().equals("open")) {
                        Identifier.parse("menu", emit.arguments().get("menu")).map(refs.menus()::add);
                    } else if (emit.type().startsWith("item-") || emit.type().equals("sell-all")) {
                        refs.materials().add(emit.arguments().getOrDefault("material", ""));
                    } else if (emit.type().equals("input")) {
                        Identifier.parse("var", emit.arguments().get("var")).map(refs.inputs()::add);
                    } else if (emit.type().equals("quota")) {
                        Identifier.parse("key", emit.arguments().get("key")).map(refs.quotas()::add);
                    } else if (emit.type().equals("command")) {
                        CommandTemplate.parse("run", emit.arguments().get("run")).map(refs.commands()::add);
                    }
                }
                case Action.Fail ignored -> {
                }
            }
        }
    }

    private static void collect(Condition condition, Refs refs) {
        if (condition == null) {
            return;
        }
        switch (condition) {
            case Condition.Compare compare -> {
                collect(compare.left(), refs);
                collect(compare.right(), refs);
            }
            case Condition.All all -> all.conditions().forEach(child -> collect(child, refs));
            case Condition.Any any -> any.conditions().forEach(child -> collect(child, refs));
            case Condition.Not not -> collect(not.condition(), refs);
            case Condition.Fact fact -> {
                if (fact.type().equals("money") && fact.arguments().containsKey("currency")) {
                    refs.currencies().add(fact.arguments().get("currency"));
                } else if (fact.type().equals("item")) {
                    refs.materials().add(fact.arguments().get("material"));
                } else if (fact.type().equals("quota")) {
                    Identifier.parse("key", fact.arguments().get("key")).map(refs.quotas()::add);
                }
            }
            case Condition.Chance ignored -> {
            }
        }
    }

    private static void write(Refs refs, Identifier key) {
        refs.variables().add(key);
        refs.writes().add(key);
    }

    private static void collect(Operand operand, Refs refs) {
        if (operand instanceof Operand.Variable variable) {
            refs.variables().add(variable.key());
        }
    }
}
