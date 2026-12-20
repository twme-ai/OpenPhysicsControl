package dev.openphysicscontrol;

import org.bukkit.World;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.WorldLoadEvent;
import org.bukkit.event.world.WorldUnloadEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class OpenPhysicsControlPlugin extends JavaPlugin implements Listener {
    static final String SET_PERMISSION = "openphysicscontrol.set";
    static final String SET_CURRENT_WORLD_PERMISSION = "openphysicscontrol.set.current-world";
    static final String DEBUG_PERMISSION = "openphysicscontrol.debug";
    static final String ALL_WORLDS = "*";

    private LocaleService locales;
    private Messages messages;
    private RuleStore rules;
    private PhysicsDebugger debugger;
    private AxiomWorldFreeze axiom;

    @Override
    public void onEnable() {
        this.locales = new LocaleService(this);
        this.locales.reload();
        this.messages = new Messages(this.locales);
        this.rules = new RuleStore(this);
        this.rules.reload();
        this.getServer().getPluginManager().registerEvents(this, this);
        this.debugger = new PhysicsDebugger(this.messages);
        this.getServer().getPluginManager().registerEvents(new PhysicsEvents(this, this.rules, this.debugger), this);
        DynamicEntityListeners.register(this, this.rules, this.debugger);
        this.axiom = AxiomWorldFreeze.registerIfPresent(this);
    }

    public RuleStore rules() {
        return this.rules;
    }

    public Messages messages() {
        return this.messages;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) return openMenu(sender);
        return switch (args[0].toLowerCase(Locale.ROOT)) {
            case "set" -> setRule(sender, args);
            case "material", "materials" -> setMaterial(sender, args);
            case "language", "lang" -> language(sender, args);
            case "reload" -> reload(sender);
            case "debug" -> debug(sender, args);
            case "freeze" -> freeze(sender, args, Boolean.TRUE);
            case "unfreeze", "thaw" -> freeze(sender, args, Boolean.FALSE);
            default -> openMenu(sender);
        };
    }

    private boolean openMenu(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            this.messages.send(sender, "players-only");
            return true;
        }
        if (!player.isOp() && !player.hasPermission("openphysicscontrol.menu")) {
            this.messages.send(player, "no-permission");
            return true;
        }
        player.openInventory(new RulesMenu(this, player, player.getWorld()).getInventory());
        return true;
    }

    private boolean setRule(CommandSender sender, String[] args) {
        if (!hasAnyWorldEditPermission(sender)) {
            this.messages.send(sender, "no-permission");
            return true;
        }
        if (args.length < 3) return false;
        Rule rule;
        try {
            rule = Rule.parse(args[1]);
        } catch (IllegalArgumentException exception) {
            this.messages.send(sender, "rule-not-found", Map.of("rule", args[1]));
            return true;
        }
        Boolean requested = switch (args[2].toLowerCase(Locale.ROOT)) {
            case "on", "true", "enable" -> Boolean.TRUE;
            case "off", "false", "disable" -> Boolean.FALSE;
            case "toggle" -> null;
            default -> {
                this.messages.send(sender, "invalid-state");
                yield null;
            }
        };
        if (!args[2].equalsIgnoreCase("toggle") && requested == null) return true;
        if (args.length >= 4 && args[3].equals(ALL_WORLDS)) return setRuleEverywhere(sender, rule, requested);

        World world;
        if (args.length >= 4) {
            world = this.getServer().getWorld(args[3]);
        } else if (sender instanceof Player player) {
            world = player.getWorld();
        } else {
            return false;
        }
        if (world == null) {
            this.messages.send(sender, "world-not-found", Map.of("world", args.length >= 4 ? args[3] : "?"));
            return true;
        }
        if (!ensureCanEditWorld(sender, world)) return true;
        boolean enabled = this.rules.set(world, rule, requested);
        this.messages.send(sender, "rule-changed", Map.of(
            "rule", this.messages.plain(sender, rule.messageKey()),
            "world", world.getName(),
            "state", this.messages.plain(sender, enabled ? "state-on" : "state-off")
        ));
        return true;
    }

    private boolean freeze(CommandSender sender, String[] args, Boolean requested) {
        if (!hasAnyWorldEditPermission(sender)) {
            this.messages.send(sender, "no-permission");
            return true;
        }
        World world;
        if (args.length >= 2) {
            world = this.getServer().getWorld(args[1]);
        } else if (sender instanceof Player player) {
            world = player.getWorld();
        } else {
            return false;
        }
        if (world == null) {
            this.messages.send(sender, "world-not-found", Map.of("world", args.length >= 2 ? args[1] : "?"));
            return true;
        }
        if (!ensureCanEditWorld(sender, world)) return true;
        setFrozen(sender, world, requested);
        return true;
    }

    /** Freezes or thaws {@code world} after the caller checked permission, then tells the sender and Axiom. */
    boolean setFrozen(CommandSender sender, World world, Boolean requested) {
        boolean frozen = applyFrozen(sender, world, requested);
        if (this.axiom != null) this.axiom.sync(world);
        return frozen;
    }

    /** For a change made in Axiom's World Properties window, which syncs the checkbox itself. */
    void setFrozenFromAxiom(Player player, World world, boolean requested) {
        applyFrozen(player, world, requested);
    }

    private boolean applyFrozen(CommandSender sender, World world, Boolean requested) {
        boolean frozen = this.rules.setFrozen(world, requested);
        this.messages.send(sender, frozen ? "world-frozen" : "world-unfrozen", Map.of("world", world.getName()));
        return frozen;
    }

    private boolean setRuleEverywhere(CommandSender sender, Rule rule, Boolean requested) {
        if (!sender.isOp() && !sender.hasPermission(SET_PERMISSION)) {
            this.messages.send(sender, "no-permission");
            return true;
        }
        if (requested == null) {
            this.messages.send(sender, "all-worlds-toggle");
            return true;
        }
        RuleStore.AllWorldsResult result = this.rules.setAll(this.getServer().getWorlds(), rule, requested);
        this.messages.send(sender, "all-worlds-rule-changed", Map.of(
            "rule", this.messages.plain(sender, rule.messageKey()),
            "loaded", Integer.toString(result.loadedWorlds()),
            "unloaded", Integer.toString(result.unloadedWorlds()),
            "state", this.messages.plain(sender, requested ? "state-on" : "state-off")
        ));
        return true;
    }

    private boolean debug(CommandSender sender, String[] args) {
        if (!sender.isOp() && !sender.hasPermission(DEBUG_PERMISSION)) {
            this.messages.send(sender, "no-permission");
            return true;
        }
        String option = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        if (option.equals("off") || option.isEmpty() && this.debugger.tracing(sender)) {
            this.messages.send(sender, this.debugger.disable(sender) ? "debug-disabled" : "debug-not-enabled");
            return true;
        }
        Rule filter = null;
        if (!option.isEmpty() && !option.equals("on") && !option.equals("all")) {
            try {
                filter = Rule.parse(args[1]);
            } catch (IllegalArgumentException exception) {
                this.messages.send(sender, "rule-not-found", Map.of("rule", args[1]));
                return true;
            }
        }
        this.debugger.enable(sender, filter);
        this.messages.send(sender, "debug-enabled", Map.of(
            "rule", filter == null ? this.messages.plain(sender, "debug-all-rules")
                : this.messages.plain(sender, filter.messageKey()) + " (" + filter.key() + ")"
        ));
        if (filter != null && sender instanceof Player player) {
            boolean enabled = this.rules.enabled(player.getWorld(), filter);
            this.messages.send(sender, "debug-rule-state", Map.of(
                "world", player.getWorld().getName(),
                "state", this.messages.plain(sender, enabled ? "state-on" : "state-off")
            ));
        }
        if (sender instanceof Player player && this.rules.frozen(player.getWorld())) {
            this.messages.send(sender, "debug-world-frozen", Map.of("world", player.getWorld().getName()));
        }
        return true;
    }

    private boolean setMaterial(CommandSender sender, String[] args) {
        if (!hasAnyWorldEditPermission(sender)) {
            this.messages.send(sender, "no-permission");
            return true;
        }
        if (args.length < 4) return false;
        Rule rule;
        try {
            rule = Rule.parse(args[1]);
        } catch (IllegalArgumentException exception) {
            this.messages.send(sender, "rule-not-found", Map.of("rule", args[1]));
            return true;
        }
        Material material = RuleStore.blockMaterial(args[2]);
        if (material == null) {
            this.messages.send(sender, "block-not-found", Map.of("block", args[2]));
            return true;
        }
        World world;
        if (args.length >= 5) {
            world = this.getServer().getWorld(args[4]);
        } else if (sender instanceof Player player) {
            world = player.getWorld();
        } else {
            return false;
        }
        if (world == null) {
            this.messages.send(sender, "world-not-found", Map.of("world", args.length >= 5 ? args[4] : "?"));
            return true;
        }
        if (!ensureCanEditWorld(sender, world)) return true;
        String state = args[3].toLowerCase(Locale.ROOT);
        if (state.equals("clear") || state.equals("reset")) {
            this.rules.clearMaterial(world, rule, material);
            this.messages.send(sender, "material-override-cleared", Map.of(
                "rule", this.messages.plain(sender, rule.messageKey()),
                "block", material.name(),
                "world", world.getName()
            ));
            return true;
        }
        Boolean requested = switch (state) {
            case "on", "true", "enable" -> Boolean.TRUE;
            case "off", "false", "disable" -> Boolean.FALSE;
            case "toggle" -> !this.rules.enabled(world, rule, material);
            default -> null;
        };
        if (requested == null) {
            this.messages.send(sender, "invalid-material-state");
            return true;
        }
        this.rules.setMaterial(world, rule, material, requested);
        this.messages.send(sender, "material-override-changed", Map.of(
            "rule", this.messages.plain(sender, rule.messageKey()),
            "block", material.name(),
            "world", world.getName(),
            "state", this.messages.plain(sender, requested ? "state-on" : "state-off")
        ));
        return true;
    }

    private boolean language(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            this.messages.send(sender, "players-only");
            return true;
        }
        if (args.length < 2) {
            this.messages.send(player, "language-current", Map.of(
                "language", this.locales.localeOf(player),
                "languages", String.join(", ", this.locales.available())
            ));
            return true;
        }
        if (!this.locales.select(player, args[1])) {
            this.messages.send(player, "language-invalid", Map.of(
                "language", args[1],
                "languages", String.join(", ", this.locales.available())
            ));
            return true;
        }
        this.messages.send(player, "language-changed", Map.of("language", this.locales.localeOf(player)));
        return true;
    }

    private boolean reload(CommandSender sender) {
        if (!sender.isOp() && !sender.hasPermission("openphysicscontrol.reload")) {
            this.messages.send(sender, "no-permission");
            return true;
        }
        this.locales.reload();
        this.rules.reload();
        if (this.axiom != null) {
            for (World world : this.getServer().getWorlds()) this.axiom.sync(world);
        }
        this.messages.send(sender, "reloaded");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.addAll(List.of("set", "material", "freeze", "unfreeze", "language", "reload", "debug"));
        } else if (args.length == 2 && args[0].equalsIgnoreCase("set")) {
            for (Rule rule : Rule.values()) options.add(rule.key());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("set")) {
            options.addAll(List.of("on", "off", "toggle"));
        } else if (args.length == 4 && args[0].equalsIgnoreCase("set")) {
            addEditableWorlds(sender, options);
            if (sender.isOp() || sender.hasPermission(SET_PERMISSION)) options.add(ALL_WORLDS);
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("freeze") || args[0].equalsIgnoreCase("unfreeze")
            || args[0].equalsIgnoreCase("thaw"))) {
            addEditableWorlds(sender, options);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("debug")) {
            options.addAll(List.of("on", "off"));
            for (Rule rule : Rule.values()) options.add(rule.key());
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("material") || args[0].equalsIgnoreCase("materials"))) {
            for (Rule rule : Rule.values()) options.add(rule.key());
        } else if (args.length == 3 && (args[0].equalsIgnoreCase("material") || args[0].equalsIgnoreCase("materials"))) {
            for (Material material : Material.values()) {
                if (material.isBlock()) options.add(material.name().toLowerCase(Locale.ROOT));
            }
        } else if (args.length == 4 && (args[0].equalsIgnoreCase("material") || args[0].equalsIgnoreCase("materials"))) {
            options.addAll(List.of("on", "off", "toggle", "clear"));
        } else if (args.length == 5 && (args[0].equalsIgnoreCase("material") || args[0].equalsIgnoreCase("materials"))) {
            addEditableWorlds(sender, options);
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("language") || args[0].equalsIgnoreCase("lang"))) {
            options.add("auto");
            options.addAll(this.locales.available());
        }
        String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        options.removeIf(option -> !option.toLowerCase(Locale.ROOT).startsWith(prefix));
        return options;
    }

    boolean ensureCanEditWorld(CommandSender sender, World world) {
        if (canEditWorld(sender, world)) return true;
        String message = sender instanceof Player && sender.hasPermission(SET_CURRENT_WORLD_PERMISSION)
            ? "current-world-only"
            : "no-permission";
        this.messages.send(sender, message);
        return false;
    }

    private boolean canEditWorld(CommandSender sender, World world) {
        boolean playerWithCurrentWorldPermission = sender instanceof Player player
            && player.hasPermission(SET_CURRENT_WORLD_PERMISSION);
        boolean currentWorld = sender instanceof Player player && player.getWorld() == world;
        return grantsWorldEdit(sender.isOp(), sender.hasPermission(SET_PERMISSION),
            playerWithCurrentWorldPermission, currentWorld);
    }

    private boolean hasAnyWorldEditPermission(CommandSender sender) {
        return sender.isOp() || sender.hasPermission(SET_PERMISSION)
            || sender instanceof Player && sender.hasPermission(SET_CURRENT_WORLD_PERMISSION);
    }

    private void addEditableWorlds(CommandSender sender, List<String> options) {
        for (World world : this.getServer().getWorlds()) {
            if (canEditWorld(sender, world)) options.add(world.getName());
        }
    }

    static boolean grantsWorldEdit(boolean operator, boolean allWorldsPermission,
                                   boolean currentWorldPermission, boolean currentWorld) {
        return operator || allWorldsPermission || (currentWorldPermission && currentWorld);
    }

    @EventHandler(ignoreCancelled = true)
    public void inventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof RulesMenu menu)) return;
        event.setCancelled(true);
        if (event.getWhoClicked() instanceof Player && event.getRawSlot() < event.getInventory().getSize()) {
            menu.click(event.getRawSlot());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void inventoryDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof RulesMenu) event.setCancelled(true);
    }

    @EventHandler
    public void quit(PlayerQuitEvent event) {
        this.debugger.forget(event.getPlayer());
    }

    @EventHandler
    public void worldLoad(WorldLoadEvent event) {
        this.rules.load(event.getWorld());
    }

    @EventHandler
    public void worldUnload(WorldUnloadEvent event) {
        this.rules.unload(event.getWorld());
    }
}
