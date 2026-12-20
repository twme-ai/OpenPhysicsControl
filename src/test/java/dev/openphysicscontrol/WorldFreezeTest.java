package dev.openphysicscontrol;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class WorldFreezeTest {
    @Test
    void freezeStopsEveryRuleExceptPlayerLockoutsRegenAndArrowCleanup() {
        Set<Rule> kept = Arrays.stream(Rule.values()).filter(rule -> !rule.freezable()).collect(Collectors.toSet());
        assertEquals(Set.of(Rule.BLOCK_HIT_PROJECTILE_REMOVAL, Rule.PLAYER_BLOCK_INTERACTIONS,
            Rule.PLAYER_ENTITY_INTERACTIONS, Rule.NATURAL_REGEN), kept);
    }

    @Test
    void menuFreezeButtonDoesNotCollideWithCategories() {
        assertEquals(false, RulesMenu.categorySlots().contains(RulesMenu.FREEZE_SLOT));
    }
}
