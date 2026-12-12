package com.dark.proceduralspider.item;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * Custom InventoryHolder for the /spider items control toolkit GUI.
 * Identified strictly via Inventory#getHolder(false) to prevent spoofing/duplication.
 */
public final class SpiderToolsMenuHolder implements InventoryHolder {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final Inventory inventory;

    public SpiderToolsMenuHolder(SpiderControlItem controlItems) {
        this.inventory = Bukkit.createInventory(this, 27, MM.deserialize("<gradient:#00f5a0:#00d9f5><bold>✦ Herramientas SpiderIK</bold></gradient>"));
        int[] slots = {10, 11, 12, 13, 14, 15, 16, 21, 23};
        SpiderControlItem.ToolType[] types = SpiderControlItem.ToolType.values();
        for (int i = 0; i < types.length && i < slots.length; i++) {
            this.inventory.setItem(slots[i], controlItems.createTool(types[i]));
        }
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public ItemStack toolAtSlot(int rawSlot) {
        if (rawSlot < 0 || rawSlot >= inventory.getSize()) return null;
        ItemStack stack = inventory.getItem(rawSlot);
        return (stack == null || stack.getType().isAir()) ? null : stack.clone();
    }
}
