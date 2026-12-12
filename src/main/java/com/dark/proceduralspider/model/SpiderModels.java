package com.dark.proceduralspider.model;

import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Exact high-detail BlockDisplay 3D torso and articulated leg models from the procedural spider series:
 * Torso variants: FLAT, BOXY, STEALTH.
 * Articulated leg segments: BASE, FEMUR, TIBIA, TIP (with cloak-capable armor plates).
 */
public final class SpiderModels {
    public static final String FLAT_TORSO_CMD = """
            /summon block_display ~-0.5 ~ ~-0.5 {Passengers:[{id:"minecraft:block_display",block_state:{Name:"minecraft:polished_deepslate_slab",Properties:{type:"bottom"}},transformation:[0f,0f,0.75f,-0.375f,0f,0.9375f,0f,-0.2906f,-0.9375f,0f,0f,0.375f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:netherite_block",Properties:{}},transformation:[0f,0f,0.625f,-0.3125f,0f,0.4375f,0f,-0.2281f,-1.8125f,0f,0f,0.75f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:anvil",Properties:{facing:"east"}},transformation:[0.861f,0f,0f,-0.4306f,0f,0.6875f,0f,-0.5275f,0f,0f,0.6875f,-0.6875f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:anvil",Properties:{facing:"east"}},transformation:[0.861f,0f,0f,-0.4306f,0f,0.6875f,0f,-0.5275f,0f,0f,0.6875f,-0.1875f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.1171f,0f,0f,0.1756f,0f,0.0301f,0.0288f,0.3546f,0f,-0.0016f,0.5492f,-0.871f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:gray_concrete",Properties:{}},transformation:[0.1171f,0f,0f,-0.1171f,0f,0.0099f,0.0052f,0.3755f,0f,-0.0005f,0.0999f,-0.4715f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:gray_concrete",Properties:{}},transformation:[0.0585f,0f,0f,-0.0585f,0f,0.0099f,0.0026f,0.3703f,0f,-0.0005f,0.0499f,-0.5714f,0f,0f,0f,1f],Tags:["blinking_lights"]},{id:"minecraft:block_display",block_state:{Name:"minecraft:gray_concrete",Properties:{}},transformation:[0.0585f,0f,0f,-0.0585f,0f,0.0099f,0.0026f,0.3675f,0f,-0.0005f,0.0499f,-0.6714f,0f,0f,0f,1f],Tags:["blinking_lights"]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_shulker_box",Properties:{}},transformation:[0.3513f,0f,0f,-0.1756f,0f,0.0076f,0.0288f,0.3546f,0f,-0.0004f,0.5492f,-0.871f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.3513f,0f,0f,-0.3513f,0f,0.4574f,0.034f,-0.1394f,0f,-0.024f,0.6491f,-1.546f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.1171f,0f,0f,-0.2927f,0f,0.0301f,0.0288f,0.3394f,0f,-0.0016f,0.5492f,-0.8702f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.3513f,0f,0f,-0.3513f,0f,0.4574f,0.034f,-0.1054f,0f,-0.024f,0.6491f,-0.8969f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.3513f,0f,0f,0f,0f,0.4574f,0.034f,-0.1394f,0f,-0.024f,0.6491f,-1.546f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.3513f,0f,0f,0f,0f,0.4574f,0.034f,-0.1054f,0f,-0.024f,0.6491f,-0.8969f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[-0.221f,0f,0.221f,-0.4375f,0f,0.3125f,0f,-0.0406f,-0.5169f,0f,-0.5169f,-0.25f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0f,0f,0.625f,-0.3125f,0.0702f,0.1703f,0f,0.0995f,-0.5863f,0.0522f,0f,1.2713f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.317f,-0.1882f,0f,0.3113f,0f,0f,0.4375f,-0.1658f,-0.8823f,-0.0676f,0f,1.2813f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0f,0f,0.25f,-0.475f,0.205f,0.2542f,0f,-0.1658f,-0.3282f,0.4065f,0f,0.3619f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0f,0f,0.5f,-0.5012f,0.3019f,0f,0f,0.0381f,0f,0.698f,0f,0.0369f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[-0.3206f,0f,0.1879f,-0.3137f,0f,0.4375f,0f,-0.1658f,-0.881f,0f,-0.0684f,1.2813f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0f,0f,0.245f,0.25f,0.205f,0.2542f,0f,-0.1658f,-0.3282f,0.4065f,0f,0.3619f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0f,0f,0.5f,0f,0.3019f,0f,0f,0.0381f,0f,0.698f,0f,0.0369f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[-0.221f,0f,0.221f,0.4375f,0f,0.3125f,0f,-0.0406f,-0.5169f,0f,-0.5169f,-0.25f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.5f,0f,0f,-0.5f,0f,0.4219f,0f,-0.1037f,0f,0f,0.625f,-1.4375f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_shulker_box",Properties:{}},transformation:[0f,0f,0.875f,-0.4425f,0f,0.403f,0f,-0.1031f,-0.5f,0f,0f,0.3125f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:netherite_block",Properties:{}},transformation:[0f,0f,0.375f,-0.1925f,0f,0.3125f,0f,-0.1656f,-0.4375f,0f,0f,1.0556f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:netherite_block",Properties:{}},transformation:[-0.1615f,0f,0f,0.0806f,0f,0f,0.1615f,-0.0762f,0f,0.1615f,0f,0.9187f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_shulker_box",Properties:{}},transformation:[0f,0f,0.04f,-0.13f,0.04f,0f,0f,-0.1388f,0f,0.125f,0f,0.9406f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_shulker_box",Properties:{}},transformation:[0f,0f,0.04f,-0.0675f,0.04f,0f,0f,-0.1388f,0f,0.125f,0f,0.9406f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_shulker_box",Properties:{}},transformation:[0f,0f,0.125f,-0.005f,0.04f,0f,0f,-0.1388f,0f,0.125f,0f,0.9406f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:cyan_shulker_box",Properties:{}},transformation:[0f,0f,0.123f,-0.0619f,0.122f,0f,0f,-0.0569f,0f,0.125f,0f,0.9844f,0f,0f,0f,1f],brightness:{sky:15,block:15},Tags:["eye"]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.5f,0f,0f,-0.5f,0f,0.4219f,0f,-0.1037f,0f,0f,0.625f,-0.8125f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.5f,0f,0f,0f,0f,0.4219f,0f,-0.1037f,0f,0f,0.625f,-1.4375f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.5f,0f,0f,0f,0f,0.4219f,0f,-0.1037f,0f,0f,0.625f,-0.8125f,0f,0f,0f,1f]}]}""".trim();

