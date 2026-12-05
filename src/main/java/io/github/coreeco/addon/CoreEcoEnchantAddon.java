package io.github.coreeco.addon;

import org.bukkit.Bukkit;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.*;
import java.util.random.RandomGenerator;

public final class CoreEcoEnchantAddon extends JavaPlugin {
    private Settings settings;
    private EcoBridge bridge;
    private ItemFactory factory;
    private Equipment equipment;
    private ItemActions actions;
    private Enchanter enchanter;
    private AddonCommands commands;
    private final RandomGenerator random = new java.security.SecureRandom();
    @Override public void onEnable() {
        settings = new Settings(this);
        try {
            settings.reload();
            bridge = new EcoBridge(this);
            bridge.refresh();
            factory = new ItemFactory(this);
            equipment = new Equipment(this);
            actions = new ItemActions(this);
            enchanter = new Enchanter(this);
            commands = new AddonCommands(this);
            var command = Objects.requireNonNull(getCommand("coreecoenchantaddon"));
            command.setExecutor(commands);
            command.setTabCompleter(commands);
            for (var listener : List.of(new InteractionListener(this), new GameplayListener(this), new ObtainingListener(this), enchanter))
                getServer().getPluginManager().registerEvents(listener, this);
            getServer().getServicesManager().register(AddonApi.class, new AddonApi(this), this, ServicePriority.Normal);
            getServer().getScheduler().runTaskTimer(this, () -> {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    // Refresh only items with our display/protection/slot state; never rewrite unrelated gear.
                    for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
                        ItemStack item = player.getInventory().getItem(slot);
                        if (ItemData.exists(item) && equipment.hasState(item)) {
                            ItemStack updated = item.clone();
                            equipment.refresh(updated);
                            if (!updated.equals(item)) player.getInventory().setItem(slot, updated);
                        }
                    }
                }
                actions.expireRenames();
            }, 20, 20);
            getLogger().info("Enabled for Paper 26.2 with " + bridge.all().size() + " EcoEnchants enchantments and " + ItemType.values().length + " special item types. Natural book generation belongs to EcoEnchants.");
        } catch (Exception ex) {
            getLogger().log(java.util.logging.Level.SEVERE, "Startup failed; addon disabled without modifying player items", ex);
            getServer().getPluginManager().disablePlugin(this);
        }
    }
    @Override public void onDisable() {
        if (enchanter != null) enchanter.closeAll();
        getServer().getServicesManager().unregisterAll(this);
    }
    public void reloadAddon() throws Exception {
        enchanter.closeAll();
        bridge.refresh();
        settings.reload();
        actions.clearRenames();
    }
    public Map<Enchantment, Integer> enchantments(ItemStack item) {
        if (!ItemData.exists(item)) return Map.of();
        var meta = item.getItemMeta();
        if (meta == null) return Map.of();
        return meta instanceof EnchantmentStorageMeta stored ? stored.getStoredEnchants() : meta.getEnchants();
    }
    public Map<Enchantment, Integer> ecoEnchantments(ItemStack item) {
        Map<Enchantment, Integer> result = new LinkedHashMap<>();
        enchantments(item).forEach((enchant, level) -> { if (bridge.isEco(enchant)) result.put(enchant, level); });
        return result;
    }
    public boolean usable(Player player, ItemType type) {
        if (!player.hasPermission("coreeco.use") || !settings.worldAllowed(player.getWorld().getName(), type)) return false;
        if (player.getGameMode() == org.bukkit.GameMode.CREATIVE && !settings.main().getBoolean("allow-creative-use", false)) return false;
        return type == null || settings.item(type).getString("permission", "").isBlank()
                || player.hasPermission(settings.item(type).getString("permission", ""));
    }
    public Settings settings() { return settings; }
    public EcoBridge bridge() { return bridge; }
    public ItemFactory factory() { return factory; }
    public Equipment equipment() { return equipment; }
    public ItemActions actions() { return actions; }
    public Enchanter enchanter() { return enchanter; }
    public RandomGenerator random() { return random; }
}
