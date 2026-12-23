package com.siberanka.vibecore.menu;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.project.Identifier;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ShopCommandGateTest {

    private static final Identifier SHOP = new Identifier("vibecore", "shops/farm");
    private static final Identifier MENU = new Identifier("vibecore", "example");

    private static MenuDefinition menu(Identifier id, String permission) {
        return new MenuDefinition(id, "t", 1, permission, null, List.of(), List.of(), List.of());
    }

    /** The same rule decides commands, the {@code open} effect, the hub, forms and each click. */
    @Test
    void aShopMenuNeedsTheShopPermissionHoweverItIsOpened() {
        assertFalse(MenuModule.allowed(Set.of(SHOP), menu(SHOP, null), node -> false));
        assertTrue(MenuModule.allowed(Set.of(SHOP), menu(SHOP, null), "vibecore.shop.open"::equals));
        assertFalse(MenuModule.allowed(Set.of(SHOP), menu(SHOP, "shop.farm"), "vibecore.shop.open"::equals));
        assertFalse(MenuModule.allowed(Set.of(SHOP), menu(SHOP, "shop.farm"), "shop.farm"::equals));
        assertTrue(MenuModule.allowed(Set.of(SHOP), menu(SHOP, "shop.farm"), node -> true));
        assertTrue(MenuModule.allowed(Set.of(SHOP), menu(MENU, null), node -> false));
    }
}
