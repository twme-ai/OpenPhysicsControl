// Compile-time signature of AxiomPaper (MIT, https://github.com/Moulberry/AxiomPaperPlugin).
// Never packaged: the running server provides the real class.
package com.moulberry.axiom.event;

import com.moulberry.axiom.world_properties.WorldPropertyCategory;
import com.moulberry.axiom.world_properties.server.ServerWorldPropertyBase;
import org.bukkit.World;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.List;

public class AxiomCreateWorldPropertiesEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    public World getWorld() {
        throw new UnsupportedOperationException();
    }

    public void addCategory(WorldPropertyCategory category, List<ServerWorldPropertyBase<?>> properties) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean isCancelled() {
        return false;
    }

    @Override
    public void setCancelled(boolean cancelled) {
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }
}
