package com.siberanka.vibecore.world;

import com.siberanka.vibecore.core.text.Messages;
import com.siberanka.vibecore.integration.chat.ChatProfiles;
import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.integration.economy.Economies;
import com.siberanka.vibecore.integration.economy.EconomyProvider;
import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.Facts;
import com.siberanka.vibecore.logic.LogicParser;
import com.siberanka.vibecore.logic.SideEffects;
import com.siberanka.vibecore.variable.VariableValue;
import com.siberanka.vibecore.variable.VariableContext;
import com.siberanka.vibecore.variable.VariableStore;
import com.siberanka.vibecore.shop.ShopCurrency;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import net.kyori.adventure.text.Component;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/**
 * The viewer's money, items and permissions as seen by a menu chain.
 *
 * <p>All checks and changes happen on the server thread within one tick, from
 * one snapshot. Money is withdrawn and items are taken before anything is
 * given; when a later step fails, earlier steps are reverted. A revert that
 * itself fails is never hidden: it is logged as compensation-required and
 * appended to {@code data/transactions.log} with a transaction id.
 */
public final class PlayerWorld implements Facts, SideEffects {

    private final Player player;
    private final Messages messages;
    private final Logger logger;
    private final Path ledger;
    private volatile TransactionPlan lastPlan;

    private final Facts adminFacts;
    private final Map<String, ShopCurrency> currencies;
    private final VariableStore store;

    public PlayerWorld(Player player, Messages messages, Logger logger, Path ledger, Facts adminFacts,
                       Map<String, ShopCurrency> currencies, VariableStore store) {
        this.currencies = currencies;
        this.store = store;
        this.player = player;
        this.messages = messages;
        this.logger = logger;
        this.ledger = ledger;
        this.adminFacts = adminFacts;
    }

    private Optional<EconomyProvider> economy() {
        return Economies.find(player.getServer());
    }

    @Override
    public Result<Boolean> test(Condition.Fact fact) {
        if (fact.arguments().containsKey("times")) {
            return Result.rejected("condition", "unsupported-fact", "'times: quantity' needs an amount selector menu");
        }
        return switch (fact.type()) {
            case "money" -> {
                String id = fact.arguments().getOrDefault("currency", ShopCurrency.DEFAULT_ID);
                ShopCurrency currency = currency(id);
                BigDecimal amount = new BigDecimal(fact.arguments().get("amount"));
                if (currency == null || !currency.represents(amount)) {
                    yield Result.accepted(false);
                }
                yield balance(currency, economyIfVault(currency)).map(value -> value.compareTo(amount) >= 0);
            }
            case "item" -> Result.accepted(snapshot(storage(), Map.of()).count(fact.arguments().get("material"))
                    >= Integer.parseInt(fact.arguments().get("amount")));
            case "permission" -> Result.accepted(player.hasPermission(fact.arguments().get("node")));
            default -> adminFacts.test(fact);
        };
    }

    @Override
    public Result<VariableValue> data(String name) {
        Location location = player.getLocation();
        VariableValue value = switch (name) {
            case "name" -> VariableValue.text(player.getName());
            case "uuid" -> VariableValue.text(player.getUniqueId().toString());
            case "world" -> VariableValue.text(player.getWorld().getName());
            case "biome" -> VariableValue.text(location.getBlock().getBiome().getKey().getKey());
            case "gamemode" -> VariableValue.text(player.getGameMode().name().toLowerCase(Locale.ROOT));
            case "health" -> VariableValue.number(player.getHealth());
            case "max-health" -> VariableValue.number(attribute(Attribute.MAX_HEALTH));
            case "food" -> VariableValue.number(player.getFoodLevel());
            case "saturation" -> VariableValue.number(player.getSaturation());
            case "armor" -> VariableValue.number(attribute(Attribute.ARMOR));
            case "air" -> VariableValue.number(player.getRemainingAir());
            case "level" -> VariableValue.number(player.getLevel());
            case "exp" -> VariableValue.number(player.getExp());
            case "x" -> VariableValue.number(location.getBlockX());
            case "y" -> VariableValue.number(location.getBlockY());
            case "z" -> VariableValue.number(location.getBlockZ());
            case "ping" -> VariableValue.number(player.getPing());
            case "online" -> VariableValue.number(player.getServer().getOnlinePlayers().size());
            case "time" -> VariableValue.number(player.getWorld().getTime());
            case "flying" -> VariableValue.bool(player.isFlying());
            case "sneaking" -> VariableValue.bool(player.isSneaking());
            case "balance" -> economy().map(provider -> VariableValue.number(provider.balance(player).doubleValue()))
                    .orElse(null);
            case "group" -> VariableValue.text(ChatProfiles.plain(ChatProfiles.of(player).group()));
            case "prefix" -> VariableValue.text(ChatProfiles.plain(ChatProfiles.of(player).prefix()));
            case "suffix" -> VariableValue.text(ChatProfiles.plain(ChatProfiles.of(player).suffix()));
            default -> null;
        };
        if (value == null && name.equals("balance")) {
            return Result.rejected("data", "economy-missing", "no economy is available for data 'balance'");
        }
        return value == null ? Facts.super.data(name) : Result.accepted(value);
    }

