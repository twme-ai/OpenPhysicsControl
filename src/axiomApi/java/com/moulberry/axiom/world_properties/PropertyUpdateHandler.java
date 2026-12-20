// Compile-time signature of AxiomPaper (MIT, https://github.com/Moulberry/AxiomPaperPlugin).
// Never packaged: the running server provides the real class.
package com.moulberry.axiom.world_properties;

import com.moulberry.axiom.world_properties.server.PropertyUpdateResult;
import org.bukkit.World;
import org.bukkit.entity.Player;

public interface PropertyUpdateHandler<T> {
    PropertyUpdateResult update(Player player, World world, T value);
}