    public static final String BOXY_TORSO_CMD = """
            /summon block_display ~-0.5 ~ ~-0.5 {Passengers:[{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.1f,0f,0f,0.15f,0f,0.0427f,0.0288f,0.4922f,0f,-0.0022f,0.5492f,-0.8771f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:gray_concrete",Properties:{}},transformation:[0.1f,0f,0f,-0.1f,0f,0.014f,0.0052f,0.5131f,0f,-0.0007f,0.0999f,-0.4777f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:gray_concrete",Properties:{}},transformation:[0.05f,0f,0f,-0.05f,0f,0.014f,0.0026f,0.5079f,0f,-0.0007f,0.0499f,-0.5775f,0f,0f,0f,1f],Tags:["blinking_lights"]},{id:"minecraft:block_display",block_state:{Name:"minecraft:gray_concrete",Properties:{}},transformation:[0.05f,0f,0f,-0.05f,0f,0.014f,0.0026f,0.5062f,0f,-0.0007f,0.0499f,-0.6776f,0f,0f,0f,1f],Tags:["blinking_lights"]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_shulker_box",Properties:{}},transformation:[0.3f,0f,0f,-0.15f,0f,0.0108f,0.0288f,0.4922f,0f,-0.0006f,0.5492f,-0.8771f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.1f,0f,0f,-0.25f,0f,0.0427f,0.0288f,0.4707f,0f,-0.0022f,0.5492f,-0.876f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.3f,0f,0f,-0.3f,0f,0.6491f,0.034f,-0.1936f,0f,-0.034f,0.6491f,-1.5421f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.3f,0f,0f,-0.3f,0f,0.6491f,0.0366f,-0.1595f,0f,-0.034f,0.699f,-0.893f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.3f,0f,0f,0f,0f,0.6491f,0.034f,-0.1936f,0f,-0.034f,0.6491f,-1.5421f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.3f,0f,0f,0f,0f,0.6491f,0.0366f,-0.1595f,0f,-0.034f,0.699f,-0.893f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0f,0f,0.625f,-0.3125f,0.1124f,0.2578f,0f,0.1663f,-0.5863f,0.0494f,0f,1.2794f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.0817f,-0.1868f,0f,0.375f,0f,0f,0.7f,-0.2863f,-0.9339f,-0.0163f,0f,1.2844f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0f,0f,0.25f,-0.435f,0.328f,0.3625f,0f,-0.2863f,-0.3282f,0.3623f,0f,0.365f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0f,0f,0.4375f,-0.4375f,0.483f,0f,0f,0.04f,0f,0.698f,0f,0.04f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[-0.0817f,0f,0.1868f,-0.375f,0f,0.7f,0f,-0.2863f,-0.9339f,0f,-0.0163f,1.2844f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0f,0f,0.245f,0.185f,0.328f,0.3625f,0f,-0.2863f,-0.3282f,0.3623f,0f,0.365f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0f,0f,0.4375f,0f,0.483f,0f,0f,0.04f,0f,0.698f,0f,0.04f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:netherite_block",Properties:{}},transformation:[0f,0f,0.375f,-0.1925f,0f,0.375f,0f,-0.1875f,-0.4375f,0f,0f,1.0588f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:netherite_block",Properties:{}},transformation:[-0.1615f,0f,0f,0.0806f,0f,0f,0.1615f,-0.0819f,0f,0.1615f,0f,0.9219f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_shulker_box",Properties:{}},transformation:[0f,0f,0.04f,-0.13f,0.04f,0f,0f,-0.1412f,0f,0.125f,0f,0.9437f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_shulker_box",Properties:{}},transformation:[0f,0f,0.04f,-0.0675f,0.04f,0f,0f,-0.1412f,0f,0.125f,0f,0.9437f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_shulker_box",Properties:{}},transformation:[0f,0f,0.125f,-0.005f,0.04f,0f,0f,-0.1412f,0f,0.125f,0f,0.9437f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:polished_deepslate_slab",Properties:{type:"bottom"}},transformation:[0f,0f,0.75f,-0.3675f,0f,0.9375f,0f,-0.3125f,-0.9375f,0f,0f,0.3781f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:netherite_block",Properties:{}},transformation:[0f,0f,0.625f,-0.3125f,0f,0.5f,0f,-0.25f,-1.8125f,0f,0f,0.7531f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.4375f,0f,0f,-0.4375f,0f,0.5469f,0f,-0.1256f,0f,0f,0.625f,-1.4344f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_shulker_box",Properties:{}},transformation:[0f,0f,0.761f,-0.3806f,0f,0.403f,0f,-0.0138f,-0.5f,0f,0f,0.3156f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:anvil",Properties:{facing:"east"}},transformation:[0.736f,0f,0f,-0.375f,0f,-0.6875f,0f,0.0625f,0f,0f,-0.6875f,0.5031f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:anvil",Properties:{facing:"east"}},transformation:[0.736f,0f,0f,-0.375f,0f,-0.6875f,0f,0.0625f,0f,0f,-0.6875f,0.0031f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:cyan_shulker_box",Properties:{}},transformation:[0f,0f,0.123f,-0.0619f,0.122f,0f,0f,-0.0625f,0f,0.125f,0f,0.9875f,0f,0f,0f,1f],brightness:{sky:15,block:15},Tags:["eye"]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.4375f,0f,0f,-0.4375f,0f,0.5469f,0f,-0.1256f,0f,0f,0.6875f,-0.8125f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.4375f,0f,0f,0f,0f,0.5469f,0f,-0.1256f,0f,0f,0.625f,-1.4344f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0.4375f,0f,0f,0f,0f,0.5469f,0f,-0.1256f,0f,0f,0.6875f,-0.8125f,0f,0f,0f,1f]}]}""".trim();