    private double attribute(Attribute attribute) {
        AttributeInstance instance = player.getAttribute(attribute);
        double value = instance == null ? 0 : instance.getValue();
        return Double.isFinite(value) ? value : 0;
    }

    private ItemStack[] storage() {
        ItemStack[] contents = player.getInventory().getStorageContents();
        ItemStack[] copy = new ItemStack[contents.length];
        for (int index = 0; index < contents.length; index++) {
            copy[index] = contents[index] == null ? null : contents[index].clone();
        }
        return copy;
    }

    private Map<String, ItemStack> namedCurrencyItems() {
        Map<String, ItemStack> named = new LinkedHashMap<>();
        for (ShopCurrency currency : currencies.values()) {
            if (currency.backing() instanceof ShopCurrency.Item item && item.exactName() != null) {
                named.computeIfAbsent(item.inventoryKey(), key -> {
                    ItemStack stack = new ItemStack(Material.matchMaterial(item.material()));
                    stack.editMeta(meta -> meta.displayName(Component.text(item.exactName())));
                    return stack;
                });
            }
        }
        return named;
    }

    private static InventoryModel snapshot(ItemStack[] contents, Map<String, ItemStack> named) {
        List<InventoryModel.Slot> slots = new ArrayList<>(contents.length);
        for (ItemStack stack : contents) {
            if (stack == null || stack.getType().isAir() || stack.getAmount() <= 0) {
                slots.add(InventoryModel.Slot.EMPTY);
            } else {
                String material = stack.getType().getKey().getKey();
                String exact = stack.hasItemMeta() ? named.entrySet().stream()
                        .filter(entry -> stack.isSimilar(entry.getValue())).map(Map.Entry::getKey)
                        .findFirst().orElse(null) : null;
                slots.add(new InventoryModel.Slot(exact == null ? material : exact, stack.getAmount(),
                        exact != null || !stack.hasItemMeta()));
            }
        }
        return new InventoryModel(slots, key -> {
            ItemStack prototype = named.get(key);
            Material material = prototype == null ? Material.matchMaterial(key) : prototype.getType();
            return material == null ? 0 : material.getMaxStackSize();
        });
    }

    private ShopCurrency currency(String id) {
        return currencies.getOrDefault(id, ShopCurrency.DEFAULT_ID.equals(id) ? ShopCurrency.DEFAULT : null);
    }

    private EconomyProvider economyIfVault(ShopCurrency currency) {
        return currency.backing() instanceof ShopCurrency.Vault ? economy().orElse(null) : null;
    }

    private Result<BigDecimal> balance(ShopCurrency currency, EconomyProvider economy) {
        return switch (currency.backing()) {
            case ShopCurrency.Vault ignored -> economy == null
                    ? Result.rejected("has-money", "economy-missing", "no economy provider is active")
                    : Result.accepted(economy.balance(player));
            case ShopCurrency.Item item -> Result.accepted(BigDecimal.valueOf(
                    snapshot(storage(), namedCurrencyItems()).count(item.inventoryKey())));
            case ShopCurrency.Variable variable -> variableBalance(currency, variable, playerContext());
        };
    }

    private VariableContext playerContext() {
        return VariableContext.player(player.getUniqueId());
    }

    private Result<BigDecimal> variableBalance(ShopCurrency currency, ShopCurrency.Variable variable,
                                               VariableContext context) {
        return store.definition(variable.key()).flatMap(definition -> {
            if (!currency.accepts(definition)) {
                return Result.rejected("currency", "invalid-account", "currency variable has an incompatible definition");
            }
            return store.get(variable.key(), context).flatMap(value -> {
                BigDecimal balance = BigDecimal.valueOf(((VariableValue.NumberValue) value).value());
                return balance.signum() >= 0 && currency.represents(balance) ? Result.accepted(balance)
                        : Result.rejected("currency", "invalid-balance", "currency balance is negative or has excessive precision");
            });
        });
    }

    private Result<Undo> unmet(String key, String amount, String material) {
        String template = messages.template(player, key)
                .replace("<amount>", amount).replace("<material>", material);
        return Result.rejected("transaction", UNMET, template);
    }

