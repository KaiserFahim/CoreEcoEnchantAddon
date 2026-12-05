package io.github.coreeco.addon;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.util.*;

public final class InventoryOps {
    private InventoryOps() { }
    public static boolean canFit(Player player, Collection<ItemStack> items) {
        ItemStack[] slots = Arrays.stream(player.getInventory().getStorageContents()).map(i -> i == null ? null : i.clone()).toArray(ItemStack[]::new);
        for (ItemStack input : items) {
            int remaining = input.getAmount();
            for (ItemStack slot : slots) {
                if (slot == null || !slot.isSimilar(input)) continue;
                int added = Math.min(remaining, Math.max(0, Math.min(slot.getMaxStackSize(), player.getInventory().getMaxStackSize()) - slot.getAmount()));
                slot.setAmount(slot.getAmount() + added);
                remaining -= added;
            }
            for (int i = 0; i < slots.length && remaining > 0; i++) {
                if (slots[i] != null && !slots[i].getType().isAir()) continue;
                slots[i] = input.clone();
                int added = Math.min(remaining, Math.min(input.getMaxStackSize(), player.getInventory().getMaxStackSize()));
                slots[i].setAmount(added);
                remaining -= added;
            }
            if (remaining > 0) return false;
        }
        return true;
    }
    public static boolean give(Player player, Collection<ItemStack> items) {
        if (!canFit(player, items)) return false;
        var before = player.getInventory().getStorageContents();
        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(items.stream().map(ItemStack::clone).toArray(ItemStack[]::new));
        if (leftovers.isEmpty()) return true;
        player.getInventory().setStorageContents(before);
        return false;
    }
}