    public static final String STEALTH_TORSO_CMD = """
            /summon block_display ~-0.5 ~ ~-0.5 {Passengers:[{id:"minecraft:block_display",block_state:{Name:"minecraft:netherite_block",Properties:{}},transformation:[0f,-0.221f,0.221f,-0.0106f,0f,0.221f,0.221f,-0.2125f,-0.8125f,0f,0f,1.2056f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:gray_shulker_box",Properties:{}},transformation:[0f,0f,0.125f,-0.0731f,0.125f,0f,0f,-0.0581f,0f,0.125f,0f,1.0875f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:cyan_shulker_box",Properties:{}},transformation:[-0.0424f,0f,0.0424f,-0.0106f,0.0424f,0f,0.0424f,-0.04f,0f,0.125f,0f,1.0906f,0f,0f,0f,1f],Tags:["eye"]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[0f,0f,0.375f,-0.1981f,0.1683f,0.1799f,0f,0.275f,-0.5728f,0.0528f,0f,1.5025f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[0.2588f,-0.1811f,0f,0.3019f,0f,0f,0.4885f,-0.2519f,-0.9659f,-0.0485f,0f,1.5488f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[-0.0915f,0.1258f,0.2415f,-0.5106f,0.3535f,0.4862f,0f,-0.2519f,-0.3416f,0.4695f,-0.0647f,0.6369f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[-0.2542f,0f,0.1811f,-0.3231f,0f,0.4885f,0f,-0.2519f,-0.9485f,0f,-0.0485f,1.5562f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[0.0915f,-0.1258f,0.2415f,0.2394f,0.3535f,0.4862f,0f,-0.2519f,-0.3416f,0.4695f,0.0647f,0.6369f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[0f,0f,0.5f,-0.2606f,0.2788f,-0.0268f,0f,0.3731f,0.0107f,0.6975f,0f,0.3119f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[-0.2415f,0.2731f,0.1279f,-0.3856f,0.1411f,0.274f,-0.1308f,0.1856f,-1.1998f,-0.0227f,-0.0411f,1.5562f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[0.2496f,-0.1277f,-0.2731f,0.3644f,0.1479f,-0.1307f,0.274f,0.1856f,-1.2159f,-0.0421f,-0.0227f,1.5563f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[0f,0f,0.375f,-0.3856f,0f,0.8125f,0f,-0.1369f,-0.75f,0f,0f,0f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[0f,0f,0.125f,-0.3231f,0f,0.06f,0f,0.675f,-0.5625f,0f,0f,-0.1875f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[0f,0f,0.125f,0.1769f,0f,0.06f,0f,0.675f,-0.5625f,0f,0f,-0.1875f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_shulker_box",Properties:{}},transformation:[0f,0f,0.125f,-0.1356f,0f,0.0175f,0f,0.675f,-0.125f,0f,0f,-0.3094f,0f,0f,0f,1f],Tags:["cloak"]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_shulker_box",Properties:{}},transformation:[0f,0f,0.0625f,-0.0731f,0f,0.0175f,0f,0.675f,-0.0625f,0f,0f,-0.5594f,0f,0f,0f,1f],Tags:["cloak"]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_shulker_box",Properties:{}},transformation:[0f,0f,0.0625f,-0.0731f,0f,0.0175f,0f,0.675f,-0.0625f,0f,0f,-0.6875f,0f,0f,0f,1f],Tags:["cloak"]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[0f,0f,0.375f,-0.0106f,0f,0.8125f,0f,-0.1369f,-0.75f,0f,0f,0f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[0f,0f,0.375f,-0.3856f,0f,0.8125f,0f,-0.1369f,-0.75f,0f,0f,-0.75f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[0f,0f,0.375f,-0.0106f,0f,0.8125f,0f,-0.1369f,-0.75f,0f,0f,-0.75f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[0f,0f,0.125f,-0.3231f,0f,0.06f,0f,0.675f,-0.5625f,0f,0f,-0.75f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[0f,0f,0.125f,0.1769f,0f,0.06f,0f,0.675f,-0.5625f,0f,0f,-0.75f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[0.4421f,0f,0.4418f,-0.125f,0f,0.5625f,0f,-0.125f,-0.5301f,0f,0.5305f,-0.5f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[0.4421f,0f,0.4418f,-0.75f,0f,0.5625f,0f,-0.125f,-0.5301f,0f,0.5305f,-0.5f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[0f,0f,0.5f,-0.5f,0f,0.7031f,0f,-0.1906f,-0.625f,0f,0f,0.125f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_shulker_box",Properties:{}},transformation:[0f,0f,0.75f,-0.3856f,0f,0.5495f,0f,-0.1894f,-0.6875f,0f,0f,0.5875f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_shulker_box",Properties:{}},transformation:[0f,0f,0.5f,-0.2606f,0f,0.5625f,0f,-0.1894f,-0.75f,0f,0f,1.15f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_shulker_box",Properties:{}},transformation:[0f,0f,0.5f,-0.2606f,0f,0.332f,0f,0.1231f,-0.6875f,0f,0f,0.5875f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:anvil",Properties:{facing:"east"}},transformation:[0.861f,0f,0f,-0.4306f,0f,0.6875f,0f,-0.4869f,0f,0f,0.6875f,-0.5938f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:anvil",Properties:{facing:"east"}},transformation:[0.861f,0f,0f,-0.4306f,0f,-0.6875f,0f,0.2006f,0f,0f,-0.6875f,0.5938f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[0f,0f,0.5f,-0.5f,0f,0.7031f,0f,-0.1906f,-0.75f,0f,0f,-0.5f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[0f,0f,0.5f,-0.0625f,0f,0.7031f,0f,-0.1906f,-0.625f,0f,0f,0.125f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:black_concrete",Properties:{}},transformation:[0f,0f,0.5f,-0.0625f,0f,0.7031f,0f,-0.1906f,-0.75f,0f,0f,-0.5f,0f,0f,0f,1f]}]}""".trim();

