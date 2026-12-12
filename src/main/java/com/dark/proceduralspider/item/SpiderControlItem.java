package com.dark.proceduralspider.item;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemLore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * PDC-authenticated control tools matching the procedural spider showcase:
 * Spider Spawner, Laser Pointer, Come Here, Switch Gait, Toggle Grip, Toggle Cloak,
 * Toggle Leg (Shears), Toggle Debug Graphics, and Switch Renderer.
 */
public final class SpiderControlItem {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    public enum ToolType {
        SPIDER("spider", Material.NETHERITE_INGOT, "<gradient:#00f5a0:#00d9f5><bold>Araña Procedural</bold></gradient>",
                List.of("<gray>Clic derecho sobre un bloque para invocarla.", "<gray>Vuelve a hacer clic para guardarla.")),
        LASER_POINTER("laser_pointer", Material.ARROW, "<red><bold>Puntero Láser</bold></red>",
                List.of("<gray>Mantenlo en la mano y apunta a cualquier superficie.", "<gray>Las arañas caminarán o treparán hacia el punto rojo.")),
        COME_HERE("come_here", Material.CARROT_ON_A_STICK, "<gold><bold>Ven Aquí</bold></gold>",
                List.of("<gray>Mantenlo en la mano para que las arañas te sigan.")),
        SWITCH_GAIT("switch_gait", Material.BREEZE_ROD, "<aqua><bold>Cambiar Paso (Caminar / Galopar)</bold></aqua>",
                List.of("<gray>Clic derecho para alternar entre paso normal y galope.")),
        TOGGLE_GRIP("toggle_grip", Material.SLIME_BALL, "<green><bold>Agarre en Paredes / Techos</bold></green>",
                List.of("<gray>Clic derecho para activar/desactivar adherencia en muros.")),
        TOGGLE_CLOAK("toggle_cloak", Material.GREEN_DYE, "<dark_aqua><bold>Camuflaje Óptico</bold></dark_aqua>",
                List.of("<gray>Clic derecho para camuflar la araña con el entorno (OKLab).")),
        TOGGLE_LEG("toggle_leg", Material.SHEARS, "<yellow><bold>Alternar Pata Individual</bold></yellow>",
                List.of("<gray>Apunta a la punta de una pata y haz clic derecho.", "<gray>¡Observa cómo cojea o pierde equilibrio!")),
        TOGGLE_DEBUG("toggle_debug", Material.BLAZE_ROD, "<light_purple><bold>Gráficos Debug IK</bold></light_purple>",
                List.of("<gray>Muestra zonas de paso, rayos de escaneo, CoM y polígono de soporte.")),
        SWITCH_RENDERER("switch_renderer", Material.LIGHT_BLUE_DYE, "<blue><bold>Cambiar Renderizador</bold></blue>",
                List.of("<gray>Alterna entre modelo 3D de bloques y esqueleto de partículas."));

        private final String id;
        private final Material material;
        private final String displayNameMm;
        private final List<String> loreMm;

        ToolType(String id, Material material, String displayNameMm, List<String> loreMm) {
            this.id = id;
            this.material = material;
            this.displayNameMm = displayNameMm;
            this.loreMm = loreMm;
        }

        public String id() { return id; }
        public Material material() { return material; }

        public static ToolType byId(String id) {
            if (id == null) return null;
            for (ToolType t : values()) {
                if (t.id.equals(id)) return t;
            }
            return null;
        }
    }

    private final NamespacedKey toolKey;
    private final NamespacedKey boundUuidKey;
    private final NamespacedKey boundPresetKey;
    private final NamespacedKey boundScaleKey;

    public SpiderControlItem(Plugin plugin) {
        this.toolKey = new NamespacedKey(plugin, "tool_type");
        this.boundUuidKey = new NamespacedKey(plugin, "bound_spider_uuid");
        this.boundPresetKey = new NamespacedKey(plugin, "bound_preset");
        this.boundScaleKey = new NamespacedKey(plugin, "bound_scale");
    }

    public ItemStack createTool(ToolType type) {
        ItemStack stack = ItemStack.of(type.material());
        stack.setData(DataComponentTypes.ITEM_NAME, MM.deserialize(type.displayNameMm));
        List<Component> lore = new ArrayList<>(type.loreMm.size());
        for (String line : type.loreMm) {
            lore.add(MM.deserialize(line));
        }
        stack.setData(DataComponentTypes.LORE, ItemLore.lore(lore));
        stack.editPersistentDataContainer(pdc -> pdc.set(toolKey, PersistentDataType.STRING, type.id()));
        return stack;
    }

    public ToolType identify(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return null;
        String id = stack.getPersistentDataContainer().get(toolKey, PersistentDataType.STRING);
        return ToolType.byId(id);
    }

    public boolean isTool(ItemStack stack, ToolType expected) {
        return identify(stack) == expected;
    }

    public UUID readBoundSpiderUuid(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return null;
        String raw = stack.getPersistentDataContainer().get(boundUuidKey, PersistentDataType.STRING);
        if (raw == null || raw.isBlank()) return null;
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public void writeBoundSpiderUuid(ItemStack stack, UUID uuid) {
        if (stack == null || stack.getType().isAir()) return;
        stack.editPersistentDataContainer(pdc -> {
            if (uuid == null) pdc.remove(boundUuidKey);
            else pdc.set(boundUuidKey, PersistentDataType.STRING, uuid.toString());
        });
    }

    public String readBoundPreset(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return null;
        return stack.getPersistentDataContainer().get(boundPresetKey, PersistentDataType.STRING);
    }

    public Double readBoundScale(ItemStack stack) {
        if (stack == null || stack.getType().isAir()) return null;
        return stack.getPersistentDataContainer().get(boundScaleKey, PersistentDataType.DOUBLE);
    }

    public void writeBoundSnapshot(ItemStack stack, String preset, double scale) {
        if (stack == null || stack.getType().isAir()) return;
        stack.editPersistentDataContainer(pdc -> {
            if (preset != null) pdc.set(boundPresetKey, PersistentDataType.STRING, preset);
            pdc.set(boundScaleKey, PersistentDataType.DOUBLE, scale);
        });
    }
}
