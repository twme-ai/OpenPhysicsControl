package dev.openphysicscontrol;

import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.FallingBlock;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockEvent;
import org.bukkit.event.block.EntityBlockFormEvent;
import org.bukkit.event.entity.EntityEvent;
import org.bukkit.event.entity.EntityExhaustionEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.hanging.HangingEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.vehicle.VehicleEvent;

/** Finds the entity a rule acts on, which is the entity type that entity overrides are matched against. */
final class EventSubjects {
    private EventSubjects() {
    }

    /** Null when the event has no entity whose type could narrow the rule down. */
    static EntityType entityType(Event event) {
        Entity entity = entity(event);
        return entity == null ? null : entity.getType();
    }

    private static Entity entity(Event event) {
        // Block events come first because they are by far the most frequent.
        if (event instanceof BlockEvent) {
            return event instanceof EntityBlockFormEvent form ? form.getEntity() : null;
        }
        if (event instanceof EntityEvent entityEvent) {
            if (concernsOneEntityType(event)) return null;
            Entity entity = entityEvent.getEntity();
            // A falling block stands for its block, which material overrides already cover.
            return entity instanceof FallingBlock ? null : entity;
        }
        if (event instanceof PlayerInteractEntityEvent interact) return interact.getRightClicked();
        // Stepping on a block is something the player's body does; using one is about the block.
        if (event instanceof PlayerInteractEvent interact) {
            return interact.getAction() == Action.PHYSICAL ? interact.getPlayer() : null;
        }
        if (event instanceof HangingEvent hanging) return hanging.getEntity();
        if (event instanceof VehicleEvent vehicle) return vehicle.getVehicle();
        return null;
    }

    /** Items for item rules and players for hunger and regeneration: a type override would equal the rule itself. */
    private static boolean concernsOneEntityType(Event event) {
        return event instanceof ItemDespawnEvent || event instanceof ItemMergeEvent
            || event instanceof FoodLevelChangeEvent || event instanceof EntityExhaustionEvent
            || event instanceof EntityRegainHealthEvent;
    }
}