    @Override
    public Result<Undo> perform(List<Action.Emit> effects) {
        lastPlan = null;
        TransactionPlan requested = TransactionPlan.of(effects);
        if (requested.empty()) {
            return Result.accepted(() -> {});
        }
        var requestedPayments = payments(requested);
        if (!requestedPayments.isAccepted()) {
            return Result.rejected(requestedPayments.problems());
        }
        for (TransactionPlan.Sale sale : requested.sales()) {
            ShopCurrency currency = currency(sale.currency());
            if (currency == null || !currency.represents(sale.price())) {
                return Result.rejected("sell-all.currency", "invalid-currency", sale.currency());
            }
        }

        ItemStack[] before = storage();
        Map<String, ItemStack> named = namedCurrencyItems();
        InventoryModel model = snapshot(before, named);
        for (var payment : requestedPayments.orThrow().entrySet()) {
            if (payment.getKey() instanceof ShopCurrency.Item item && payment.getValue().take().signum() > 0
                    && !takeCurrency(model, item, payment.getValue().take())) {
                return unmet("menu.not-enough-money", payment.getValue().take().toPlainString(), "");
            }
        }

        Result<TransactionPlan> resolved = requested.resolveSales(model, id -> currency(id).decimals());
        if (!resolved.isAccepted()) {
            return unmet("menu.nothing-to-sell", "", resolved.problems().getFirst().detail());
        }
        TransactionPlan plan = resolved.orThrow();
        var shortfall = plan.applyTo(model);
        if (shortfall.isPresent()) {
            String material = shortfall.get().material();
            return shortfall.get().missing()
                    ? unmet("menu.not-enough-items", Integer.toString(plan.itemTake().get(material)), material)
                    : unmet("menu.inventory-full", "", material);
        }

        var grouped = payments(plan);
        if (!grouped.isAccepted()) {
            return Result.rejected(grouped.problems());
        }
        TransactionPlan.Payment vault = grouped.orThrow().getOrDefault(new ShopCurrency.Vault(),
                TransactionPlan.Payment.ZERO);
        EconomyProvider economy = null;
        if (!vault.equals(TransactionPlan.Payment.ZERO)) {
            economy = economy().orElse(null);
            if (economy == null) {
                return unmet("menu.economy-missing", "", "");
            }
            BigDecimal balance = economy.balance(player);
            if (balance.compareTo(vault.take()) < 0) {
                return unmet("menu.not-enough-money", vault.take().subtract(balance).toPlainString(), "");
            }
        }

        List<VariableStore.Write> writes = new ArrayList<>();
        List<VariableStore.Write> restores = new ArrayList<>();
        VariableContext playerContext = playerContext();
        for (var payment : grouped.orThrow().entrySet()) {
            BigDecimal give = payment.getValue().give();
            if (payment.getKey() instanceof ShopCurrency.Item item && give.signum() > 0
                    && (give.compareTo(BigDecimal.valueOf(2304)) > 0
                    || !model.give(item.inventoryKey(), give.intValueExact()))) {
                return unmet("menu.inventory-full", "", item.material());
            }
            if (payment.getKey() instanceof ShopCurrency.Variable variable) {
                ShopCurrency account = currencyFor(plan, variable);
                var balance = variableBalance(account, variable, playerContext);
                if (!balance.isAccepted()) {
                    return Result.rejected(balance.problems());
                }
                BigDecimal take = payment.getValue().take();
                if (balance.orThrow().compareTo(take) < 0) {
                    return unmet("menu.not-enough-money", take.subtract(balance.orThrow()).toPlainString(), "");
                }
                BigDecimal next = balance.orThrow().subtract(take).add(give);
                double value = next.doubleValue();
                if (!Double.isFinite(value) || BigDecimal.valueOf(value).compareTo(next) != 0) {
                    return Result.rejected("currency", "range", "currency balance cannot be stored exactly");
                }
                writes.add(new VariableStore.Write(variable.key(), playerContext, VariableValue.number(value)));
                restores.add(store.snapshot(variable.key(), playerContext).orThrow());
            }
        }

        return commit(plan, before, model, named, economy, vault, writes, restores);
    }

    private ShopCurrency currencyFor(TransactionPlan plan, ShopCurrency.Variable backing) {
        return plan.currencies().keySet().stream().map(this::currency)
                .filter(currency -> currency.backing().equals(backing))
                .min(java.util.Comparator.comparingInt(ShopCurrency::decimals)).orElseThrow();
    }

