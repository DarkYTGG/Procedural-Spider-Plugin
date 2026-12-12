package com.dark.proceduralspider.math;

import org.joml.Vector2d;

import java.util.List;

/**
 * 2D support polygon geometry for spider center-of-mass stability and toppling pivot calculations.
 */
public final class Polygon2D {
    private Polygon2D() {
    }

    public static boolean pointInPolygon(Vector2d point, List<Vector2d> polygon) {
        if (polygon == null || polygon.size() < 3) return false;
        int count = 0;
        int n = polygon.size();
        for (int i = 0; i < n; i++) {
            Vector2d a = polygon.get(i);
            Vector2d b = polygon.get((i + 1) % n);
            if ((a.y <= point.y && b.y > point.y) || (b.y <= point.y && a.y > point.y)) {
                double slope = (b.x - a.x) / (b.y - a.y);
                double intersect = a.x + (point.y - a.y) * slope;
                if (intersect < point.x) {
                    count++;
                }
            }
        }
        return (count & 1) == 1;
    }

    public static Vector2d nearestPointInPolygon(Vector2d point, List<Vector2d> polygon) {
        if (polygon == null || polygon.isEmpty()) return new Vector2d(point);
        Vector2d closest = new Vector2d(polygon.get(0));
        double closestDistSq = point.distanceSquared(closest);
        int n = polygon.size();
        for (int i = 0; i < n; i++) {
            Vector2d a = polygon.get(i);
            Vector2d b = polygon.get((i + 1) % n);
            Vector2d candidate = nearestPointOnClampedLine(point, a, b);
            double distSq = point.distanceSquared(candidate);
            if (distSq < closestDistSq) {
                closest = candidate;
                closestDistSq = distSq;
            }
        }
        return closest;
    }

    public static Vector2d nearestPointOnClampedLine(Vector2d point, Vector2d a, Vector2d b) {
        double abX = b.x - a.x;
        double abY = b.y - a.y;
        double lenSq = abX * abX + abY * abY;
        if (lenSq < 1e-12) return new Vector2d(a);
        double apX = point.x - a.x;
        double apY = point.y - a.y;
        double t = MathUtil.clamp((apX * abX + apY * abY) / lenSq, 0.0, 1.0);
        return new Vector2d(a.x + t * abX, a.y + t * abY);
    }
}
