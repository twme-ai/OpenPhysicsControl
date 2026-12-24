package dev.openphysicscontrol;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class PhysicsDebuggerTest {
    @Test
    void throttleReportsOncePerIntervalAndCountsHiddenRepeats() {
        PhysicsDebugger.Throttle throttle = new PhysicsDebugger.Throttle();
        assertEquals(0, throttle.admit(10_000));
        assertEquals(-1, throttle.admit(10_100));
        assertEquals(-1, throttle.admit(10_999));
        assertEquals(2, throttle.admit(10_000 + PhysicsDebugger.REPEAT_INTERVAL_MILLIS));
        assertEquals(0, throttle.admit(20_000));
    }

    @Test
    void offersOnlyButtonsThatWouldLetTheActionThrough() {
        assertEquals(List.of(
            "/openphysics set mob-griefing on my world",
            "/openphysics material mob-griefing grass_block on my world",
            "/openphysics entity mob-griefing enderman on my world"
        ), commands(Material.GRASS_BLOCK, EntityType.ENDERMAN, RuleStore.Blocker.RULE));
        assertEquals(List.of("/openphysics set mob-griefing on my world"),
            commands(null, null, RuleStore.Blocker.RULE));
        assertEquals(List.of("/openphysics material mob-griefing grass_block on my world"),
            commands(Material.GRASS_BLOCK, EntityType.ENDERMAN, RuleStore.Blocker.MATERIAL_OVERRIDE));
        assertEquals(List.of("/openphysics entity mob-griefing enderman on my world"),
            commands(Material.GRASS_BLOCK, EntityType.ENDERMAN, RuleStore.Blocker.ENTITY_OVERRIDE));
    }

    private static List<String> commands(Material block, EntityType entity, RuleStore.Blocker blocker) {
        return PhysicsDebugger.allowButtons("my world", Rule.MOB_GRIEFING, block, entity, blocker).stream()
            .map(Messages.Button::command).toList();
    }
}