    public static final String LEG_BASE_CMD = """
            /summon block_display ~-0.5 ~ ~-0.5 {Passengers:[{id:"minecraft:block_display",block_state:{Name:"minecraft:anvil",Properties:{facing:"east"}},transformation:[0f,0f,0.25f,-0.125f,0.1f,0f,0f,-0.125f,0f,1f,0f,0f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:cauldron",Properties:{}},transformation:[-0.25f,0f,0f,0.125f,0f,0f,0.205f,-0.0625f,0f,1.1875f,0f,-0.1875f,0f,0f,0f,1f]}]}""".trim();

    public static final String LEG_FEMUR_CMD = """
            /summon block_display ~-0.5 ~ ~-0.5 {Passengers:[{id:"minecraft:block_display",block_state:{Name:"minecraft:anvil",Properties:{facing:"east"}},transformation:[0f,0f,0.125f,-0.125f,-0.1f,0f,0f,0f,0f,-1f,0f,1f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:cauldron",Properties:{}},transformation:[-0.205f,0f,0f,0.1025f,0f,0f,0.125f,0f,0f,1f,0f,0f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:anvil",Properties:{facing:"east"}},transformation:[0f,0f,0.125f,0f,-0.1f,0f,0f,0f,0f,-1f,0f,1f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:anvil",Properties:{facing:"east"}},transformation:[0f,0f,-0.25f,0.125f,0.1f,0f,0f,0.0125f,0f,-1f,0f,0.9981f,0f,0f,0f,1f]}]}""".trim();

    public static final String LEG_TIBIA_CMD = """
            /summon block_display ~-0.5 ~ ~-0.5 {Passengers:[{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0f,-0.248f,0f,0.124f,0.0739f,0f,-0.0739f,0.1494f,0.4722f,0f,0.4722f,-0.1541f,0f,0f,0f,1f],Tags:["cloak"]},{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0f,0f,0.25f,-0.125f,-0.0012f,0.1185f,0f,0.0325f,-0.9457f,-0.0827f,0f,0.875f,0f,0f,0f,1f],Tags:["cloak"]},{id:"minecraft:block_display",block_state:{Name:"minecraft:anvil",Properties:{facing:"east"}},transformation:[-0.1425f,0f,0f,0.0625f,0f,0f,0.16f,-0.0925f,0f,0.375f,0f,0.625f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:gray_shulker_box",Properties:{}},transformation:[-0.08f,0f,0f,0.04f,0f,0f,0.08f,-0.155f,0f,0.5f,0f,0.25f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:anvil",Properties:{facing:"east"}},transformation:[0.0566f,0f,-0.0566f,-0.0119f,-0.0566f,0f,-0.0566f,0.0756f,0f,0.5f,0f,0f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:anvil",Properties:{facing:"east"}},transformation:[0.1425f,0f,0f,-0.0712f,0f,0f,0.16f,-0.1325f,0f,-0.3125f,0f,0.3125f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:anvil",Properties:{facing:"east"}},transformation:[0.0566f,0f,0.0566f,-0.0688f,-0.0566f,0f,0.0566f,0.0187f,0f,-0.3125f,0f,0.8125f,0f,0f,0f,1f]}]}""".trim();