    private Result<Map<ShopCurrency.Backing, TransactionPlan.Payment>> payments(TransactionPlan plan) {
        Map<ShopCurrency.Backing, TransactionPlan.Payment> grouped = new LinkedHashMap<>();
        Map<String, TransactionPlan.Payment> byId = new LinkedHashMap<>(plan.currencies());
        var vault = plan.payment(ShopCurrency.DEFAULT_ID);
        if (!vault.equals(TransactionPlan.Payment.ZERO)) {
            byId.put(ShopCurrency.DEFAULT_ID, vault);
        }
        for (var entry : byId.entrySet()) {
            ShopCurrency currency = currency(entry.getKey());
            var value = entry.getValue();
            if (currency == null || !currency.represents(value.take()) || !currency.represents(value.give())) {
                return Result.rejected("transaction.currency", "invalid-currency", entry.getKey());
            }
            grouped.merge(currency.backing(), value, TransactionPlan.Payment::plus);
        }
        return Result.accepted(grouped);
    }

    private static boolean takeCurrency(InventoryModel model, ShopCurrency.Item item, BigDecimal amount) {
        return amount.compareTo(BigDecimal.valueOf(model.count(item.inventoryKey()))) <= 0
                && model.take(item.inventoryKey(), amount.intValueExact());
    }

    private Result<Undo> commit(TransactionPlan plan, ItemStack[] before, InventoryModel model,
                                Map<String, ItemStack> named, EconomyProvider economy, TransactionPlan.Payment vault,
                                List<VariableStore.Write> writes, List<VariableStore.Write> restores) {
        String transaction = UUID.randomUUID().toString().substring(0, 8);
        Deque<Step> undo = new ArrayDeque<>();
        try {
            if (vault.take().signum() > 0) {
                if (!economy.withdraw(player, vault.take())) {
                    return unmet("menu.not-enough-money", vault.take().toPlainString(), "");
                }
                undo.push(new Step("refund " + vault.take().toPlainString(), () -> economy.deposit(player, vault.take())));
            }

            List<Integer> changed = model.changedSince(snapshot(before, named).slots());
            PlayerInventory inventory = player.getInventory();
            List<InventoryModel.Slot> after = model.slots();
            if (!changed.isEmpty()) {
                undo.push(new Step("restore " + changed.size() + " slot(s)", () -> {
                    for (int slot : changed) {
                        inventory.setItem(slot, before[slot] == null ? null : before[slot].clone());
                    }
                    return true;
                }));
                for (int slot : changed) {
                    InventoryModel.Slot target = after.get(slot);
                    ItemStack prototype = named.get(target.material());
                    inventory.setItem(slot, target.empty() ? null : prototype != null
                            ? prototype.asQuantity(target.amount())
                            : new ItemStack(Material.matchMaterial(target.material()), target.amount()));
                }
            }
            if (vault.give().signum() > 0) {
                if (!economy.deposit(player, vault.give())) {
                    revert(transaction, plan, undo);
                    return Result.rejected("money-give", "provider-refused", economy.name() + " refused the deposit");
                }
                undo.push(new Step("withdraw " + vault.give().toPlainString(), () -> economy.withdraw(player, vault.give())));
            }
            if (!writes.isEmpty()) {
                var applied = store.applyAll(writes);
                if (!applied.isAccepted()) {
                    revert(transaction, plan, undo);
                    return Result.rejected(applied.problems());
                }
                undo.push(new Step("restore currency balances", () -> store.applyAll(restores).isAccepted()));
            }
        } catch (RuntimeException failure) {
            revert(transaction, plan, undo);
            logger.log(Level.WARNING, "A transaction failed", failure);
            return Result.rejected("transaction", "failure", "could not complete the transaction");
        }
        lastPlan = plan;
        return Result.accepted(() -> revert(transaction, plan, undo));
    }

    /** The concrete plan of the most recent transaction, with sell-all sales resolved to counts; for the shop log. */
    public Optional<TransactionPlan> lastPlan() {
        return Optional.ofNullable(lastPlan);
    }

    /** One revert step; returns false when the revert did not succeed. */
    private record Step(String description, java.util.function.BooleanSupplier action) {
    }

    private void revert(String transaction, TransactionPlan plan, Deque<Step> undo) {
        while (!undo.isEmpty()) {
            Step step = undo.pop();
            boolean reverted;
            try {
                reverted = step.action().getAsBoolean();
            } catch (RuntimeException failure) {
                logger.log(Level.SEVERE, "Revert step failed in transaction " + transaction, failure);
                reverted = false;
            }
            if (!reverted) {
                String record = Instant.now() + " compensation-required tx=" + transaction + " player="
                        + player.getUniqueId() + " step=\"" + step.description() + "\" plan=" + plan + "\n";
                logger.severe("Transaction " + transaction + " could not be reverted (" + step.description()
                        + "); manual correction is required. Recorded in data/transactions.log");
                try {
                    Files.createDirectories(ledger.getParent());
                    Files.writeString(ledger, record, StandardCharsets.UTF_8,
                            StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                } catch (IOException failure) {
                    logger.log(Level.SEVERE, "Could not record transaction " + transaction + ": " + record, failure);
                }
            }
        }
    }
}
