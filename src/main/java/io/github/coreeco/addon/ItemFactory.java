package io.github.coreeco.addon;

import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import java.util.*;

public final class ItemFactory {
    private final CoreEcoEnchantAddon plugin;
    ItemFactory(CoreEcoEnchantAddon plugin) { this.plugin = plugin; }
    public ItemStack create(String specification) {
        String[] args = specification.trim().split("\\s+");
        if (args.length == 0) throw new IllegalArgumentException("Missing item specification");
        ItemType type = ItemType.parse(args[0]).orElseThrow(() -> new IllegalArgumentException("Unknown item: " + args[0]));
        int amount = args.length > 1 ? positive(args[1], 64) : 1;
        return create(type, amount, Arrays.copyOfRange(args, Math.min(2, args.length), args.length));
    }
    public ItemStack create(ItemType type, int amount, String... args) {
        if (!plugin.settings().enabled(type)) throw new IllegalArgumentException("Item is disabled or removed from items.yml: " + type.id());
        if (amount < 1 || amount > 64) throw new IllegalArgumentException("Amount must be between 1 and 64 per stack");
        int arguments = switch (type) {
            case MAGIC -> 2;
            case SLOTINCREASER, SECRET, RANDOMIZER, BLACKSCROLL -> 1;
            case ORB -> 3;
            default -> 0;
        };
        if (args.length > arguments) throw new IllegalArgumentException("Too many arguments for " + type.id());
        var config = plugin.settings().item(type);
        ItemStack item = new ItemStack(Objects.requireNonNull(Material.matchMaterial(config.getString("material", "PAPER"))), amount);
        ItemData.setString(item, "type", type.id());
        ItemData.setInteger(item, "schema", 1);
        String group = plugin.settings().group(null);
        switch (type) {
            case SLOTINCREASER, SECRET, MAGIC, RANDOMIZER -> {
                group = plugin.settings().group(args.length > 0 ? args[0] : null);
                ItemData.setString(item, "group", group);
                if (type == ItemType.MAGIC) ItemData.setInteger(item, "percent", args.length > 1 ? percentage(args[1])
                        : randomRange(config.getInt("percent-min", 1), config.getInt("percent-max", 10)));
            }
            case BLACKSCROLL -> {
                int chance = args.length > 0 ? percentage(args[0]) : config.getInt("book-success", 0);
                ItemData.setInteger(item, "success", chance == 0 ? -1 : chance);
            }
            case ORB -> {
                String target = args.length > 0 ? args[0].toUpperCase(Locale.ROOT) : "ARMOR";
                if (!Set.of("ARMOR", "WEAPON", "TOOL", "ALL").contains(target)) throw new IllegalArgumentException("Orb target must be ARMOR, WEAPON, TOOL or ALL");
                ItemData.setString(item, "target", target);
                int capacity = args.length > 1 ? positive(args[1], plugin.settings().main().getInt("slots.maximum", 15)) : config.getInt("max-slots", 10);
                ItemData.setInteger(item, "capacity", capacity);
                ItemData.setInteger(item, "success", args.length > 2 ? percentage(args[2]) : Rules.percent(config.getInt("success", 100)));
            }
            default -> { if (args.length > 0) throw new IllegalArgumentException(type.id() + " does not accept extra arguments"); }
        }
        String selectedGroup = group;
        ItemData.edit(item, meta -> {
            meta.setEnchantmentGlintOverride(config.getBoolean("glow", false));
            int model = config.getInt("custom-model-data", 0);
            if (model > 0) {
                var data = meta.getCustomModelDataComponent();
                data.setFloats(List.of((float) model));
                meta.setCustomModelDataComponent(data);
            }
            String itemModel = config.getString("item-model", "");
            if (!itemModel.isEmpty()) meta.setItemModel(NamespacedKey.fromString(itemModel));
            Map<String, String> vars = variables(item, selectedGroup);
            meta.customName(Text.color(Text.replace(config.getString("name", type.id()), vars)));
            meta.lore(config.getStringList("lore").stream().map(line -> Text.color(Text.replace(line, vars))).toList());
        });
        return item;
    }
    public ItemStack book(EcoBridge.Descriptor descriptor, int level, int success, int destroy) {
        if (!plugin.settings().main().getBoolean("books.enabled", true)) throw new IllegalArgumentException("Addon books are disabled");
        if (level < 1 || level > descriptor.maximum()) throw new IllegalArgumentException("Invalid enchantment level: 1-" + descriptor.maximum());
        ItemStack item = new ItemStack(Material.ENCHANTED_BOOK);
        var meta = (EnchantmentStorageMeta) item.getItemMeta();
        meta.addStoredEnchant(descriptor.enchantment(), level, true);
        item.setItemMeta(meta);
        ItemData.setString(item, "type", "enchantbook");
        ItemData.setString(item, "group", plugin.bridge().groupOf(descriptor.enchantment()));
        ItemData.setInteger(item, "success", Rules.percent(success));
        ItemData.setInteger(item, "destroy", Rules.percent(destroy));
        refreshBook(item);
        return item;
    }
    public void refreshBook(ItemStack book) {
        var enchants = plugin.enchantments(book);
        if (enchants.size() != 1) throw new IllegalArgumentException("Addon books must contain one enchantment");
        var enchant = enchants.entrySet().iterator().next();
        ItemData.edit(book, meta -> {
            meta.customName(plugin.bridge().display(enchant.getKey(), enchant.getValue()));
            Map<String, String> vars = Map.of("success", String.valueOf(ItemData.integer(book, "success", 100)),
                    "destroy", String.valueOf(ItemData.integer(book, "destroy", 0)), "group", ItemData.string(book, "group", ""),
                    "level", String.valueOf(enchant.getValue()));
            meta.lore(plugin.settings().main().getStringList("books.lore").stream().map(line -> Text.color(Text.replace(line, vars))).toList());
        });
    }
    private Map<String, String> variables(ItemStack item, String group) {
        return Map.of("group", group, "group-color", plugin.settings().groupConfig(group).getString("color", "&f"),
                "percent", String.valueOf(ItemData.integer(item, "percent", 0)),
                "slots", String.valueOf(plugin.settings().groupConfig(group).getInt("slot-add", 1)),
                "capacity", String.valueOf(ItemData.integer(item, "capacity", 0)), "target", ItemData.string(item, "target", "ALL"),
                "success", ItemData.integer(item, "success", -1) < 0 ? "Random" : String.valueOf(ItemData.integer(item, "success", 100)),
                "success-display", ItemData.integer(item, "success", -1) < 0 ? "Random" : ItemData.integer(item, "success", 100) + "%");
    }
    private int randomRange(int min, int max) {
        if (min < 0 || max > 100 || min > max) throw new IllegalArgumentException("Invalid item percentage range");
        return plugin.random().nextInt(min, max + 1);
    }
    public static int positive(String value, int max) {
        try {
            int result = Integer.parseInt(value);
            if (result < 1 || result > max) throw new IllegalArgumentException("Value must be between 1 and " + max);
            return result;
        } catch (NumberFormatException ex) { throw new IllegalArgumentException("Expected a whole number: " + value); }
    }
    public static int percentage(String value) {
        try {
            int result = Integer.parseInt(value);
            if (result < 0 || result > 100) throw new IllegalArgumentException("Percentage must be 0-100");
            return result;
        } catch (NumberFormatException ex) { throw new IllegalArgumentException("Expected a percentage: " + value); }
    }
}
