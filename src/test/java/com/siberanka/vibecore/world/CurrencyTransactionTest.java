package com.siberanka.vibecore.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.siberanka.vibecore.logic.Action;
import com.siberanka.vibecore.logic.Facts;
import com.siberanka.vibecore.shop.ShopCurrency;
import com.siberanka.vibecore.variable.VariableContext;
import com.siberanka.vibecore.variable.VariableDefinition;
import com.siberanka.vibecore.variable.VariableStore;
import com.siberanka.vibecore.variable.VariableValue;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;

class CurrencyTransactionTest {
    @Test
    void variablePaymentRollsBackToAnUnsetBalance() {
        var fixture = new Fixture();
        var undo = fixture.world.perform(List.of(payment("money-take", "1.75"),
                payment("money-give", "0.25"))).orThrow();
        assertEquals(VariableValue.number(8.5), fixture.balance());
        undo.undo();
        assertEquals(VariableValue.number(10), fixture.balance());
        assertEquals(new VariableStore.Write(fixture.definition.key(), fixture.context, null),
                fixture.store.snapshot(fixture.definition.key(), fixture.context).orThrow());
    }

    @Test
    void aRejectedCreditKeepsThePreviousBalance() {
        var fixture = new Fixture();
        assertFalse(fixture.world.perform(List.of(payment("money-take", "1"),
                payment("money-give", "100"))).isAccepted());
        assertEquals(VariableValue.number(10), fixture.balance());
        assertEquals(new VariableStore.Write(fixture.definition.key(), fixture.context, null),
                fixture.store.snapshot(fixture.definition.key(), fixture.context).orThrow());
    }

    private static Action.Emit payment(String kind, String amount) {
        return new Action.Emit(kind, Map.of("currency", "tokens", "amount", amount));
    }

    private static final class Fixture {
        private final VariableDefinition definition = VariableDefinition.read(Map.of("key", "tokens",
                "type", "number", "scope", "persistent-player", "default", 10, "min", 0, "max", 100)).orThrow();
        private final VariableStore store = VariableStore.create(List.of(definition), 1).orThrow();
        private final VariableContext context = VariableContext.player(UUID.randomUUID());
        private final PlayerWorld world = new PlayerWorld(player(context.subject()), null,
                Logger.getAnonymousLogger(), null, Facts.NONE, Map.of("tokens",
                new ShopCurrency("Tokens", "T ", 2, new ShopCurrency.Variable(definition.key()))), store);

        private VariableValue balance() {
            return store.get(definition.key(), context).orThrow();
        }
    }

    private static Player player(UUID id) {
        var inventory = (PlayerInventory) Proxy.newProxyInstance(PlayerInventory.class.getClassLoader(),
                new Class<?>[] {PlayerInventory.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getStorageContents")) {
                        return new ItemStack[36];
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[] {Player.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getUniqueId" -> id;
                    case "getInventory" -> inventory;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
