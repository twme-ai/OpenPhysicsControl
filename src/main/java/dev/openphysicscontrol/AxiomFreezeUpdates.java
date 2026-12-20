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
 * Mirrors the world's block-updates rule as a "Freeze Updates" checkbox in Axiom's World Properties
 * window when AxiomPaper is installed. It is the world-level counterpart of Axiom's No Updates
 * capability. Only this class touches AxiomPaper types, and it is loaded only after AxiomPaper is found.
 */
final class AxiomFreezeUpdates implements Listener {
    static final String AXIOM_PLUGIN = "AxiomPaper";

    private final OpenPhysicsControlPlugin plugin;
    private final ServerWorldProperty<Boolean> freezeUpdates;

    private AxiomFreezeUpdates(OpenPhysicsControlPlugin plugin) {
        this.plugin = plugin;
        this.freezeUpdates = new ServerWorldProperty<>(
            new NamespacedKey(plugin, "freeze_updates"),
            consoleText("axiom-freeze-updates-property"),
            false,
            WorldPropertyWidgetType.CHECKBOX,
            world -> !plugin.rules().enabled(world, Rule.BLOCK_UPDATES),
            this::update);
    }

    static AxiomFreezeUpdates registerIfPresent(OpenPhysicsControlPlugin plugin) {
        Plugin axiom = plugin.getServer().getPluginManager().getPlugin(AXIOM_PLUGIN);
        if (axiom == null || !axiom.isEnabled()) return null;
        try {
            AxiomFreezeUpdates integration = new AxiomFreezeUpdates(plugin);
            plugin.getServer().getPluginManager().registerEvents(integration, plugin);
            plugin.getLogger().info("AxiomPaper found: the Freeze Updates checkbox is available in Axiom's World Properties window.");
            return integration;
        } catch (LinkageError incompatible) {
            plugin.getLogger().warning("This AxiomPaper version has no compatible World Properties API ("
                + incompatible + "); the Axiom Freeze Updates checkbox is disabled.");
            return null;
        }
    }

    @EventHandler
    public void createWorldProperties(AxiomCreateWorldPropertiesEvent event) {
        List<ServerWorldPropertyBase<?>> properties = List.of(this.freezeUpdates);
        event.addCategory(new WorldPropertyCategory(consoleText("axiom-category"), false), properties);
    }

    /** Sends the current freeze-updates state to Axiom clients; harmless before Axiom built the world's registry. */
    void sync(World world) {
        try {
            this.freezeUpdates.setValue(world, !this.plugin.rules().enabled(world, Rule.BLOCK_UPDATES));
        } catch (RuntimeException | LinkageError failure) {
            this.plugin.getLogger().warning("Unable to sync the Axiom Freeze Updates checkbox for " + world.getName()
                + ": " + failure);
        }
    }

    private PropertyUpdateResult update(Player player, World world, Boolean frozen) {
        if (frozen == null || !this.plugin.ensureCanEditWorld(player, world)) {
            sync(world);
            return PropertyUpdateResult.CANCEL;
        }
        this.plugin.setBlockUpdatesFromAxiom(player, world, !frozen);
        return PropertyUpdateResult.UPDATE_AND_SYNC;
    }

    private String consoleText(String key) {
        return this.plugin.messages().plain(this.plugin.getServer().getConsoleSender(), key);
    }
}
