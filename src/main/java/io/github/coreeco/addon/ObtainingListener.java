package io.github.coreeco.addon;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.VillagerAcquireTradeEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import java.util.*;

/** Distributes special items only. EcoEnchants independently owns natural enchantment books. */
public final class ObtainingListener implements Listener {
    private record Reward(ItemStack item, ConfigurationSection rule) { }
    private final CoreEcoEnchantAddon plugin;
    ObtainingListener(CoreEcoEnchantAddon plugin) { this.plugin = plugin; }
    private List<Reward> roll(String source, String world, String category, String value) {
        var config = plugin.settings().file("obtaining");
        if (!plugin.settings().worldAllowed(world, null) || !config.getBoolean(source + ".enabled", false)
                || Rules.roll(config.getDouble(source + ".pass-through-chance", 0), plugin.random())) return List.of();
        var section = config.getConfigurationSection(source + ".rules");
        if (section == null) return List.of();
        List<String> ids = new ArrayList<>(section.getKeys(false));
        for (int i = ids.size() - 1; i > 0; i--) Collections.swap(ids, i, plugin.random().nextInt(i + 1));
        List<Reward> result = new ArrayList<>();
        double multiplier = config.getDouble(source + ".item-multiplier", 1);
        int cap = config.getInt(source + ".cap", source.equals("villagers") ? 1 : 3);
        for (String id : ids) {
            if (result.size() >= cap) break;
            ConfigurationSection rule = section.getConfigurationSection(id);
            if (rule == null || !rule.getBoolean("enabled", true)) continue;
            var worlds = rule.getStringList("worlds"); var allowed = rule.getStringList(category);
            if ((!worlds.isEmpty() && !worlds.contains(world)) || (!allowed.isEmpty() && !allowed.contains("*") && allowed.stream().noneMatch(v -> v.equalsIgnoreCase(value)))) continue;
            if (!Rules.roll(Math.min(100, rule.getDouble("chance", 0) * multiplier), plugin.random())) continue;
            try {
                ItemStack item = plugin.factory().create(rule.getString("item", "whitescroll 1"));
                var type = ItemType.parse(ItemData.string(item, "type", "")).orElseThrow();
                if (!plugin.settings().worldAllowed(world, type)) continue;
                result.add(new Reward(item, rule));
                multiplier /= config.getDouble(source + ".reduction", 1);
            } catch (IllegalArgumentException ignored) { /* Disabled items are unobtainable. */ }
        }
        return result;
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void loot(LootGenerateEvent event) {
        if (event.isPlugin() && !plugin.settings().file("obtaining").getBoolean("loot.include-plugin-generated", false)) return;
        for (var reward : roll("loot", event.getWorld().getName(), "tables", event.getLootTable().getKey().toString())) event.getLoot().add(reward.item());
    }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void mob(EntityDeathEvent event) {
        if (event.getEntity() instanceof Player || event.getEntity().getKiller() == null || event.getEntity().getKiller().getGameMode() == org.bukkit.GameMode.CREATIVE) return;
        for (var reward : roll("mobs", event.getEntity().getWorld().getName(), "entities", event.getEntityType().name())) event.getDrops().add(reward.item());
    }
    private static boolean book(ItemStack item) { return item.getType() == Material.BOOK || item.getType() == Material.ENCHANTED_BOOK; }
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void trade(VillagerAcquireTradeEvent event) {
        if (!(event.getEntity() instanceof Villager villager)) return;
        MerchantRecipe original = event.getRecipe();
        // Protect buying/selling books, existing addon offers, and gear EcoEnchants already modified.
        if (book(original.getResult()) || original.getIngredients().stream().anyMatch(ObtainingListener::book)
                || ItemData.special(original.getResult()) || !plugin.ecoEnchantments(original.getResult()).isEmpty()) return;
        var results = roll("villagers", villager.getWorld().getName(), "professions", villager.getProfession().getKey().getKey());
        if (results.isEmpty()) return;
        var selected = results.getFirst(); var rule = selected.rule();
        int min = rule.getInt("emeralds-min", 8), max = rule.getInt("emeralds-max", 32);
        MerchantRecipe trade = new MerchantRecipe(selected.item(), Math.clamp(rule.getInt("max-uses", 8), 1, 10000));
        trade.addIngredient(new ItemStack(Material.EMERALD, plugin.random().nextInt(min, max + 1)));
        trade.setExperienceReward(true);
        trade.setVillagerExperience(Math.max(0, rule.getInt("villager-xp", 5)));
        event.setRecipe(trade);
        // Only acquired offers are handled: restocking, opening and reloading never reroll existing offers.
    }
}
