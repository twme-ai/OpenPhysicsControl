package dev.openphysicscontrol;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

public final class RuleStore {
    private static final String DEFAULTS_RESOURCE = "default-rules.yml";
    private static final String INVALID_FILE_CHARACTERS = "\\/:*?\"<>|%";
    private static final char[] HEX = "0123456789ABCDEF".toCharArray();
    private static final Set<String> WINDOWS_RESERVED_NAMES = Set.of(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
    );

    private final JavaPlugin plugin;
    private final Map<UUID, Map<Rule, Boolean>> states = new ConcurrentHashMap<>();
    private final Overrides<Material> materials = new Overrides<>(
        "material-overrides", "unknown or non-block material", RuleStore::blockMaterial);
    private final Overrides<EntityType> entities = new Overrides<>(
        "entity-overrides", "unknown entity type", RuleStore::entityType);
    private volatile Map<Rule, Boolean> defaults = allDefaults();

    public RuleStore(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public synchronized void reload() {
        this.defaults = loadDefaults();
        this.states.clear();
        this.materials.states.clear();
        this.entities.states.clear();
        for (World world : this.plugin.getServer().getWorlds()) load(world);
    }

    public synchronized void load(World world) {
        File file = file(world);
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        EnumMap<Rule, Boolean> values = new EnumMap<>(Rule.class);
        boolean changed = false;
        for (Rule rule : Rule.values()) {
            String path = rule.key();
            String legacyPath = legacyPath(rule);
            boolean value = yaml.isBoolean(path)
                ? yaml.getBoolean(path)
                : legacyPath != null && yaml.isBoolean(legacyPath)
                    ? yaml.getBoolean(legacyPath)
                    : this.defaults.getOrDefault(rule, rule.defaultEnabled());
            values.put(rule, value);
            if (!yaml.isBoolean(path)) {
                yaml.set(path, value);
                changed = true;
            }
        }
        this.materials.load(world, yaml);
        this.entities.load(world, yaml);
        // Last, because a present state marks the world as loaded for other region threads.
        this.states.put(world.getUID(), Collections.unmodifiableMap(values));
        if (changed) save(yaml, file);
    }

    public void unload(World world) {
        this.states.remove(world.getUID());
        this.materials.states.remove(world.getUID());
        this.entities.states.remove(world.getUID());
    }

    public boolean enabled(World world, Rule rule) {
        Map<Rule, Boolean> worldRules = this.states.get(world.getUID());
        if (worldRules == null) {
            load(world);
            worldRules = this.states.get(world.getUID());
        }
        return worldRules.getOrDefault(rule, this.defaults.getOrDefault(rule, rule.defaultEnabled()));
    }

    /**
     * What stops {@code rule} from running for this block and entity, or null when it may run.
     * Either argument may be null when the event has no such subject.
     */
    public Blocker blocker(World world, Rule rule, Material material, EntityType entity) {
        boolean enabled = enabled(world, rule);
        return decide(enabled, this.materials.get(world, rule, material), this.entities.get(world, rule, entity));
    }

    /** Any override set to off stops the action, then any override set to on allows it, then the rule decides. */
    static Blocker decide(boolean ruleEnabled, Boolean materialOverride, Boolean entityOverride) {
        if (Boolean.FALSE.equals(entityOverride)) return Blocker.ENTITY_OVERRIDE;
        if (Boolean.FALSE.equals(materialOverride)) return Blocker.MATERIAL_OVERRIDE;
        if (ruleEnabled || materialOverride != null || entityOverride != null) return null;
        return Blocker.RULE;
    }

    public enum Blocker {
        RULE, MATERIAL_OVERRIDE, ENTITY_OVERRIDE
    }

    public Overrides<Material> materials() {
        return this.materials;
    }

    public Overrides<EntityType> entities() {
        return this.entities;
    }

    /** Stops every freezable rule when {@code frozen}, or resumes every one of them. */
    public synchronized void setPhysicsFrozen(World world, boolean frozen) {
        Map<Rule, Boolean> current = this.states.get(world.getUID());
        if (current == null) {
            load(world);
            current = this.states.get(world.getUID());
        }
        EnumMap<Rule, Boolean> updated = new EnumMap<>(current);
        File file = file(world);
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        for (Rule rule : Rule.values()) {
            if (!rule.freezable()) continue;
            updated.put(rule, !frozen);
            yaml.set(rule.key(), !frozen);
        }
        this.states.put(world.getUID(), Collections.unmodifiableMap(updated));
        save(yaml, file);
    }

    /** True when at least one freezable rule is stopped; false when all of them are running. */
    public boolean updatesFrozen(World world) {
        for (Rule rule : Rule.values()) {
            if (rule.freezable() && !enabled(world, rule)) return true;
        }
        return false;
    }

    public synchronized boolean set(World world, Rule rule, Boolean requested) {
        Map<Rule, Boolean> current = this.states.get(world.getUID());
        if (current == null) {
            load(world);
            current = this.states.get(world.getUID());
        }
        boolean value = requested == null
            ? !current.getOrDefault(rule, this.defaults.getOrDefault(rule, rule.defaultEnabled()))
            : requested;
        EnumMap<Rule, Boolean> updated = new EnumMap<>(current);
        updated.put(rule, value);
        this.states.put(world.getUID(), Collections.unmodifiableMap(updated));

        File file = file(world);
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        yaml.set(rule.key(), value);
        save(yaml, file);
        return value;
    }

    /**
     * Applies one rule value everywhere: every loaded world, the saved file of every unloaded world,
     * and default-rules.yml so worlds created later start with the same value.
     */
    public synchronized AllWorldsResult setAll(Iterable<World> loadedWorlds, Rule rule, boolean value) {
        Set<String> loadedFiles = new java.util.HashSet<>();
        int loaded = 0;
        for (World world : loadedWorlds) {
            set(world, rule, value);
            loadedFiles.add(worldFileName(world.getName()));
            loadedFiles.add(world.getUID() + ".yml");
            loaded++;
        }
        File directory = new File(this.plugin.getDataFolder(), "worlds");
        int unloaded = applyToSavedWorldFiles(directory, loadedFiles, rule, value);

        File defaultsFile = new File(this.plugin.getDataFolder(), DEFAULTS_RESOURCE);
        if (!defaultsFile.isFile()) this.plugin.saveResource(DEFAULTS_RESOURCE, false);
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(defaultsFile);
        yaml.set(rule.key(), value);
        save(yaml, defaultsFile);
        EnumMap<Rule, Boolean> updatedDefaults = new EnumMap<>(this.defaults);
        updatedDefaults.put(rule, value);
        this.defaults = Collections.unmodifiableMap(updatedDefaults);
        return new AllWorldsResult(loaded, unloaded);
    }

    /** Writes {@code rule: value} into every saved world file in {@code directory} not named in {@code skip}. */
    static int applyToSavedWorldFiles(File directory, Set<String> skip, Rule rule, boolean value) {
        File[] files = directory.listFiles((dir, name) -> name.endsWith(".yml") && !skip.contains(name));
        if (files == null) return 0;
        int changed = 0;
        for (File file : files) {
            if (!file.isFile()) continue;
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            yaml.set(rule.key(), value);
            try {
                yaml.save(file);
            } catch (IOException exception) {
                throw new IllegalStateException("Unable to save " + file, exception);
            }
            changed++;
        }
        return changed;
    }

    public record AllWorldsResult(int loadedWorlds, int unloadedWorlds) {
    }

    /** Per-block or per-entity-type exceptions to a rule's own on/off value. */
    public final class Overrides<K extends Enum<K>> {
        private final String section;
        private final String unknownKey;
        private final Function<String, K> parser;
        private final Map<UUID, Map<Rule, Map<K, Boolean>>> states = new ConcurrentHashMap<>();
        private volatile Map<Rule, Map<K, Boolean>> defaults = Map.of();

        private Overrides(String section, String unknownKey, Function<String, K> parser) {
            this.section = section;
            this.unknownKey = unknownKey;
            this.parser = parser;
        }

        /** The block or entity type called {@code input}, or null when there is none. */
        public K parse(String input) {
            return this.parser.apply(input);
        }

        /** The override for {@code key}, or null when the rule's own value applies. */
        public Boolean get(World world, Rule rule, K key) {
            if (key == null) return null;
            Map<K, Boolean> values = in(world).get(rule);
            return values == null ? null : values.get(key);
        }

        public int count(World world, Rule rule) {
            return in(world).getOrDefault(rule, Map.of()).size();
        }

        /** Saves an override; a null {@code requested} removes it and returns to the default-rules.yml override. */
        public void set(World world, Rule rule, K key, Boolean requested) {
            synchronized (RuleStore.this) {
                Map<Rule, Map<K, Boolean>> updated = mutableOverrides(in(world));
                Boolean value = requested != null ? requested : this.defaults.getOrDefault(rule, Map.of()).get(key);
                Map<K, Boolean> values = updated.computeIfAbsent(rule, ignored -> new HashMap<>());
                if (value != null) values.put(key, value);
                else values.remove(key);
                if (values.isEmpty()) updated.remove(rule);
                this.states.put(world.getUID(), freezeOverrides(updated));

                File file = file(world);
                YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
                yaml.set(this.section + "." + rule.key() + "." + key.name(), requested);
                save(yaml, file);
            }
        }

        private Map<Rule, Map<K, Boolean>> in(World world) {
            if (!RuleStore.this.states.containsKey(world.getUID())) RuleStore.this.load(world);
            return this.states.getOrDefault(world.getUID(), Map.of());
        }

        private void load(World world, YamlConfiguration yaml) {
            Map<Rule, Map<K, Boolean>> merged = mutableOverrides(this.defaults);
            parse(yaml).forEach((rule, values) ->
                merged.computeIfAbsent(rule, ignored -> new HashMap<>()).putAll(values));
            this.states.put(world.getUID(), freezeOverrides(merged));
        }

        private Map<Rule, Map<K, Boolean>> parse(YamlConfiguration yaml) {
            return parseOverrides(yaml, this.section, this.unknownKey, plugin.getLogger()::warning, this.parser);
        }
    }

    private Map<Rule, Boolean> loadDefaults() {
        File file = new File(this.plugin.getDataFolder(), DEFAULTS_RESOURCE);
        if (!file.isFile()) this.plugin.saveResource(DEFAULTS_RESOURCE, false);
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        EnumMap<Rule, Boolean> values = new EnumMap<>(Rule.class);
        boolean changed = false;
        for (Rule rule : Rule.values()) {
            boolean value = yaml.isBoolean(rule.key()) ? yaml.getBoolean(rule.key()) : rule.defaultEnabled();
            values.put(rule, value);
            if (!yaml.isBoolean(rule.key())) {
                yaml.set(rule.key(), value);
                changed = true;
            }
        }
        for (Overrides<?> overrides : List.of(this.materials, this.entities)) {
            if (yaml.isSet(overrides.section)) continue;
            yaml.set(overrides.section, Map.of());
            changed = true;
        }
        if (changed) save(yaml, file);
        this.materials.defaults = this.materials.parse(yaml);
        this.entities.defaults = this.entities.parse(yaml);
        return Collections.unmodifiableMap(values);
    }

    static <K> Map<Rule, Map<K, Boolean>> parseOverrides(YamlConfiguration yaml, String path, String unknownKey,
                                                         Consumer<String> warn, Function<String, K> parser) {
        ConfigurationSection root = yaml.getConfigurationSection(path);
        if (root == null) return Map.of();
        Map<Rule, Map<K, Boolean>> parsed = new EnumMap<>(Rule.class);
        for (String rawRule : root.getKeys(false)) {
            Rule rule;
            try {
                rule = Rule.parse(rawRule);
            } catch (IllegalArgumentException exception) {
                warn.accept("Ignoring unknown rule '" + rawRule + "' in " + path + ".");
                continue;
            }
            ConfigurationSection section = root.getConfigurationSection(rawRule);
            if (section == null) {
                warn.accept("Ignoring " + path + " for " + rawRule + "; it must be a YAML section.");
                continue;
            }
            Map<K, Boolean> values = new HashMap<>();
            for (String rawKey : section.getKeys(false)) {
                K key = parser.apply(rawKey);
                if (key == null) {
                    warn.accept("Ignoring " + unknownKey + " '" + rawKey + "' for " + rawRule + " in " + path + ".");
                    continue;
                }
                if (!section.isBoolean(rawKey)) {
                    warn.accept("Ignoring non-boolean value of " + path + "." + rawRule + "." + rawKey + ".");
                    continue;
                }
                values.put(key, section.getBoolean(rawKey));
            }
            if (!values.isEmpty()) parsed.put(rule, values);
        }
        return freezeOverrides(parsed);
    }

    static Material blockMaterial(String input) {
        return blockMaterial(input, Material::isBlock);
    }

    static Material blockMaterial(String input, Predicate<Material> isBlock) {
        try {
            Material material = Material.valueOf(input.trim().toUpperCase(Locale.ROOT));
            return isBlock.test(material) ? material : null;
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    static EntityType entityType(String input) {
        try {
            EntityType type = EntityType.valueOf(input.trim().toUpperCase(Locale.ROOT));
            return type == EntityType.UNKNOWN ? null : type;
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static <K> Map<Rule, Map<K, Boolean>> mutableOverrides(Map<Rule, Map<K, Boolean>> source) {
        Map<Rule, Map<K, Boolean>> copy = new EnumMap<>(Rule.class);
        source.forEach((rule, values) -> copy.put(rule, new HashMap<>(values)));
        return copy;
    }

    private static <K> Map<Rule, Map<K, Boolean>> freezeOverrides(Map<Rule, Map<K, Boolean>> source) {
        Map<Rule, Map<K, Boolean>> frozen = new EnumMap<>(Rule.class);
        source.forEach((rule, values) -> frozen.put(rule, Collections.unmodifiableMap(new HashMap<>(values))));
        return Collections.unmodifiableMap(frozen);
    }

    private File file(World world) {
        File directory = new File(this.plugin.getDataFolder(), "worlds");
        if (!directory.isDirectory() && !directory.mkdirs()) {
            throw new IllegalStateException("Unable to create " + directory);
        }
        File named = new File(directory, worldFileName(world.getName()));
        File legacy = new File(directory, world.getUID() + ".yml");
        migrateLegacyPhysicsControl(world, named, legacy);
        boolean migration = !named.exists() && legacy.isFile();
        try {
            File resolved = resolveWorldFile(directory, world.getName(), world.getUID());
            if (migration) {
                this.plugin.getLogger().info("Migrated world rules from " + legacy.getName()
                    + " to " + resolved.getName() + ".");
            }
            return resolved;
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to migrate world rules for " + world.getName(), exception);
        }
    }

    private void migrateLegacyPhysicsControl(World world, File named, File uuidFile) {
        if (named.exists() || uuidFile.isFile()) return;
        File pluginsDirectory = this.plugin.getDataFolder().getParentFile();
        if (pluginsDirectory == null) return;
        try {
            LegacyPhysicsControlMigrator.MigrationResult result = LegacyPhysicsControlMigrator.migrate(
                pluginsDirectory, world.getName(), named);
            if (!result.sourceFound()) return;
            if (result.importedRules() == 0) {
                this.plugin.getLogger().warning("Found legacy PhysicsControl settings for world " + world.getName()
                    + " but no supported rules to import from " + result.source().getPath() + ".");
            } else {
                this.plugin.getLogger().info("Imported " + result.importedRules()
                    + " rule values for world " + world.getName() + " from legacy PhysicsControl settings "
                    + result.source().getPath() + ". The source file was preserved.");
            }
            if (!result.unsupportedTriggers().isEmpty()) {
                this.plugin.getLogger().warning("Legacy PhysicsControl triggers without a matching OpenPhysicsControl rule"
                    + " for world " + world.getName() + ": "
                    + String.join(", ", result.unsupportedTriggers()) + ".");
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to migrate legacy PhysicsControl rules for " + world.getName(), exception);
        }
    }

    private void save(YamlConfiguration yaml, File file) {
        try {
            yaml.save(file);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to save " + file, exception);
        }
    }

    static String legacyPath(Rule rule) {
        return switch (rule) {
            case FIRE_EXTINGUISH, ICE_MELT, SNOW_MELT, FROSTED_ICE, CORAL_FADE,
                GROUND_FADE, COPPER_WEATHER -> "block-fade";
            case CROP_GROWTH, STEM_GROWTH, VERTICAL_PLANT_GROWTH, VINE_GROWTH,
                MUSHROOM_GROWTH, AMETHYST_GROWTH, DRIPSTONE_GROWTH,
                TURTLE_EGG_HATCH, FROGSPAWN_HATCH -> "plant-growth";
            case EXPLOSION_BLOCK_DAMAGE -> "explosions";
            case FLUID_REACTIONS, CONCRETE_HARDEN, NATURAL_BLOCK_FORM -> "block-formation";
            default -> null;
        };
    }

    static File resolveWorldFile(File directory, String worldName, UUID worldId) throws IOException {
        File named = new File(directory, worldFileName(worldName));
        File legacy = new File(directory, worldId + ".yml");
        if (!named.exists() && legacy.isFile()) Files.move(legacy.toPath(), named.toPath());
        return named;
    }

    static String worldFileName(String worldName) {
        if (worldName == null || worldName.isEmpty()) {
            throw new IllegalArgumentException("World name cannot be empty");
        }
        boolean dotPath = worldName.equals(".") || worldName.equals("..");
        boolean reserved = isWindowsReserved(worldName);
        StringBuilder encoded = new StringBuilder(worldName.length());
        for (int offset = 0; offset < worldName.length();) {
            int codePoint = worldName.codePointAt(offset);
            int width = Character.charCount(codePoint);
            boolean trailing = offset + width == worldName.length();
            boolean unsafe = dotPath || Character.isISOControl(codePoint)
                || INVALID_FILE_CHARACTERS.indexOf(codePoint) >= 0
                || trailing && (codePoint == '.' || codePoint == ' ')
                || offset == 0 && reserved;
            if (unsafe) {
                appendEncoded(encoded, codePoint);
            } else {
                encoded.appendCodePoint(codePoint);
            }
            offset += width;
        }
        return encoded + ".yml";
    }

    private static boolean isWindowsReserved(String worldName) {
        String trimmed = worldName.stripTrailing();
        int extension = trimmed.indexOf('.');
        String stem = extension < 0 ? trimmed : trimmed.substring(0, extension);
        return WINDOWS_RESERVED_NAMES.contains(stem.toUpperCase(Locale.ROOT));
    }

    private static void appendEncoded(StringBuilder target, int codePoint) {
        byte[] bytes = new String(Character.toChars(codePoint)).getBytes(StandardCharsets.UTF_8);
        for (byte value : bytes) {
            int unsigned = Byte.toUnsignedInt(value);
            target.append('%').append(HEX[unsigned >>> 4]).append(HEX[unsigned & 0x0F]);
        }
    }

    private static Map<Rule, Boolean> allDefaults() {
        EnumMap<Rule, Boolean> values = new EnumMap<>(Rule.class);
        for (Rule rule : Rule.values()) values.put(rule, rule.defaultEnabled());
        return Collections.unmodifiableMap(values);
    }
}
