package com.siberanka.vibecore.menu;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.project.Identifier;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ShopCommandGateTest {

    private static final Identifier SHOP = new Identifier("vibecore", "shops/farm");
    private static final Identifier MENU = new Identifier("vibecore", "example");

    @Test
    void aShopMenuNeedsTheShopPermissionByAnyCommand() {
        assertFalse(MenuModule.mayOpenByCommand(Set.of(SHOP), SHOP, node -> false));
        assertTrue(MenuModule.mayOpenByCommand(Set.of(SHOP), SHOP, "vibecore.shop.open"::equals));
        assertTrue(MenuModule.mayOpenByCommand(Set.of(SHOP), MENU, node -> false));
    }
}
