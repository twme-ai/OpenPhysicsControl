package dev.openphysicscontrol;

import com.moulberry.axiom.event.AxiomCreateWorldPropertiesEvent;
import com.moulberry.axiom.world_properties.WorldPropertyCategory;
import com.moulberry.axiom.world_properties.WorldPropertyWidgetType;
import com.moulberry.axiom.world_properties.server.PropertyUpdateResult;
import com.moulberry.axiom.world_properties.server.ServerWorldProperty;
import com.moulberry.axiom.world_properties.server.ServerWorldPropertyBase;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * Adds a "freeze world physics" checkbox to the Axiom World Properties window when AxiomPaper is installed.
 * Only this class touches AxiomPaper types, and it is loaded only after AxiomPaper is found.
 */
final class AxiomWorldFreeze implements Listener {
    static final String AXIOM_PLUGIN = "AxiomPaper";

    private final OpenPhysicsControlPlugin plugin;
    private final ServerWorldProperty<Boolean> freeze;

    private AxiomWorldFreeze(OpenPhysicsControlPlugin plugin) {
        this.plugin = plugin;
        this.freeze = new ServerWorldProperty<>(
            new NamespacedKey(plugin, "freeze_world"),
            consoleText("axiom-freeze-property"),
            false,
            WorldPropertyWidgetType.CHECKBOX,
            world -> plugin.rules().frozen(world),
            this::update);
    }

    static AxiomWorldFreeze registerIfPresent(OpenPhysicsControlPlugin plugin) {
        Plugin axiom = plugin.getServer().getPluginManager().getPlugin(AXIOM_PLUGIN);
        if (axiom == null || !axiom.isEnabled()) return null;
        try {
            AxiomWorldFreeze integration = new AxiomWorldFreeze(plugin);
            plugin.getServer().getPluginManager().registerEvents(integration, plugin);
            plugin.getLogger().info("AxiomPaper found: world freeze is available in Axiom's World Properties window.");
            return integration;
        } catch (LinkageError incompatible) {
            plugin.getLogger().warning("This AxiomPaper version has no compatible World Properties API ("
                + incompatible + "); the Axiom freeze checkbox is disabled.");
            return null;
        }
    }

    @EventHandler
    public void createWorldProperties(AxiomCreateWorldPropertiesEvent event) {
        List<ServerWorldPropertyBase<?>> properties = List.of(this.freeze);
        event.addCategory(new WorldPropertyCategory(consoleText("axiom-category"), false), properties);
    }

    /** Sends the current freeze state to every Axiom client; harmless before Axiom built the world's registry. */
    void sync(World world) {
        try {
            this.freeze.setValue(world, this.plugin.rules().frozen(world));
        } catch (RuntimeException | LinkageError failure) {
            this.plugin.getLogger().warning("Unable to sync the Axiom freeze checkbox for " + world.getName()
                + ": " + failure);
        }
    }

    private PropertyUpdateResult update(Player player, World world, Boolean requested) {
        if (requested == null || !this.plugin.ensureCanEditWorld(player, world)) {
            // Put the player's checkbox back to the real state.
            this.freeze.setValue(world, this.plugin.rules().frozen(world));
            return PropertyUpdateResult.CANCEL;
        }
        this.plugin.setFrozenFromAxiom(player, world, requested);
        return PropertyUpdateResult.UPDATE_AND_SYNC;
    }

    private String consoleText(String key) {
        return this.plugin.messages().plain(this.plugin.getServer().getConsoleSender(), key);
    }
}
