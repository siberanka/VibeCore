package com.siberanka.vibecore.menu;

import com.siberanka.vibecore.core.validation.Result;
import com.siberanka.vibecore.logic.Condition;
import com.siberanka.vibecore.logic.Facts;
import com.siberanka.vibecore.variable.VariableValue;

/** Answers the page conditions from the menu session and everything else from the viewer's world. */
record SessionFacts(MenuSession session, Facts world) implements Facts {

    @Override
    public Result<Boolean> test(Condition.Fact fact) {
        if (!fact.type().equals("page")) {
            return world.test(fact);
        }
        return switch (fact.arguments().getOrDefault("is", "")) {
            case "has-next" -> Result.accepted(session.hasNext());
            case "has-previous" -> Result.accepted(session.hasPrevious());
            default -> Result.rejected("page", "unsupported-fact", "unknown page condition");
        };
    }

    @Override
    public Result<VariableValue> data(String name) {
        return world.data(name);
    }
}