    public static final String LEG_TIP_CMD = """
            /summon block_display ~-0.5 ~ ~-0.5 {Passengers:[{id:"minecraft:block_display",block_state:{Name:"minecraft:smooth_quartz",Properties:{}},transformation:[0f,0f,0.1875f,-0.0938f,-0.0008f,0.1185f,0f,0.0193f,-0.619f,-0.0827f,0f,0.5627f,0f,0f,0f,1f],Tags:["cloak"]},{id:"minecraft:block_display",block_state:{Name:"minecraft:gray_shulker_box",Properties:{}},transformation:[0f,0f,0.0813f,-0.0406f,0.0813f,0f,0f,-0.0744f,0f,0.9375f,0f,0.0625f,0f,0f,0f,1f]},{id:"minecraft:block_display",block_state:{Name:"minecraft:netherite_block",Properties:{}},transformation:[0f,0f,0.1705f,-0.085f,0f,-0.125f,0f,0.0625f,0.5f,0f,0f,0f,0f,0f,0f,1f]}]}""".trim();

    private static volatile DisplayModel cachedFlatTorso;
    private static volatile DisplayModel cachedBoxyTorso;
    private static volatile DisplayModel cachedStealthTorso;
    private static volatile DisplayModel cachedSpiderTorso;
    private static volatile DisplayModel cachedCaveSpiderTorso;
    private static volatile DisplayModel cachedLegBase;
    private static volatile DisplayModel cachedLegFemur;
    private static volatile DisplayModel cachedLegTibia;
    private static volatile DisplayModel cachedLegTip;
    private static volatile DisplayModel cachedSpiderCoxa;
    private static volatile DisplayModel cachedSpiderFemur;
    private static volatile DisplayModel cachedSpiderTibia;
    private static volatile DisplayModel cachedSpiderTarsus;
    private static volatile DisplayModel cachedCaveCoxa;
    private static volatile DisplayModel cachedCaveFemur;
    private static volatile DisplayModel cachedCaveTibia;
    private static volatile DisplayModel cachedCaveTarsus;

    private SpiderModels() {
    }

    public static DisplayModel flatTorso() {
        if (cachedFlatTorso == null) {
            DisplayModel m = ModelCommandParser.parse(FLAT_TORSO_CMD).scale(0.8f);
            for (DisplayModel.Piece p : m.pieces()) {
                p.tags().add("torso");
                if (p.block().getMaterial() == Material.SMOOTH_QUARTZ) {
                    p.tags().add("cloak");
                    p.setBlock(Material.WHITE_CONCRETE.createBlockData());
                }
            }
            cachedFlatTorso = m;
        }
        return cachedFlatTorso.copy();
    }

    public static DisplayModel boxyTorso() {
        if (cachedBoxyTorso == null) {
            DisplayModel m = ModelCommandParser.parse(BOXY_TORSO_CMD).scale(0.75f);
            for (DisplayModel.Piece p : m.pieces()) {
                p.tags().add("torso");
                if (p.block().getMaterial() == Material.SMOOTH_QUARTZ) {
                    p.tags().add("cloak");
                    p.setBlock(Material.WHITE_CONCRETE.createBlockData());
                }
            }
            cachedBoxyTorso = m;
        }
        return cachedBoxyTorso.copy();
    }

    public static DisplayModel stealthTorso() {
        if (cachedStealthTorso == null) {
            DisplayModel m = ModelCommandParser.parse(STEALTH_TORSO_CMD).scale(0.8f);
            for (DisplayModel.Piece p : m.pieces()) {
                p.tags().add("torso");
                if (p.block().getMaterial() == Material.BLACK_CONCRETE) {
                    p.tags().add("cloak");
                    p.setBlock(Material.GRAY_CONCRETE.createBlockData());
                    p.setBrightness(new Display.Brightness(0, 7));
                } else if (p.block().getMaterial() == Material.NETHERITE_BLOCK
                        || p.block().getMaterial() == Material.ANVIL
                        || p.block().getMaterial() == Material.GRAY_SHULKER_BOX) {
                    p.setBrightness(new Display.Brightness(0, 7));
                }
            }
            cachedStealthTorso = m;
        }
        return cachedStealthTorso.copy();
    }

    public static DisplayModel legBase() {
        if (cachedLegBase == null) {
            DisplayModel m = ModelCommandParser.parse(LEG_BASE_CMD);
            for (DisplayModel.Piece p : m.pieces()) {
                p.tags().add("base");
                p.tags().add("leg");
            }
            cachedLegBase = m;
        }
        return cachedLegBase.copy();
    }

    public static DisplayModel legFemur() {
        if (cachedLegFemur == null) {
            DisplayModel m = ModelCommandParser.parse(LEG_FEMUR_CMD);
            for (DisplayModel.Piece p : m.pieces()) {
                p.tags().add("femur");
                p.tags().add("leg");
            }
            cachedLegFemur = m;
        }
        return cachedLegFemur.copy();
    }

