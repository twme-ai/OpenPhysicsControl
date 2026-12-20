// Compile-time signature of AxiomPaper (MIT, https://github.com/Moulberry/AxiomPaperPlugin).
// Never packaged: the running server provides the real class.
package com.moulberry.axiom.world_properties.server;

import com.moulberry.axiom.world_properties.WorldPropertyWidgetType;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;

public abstract class ServerWorldPropertyBase<T> {
    public ServerWorldPropertyBase(NamespacedKey id, String name, boolean localizeName, WorldPropertyWidgetType<T> widget) {
    }

    public abstract T getDefaultValue(World world);

    public abstract PropertyUpdateResult handleUpdateProperty(Player player, World world, T value);

    /** Updates the value and sends it to Axiom clients; false when the world has no Axiom property registry yet. */
    public boolean setValue(World world, T value) {
        throw new UnsupportedOperationException();
    }
}
