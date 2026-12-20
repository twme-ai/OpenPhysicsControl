// Compile-time signature of AxiomPaper (MIT, https://github.com/Moulberry/AxiomPaperPlugin).
// Never packaged: the running server provides the real class.
package com.moulberry.axiom.world_properties.server;

import com.moulberry.axiom.world_properties.PropertyUpdateHandler;
import com.moulberry.axiom.world_properties.WorldPropertyWidgetType;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.function.Function;

public class ServerWorldProperty<T> extends ServerWorldPropertyBase<T> {
    public ServerWorldProperty(NamespacedKey id, String name, boolean localizeName, WorldPropertyWidgetType<T> widget,
                               Function<World, T> defaultValue, PropertyUpdateHandler<T> handler) {
        super(id, name, localizeName, widget);
    }

    @Override
    public T getDefaultValue(World world) {
        throw new UnsupportedOperationException();
    }

    @Override
    public PropertyUpdateResult handleUpdateProperty(Player player, World world, T value) {
        throw new UnsupportedOperationException();
    }
}