    public static DisplayModel legTibia() {
        if (cachedLegTibia == null) {
            DisplayModel m = ModelCommandParser.parse(LEG_TIBIA_CMD);
            for (DisplayModel.Piece p : m.pieces()) {
                p.tags().add("tibia");
                p.tags().add("leg");
                if (p.block().getMaterial() == Material.SMOOTH_QUARTZ) {
                    p.tags().add("cloak");
                    p.setBlock(Material.WHITE_CONCRETE.createBlockData());
                }
            }
            cachedLegTibia = m;
        }
        return cachedLegTibia.copy();
    }

    public static DisplayModel legTip() {
        if (cachedLegTip == null) {
            DisplayModel m = ModelCommandParser.parse(LEG_TIP_CMD);
            for (DisplayModel.Piece p : m.pieces()) {
                p.tags().add("tip");
                p.tags().add("leg");
                if (p.block().getMaterial() == Material.SMOOTH_QUARTZ) {
                    p.tags().add("cloak");
                    p.setBlock(Material.WHITE_CONCRETE.createBlockData());
                }
            }
            cachedLegTip = m;
        }
        return cachedLegTip.copy();
    }

    public static DisplayModel lineSegment(BlockData block, double length, double thickness) {
        Matrix4f mat = new Matrix4f()
                .scale((float) thickness, (float) thickness, (float) length)
                .translate(-0.5f, -0.5f, 0f);
        return new DisplayModel(List.of(
                new DisplayModel.Piece(block.clone(), mat, new Display.Brightness(0, 15), Set.of("leg", "cloak"))
        ));
    }

    /**
     * Authentic Minecraft-essence Arachnid Torso:
     * Chunky blocky head with 8 glowing red vanilla-pattern eyes + fangs + pedipalps,
     * armored narrow thorax/waist with leg sockets, and bulky raised segmented abdomen with spinnerets.
     */
    public static DisplayModel minecraftSpiderTorso(boolean caveVariant) {
        if (caveVariant) {
            if (cachedCaveSpiderTorso == null) cachedCaveSpiderTorso = buildSpiderTorso(true);
            return cachedCaveSpiderTorso.copy();
        }
        if (cachedSpiderTorso == null) cachedSpiderTorso = buildSpiderTorso(false);
        return cachedSpiderTorso.copy();
    }

    public static DisplayModel spiderLegSegment(int segmentRole, boolean caveVariant) {
        if (caveVariant) {
            return switch (segmentRole) {
                case 0 -> {
                    if (cachedCaveCoxa == null) cachedCaveCoxa = buildSpiderLegSegment(0, true);
                    yield cachedCaveCoxa.copy();
                }
                case 1 -> {
                    if (cachedCaveFemur == null) cachedCaveFemur = buildSpiderLegSegment(1, true);
                    yield cachedCaveFemur.copy();
                }
                case 2 -> {
                    if (cachedCaveTibia == null) cachedCaveTibia = buildSpiderLegSegment(2, true);
                    yield cachedCaveTibia.copy();
                }
                default -> {
                    if (cachedCaveTarsus == null) cachedCaveTarsus = buildSpiderLegSegment(3, true);
                    yield cachedCaveTarsus.copy();
                }
            };
        }
        return switch (segmentRole) {
            case 0 -> {
                if (cachedSpiderCoxa == null) cachedSpiderCoxa = buildSpiderLegSegment(0, false);
                yield cachedSpiderCoxa.copy();
            }
            case 1 -> {
                if (cachedSpiderFemur == null) cachedSpiderFemur = buildSpiderLegSegment(1, false);
                yield cachedSpiderFemur.copy();
            }
            case 2 -> {
                if (cachedSpiderTibia == null) cachedSpiderTibia = buildSpiderLegSegment(2, false);
                yield cachedSpiderTibia.copy();
            }
            default -> {
                if (cachedSpiderTarsus == null) cachedSpiderTarsus = buildSpiderLegSegment(3, false);
                yield cachedSpiderTarsus.copy();
            }
        };
    }

