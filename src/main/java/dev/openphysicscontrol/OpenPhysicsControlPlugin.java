package dev.openphysicscontrol;

import org.bukkit.World;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.EntityType;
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
import java.util.Arrays;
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
    private AxiomFreezeUpdates axiom;

    @Override
    public void onEnable() {
        this.locales = new LocaleService(this);
        this.locales.reload();
        this.messages = new Messages(this.locales);
        this.rules = new RuleStore(this);
        this.rules.reload();
        this.getServer().getPluginManager().registerEvents(this, this);
        this.debugger = new PhysicsDebugger(this.messages, this.rules, this::canEditWorld);
        this.getServer().getPluginManager().registerEvents(new PhysicsEvents(this, this.rules, this.debugger), this);
        DynamicEntityListeners.register(this, this.rules, this.debugger);
        this.axiom = AxiomFreezeUpdates.registerIfPresent(this);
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
            case "on", "off", "toggle" -> switchWorld(sender, args);
            case "set" -> setRule(sender, args);
            case "material", "materials" -> setOverride(sender, args, this.rules.materials(), "material", "block");
            case "entity", "entities" -> setOverride(sender, args, this.rules.entities(), "entity", "entity");
            case "language", "lang" -> language(sender, args);
            case "reload" -> reload(sender);
            case "debug" -> debug(sender, args);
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

    /** Runs or stops every freezable rule of one world at once, like Axiom's Freeze Updates checkbox. */
    private boolean switchWorld(CommandSender sender, String[] args) {
        if (!hasAnyWorldEditPermission(sender)) {
            this.messages.send(sender, "no-permission");
            return true;
        }
        World world;
        if (args.length >= 2) {
            world = this.getServer().getWorld(worldName(args, 1));
        } else if (sender instanceof Player player) {
            world = player.getWorld();
        } else {
            return false;
        }
        if (world == null) {
            this.messages.send(sender, "world-not-found", Map.of("world", worldName(args, 1)));
            return true;
        }
        if (!ensureCanEditWorld(sender, world)) return true;
        boolean frozen = switch (args[0].toLowerCase(Locale.ROOT)) {
            case "on" -> false;
            case "off" -> true;
            default -> !this.rules.updatesFrozen(world);
        };
        setPhysicsFrozen(sender, world, frozen);
        if (this.axiom != null) this.axiom.sync(world);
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
            world = this.getServer().getWorld(worldName(args, 3));
        } else if (sender instanceof Player player) {
            world = player.getWorld();
        } else {
            return false;
        }
        if (world == null) {
            this.messages.send(sender, "world-not-found", Map.of("world", worldName(args, 3)));
            return true;
        }
        if (!ensureCanEditWorld(sender, world)) return true;
        boolean enabled = this.rules.set(world, rule, requested);
        syncAxiomRule(world, rule);
        this.messages.send(sender, "rule-changed", Map.of(
            "rule", this.messages.plain(sender, rule.messageKey()),
            "world", world.getName(),
            "state", this.messages.plain(sender, enabled ? "state-on" : "state-off")
        ), List.of(new Messages.Button(enabled ? "button-stop" : "button-resume",
            Commands.set(rule, !enabled, world.getName()))));
        return true;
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
        for (World world : this.getServer().getWorlds()) syncAxiomRule(world, rule);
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
        return true;
    }

    /** {@code kind} is both the subcommand and the message prefix; {@code placeholder} names the key in messages. */
    private <K extends Enum<K>> boolean setOverride(CommandSender sender, String[] args,
                                                    RuleStore.Overrides<K> overrides, String kind, String placeholder) {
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
        K key = overrides.parse(args[2]);
        if (key == null) {
            this.messages.send(sender, placeholder + "-not-found", Map.of(placeholder, args[2]));
            return true;
        }
        World world;
        if (args.length >= 5) {
            world = this.getServer().getWorld(worldName(args, 4));
        } else if (sender instanceof Player player) {
            world = player.getWorld();
        } else {
            return false;
        }
        if (world == null) {
            this.messages.send(sender, "world-not-found", Map.of("world", worldName(args, 4)));
            return true;
        }
        if (!ensureCanEditWorld(sender, world)) return true;
        String state = args[3].toLowerCase(Locale.ROOT);
        if (state.equals("clear") || state.equals("reset")) {
            overrides.set(world, rule, key, null);
            this.messages.send(sender, kind + "-override-cleared", Map.of(
                "rule", this.messages.plain(sender, rule.messageKey()),
                placeholder, key.name(),
                "world", world.getName()
            ));
            return true;
        }
        Boolean current = overrides.get(world, rule, key);
        Boolean requested = switch (state) {
            case "on", "true", "enable" -> Boolean.TRUE;
            case "off", "false", "disable" -> Boolean.FALSE;
            case "toggle" -> !(current != null ? current : this.rules.enabled(world, rule));
            default -> null;
        };
        if (requested == null) {
            this.messages.send(sender, "invalid-" + kind + "-state");
            return true;
        }
        overrides.set(world, rule, key, requested);
        this.messages.send(sender, kind + "-override-changed", Map.of(
            "rule", this.messages.plain(sender, rule.messageKey()),
            placeholder, key.name(),
            "world", world.getName(),
            "state", this.messages.plain(sender, requested ? "state-on" : "state-off")
        ), List.of(
            new Messages.Button(requested ? "button-stop" : "button-resume",
                Commands.override(kind, rule, key, requested ? "off" : "on", world.getName())),
            new Messages.Button("button-clear-override",
                Commands.override(kind, rule, key, "clear", world.getName()))
        ));
        return true;
    }

    /** World names may contain spaces, so everything from {@code index} on belongs to the name. */
    private static String worldName(String[] args, int index) {
        return String.join(" ", Arrays.copyOfRange(args, index, args.length));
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

    void syncAxiomRule(World world, Rule rule) {
        if (rule.freezable() && this.axiom != null) this.axiom.sync(world);
    }

    /** Leaves syncing the Axiom checkbox to the caller, because Axiom does that itself for its own changes. */
    void setPhysicsFrozen(CommandSender sender, World world, boolean frozen) {
        this.rules.setPhysicsFrozen(world, frozen);
        this.messages.send(sender, frozen ? "world-physics-stopped" : "world-physics-resumed",
            Map.of("world", world.getName()),
            List.of(new Messages.Button(frozen ? "button-resume" : "button-stop",
                Commands.world(frozen, world.getName()))));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.addAll(List.of("on", "off", "toggle", "set", "material", "entity", "language", "reload", "debug"));
        } else if (args.length == 2 && List.of("on", "off", "toggle").contains(args[0].toLowerCase(Locale.ROOT))) {
            addEditableWorlds(sender, options);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("set")) {
            for (Rule rule : Rule.values()) options.add(rule.key());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("set")) {
            options.addAll(List.of("on", "off", "toggle"));
        } else if (args.length == 4 && args[0].equalsIgnoreCase("set")) {
            addEditableWorlds(sender, options);
            if (sender.isOp() || sender.hasPermission(SET_PERMISSION)) options.add(ALL_WORLDS);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("debug")) {
            options.addAll(List.of("on", "off"));
            for (Rule rule : Rule.values()) options.add(rule.key());
        } else if (args.length == 2 && (isMaterialCommand(args[0]) || isEntityCommand(args[0]))) {
            for (Rule rule : Rule.values()) options.add(rule.key());
        } else if (args.length == 3 && isMaterialCommand(args[0])) {
            for (Material material : Material.values()) {
                if (material.isBlock()) options.add(material.name().toLowerCase(Locale.ROOT));
            }
        } else if (args.length == 3 && isEntityCommand(args[0])) {
            for (EntityType type : EntityType.values()) {
                if (type != EntityType.UNKNOWN) options.add(type.name().toLowerCase(Locale.ROOT));
            }
        } else if (args.length == 4 && (isMaterialCommand(args[0]) || isEntityCommand(args[0]))) {
            options.addAll(List.of("on", "off", "toggle", "clear"));
        } else if (args.length == 5 && (isMaterialCommand(args[0]) || isEntityCommand(args[0]))) {
            addEditableWorlds(sender, options);
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("language") || args[0].equalsIgnoreCase("lang"))) {
            options.add("auto");
            options.addAll(this.locales.available());
        }
        String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        options.removeIf(option -> !option.toLowerCase(Locale.ROOT).startsWith(prefix));
        return options;
    }

    private static boolean isMaterialCommand(String name) {
        return name.equalsIgnoreCase("material") || name.equalsIgnoreCase("materials");
    }

    private static boolean isEntityCommand(String name) {
        return name.equalsIgnoreCase("entity") || name.equalsIgnoreCase("entities");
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
