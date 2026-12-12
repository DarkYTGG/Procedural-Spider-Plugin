package com.dark.proceduralspider.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.joml.Matrix4f;

import java.util.*;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Type-safe parser for BlockDisplay summon-command models (zero unchecked casts).
 * Parses row-major 4x4 transformation arrays into column-major JOML Matrix4f, block states,
 * optional brightness compounds, and semantic piece tags.
 */
public final class ModelCommandParser {
    private static final String PREFIX = "/summon block_display ~-0.5 ~ ~-0.5 ";
    private static final Pattern FLOAT_SUFFIX = Pattern.compile("(-?\\d*\\.?\\d+)f");

    public record RawPiece(
            String blockString,
            Matrix4f transform,
            Display.Brightness brightness,
            Set<String> tags
    ) {
    }

    private ModelCommandParser() {
    }

    public static List<RawPiece> parseRaw(String command) {
        if (command == null || !command.startsWith(PREFIX)) {
            throw new IllegalArgumentException("Model command must start with " + PREFIX);
        }
        String json = FLOAT_SUFFIX.matcher(command.substring(PREFIX.length())).replaceAll("$1");
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonArray passengers = root.getAsJsonArray("Passengers");
        if (passengers == null) {
            return List.of();
        }

        List<RawPiece> result = new ArrayList<>(passengers.size());
        for (JsonElement elem : passengers) {
            JsonObject p = elem.getAsJsonObject();
            JsonObject state = p.getAsJsonObject("block_state");
            if (state == null || !state.has("Name")) {
                throw new IllegalArgumentException("Missing block_state.Name");
            }
            String blockName = state.get("Name").getAsString();
            StringBuilder blockStr = new StringBuilder(blockName);
            if (state.has("Properties") && state.get("Properties").isJsonObject()) {
                JsonObject props = state.getAsJsonObject("Properties");
                if (!props.isEmpty()) {
                    blockStr.append('[');
                    boolean first = true;
                    for (Map.Entry<String, JsonElement> entry : props.entrySet()) {
                        if (!first) blockStr.append(',');
                        first = false;
                        blockStr.append(entry.getKey()).append('=').append(entry.getValue().getAsString());
                    }
                    blockStr.append(']');
                }
            }

            JsonArray arr = p.getAsJsonArray("transformation");
            if (arr == null || arr.size() != 16) {
                throw new IllegalArgumentException("Invalid transformation array");
            }
            float[] m = new float[16];
            for (int i = 0; i < 16; i++) {
                m[i] = arr.get(i).getAsFloat();
            }
            // Input array is row-major (m[0..3] = row 0); JOML constructor takes column-major arguments
            Matrix4f matrix = new Matrix4f(
                    m[0], m[4], m[8], m[12],
                    m[1], m[5], m[9], m[13],
                    m[2], m[6], m[10], m[14],
                    m[3], m[7], m[11], m[15]
            );

            Display.Brightness brightness = null;
            if (p.has("brightness") && p.get("brightness").isJsonObject()) {
                JsonObject br = p.getAsJsonObject("brightness");
                int blockLight = br.has("block") ? br.get("block").getAsInt() : 0;
                int skyLight = br.has("sky") ? br.get("sky").getAsInt() : 15;
                brightness = new Display.Brightness(blockLight, skyLight);
            }

            Set<String> tags = new HashSet<>();
            if (p.has("Tags") && p.get("Tags").isJsonArray()) {
                for (JsonElement tagEl : p.getAsJsonArray("Tags")) {
                    tags.add(tagEl.getAsString());
                }
            }

            result.add(new RawPiece(blockStr.toString(), matrix, brightness, tags));
        }
        return result;
    }

    public static DisplayModel parse(String command) {
        return parse(command, Bukkit::createBlockData);
    }

    public static DisplayModel parse(String command, Function<String, BlockData> blockFactory) {
        List<RawPiece> raw = parseRaw(command);
        List<DisplayModel.Piece> pieces = new ArrayList<>(raw.size());
        for (RawPiece rp : raw) {
            pieces.add(new DisplayModel.Piece(blockFactory.apply(rp.blockString()), rp.transform(), rp.brightness(), rp.tags()));
        }
        return new DisplayModel(pieces);
    }
}
