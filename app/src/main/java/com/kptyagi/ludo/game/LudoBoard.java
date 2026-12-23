package com.kptyagi.ludo.game;

import com.kptyagi.ludo.game.GameTypes.PlayerColor;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Exact 15x15 classic Ludo board geometry with verified 4-fold rotational symmetry.
 * Grid cell (row, col) spans [col, col+1] x [row, row+1] in board units (0..15).
 */
public final class LudoBoard {

    private LudoBoard() {}

    public static final class GridCoord {
        public final int row;
        public final int col;

        public GridCoord(int row, int col) {
            this.row = row;
            this.col = col;
        }
    }

    public static final class Point {
        public final float x;
        public final float y;

        public Point(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    public static final class ClusterLayout {
        public final float dx;
        public final float dy;
        public final float scale;

        public ClusterLayout(float dx, float dy, float scale) {
            this.dx = dx;
            this.dy = dy;
            this.scale = scale;
        }
    }

    public static final int BOARD_SIZE = 15;
    public static final int TRACK_LENGTH = 52;
    public static final int HOME_LANE_LENGTH = 5;
    public static final int MAX_OUTER_STEP = 50;
    public static final int HOME_LANE_START_STEP = 51;
    public static final int FINISH_STEP = 56;
    public static final int BASE_STEP = -1;

    /**
     * 52-square clockwise outer shared track.
     * Index 0 is Red's start square (6, 1).
     * 90-degree clockwise rotation (r, c) -> (c, 14 - r) shifts track index by +13.
     */
    public static final GridCoord[] OUTER_TRACK = {
            // Red leg (0..12)
            new GridCoord(6, 1),  // 0  - Red start (safe)
            new GridCoord(6, 2),  // 1
            new GridCoord(6, 3),  // 2
            new GridCoord(6, 4),  // 3
            new GridCoord(6, 5),  // 4
            new GridCoord(5, 6),  // 5
            new GridCoord(4, 6),  // 6
            new GridCoord(3, 6),  // 7
            new GridCoord(2, 6),  // 8  - Star (safe)
            new GridCoord(1, 6),  // 9
            new GridCoord(0, 6),  // 10
            new GridCoord(0, 7),  // 11 - Green gate
            new GridCoord(0, 8),  // 12

            // Green leg (13..25)
            new GridCoord(1, 8),  // 13 - Green start (safe)
            new GridCoord(2, 8),  // 14
            new GridCoord(3, 8),  // 15
            new GridCoord(4, 8),  // 16
            new GridCoord(5, 8),  // 17
            new GridCoord(6, 9),  // 18
            new GridCoord(6, 10), // 19
            new GridCoord(6, 11), // 20
            new GridCoord(6, 12), // 21 - Star (safe)
            new GridCoord(6, 13), // 22
            new GridCoord(6, 14), // 23
            new GridCoord(7, 14), // 24 - Yellow gate
            new GridCoord(8, 14), // 25

            // Yellow leg (26..38)
            new GridCoord(8, 13), // 26 - Yellow start (safe)
            new GridCoord(8, 12), // 27
            new GridCoord(8, 11), // 28
            new GridCoord(8, 10), // 29
            new GridCoord(8, 9),  // 30
            new GridCoord(9, 8),  // 31
            new GridCoord(10, 8), // 32
            new GridCoord(11, 8), // 33
            new GridCoord(12, 8), // 34 - Star (safe)
            new GridCoord(13, 8), // 35
            new GridCoord(14, 8), // 36
            new GridCoord(14, 7), // 37 - Blue gate
            new GridCoord(14, 6), // 38

            // Blue leg (39..51)
            new GridCoord(13, 6), // 39 - Blue start (safe)
            new GridCoord(12, 6), // 40
            new GridCoord(11, 6), // 41
            new GridCoord(10, 6), // 42
            new GridCoord(9, 6),  // 43
            new GridCoord(8, 5),  // 44
            new GridCoord(8, 4),  // 45
            new GridCoord(8, 3),  // 46
            new GridCoord(8, 2),  // 47 - Star (safe)
            new GridCoord(8, 1),  // 48
            new GridCoord(8, 0),  // 49
            new GridCoord(7, 0),  // 50 - Red gate
            new GridCoord(6, 0),  // 51
    };

    public static final int[] START_TRACK_INDICES = {0, 13, 26, 39};
    public static final int[] STAR_TRACK_INDICES = {8, 21, 34, 47};
    public static final Set<Integer> SAFE_TRACK_INDICES;

    public static final Map<PlayerColor, Integer> START_TRACK_INDEX = new EnumMap<>(PlayerColor.class);
    public static final Map<PlayerColor, Integer> GATE_TRACK_INDEX = new EnumMap<>(PlayerColor.class);
    public static final Map<PlayerColor, Float> ARROW_ANGLE = new EnumMap<>(PlayerColor.class);
    public static final Map<PlayerColor, GridCoord> YARD_ORIGIN = new EnumMap<>(PlayerColor.class);
    public static final Map<PlayerColor, GridCoord[]> HOME_LANES = new EnumMap<>(PlayerColor.class);
    public static final Map<PlayerColor, Point[]> BASE_SLOTS = new EnumMap<>(PlayerColor.class);
    public static final Map<PlayerColor, Point[]> FINISH_SLOTS = new EnumMap<>(PlayerColor.class);

    static {
        Set<Integer> safe = new HashSet<>();
        for (int idx : START_TRACK_INDICES) safe.add(idx);
        for (int idx : STAR_TRACK_INDICES) safe.add(idx);
        SAFE_TRACK_INDICES = Collections.unmodifiableSet(safe);

        START_TRACK_INDEX.put(PlayerColor.RED, 0);
        START_TRACK_INDEX.put(PlayerColor.GREEN, 13);
        START_TRACK_INDEX.put(PlayerColor.YELLOW, 26);
        START_TRACK_INDEX.put(PlayerColor.BLUE, 39);

        GATE_TRACK_INDEX.put(PlayerColor.RED, 50);
        GATE_TRACK_INDEX.put(PlayerColor.GREEN, 11);
        GATE_TRACK_INDEX.put(PlayerColor.YELLOW, 24);
        GATE_TRACK_INDEX.put(PlayerColor.BLUE, 37);

        ARROW_ANGLE.put(PlayerColor.RED, 0f);
        ARROW_ANGLE.put(PlayerColor.GREEN, 90f);
        ARROW_ANGLE.put(PlayerColor.YELLOW, 180f);
        ARROW_ANGLE.put(PlayerColor.BLUE, -90f);

        YARD_ORIGIN.put(PlayerColor.RED, new GridCoord(0, 0));
        YARD_ORIGIN.put(PlayerColor.GREEN, new GridCoord(0, 9));
        YARD_ORIGIN.put(PlayerColor.YELLOW, new GridCoord(9, 9));
        YARD_ORIGIN.put(PlayerColor.BLUE, new GridCoord(9, 0));

        HOME_LANES.put(PlayerColor.RED, new GridCoord[]{
                new GridCoord(7, 1), new GridCoord(7, 2), new GridCoord(7, 3),
                new GridCoord(7, 4), new GridCoord(7, 5)
        });
        HOME_LANES.put(PlayerColor.GREEN, new GridCoord[]{
                new GridCoord(1, 7), new GridCoord(2, 7), new GridCoord(3, 7),
                new GridCoord(4, 7), new GridCoord(5, 7)
        });
        HOME_LANES.put(PlayerColor.YELLOW, new GridCoord[]{
                new GridCoord(7, 13), new GridCoord(7, 12), new GridCoord(7, 11),
                new GridCoord(7, 10), new GridCoord(7, 9)
        });
        HOME_LANES.put(PlayerColor.BLUE, new GridCoord[]{
                new GridCoord(13, 7), new GridCoord(12, 7), new GridCoord(11, 7),
                new GridCoord(10, 7), new GridCoord(9, 7)
        });

        BASE_SLOTS.put(PlayerColor.RED, new Point[]{
                new Point(2.05f, 2.05f), new Point(3.95f, 2.05f),
                new Point(2.05f, 3.95f), new Point(3.95f, 3.95f)
        });
        BASE_SLOTS.put(PlayerColor.GREEN, new Point[]{
                new Point(11.05f, 2.05f), new Point(12.95f, 2.05f),
                new Point(11.05f, 3.95f), new Point(12.95f, 3.95f)
        });
        BASE_SLOTS.put(PlayerColor.YELLOW, new Point[]{
                new Point(11.05f, 11.05f), new Point(12.95f, 11.05f),
                new Point(11.05f, 12.95f), new Point(12.95f, 12.95f)
        });
        BASE_SLOTS.put(PlayerColor.BLUE, new Point[]{
                new Point(2.05f, 11.05f), new Point(3.95f, 11.05f),
                new Point(2.05f, 12.95f), new Point(3.95f, 12.95f)
        });

        FINISH_SLOTS.put(PlayerColor.RED, new Point[]{
                new Point(6.45f, 7.5f), new Point(6.42f, 6.82f),
                new Point(6.42f, 8.18f), new Point(6.92f, 7.5f)
        });
        FINISH_SLOTS.put(PlayerColor.GREEN, new Point[]{
                new Point(7.5f, 6.45f), new Point(6.82f, 6.42f),
                new Point(8.18f, 6.42f), new Point(7.5f, 6.92f)
        });
        FINISH_SLOTS.put(PlayerColor.YELLOW, new Point[]{
                new Point(8.55f, 7.5f), new Point(8.58f, 6.82f),
                new Point(8.58f, 8.18f), new Point(8.08f, 7.5f)
        });
        FINISH_SLOTS.put(PlayerColor.BLUE, new Point[]{
                new Point(7.5f, 8.55f), new Point(6.82f, 8.58f),
                new Point(8.18f, 8.58f), new Point(7.5f, 8.08f)
        });
    }

    public static Integer getTrackIndex(PlayerColor color, int step) {
        if (step < 0 || step > MAX_OUTER_STEP) return null;
        return (START_TRACK_INDEX.get(color) + step) % TRACK_LENGTH;
    }

    public static boolean isSafeTrackIndex(int trackIndex) {
        int norm = ((trackIndex % TRACK_LENGTH) + TRACK_LENGTH) % TRACK_LENGTH;
        return SAFE_TRACK_INDICES.contains(norm);
    }

    public static String getCellKey(PlayerColor color, int step, int slot) {
        if (step == BASE_STEP) return "base-" + color.id + "-" + slot;
        if (step == FINISH_STEP) return "finish-" + color.id + "-" + slot;
        if (step >= HOME_LANE_START_STEP) {
            return "home-" + color.id + "-" + (step - HOME_LANE_START_STEP);
        }
        return "track-" + getTrackIndex(color, step);
    }

    public static Point getTokenBoardPoint(PlayerColor color, int step, int slot) {
        if (step == BASE_STEP) {
            Point[] slots = BASE_SLOTS.get(color);
            return slots[Math.max(0, Math.min(slots.length - 1, slot))];
        }
        if (step == FINISH_STEP) {
            Point[] slots = FINISH_SLOTS.get(color);
            return slots[Math.max(0, Math.min(slots.length - 1, slot))];
        }
        if (step >= HOME_LANE_START_STEP) {
            GridCoord[] lane = HOME_LANES.get(color);
            int idx = Math.min(lane.length - 1, step - HOME_LANE_START_STEP);
            GridCoord cell = lane[idx];
            return new Point(cell.col + 0.5f, cell.row + 0.5f);
        }
        int trackIdx = getTrackIndex(color, step);
        GridCoord cell = OUTER_TRACK[trackIdx];
        return new Point(cell.col + 0.5f, cell.row + 0.5f);
    }

    public static ClusterLayout getClusterLayout(int count, int index) {
        if (count <= 1) {
            return new ClusterLayout(0f, 0f, 1f);
        }
        if (count == 2) {
            return index % 2 == 0
                    ? new ClusterLayout(-0.2f, -0.05f, 0.78f)
                    : new ClusterLayout(0.2f, 0.05f, 0.78f);
        }
        if (count == 3) {
            switch (index % 3) {
                case 0: return new ClusterLayout(0f, -0.2f, 0.68f);
                case 1: return new ClusterLayout(-0.21f, 0.16f, 0.68f);
                default: return new ClusterLayout(0.21f, 0.16f, 0.68f);
            }
        }
        if (count == 4) {
            switch (index % 4) {
                case 0: return new ClusterLayout(-0.2f, -0.2f, 0.62f);
                case 1: return new ClusterLayout(0.2f, -0.2f, 0.62f);
                case 2: return new ClusterLayout(-0.2f, 0.2f, 0.62f);
                default: return new ClusterLayout(0.2f, 0.2f, 0.62f);
            }
        }
        double angle = (index / (double) count) * Math.PI * 2.0 - Math.PI / 2.0;
        float radius = 0.24f;
        return new ClusterLayout((float) Math.cos(angle) * radius, (float) Math.sin(angle) * radius, 0.54f);
    }
}
