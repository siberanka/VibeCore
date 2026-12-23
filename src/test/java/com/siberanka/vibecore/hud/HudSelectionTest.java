package com.siberanka.vibecore.hud;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.logic.Condition;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HudSelectionTest {

    @Test
    void aPermissionAnywhereInTheConditionIsFound() {
        Condition permission = new Condition.Fact("permission", Map.of("node", "staff.hud"));
        Condition chance = new Condition.Chance(0.5);
        assertTrue(HudModule.checksPermission(permission));
        assertTrue(HudModule.checksPermission(new Condition.All(List.of(chance, new Condition.Not(permission)))));
        assertTrue(HudModule.checksPermission(new Condition.Any(List.of(permission))));
        assertFalse(HudModule.checksPermission(new Condition.All(List.of(chance))));
    }
}
