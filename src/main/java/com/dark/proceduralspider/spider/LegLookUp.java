package com.dark.proceduralspider.spider;

import java.util.List;

/**
 * Index topology lookup for symmetric left/right leg pairs (0=FL, 1=FR, 2=ML, 3=MR, ...).
 */
public final class LegLookUp {
    private LegLookUp() {
    }

    public static boolean isLeftLeg(int leg) { return (leg & 1) == 0; }
    public static boolean isRightLeg(int leg) { return (leg & 1) == 1; }
    public static int pairIndex(int leg) { return leg / 2; }

    public static boolean isDiagonal1(int leg) {
        return (pairIndex(leg) & 1) == 0 ? isLeftLeg(leg) : isRightLeg(leg);
    }

    public static boolean isDiagonal2(int leg) {
        return !isDiagonal1(leg);
    }

    public static int diagonalFront(int leg) { return isLeftLeg(leg) ? leg - 1 : leg - 3; }
    public static int diagonalBack(int leg) { return isLeftLeg(leg) ? leg + 3 : leg + 1; }
    public static int front(int leg) { return leg - 2; }
    public static int back(int leg) { return leg + 2; }
    public static int horizontal(int leg) { return isLeftLeg(leg) ? leg + 1 : leg - 1; }

    public static List<Integer> diagonal(int leg) {
        return List.of(diagonalFront(leg), diagonalBack(leg));
    }

    public static List<Integer> adjacent(int leg) {
        return List.of(front(leg), back(leg), horizontal(leg));
    }
}
