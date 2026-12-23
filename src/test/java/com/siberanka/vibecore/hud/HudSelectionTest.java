package com.siberanka.vibecore.hud;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.Condition;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HudSelectionTest {

    @Test
    void everyConditionIsEnforcedOnASelfChoiceNotOnlyPermissions() {
        Condition permission = new Condition.Fact("permission", Map.of("node", "staff.hud"));
        for (Condition when : new Condition[] {permission, new Condition.Chance(0.5),
                new Condition.Not(permission)}) {
            assertFalse(HudModule.selfSelectable(when, condition -> Result.accepted(false)));
            assertFalse(HudModule.selfSelectable(when,
                    condition -> Result.rejected("data.group", "unavailable", "no group data")));
            assertTrue(HudModule.selfSelectable(when, condition -> Result.accepted(true)));
        }
        assertTrue(HudModule.selfSelectable(null, condition -> Result.accepted(false)));
    }
}
