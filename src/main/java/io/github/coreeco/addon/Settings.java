package io.github.coreeco.addon;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import java.io.IOException;
import java.util.*;

public final class Settings {
    private final CoreEcoEnchantAddon plugin;
    private Map<String, YamlConfiguration> files = Map.of();
    private static final List<String> FILES = List.of("config", "items", "groups", "enchanter", "obtaining", "messages");
    Settings(CoreEcoEnchantAddon plugin) { this.plugin = plugin; }
    public void reload() throws IOException, InvalidConfigurationException {
        Map<String, YamlConfiguration> next = new HashMap<>();
        for (String name : FILES) {
            File file = new File(plugin.getDataFolder(), name + ".yml");
            if (!file.exists()) plugin.saveResource(name + ".yml", false);
            YamlConfiguration config = new YamlConfiguration();
            config.load(file);
            next.put(name, config);
        }
        Set<String> migrated = retireBookVouchers(next);
        validate(next);
        for (String name : migrated) {
            var path = new File(plugin.getDataFolder(), name + ".yml").toPath();
            var backup = path.resolveSibling(name + ".yml.pre-1.2.0.bak");
            if (!java.nio.file.Files.exists(backup)) java.nio.file.Files.copy(path, backup);
            next.get(name).save(path.toFile());
        }
        if (!migrated.isEmpty()) plugin.getLogger().info("Removed obsolete random-book voucher entries; original configuration backed up as *.pre-1.2.0.bak. Existing trades are unchanged.");
        files = Map.copyOf(next); // Publish only a completely parsed and validated configuration.
    }
    private static Set<String> retireBookVouchers(Map<String, YamlConfiguration> configs) {
        Set<String> changed = new HashSet<>();
        var items = configs.get("items");
        if (items.contains("items.randomenchantmentbook")) { items.set("items.randomenchantmentbook", null); changed.add("items"); }
        for (String file : List.of("enchanter", "obtaining")) {
            var config = configs.get(file);
            List<String> sections = file.equals("enchanter") ? List.of("entries") : List.of("loot.rules", "villagers.rules", "mobs.rules");
            for (String path : sections) {
                var rules = config.getConfigurationSection(path);
                if (rules == null) continue;
                for (String id : new HashSet<>(rules.getKeys(false))) {
                    String spec = rules.getString(id + ".item", "").strip().toLowerCase(Locale.ROOT).split("\\s+")[0].replace("-", "").replace("_", "");
                    if (Set.of("randomenchantmentbook", "randombook", "book").contains(spec)) { rules.set(id, null); changed.add(file); }
                }
            }
        }
        return changed;
    }
    static void validate(Map<String, YamlConfiguration> configs) {
        var main = configs.get("config");
        require(main.getInt("slots.base", 5) >= 0, "slots.base must be nonnegative");
        require(main.getInt("slots.maximum", 15) >= main.getInt("slots.base", 5), "slots.maximum must be at least slots.base");
        for (String rate : List.of("success", "destroy")) {
            int min = main.getInt("books." + rate + ".min");
            int max = main.getInt("books." + rate + ".max");
            require(min >= 0 && max <= 100 && min <= max, "Invalid books." + rate + " percentage range");
        }
        var items = configs.get("items").getConfigurationSection("items");
        if (items != null) for (String id : items.getKeys(false)) {
            require(ItemType.parse(id).isPresent(), "Unknown item id: " + id);
            String material = items.getString(id + ".material", "PAPER");
            Material mat = Material.matchMaterial(material);
            require(mat != null && mat.isItem() && !mat.isAir(), "Invalid item material for " + id + ": " + material);
            String model = items.getString(id + ".item-model", "");
            require(model.isEmpty() || org.bukkit.NamespacedKey.fromString(model) != null, "Invalid item-model for " + id);
        }
        int rows = configs.get("enchanter").getInt("rows", 6);
        require(rows >= 1 && rows <= 6, "Enchanter rows must be between 1 and 6");
        var entries = configs.get("enchanter").getConfigurationSection("entries");
        Set<Integer> occupied = new HashSet<>();
        if (entries != null) for (String id : entries.getKeys(false)) {
            var entry = entries.getConfigurationSection(id);
            if (entry == null || !entry.getBoolean("enabled", true)) continue;
            int slot = entry.getInt("slot", -1);
            require(slot >= 0 && slot < rows * 9 && occupied.add(slot), "Invalid or duplicate shop slot for " + id);
            require(Double.isFinite(entry.getDouble("price", 0)) && entry.getDouble("price", 0) >= 0, "Invalid shop price for " + id);
            require(Set.of("exp", "level", "money", "diamonds", "gold", "emeralds").contains(entry.getString("currency", "exp")), "Unknown currency for " + id);
        }
        var groups = configs.get("groups").getConfigurationSection("groups");
        require(groups != null && !groups.getKeys(false).isEmpty(), "At least one group must be configured");
        for (String id : groups.getKeys(false)) {
            require(id.matches("[A-Za-z0-9_-]+"), "Group ids must be alphanumeric: " + id);
            require(groups.getInt(id + ".slot-add", 1) > 0, "slot-add must be positive: " + id);
            chance(groups.getDouble(id + ".slot-success", 100), "Group " + id + " slot-success");
            require(!groups.getStringList(id + ".rarities").isEmpty(), "Group " + id + " requires at least one EcoEnchants rarity");
        }
        String defaultGroup = main.getString("default-group", "SIMPLE");
        require(groups.getKeys(false).stream().anyMatch(id -> id.equalsIgnoreCase(defaultGroup)), "Unknown default-group " + defaultGroup);
        if (items != null) for (String id : items.getKeys(false)) {
            require(ItemType.parse(id).orElseThrow().id().equals(id), "Use canonical item id in items.yml: " + id);
            if (items.contains(id + ".success")) chance(items.getDouble(id + ".success"), id + " success");
            if (items.contains(id + ".book-success")) chance(items.getDouble(id + ".book-success"), id + " book-success");
            if (items.contains(id + ".magic-chance")) chance(items.getDouble(id + ".magic-chance"), id + " magic-chance");
            require(items.getInt(id + ".custom-model-data", 0) >= 0, "Negative custom-model-data for " + id);
            if (id.equals("magic")) {
                int min = items.getInt(id + ".percent-min", 1), max = items.getInt(id + ".percent-max", 10);
                require(min >= 1 && min <= max && max <= 100, "Magic Dust percent-min/max must be 1-100");
            }
        }
        if (entries != null) for (String id : entries.getKeys(false)) {
            String spec = entries.getString(id + ".item", "");
            if (!spec.isBlank()) validateSpec(spec, groups, main.getInt("slots.maximum", 15));
        }
        for (String source : List.of("loot", "mobs", "villagers")) {
            var sourceConfig = configs.get("obtaining");
            chance(sourceConfig.getDouble(source + ".pass-through-chance", 0), source + " pass-through-chance");
            double multiplier = sourceConfig.getDouble(source + ".item-multiplier", 1), reduction = sourceConfig.getDouble(source + ".reduction", 1);
            require(Double.isFinite(multiplier) && multiplier >= 0, source + " item-multiplier must be finite and nonnegative");
            require(Double.isFinite(reduction) && reduction >= 1, source + " reduction must be at least 1");
            int cap = sourceConfig.getInt(source + ".cap", source.equals("villagers") ? 1 : 3);
            require(cap >= 1 && cap <= 16 && (!source.equals("villagers") || cap == 1), source + " cap must be 1-16; villagers must use 1");
            var rules = configs.get("obtaining").getConfigurationSection(source + ".rules");
            if (rules == null) continue;
            for (String id : rules.getKeys(false)) {
                chance(rules.getDouble(id + ".chance", 0), source + " rule " + id);
                validateSpec(rules.getString(id + ".item", ""), groups, main.getInt("slots.maximum", 15));
                int min = rules.getInt(id + ".emeralds-min", 8), max = rules.getInt(id + ".emeralds-max", 32);
                if (source.equals("villagers")) require(min >= 1 && min <= max && max <= 64, "Invalid emerald price range for " + id);
            }
        }
    }
    private static void chance(double value, String label) { require(Double.isFinite(value) && value >= 0 && value <= 100, label + " must be a percentage from 0 to 100"); }
    private static void validateSpec(String spec, ConfigurationSection groups, int maximum) {
        String[] args = spec.trim().split("\\s+");
        ItemType type = ItemType.parse(args[0]).orElseThrow(() -> new IllegalArgumentException("Unknown item in specification: " + spec));
        if (args.length > 1) ItemFactory.positive(args[1], 64);
        int extra = args.length - Math.min(args.length, 2);
        switch (type) {
            case SLOTINCREASER, SECRET, MAGIC, RANDOMIZER -> {
                require(extra <= (type == ItemType.MAGIC ? 2 : 1), "Too many arguments: " + spec);
                if (extra > 0) require(groups.getKeys(false).stream().anyMatch(id -> id.equalsIgnoreCase(args[2])), "Unknown group: " + spec);
                if (extra > 1) ItemFactory.positive(args[3], 100);
            }
            case BLACKSCROLL -> { require(extra <= 1, "Too many arguments: " + spec); if (extra > 0) ItemFactory.percentage(args[2]); }
            case ORB -> {
                require(extra <= 3, "Too many arguments: " + spec);
                if (extra > 0) require(Set.of("ARMOR", "WEAPON", "TOOL", "ALL").contains(args[2].toUpperCase(Locale.ROOT)), "Invalid orb target: " + spec);
                if (extra > 1) ItemFactory.positive(args[3], maximum);
                if (extra > 2) ItemFactory.percentage(args[4]);
            }
            default -> require(extra == 0, "Unexpected arguments: " + spec);
        }
    }
    private static void require(boolean value, String message) { if (!value) throw new IllegalArgumentException(message); }
    public YamlConfiguration file(String name) { return files.get(name); }
    public YamlConfiguration main() { return file("config"); }
    public boolean enabled() { return main().getBoolean("enabled", true); }
    public ConfigurationSection item(ItemType type) { return file("items").getConfigurationSection("items." + type.id()); }
    public boolean enabled(ItemType type) {
        var section = item(type);
        return enabled() && section != null && section.getBoolean("enabled", true);
    }
    public boolean worldAllowed(String world, ItemType type) {
        if (!enabled() || main().getStringList("world-blacklist").contains(world)) return false;
        return type == null || (enabled(type) && !item(type).getStringList("world-blacklist").contains(world));
    }
    public String group(String name) {
        var section = file("groups").getConfigurationSection("groups");
        if (section == null) throw new IllegalArgumentException("No groups are configured");
        String requested = name == null || name.isBlank() ? main().getString("default-group", "SIMPLE") : name;
        return section.getKeys(false).stream().filter(id -> id.equalsIgnoreCase(requested)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown group: " + requested));
    }
    public ConfigurationSection groupConfig(String group) { return file("groups").getConfigurationSection("groups." + group(group)); }
    public List<String> groupIds() { return List.copyOf(Objects.requireNonNull(file("groups").getConfigurationSection("groups")).getKeys(false)); }
    public int range(String path, java.util.random.RandomGenerator random) {
        int min = main().getInt(path + ".min", 0), max = main().getInt(path + ".max", min);
        return random.nextInt(min, max + 1);
    }
    public void setEnabled(ItemType type, boolean enabled) throws IOException {
        var copy = new YamlConfiguration();
        try { copy.loadFromString(file("items").saveToString()); }
        catch (InvalidConfigurationException impossible) { throw new IOException(impossible); }
        copy.set("items." + type.id() + ".enabled", enabled);
        copy.save(new File(plugin.getDataFolder(), "items.yml"));
        Map<String, YamlConfiguration> next = new HashMap<>(files);
        next.put("items", copy);
        files = Map.copyOf(next);
    }
}
