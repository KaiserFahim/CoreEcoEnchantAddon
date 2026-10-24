package io.github.coreeco.addon;

import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.plugin.RegisteredServiceProvider;
import java.util.*;

public final class Enchanter implements Listener {
    private final CoreEcoEnchantAddon plugin;
    private final Map<UUID, Long> clicks = new HashMap<>();
    private static final class Menu implements InventoryHolder {
        Inventory inventory;
        final Map<Integer, String> products = new HashMap<>();
        @Override public Inventory getInventory() { return inventory; }
    }
    Enchanter(CoreEcoEnchantAddon plugin) { this.plugin = plugin; }
    public void open(Player player) {
        var config = plugin.settings().file("enchanter");
        if (!plugin.settings().worldAllowed(player.getWorld().getName(), null) || !config.getBoolean("enabled", true) || !player.hasPermission("coreeco.player.shop")) throw new IllegalArgumentException("The enchanter is unavailable here");
        Menu menu = new Menu();
        menu.inventory = Bukkit.createInventory(menu, config.getInt("rows", 6) * 9, Text.color(config.getString("title", "Core Enchanter")));
        var entries = config.getConfigurationSection("entries");
        if (entries != null) for (String id : entries.getKeys(false)) {
            var entry = entries.getConfigurationSection(id);
            if (entry == null || !entry.getBoolean("enabled", true)) continue;
            String permission = entry.getString("permission", "");
            if (!permission.isBlank() && !player.hasPermission(permission)) continue;
            try {
                ItemStack display;
                String spec = entry.getString("item", "");
                if (!spec.isBlank()) display = plugin.factory().create(spec);
                else display = new ItemStack(Objects.requireNonNull(Material.matchMaterial(entry.getString("material", "PAPER"))));
                var meta = display.getItemMeta();
                if (entry.contains("name")) meta.customName(Text.color(entry.getString("name")));
                List<Component> lore = new ArrayList<>(meta.lore() == null ? List.of() : meta.lore());
                lore.add(Component.empty());
                lore.add(Text.color("&ePrice: " + entry.getDouble("price", 0) + " " + entry.getString("currency", "exp")));
                for (String line : entry.getStringList("lore")) lore.add(Text.color(line));
                meta.lore(lore);
                display.setItemMeta(meta);
                int slot = entry.getInt("slot");
                menu.products.put(slot, id);
                menu.inventory.setItem(slot, display);
            } catch (IllegalArgumentException ignored) {
                // Disabled/removed item types are automatically omitted from the shop.
            }
        }
        player.openInventory(menu.inventory);
    }
    public void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) if (player.getOpenInventory().getTopInventory().getHolder() instanceof Menu) player.closeInventory();
    }
    @EventHandler(priority = EventPriority.LOWEST)
    public void click(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() != menu.inventory || event.getClick() != ClickType.LEFT) return;
        String id = menu.products.get(event.getRawSlot());
        if (id == null) return;
        long now = System.currentTimeMillis();
        if (now - clicks.getOrDefault(player.getUniqueId(), 0L) < 250) return;
        clicks.put(player.getUniqueId(), now);
        try {
            if (!plugin.settings().file("enchanter").getBoolean("enabled", true) || !plugin.settings().worldAllowed(player.getWorld().getName(), null) || !player.hasPermission("coreeco.player.shop") || player.getGameMode() == GameMode.SPECTATOR) throw new IllegalArgumentException("The enchanter is unavailable here");
            ConfigurationSection entry = plugin.settings().file("enchanter").getConfigurationSection("entries." + id);
            if (entry == null || !entry.getBoolean("enabled", true)) throw new IllegalArgumentException("This shop entry is disabled");
            String permission = entry.getString("permission", "");
            if (!permission.isBlank() && !player.hasPermission(permission)) throw new IllegalArgumentException("You lack permission for this product");
            String spec = entry.getString("item", "");
            List<ItemStack> rewards = spec.isBlank() ? List.of() : List.of(plugin.factory().create(spec));
            if (!InventoryOps.canFit(player, rewards)) throw new IllegalArgumentException("Make inventory space before purchasing");
            Runnable refund = charge(player, entry.getString("currency", "exp"), entry.getDouble("price", 0));
            if (!InventoryOps.give(player, rewards)) { refund.run(); throw new IllegalArgumentException("Delivery failed; payment was refunded"); }
            for (String command : entry.getStringList("console-commands")) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command.replace("%player%", player.getName()));
            for (String command : entry.getStringList("player-commands")) player.performCommand(command.replace("%player%", player.getName()));
            Text.send(plugin, player, "purchased");
        } catch (IllegalArgumentException ex) { Text.send(plugin, player, "error", "message", ex.getMessage()); }
        catch (Exception ex) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Enchanter transaction failed for " + id, ex);
            Text.send(plugin, player, "error", "message", "The transaction failed; check the server log");
        }
    }
    @EventHandler(priority = EventPriority.LOWEST) public void drag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
    }
    @EventHandler public void close(InventoryCloseEvent event) { if (event.getInventory().getHolder() instanceof Menu) clicks.remove(event.getPlayer().getUniqueId()); }
    private Runnable charge(Player player, String currency, double price) {
        if (!Double.isFinite(price) || price < 0) throw new IllegalArgumentException("Invalid price");
        if (price == 0) return () -> { };
        if (currency.equals("money")) return vault(player, price);
        if (price != Math.rint(price) || price > Integer.MAX_VALUE) throw new IllegalArgumentException("This currency requires a whole-number price");
        int amount = (int) price;
        int oldLevel = player.getLevel(), oldTotal = player.getTotalExperience();
        float oldProgress = player.getExp();
        Runnable restoreXp = () -> { player.setLevel(oldLevel); player.setExp(oldProgress); player.setTotalExperience(oldTotal); };
        if (currency.equals("exp")) {
            long total = Rules.totalXp(player.getLevel()) + Math.round(player.getExp() * Rules.xpToNext(player.getLevel()));
            if (total < amount) throw new IllegalArgumentException("Not enough experience points");
            player.giveExp(-amount);
            return restoreXp;
        }
        if (currency.equals("level")) {
            if (player.getLevel() < amount) throw new IllegalArgumentException("Not enough experience levels");
            player.giveExpLevels(-amount);
            return restoreXp;
        }
        Material material = switch (currency) {
            case "diamonds" -> Material.DIAMOND;
            case "gold" -> Material.GOLD_INGOT;
            case "emeralds" -> Material.EMERALD;
            default -> throw new IllegalArgumentException("Unknown currency " + currency);
        };
        ItemStack template = new ItemStack(material);
        var before = player.getInventory().getStorageContents();
        int count = Arrays.stream(before).filter(Objects::nonNull).filter(item -> item.isSimilar(template)).mapToInt(ItemStack::getAmount).sum();
        if (count < amount) throw new IllegalArgumentException("Not enough " + currency);
        ItemStack[] changed = Arrays.stream(before).map(item -> item == null ? null : item.clone()).toArray(ItemStack[]::new);
        int remaining = amount;
        for (int i = 0; i < changed.length && remaining > 0; i++) if (changed[i] != null && changed[i].isSimilar(template)) {
            int take = Math.min(remaining, changed[i].getAmount());
            changed[i].setAmount(changed[i].getAmount() - take);
            remaining -= take;
        }
        player.getInventory().setStorageContents(changed);
        return () -> player.getInventory().setStorageContents(before);
    }
    @SuppressWarnings({"rawtypes", "unchecked"})
    private Runnable vault(Player player, double amount) {
        try {
            Class economy = Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider provider = Bukkit.getServicesManager().getRegistration(economy);
            if (provider == null) throw new IllegalArgumentException("Vault has no economy provider installed");
            Object service = provider.getProvider();
            Object response = economy.getMethod("withdrawPlayer", OfflinePlayer.class, double.class).invoke(service, player, amount);
            if (!(Boolean) response.getClass().getMethod("transactionSuccess").invoke(response)) throw new IllegalArgumentException("Economy payment failed or balance is insufficient");
            return () -> {
                try {
                    Object deposit = economy.getMethod("depositPlayer", OfflinePlayer.class, double.class).invoke(service, player, amount);
                    if (!(Boolean) deposit.getClass().getMethod("transactionSuccess").invoke(deposit)) plugin.getLogger().severe("Vault refund failed for " + player.getUniqueId() + " amount " + amount);
                } catch (ReflectiveOperationException ex) { plugin.getLogger().log(java.util.logging.Level.SEVERE, "Vault refund failed for " + player.getUniqueId(), ex); }
            };
        } catch (ClassNotFoundException ex) { throw new IllegalArgumentException("Install Vault and an economy plugin to use money prices"); }
        catch (ReflectiveOperationException ex) { throw new IllegalArgumentException("Cannot access Vault economy API", ex); }
    }
}
