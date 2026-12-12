package com.dark.proceduralspider.math;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Predicate;

/**
 * Maps Minecraft block materials to perceptual OKLab colors (and brightness-scaled full-block matches)
 * using block_colors.json for real-time optical camouflage.
 */
public final class BlockColorPalette {
    public record BlockColorMatch(Material material, int brightness) {
        public BlockData createBlockData() {
            return material.createBlockData();
        }
    }

    private record Entry(Material material, int brightness, Color rgb, OklabColor oklab) {
    }

    private final Map<Material, Color> blockToColor;
    private final List<Entry> allEntries;
    private final List<Entry> brightEntries;

    private BlockColorPalette(Map<Material, Color> blockToColor, List<Entry> allEntries) {
        this.blockToColor = Collections.unmodifiableMap(blockToColor);
        this.allEntries = Collections.unmodifiableList(allEntries);
        List<Entry> b15 = new ArrayList<>();
        for (Entry e : allEntries) {
            if (e.brightness == 15) b15.add(e);
        }
        this.brightEntries = Collections.unmodifiableList(b15);
    }

    public static BlockColorPalette loadDefault() {
        InputStream stream = BlockColorPalette.class.getClassLoader().getResourceAsStream("block_colors.json");
        if (stream == null) {
            return new BlockColorPalette(Map.of(), List.of());
        }
        return loadFromStream(stream);
    }

    public static BlockColorPalette loadFromStream(InputStream stream) {
        return loadFromStream(stream, Material::isOccluding);
    }

    public static BlockColorPalette loadFromStream(InputStream stream, Predicate<Material> occludingFilter) {
        Type mapType = new TypeToken<Map<String, List<Integer>>>() {}.getType();
        Map<String, List<Integer>> json;
        try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            json = new Gson().fromJson(reader, mapType);
        } catch (Exception ex) {
            return new BlockColorPalette(Map.of(), List.of());
        }

        Map<Material, Color> base = new EnumMap<>(Material.class);
        if (json != null) {
            for (Map.Entry<String, List<Integer>> e : json.entrySet()) {
                List<Integer> rgb = e.getValue();
                if (rgb == null || rgb.size() < 3) continue;
                Material mat = Material.matchMaterial("minecraft:" + e.getKey());
                if (mat != null) {
                    base.put(mat, Color.fromRGB(rgb.get(0), rgb.get(1), rgb.get(2)));
                }
            }
        }

        // Biome/special block overrides matching the reference plugin
        Color moss = base.get(Material.MOSS_BLOCK);
        if (moss != null) {
            base.put(Material.GRASS_BLOCK, moss);
            base.put(Material.OAK_LEAVES, OklabColor.withBrightness(moss, 10));
            base.put(Material.BIRCH_LEAVES, OklabColor.withBrightness(moss, 8));
            base.put(Material.SPRUCE_LEAVES, OklabColor.withBrightness(moss, 6));
        }
        copyIfPresent(base, Material.WARPED_PLANKS, Material.WARPED_TRAPDOOR);
        copyIfPresent(base, Material.SPRUCE_PLANKS, Material.BARREL);
        copyIfPresent(base, Material.CRYING_OBSIDIAN, Material.RESPAWN_ANCHOR);

        for (Map.Entry<Material, Color> e : new ArrayList<>(base.entrySet())) {
            Material wood = woodVariantOf(e.getKey());
            if (wood != null) {
                base.put(wood, e.getValue());
            }
        }

        // Build occluding match table across brightness 15..0
        Map<Color, Entry> unique = new LinkedHashMap<>();
        for (int brightness = 15; brightness >= 0; brightness--) {
            for (Map.Entry<Material, Color> e : base.entrySet()) {
                Material mat = e.getKey();
                if (!occludingFilter.test(mat)) continue;
                Material wood = woodVariantOf(mat);
                if (wood != null && base.containsKey(wood)) continue;
                if (mat == Material.SPAWNER || mat == Material.TRIAL_SPAWNER) continue;
                String id = mat.getKey().toString();
                if (id.endsWith("shulker_box")) continue;

                Color shaded = OklabColor.withBrightness(e.getValue(), brightness);
                unique.putIfAbsent(shaded, new Entry(mat, brightness, shaded, OklabColor.fromRgb(shaded)));
            }
        }

        // Infer partial blocks (slabs, stairs, walls, trapdoors, waxed) for source color lookup
        Map<Material, Color> lookup = new EnumMap<>(base);
        for (Map.Entry<Material, Color> e : base.entrySet()) {
            String id = e.getKey().getKey().toString();
            List<String> stems = List.of(
                    id,
                    replaceEnd(id, "_planks", ""),
                    replaceEnd(id, "_wood", ""),
                    replaceEnd(id, "s", "")
            );
            for (String stem : stems) {
                for (String suffix : List.of("_slab", "_stairs", "_wall", "_trapdoor")) {
                    Material variant = Material.matchMaterial(stem + suffix);
                    if (variant != null) lookup.putIfAbsent(variant, e.getValue());
                }
                Material waxed = Material.matchMaterial("waxed_" + stem);
                if (waxed != null) lookup.putIfAbsent(waxed, e.getValue());
            }
        }
        copyIfPresent(lookup, Material.OAK_LOG, Material.CAMPFIRE);

        return new BlockColorPalette(lookup, new ArrayList<>(unique.values()));
    }

    public int entryCount() {
        return allEntries.size();
    }

    public Color getBlockColor(Material material, int brightness) {
        Color base = blockToColor.get(material);
        return base == null ? null : OklabColor.withBrightness(base, brightness);
    }

    public BlockColorMatch findBestMatch(OklabColor target, boolean allowCustomBrightness) {
        List<Entry> list = allowCustomBrightness ? allEntries : brightEntries;
        if (list.isEmpty()) {
            return new BlockColorMatch(Material.STONE, 15);
        }
        Entry best = list.get(0);
        float bestDist = best.oklab.distanceTo(target);
        for (int i = 1; i < list.size(); i++) {
            Entry cur = list.get(i);
            float d = cur.oklab.distanceTo(target);
            if (d < bestDist) {
                bestDist = d;
                best = cur;
            }
        }
        return new BlockColorMatch(best.material, best.brightness);
    }

    private static void copyIfPresent(Map<Material, Color> map, Material from, Material to) {
        Color c = map.get(from);
        if (c != null) map.put(to, c);
    }

    private static Material woodVariantOf(Material material) {
        String id = material.getKey().toString();
        if (id.endsWith("_log")) {
            return Material.matchMaterial(replaceEnd(id, "_log", "_wood"));
        }
        if (id.endsWith("_stem")) {
            return Material.matchMaterial(replaceEnd(id, "_stem", "_hyphae"));
        }
        return null;
    }

    private static String replaceEnd(String text, String suffix, String replacement) {
        return text.endsWith(suffix) ? text.substring(0, text.length() - suffix.length()) + replacement : text;
    }
}
