package com.dark.proceduralspider.math;

import org.bukkit.Color;

/**
 * Perceptual OKLab color space representation for silky smooth optical camouflage transitions.
 */
public record OklabColor(float l, float a, float b, int alpha) {

    public OklabColor lerp(OklabColor other, float t) {
        return new OklabColor(
                MathUtil.lerp(l, other.l, t),
                MathUtil.lerp(a, other.a, t),
                MathUtil.lerp(b, other.b, t),
                MathUtil.lerpSafely(alpha, other.alpha, t)
        );
    }

    public float distanceTo(OklabColor other) {
        float dl = l - other.l;
        float da = a - other.a;
        float db = b - other.b;
        return (float) Math.sqrt(dl * dl + da * da + db * db);
    }

    public OklabColor moveTowards(OklabColor target, float maxDelta) {
        float delta = distanceTo(target);
        if (delta <= maxDelta || delta <= 1e-7f) return target;
        return lerp(target, maxDelta / delta);
    }

    public Color toRgb() {
        double L = Math.pow(l * 0.99999999845051981432 + 0.39633779217376785678 * a + 0.21580375806075880339 * b, 3.0);
        double M = Math.pow(l * 1.0000000088817607767 - 0.1055613423236563494 * a - 0.063854174771705903402 * b, 3.0);
        double S = Math.pow(l * 1.0000000546724109177 - 0.089484182094965759684 * a - 1.2914855378640917399 * b, 3.0);

        double r = +4.076741661347994 * L - 3.307711590408193 * M + 0.230969928729428 * S;
        double g = -1.2684380040921763 * L + 2.6097574006633715 * M - 0.3413193963102197 * S;
        double bl = -0.004196086541837188 * L - 0.7034186144594493 * M + 1.7076147009309444 * S;

        return Color.fromARGB(
                Math.max(0, Math.min(255, alpha)),
                (int) (MathUtil.clamp(r, 0.0, 1.0) * 255.0),
                (int) (MathUtil.clamp(g, 0.0, 1.0) * 255.0),
                (int) (MathUtil.clamp(bl, 0.0, 1.0) * 255.0)
        );
    }

    public static OklabColor fromRgb(Color color) {
        double r = color.getRed() / 255.0;
        double g = color.getGreen() / 255.0;
        double bl = color.getBlue() / 255.0;

        double L = Math.cbrt(0.41222147079999993 * r + 0.5363325363 * g + 0.0514459929 * bl);
        double M = Math.cbrt(0.2119034981999999 * r + 0.6806995450999999 * g + 0.1073969566 * bl);
        double S = Math.cbrt(0.08830246189999998 * r + 0.2817188376 * g + 0.6299787005000002 * bl);

        return new OklabColor(
                (float) (0.2104542553 * L + 0.793617785 * M - 0.0040720468 * S),
                (float) (1.9779984951 * L - 2.428592205 * M + 0.4505937099 * S),
                (float) (0.0259040371 * L + 0.7827717662 * M - 0.808675766 * S),
                color.getAlpha()
        );
    }

    public static Color withBrightness(Color color, int brightness) {
        int b = Math.max(0, Math.min(15, brightness));
        return Color.fromRGB(
                (int) (color.getRed() * (b / 15.0)),
                (int) (color.getGreen() * (b / 15.0)),
                (int) (color.getBlue() * (b / 15.0))
        );
    }
}