    private static DisplayModel buildSpiderTorso(boolean cave) {
        Material bodyMain = cave ? Material.CYAN_TERRACOTTA : Material.BLACK_WOOL;
        Material carapace = cave ? Material.DEEPSLATE_TILES : Material.POLISHED_BLACKSTONE;
        Material darkTrim = cave ? Material.SCULK : Material.COAL_BLOCK;
        Material stripeMat = cave ? Material.WARPED_HYPHAE : Material.DEEPSLATE_BRICKS;
        Material fangMat = Material.NETHERITE_BLOCK;
        Material fangTipMat = Material.OBSIDIAN;
        Material eyeMat = Material.RED_CONCRETE;
        Display.Brightness eyeBright = new Display.Brightness(15, 15);

        List<DisplayModel.Piece> pieces = new ArrayList<>();

        // 1. Chunky Minecraft Spider Head (+Z = forward)
        addBox(pieces, carapace, 0f, 0.03f, 0.56f, 0.62f, 0.50f, 0.54f, 0.05f, 0f, 0f, null, "torso", "cloak");
        addBox(pieces, darkTrim, 0f, 0.24f, 0.55f, 0.56f, 0.12f, 0.48f, 0.04f, 0f, 0f, null, "torso", "cloak");
        // Subtle head cheeks
        addBox(pieces, darkTrim, 0.31f, -0.02f, 0.56f, 0.08f, 0.34f, 0.42f, 0f, 0f, 0f, null, "torso", "cloak");
        addBox(pieces, darkTrim, -0.31f, -0.02f, 0.56f, 0.08f, 0.34f, 0.42f, 0f, 0f, 0f, null, "torso", "cloak");

        // 8 Iconic Glowing Red Minecraft Spider Eyes (vanilla asymmetric cluster)
        addBox(pieces, eyeMat, 0.135f, 0.06f, 0.845f, 0.135f, 0.135f, 0.05f, 0f, 0f, 0f, eyeBright, "torso", "eye");
        addBox(pieces, eyeMat, -0.135f, 0.06f, 0.845f, 0.135f, 0.135f, 0.05f, 0f, 0f, 0f, eyeBright, "torso", "eye");
        addBox(pieces, eyeMat, 0.245f, 0.165f, 0.825f, 0.09f, 0.09f, 0.05f, 0f, 0f, 0f, eyeBright, "torso", "eye");
        addBox(pieces, eyeMat, -0.245f, 0.165f, 0.825f, 0.09f, 0.09f, 0.05f, 0f, 0f, 0f, eyeBright, "torso", "eye");
        addBox(pieces, eyeMat, 0.265f, 0.01f, 0.805f, 0.08f, 0.08f, 0.05f, 0f, 0f, 0f, eyeBright, "torso", "eye");
        addBox(pieces, eyeMat, -0.265f, 0.01f, 0.805f, 0.08f, 0.08f, 0.05f, 0f, 0f, 0f, eyeBright, "torso", "eye");
        addBox(pieces, eyeMat, 0.085f, -0.07f, 0.845f, 0.075f, 0.075f, 0.05f, 0f, 0f, 0f, eyeBright, "torso", "eye");
        addBox(pieces, eyeMat, -0.085f, -0.07f, 0.845f, 0.075f, 0.075f, 0.05f, 0f, 0f, 0f, eyeBright, "torso", "eye");

        // Articulated Chelicerae (Fangs) & Pedipalps
        addBox(pieces, fangMat, 0.13f, -0.17f, 0.83f, 0.13f, 0.22f, 0.13f, 0.24f, 0f, -0.10f, null, "torso");
        addBox(pieces, fangMat, -0.13f, -0.17f, 0.83f, 0.13f, 0.22f, 0.13f, 0.24f, 0f, 0.10f, null, "torso");
        addBox(pieces, fangTipMat, 0.11f, -0.29f, 0.86f, 0.07f, 0.14f, 0.07f, 0.42f, 0f, -0.22f, null, "torso");
        addBox(pieces, fangTipMat, -0.11f, -0.29f, 0.86f, 0.07f, 0.14f, 0.07f, 0.42f, 0f, 0.22f, null, "torso");
        addBox(pieces, stripeMat, 0.27f, -0.10f, 0.86f, 0.09f, 0.10f, 0.26f, 0.26f, -0.22f, 0f, null, "torso");
        addBox(pieces, stripeMat, -0.27f, -0.10f, 0.86f, 0.09f, 0.10f, 0.26f, 0.26f, 0.22f, 0f, null, "torso");

        // 2. Narrow Armored Thorax / Waist (where all 8 legs anchor)
        addBox(pieces, darkTrim, 0f, -0.02f, 0.02f, 0.50f, 0.40f, 0.62f, 0f, 0f, 0f, null, "torso", "cloak");
        addBox(pieces, carapace, 0f, 0.18f, 0.02f, 0.42f, 0.09f, 0.54f, 0f, 0f, 0f, null, "torso", "cloak");
        addBox(pieces, stripeMat, 0.27f, -0.04f, 0.02f, 0.08f, 0.22f, 0.56f, 0f, 0f, 0f, null, "torso");
        addBox(pieces, stripeMat, -0.27f, -0.04f, 0.02f, 0.08f, 0.22f, 0.56f, 0f, 0f, 0f, null, "torso");

        // 3. Bulky Raised Blocky-Organic Spider Abdomen (-Z = rear)
        float abdPitch = -0.15f;
        addBox(pieces, bodyMain, 0f, 0.16f, -0.82f, 0.94f, 0.72f, 1.08f, abdPitch, 0f, 0f, null, "torso", "cloak");
        // Rounded blocky dorsal carapace + side bulges + tapered tail
        addBox(pieces, darkTrim, 0f, 0.51f, -0.84f, 0.78f, 0.14f, 0.92f, abdPitch, 0f, 0f, null, "torso", "cloak");
        addBox(pieces, carapace, 0.48f, 0.16f, -0.82f, 0.10f, 0.56f, 0.88f, abdPitch, 0f, 0f, null, "torso", "cloak");
        addBox(pieces, carapace, -0.48f, 0.16f, -0.82f, 0.10f, 0.56f, 0.88f, abdPitch, 0f, 0f, null, "torso", "cloak");
        addBox(pieces, darkTrim, 0f, -0.20f, -0.80f, 0.76f, 0.10f, 0.90f, abdPitch, 0f, 0f, null, "torso", "cloak");
        addBox(pieces, carapace, 0f, 0.20f, -1.39f, 0.72f, 0.54f, 0.22f, abdPitch, 0f, 0f, null, "torso", "cloak");

        // Authentic Minecraft Spider Dorsal Stripes / Markings
        addBox(pieces, stripeMat, 0f, 0.56f, -0.58f, 0.62f, 0.07f, 0.14f, abdPitch, 0f, 0f, null, "torso", "cloak");
        addBox(pieces, stripeMat, 0f, 0.59f, -0.88f, 0.66f, 0.07f, 0.16f, abdPitch, 0f, 0f, null, "torso", "cloak");
        addBox(pieces, stripeMat, 0f, 0.54f, -1.16f, 0.50f, 0.07f, 0.13f, abdPitch, 0f, 0f, null, "torso", "cloak");
        if (cave) {
            // Subtle toxic crimson dorsal diamond on cave spider
            addBox(pieces, Material.RED_NETHER_BRICKS, 0f, 0.61f, -0.86f, 0.24f, 0.06f, 0.30f, abdPitch, 0f, 0f, null, "torso");
        }

        // Twin Spinnerets at rear tip (where Silk Rappel Thread anchors!)
        addBox(pieces, fangMat, 0.11f, 0.12f, -1.52f, 0.11f, 0.11f, 0.14f, abdPitch, 0f, 0f, null, "torso");
        addBox(pieces, fangMat, -0.11f, 0.12f, -1.52f, 0.11f, 0.11f, 0.14f, abdPitch, 0f, 0f, null, "torso");

        return new DisplayModel(pieces);
    }

