package io.github.coreeco.addon;

import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import java.util.*;

public final class AddonCommands implements CommandExecutor, TabCompleter {
    private final CoreEcoEnchantAddon plugin;
    AddonCommands(CoreEcoEnchantAddon plugin) { this.plugin = plugin; }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        try {
            if (Set.of("giveitem", "reload", "enable", "disable", "purge", "strip", "inspect").contains(sub) && !sender.hasPermission("coreeco.admin")) throw new IllegalArgumentException("You lack coreeco.admin permission");
            switch (sub) {
                case "help" -> help(sender);
                case "list" -> {
                    for (ItemType type : ItemType.values()) sender.sendMessage(Text.color("&e" + type.id() + " &7- " + (plugin.settings().enabled(type) ? "enabled" : "disabled")));
                }
                case "info" -> {
                    require(args, 2, "/ceea info <item>");
                    var type = type(args[1]);
                    var section = plugin.settings().item(type);
                    sender.sendMessage(Text.color("&e" + type.id() + " &7- " + (section == null ? "Removed from items.yml" : section.getString("description", "See the README item guide"))));
                }
                case "shop", "enchanter" -> plugin.enchanter().open(player(sender));
                case "rename" -> {
                    require(args, 2, "/ceea rename <new name>");
                    plugin.actions().rename(player(sender), String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
                }
                case "cancel" -> { plugin.actions().cancelRename(player(sender)); Text.send(plugin, sender, "cancelled"); }
                case "giveitem" -> giveItem(sender, args);
                
                case "reload" -> { plugin.reloadAddon(); Text.send(plugin, sender, "reloaded"); }
                case "enable", "disable" -> {
                    require(args, 2, "/ceea " + sub + " <item>");
                    ItemType type = type(args[1]);
                    if (plugin.settings().item(type) == null) throw new IllegalArgumentException("Restore the item's section in items.yml before enabling it");
                    plugin.settings().setEnabled(type, sub.equals("enable"));
                    plugin.enchanter().closeAll();
                    Text.send(plugin, sender, "result", "message", type.id() + " " + (sub.equals("enable") ? "enabled" : "disabled") + ". Existing applied enhancements remain on equipment.");
                }
                case "purge" -> purge(sender, args);
                case "strip" -> strip(sender, args);
                case "inspect" -> {
                    ItemStack item = player(sender).getInventory().getItemInMainHand();
                    sender.sendMessage(Text.color("&eType: &f" + ItemData.string(item, "type", "equipment/native") + " &7| Slots: " + plugin.equipment().used(item) + "/" + plugin.equipment().capacity(item)));
                    sender.sendMessage(Text.color("&7White: " + ItemData.flag(item, "white") + " | Holy: " + ItemData.flag(item, "holy") + " | Transmog: " + ItemData.flag(item, "transmog")));
                    sender.sendMessage(Text.color("&7EcoEnchants: " + plugin.ecoEnchantments(item).keySet().stream().map(e -> e.getKey().toString()).toList()));
                }
                default -> throw new IllegalArgumentException("Unknown command. Use /ceea help");
            }
        } catch (IllegalArgumentException ex) { Text.send(plugin, sender, "error", "message", ex.getMessage()); }
        catch (Exception ex) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "Command failed: " + sub, ex);
            Text.send(plugin, sender, "error", "message", "Command failed: " + ex.getMessage());
        }
        return true;
    }
    private void giveItem(CommandSender sender, String[] args) {
        require(args, 4, "/ceea giveitem <player> <item> <amount> [item arguments]");
        Player target = online(args[1]);
        ItemType type = type(args[2]);
        int amount = ItemFactory.positive(args[3], 2304);
        String[] options = Arrays.copyOfRange(args, 4, args.length);
        List<ItemStack> items = new ArrayList<>();
        while (amount > 0) {
            ItemStack item = plugin.factory().create(type, 1, options);
            int stack = Math.min(amount, item.getMaxStackSize());
            item.setAmount(stack);
            items.add(item);
            amount -= stack;
        }
        if (!InventoryOps.give(target, items)) throw new IllegalArgumentException("The player needs more inventory space; nothing was given");
        Text.send(plugin, sender, "given", "player", target.getName(), "item", type.id());
    }
    private void purge(CommandSender sender, String[] args) {
        require(args, 3, "/ceea purge <online player|all> <item|books|all>");
        String id = args[2].toLowerCase(Locale.ROOT);
        if (!Set.of("all", "books").contains(id)) id = type(id).id();
        Collection<? extends Player> players = args[1].equalsIgnoreCase("all") ? Bukkit.getOnlinePlayers() : List.of(online(args[1]));
        int count = 0;
        for (Player player : players) {
            count += purgeInventory(player.getInventory(), id);
            count += purgeInventory(player.getEnderChest(), id);
            if (purgeMatches(player.getItemOnCursor(), id)) { count += player.getItemOnCursor().getAmount(); player.setItemOnCursor(null); }
        }
        Text.send(plugin, sender, "result", "message", "Removed " + count + " unused addon items/books from online inventory, cursor and ender chest contents.");
    }
    private int purgeInventory(Inventory inventory, String id) {
        int count = 0;
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (purgeMatches(item, id)) { count += item.getAmount(); inventory.setItem(slot, null); }
        }
        return count;
    }
    private boolean purgeMatches(ItemStack item, String id) {
        String tag = ItemData.string(item, "type", "");
        return !tag.isBlank() && (id.equals("all") ? ItemData.special(item) || ItemData.book(item) : id.equals("books") ? ItemData.book(item) : tag.equals(id));
    }
    private void strip(CommandSender sender, String[] args) {
        require(args, 2, "/ceea strip <white|holy|transmog|blocktrak|stattrak|mobtrak|slots|all>");
        List<String> all = List.of("white", "holy", "transmog", "blocktrak", "stattrak", "mobtrak", "slots");
        String selected = args[1].toLowerCase(Locale.ROOT);
        if (!selected.equals("all") && !all.contains(selected)) throw new IllegalArgumentException("Unknown equipment enhancement");
        Player player = player(sender);
        ItemStack held = player.getInventory().getItemInMainHand();
        if (!ItemData.exists(held) || ItemData.special(held) || ItemData.book(held)) throw new IllegalArgumentException("Hold equipment first");
        ItemStack item = held.clone();
        for (String feature : selected.equals("all") ? all : List.of(selected)) {
            if (feature.equals("slots")) {
                plugin.equipment().strip(item, "capacity");
                ItemData.remove(item, "increaser-uses");
                ItemData.remove(item, "orb-uses");
            } else {
                // Avoid changing names/flags on equipment that never had Transmog applied.
                if (feature.equals("transmog") && !ItemData.flag(item, "transmog")) continue;
                plugin.equipment().strip(item, feature);
                if (feature.endsWith("trak")) ItemData.remove(item, feature + "-count");
            }
        }
        player.getInventory().setItemInMainHand(item);
        Text.send(plugin, sender, "result", "message", "Removed the selected addon enhancement. Actual enchantments were retained.");
    }
    private ItemType type(String id) { return ItemType.parse(id).orElseThrow(() -> new IllegalArgumentException("Unknown item " + id)); }
    private static Player player(CommandSender sender) {
        if (sender instanceof Player player) return player;
        throw new IllegalArgumentException("This command requires a player");
    }
    private static Player online(String name) {
        Player player = Bukkit.getPlayerExact(name);
        if (player == null) throw new IllegalArgumentException("Player is not online: " + name);
        return player;
    }
    private static void require(String[] args, int length, String usage) { if (args.length < length) throw new IllegalArgumentException(usage); }
    private void help(CommandSender sender) {
        sender.sendMessage(Text.color("&aCoreEcoEnchantAddon &7— /ceea"));
        for (String line : List.of("list | info <item> | shop", "rename <new name> | cancel")) sender.sendMessage(Text.color("&f/ceea " + line));
        if (sender.hasPermission("coreeco.admin")) for (String line : List.of(
                "giveitem <player> <item> <amount> [arguments]",
                "enable <item> | disable <item> | reload", "purge <player|all> <item|books|all>", "strip <enhancement|all> | inspect")) sender.sendMessage(Text.color("&e/ceea " + line));
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> candidates = new ArrayList<>();
        if (args.length == 1) {
            candidates.addAll(List.of("help", "list", "info", "shop", "enchanter", "rename", "cancel"));
            if (sender.hasPermission("coreeco.admin")) candidates.addAll(List.of("giveitem", "reload", "enable", "disable", "purge", "strip", "inspect"));
        } else if (args.length == 2 && Set.of("giveitem", "purge").contains(args[0])) {
            Bukkit.getOnlinePlayers().forEach(player -> candidates.add(player.getName()));
            if (args[0].equals("purge")) candidates.add("all");
        } else if ((args.length == 2 && Set.of("info", "enable", "disable").contains(args[0]))
                || (args.length == 3 && Set.of("giveitem", "purge").contains(args[0]))) {
            candidates.addAll(Arrays.stream(ItemType.values()).map(ItemType::id).toList());
            if (args[0].equals("purge")) candidates.addAll(List.of("all", "books"));
        } else if (args.length == 5 && args[0].equals("giveitem")) {
            if (Set.of("slotincreaser", "magic", "secret", "randomizer").contains(args[2])) candidates.addAll(plugin.settings().groupIds());
            if (args[2].equals("orb")) candidates.addAll(List.of("ARMOR", "WEAPON", "TOOL", "ALL"));
            if (args[2].equals("blackscroll")) candidates.addAll(List.of("0", "50", "75", "100"));
        } else if (args.length == 2 && args[0].equals("strip")) candidates.addAll(List.of("white", "holy", "transmog", "blocktrak", "stattrak", "mobtrak", "slots", "all"));
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        return candidates.stream().filter(value -> value.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
    }
}