    private static DisplayModel buildSpiderLegSegment(int role, boolean cave) {
        Material mainMat = cave ? Material.CYAN_TERRACOTTA : Material.BLACK_WOOL;
        Material chitinMat = cave ? Material.DEEPSLATE_TILES : Material.POLISHED_BLACKSTONE;
        Material jointMat = cave ? Material.SCULK : Material.COAL_BLOCK;
        Material clawMat = Material.NETHERITE_BLOCK;
        List<DisplayModel.Piece> pieces = new ArrayList<>();

        switch (role) {
            case 0 -> { // COXA (hip joint root along Z in [0..1])
                addSegmentBox(pieces, jointMat, 0.22f, 0.22f, 0.0f, 0.96f, "leg", "base", "cloak");
                addSegmentBox(pieces, chitinMat, 0.25f, 0.25f, 0.78f, 1.04f, "leg", "base");
            }
            case 1 -> { // FEMUR (strong arched upper spider leg)
                addSegmentBox(pieces, mainMat, 0.20f, 0.22f, 0.0f, 0.96f, "leg", "femur", "cloak");
                addSegmentBox(pieces, chitinMat, 0.23f, 0.10f, 0.15f, 0.85f, "leg", "femur", "cloak");
                addSegmentBox(pieces, jointMat, 0.24f, 0.24f, 0.86f, 1.05f, "leg", "femur");
            }
            case 2 -> { // TIBIA (tapered mid-lower leg with dark chitin ring)
                addSegmentBox(pieces, chitinMat, 0.155f, 0.165f, 0.0f, 0.96f, "leg", "tibia", "cloak");
                addSegmentBox(pieces, mainMat, 0.175f, 0.185f, 0.38f, 0.62f, "leg", "tibia", "cloak");
                addSegmentBox(pieces, jointMat, 0.17f, 0.17f, 0.88f, 1.04f, "leg", "tibia");
            }
            default -> { // TARSUS (tapered lower shank + sharp dark claw tip)
                addSegmentBox(pieces, chitinMat, 0.115f, 0.115f, 0.0f, 0.62f, "leg", "tip", "cloak");
                addSegmentBox(pieces, clawMat, 0.072f, 0.072f, 0.56f, 1.0f, "leg", "tip");
            }
        }
        return new DisplayModel(pieces);
    }

    private static void addBox(
            List<DisplayModel.Piece> out, Material mat,
            float cx, float cy, float cz,
            float sx, float sy, float sz,
            float rx, float ry, float rz,
            Display.Brightness brightness, String... tags
    ) {
        Matrix4f m = new Matrix4f()
                .translate(cx, cy, cz)
                .rotateXYZ(rx, ry, rz)
                .scale(sx, sy, sz)
                .translate(-0.5f, -0.5f, -0.5f);
        Set<String> tagSet = new HashSet<>();
        for (String t : tags) tagSet.add(t);
        out.add(new DisplayModel.Piece(mat.createBlockData(), m, brightness, tagSet));
    }

    private static void addSegmentBox(
            List<DisplayModel.Piece> out, Material mat,
            float width, float height, float zStart, float zEnd, String... tags
    ) {
        float len = Math.max(0.01f, zEnd - zStart);
        Matrix4f m = new Matrix4f()
                .translate(0f, 0f, zStart)
                .scale(width, height, len)
                .translate(-0.5f, -0.5f, 0f);
        Set<String> tagSet = new HashSet<>();
        for (String t : tags) tagSet.add(t);
        out.add(new DisplayModel.Piece(mat.createBlockData(), m, null, tagSet));
    }
}
