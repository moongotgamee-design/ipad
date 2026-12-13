package net.ipadmod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Plain Tetris rules: 10x20 board, 7-bag, line clears, levels. No drawing in here. */
public class TetrisGame {

    public static final int W = 10;
    public static final int H = 20;

    public enum State { READY, PLAYING, OVER }

    // piece order: I, O, T, S, Z, J, L ; cells are (x, y) inside a small box
    private static final int[][][] BASE = {
            {{0, 1}, {1, 1}, {2, 1}, {3, 1}},
            {{1, 0}, {2, 0}, {1, 1}, {2, 1}},
            {{1, 0}, {0, 1}, {1, 1}, {2, 1}},
            {{1, 0}, {2, 0}, {0, 1}, {1, 1}},
            {{0, 0}, {1, 0}, {1, 1}, {2, 1}},
            {{0, 0}, {0, 1}, {1, 1}, {2, 1}},
            {{2, 0}, {0, 1}, {1, 1}, {2, 1}},
    };
    private static final int[] BOX = {4, 4, 3, 3, 3, 3, 3};

    /** SHAPES[piece][rotation] = four {x, y} cells */
    public static final int[][][][] SHAPES = new int[7][4][][];

    static {
        for (int p = 0; p < 7; p++) {
            SHAPES[p][0] = BASE[p];
            for (int r = 1; r < 4; r++) {
                if (p == 1) {
                    SHAPES[p][r] = BASE[p]; // the square never changes
                } else {
                    int[][] prev = SHAPES[p][r - 1];
                    int[][] next = new int[4][2];
                    for (int i = 0; i < 4; i++) {
                        next[i][0] = BOX[p] - 1 - prev[i][1];
                        next[i][1] = prev[i][0];
                    }
                    SHAPES[p][r] = next;
                }
            }
        }
    }

    private static final int[] LINE_SCORE = {0, 100, 300, 500, 800};

    public final int[][] board = new int[H][W]; // 0 = empty, 1..7 = piece colour
    public State state = State.READY;
    public int score;
    public int lines;
    public int level = 1;

    public int type;
    public int rot;
    public int px;
    public int py;
    public int nextType;

    private final Random rng = new Random();
    private final ArrayDeque<Integer> bag = new ArrayDeque<>();
    private double timer;

    public void start() {
        for (int[] row : board) {
            java.util.Arrays.fill(row, 0);
        }
        score = 0;
        lines = 0;
        level = 1;
        timer = 0;
        bag.clear();
        nextType = draw();
        state = State.PLAYING;
        spawn();
    }

    private int draw() {
        if (bag.isEmpty()) {
            List<Integer> l = new ArrayList<>();
            for (int i = 0; i < 7; i++) {
                l.add(i);
            }
            Collections.shuffle(l, rng);
            bag.addAll(l);
        }
        return bag.poll();
    }

    private void spawn() {
        type = nextType;
        nextType = draw();
        rot = 0;
        px = 3;
        py = type == 0 ? -1 : 0;
        if (collides(type, rot, px, py)) {
            state = State.OVER;
        }
    }

    private boolean collides(int t, int r, int x, int y) {
        for (int[] c : SHAPES[t][r]) {
            int cx = x + c[0];
            int cy = y + c[1];
            if (cx < 0 || cx >= W || cy >= H) {
                return true;
            }
            if (cy >= 0 && board[cy][cx] != 0) {
                return true;
            }
        }
        return false;
    }

    public boolean move(int dx, int dy) {
        if (state != State.PLAYING) {
            return false;
        }
        if (collides(type, rot, px + dx, py + dy)) {
            return false;
        }
        px += dx;
        py += dy;
        return true;
    }

    public void rotate(boolean clockwise) {
        if (state != State.PLAYING) {
            return;
        }
        int nr = (rot + (clockwise ? 1 : 3)) % 4;
        int[] kicks = {0, -1, 1, -2, 2};
        for (int k : kicks) {
            if (!collides(type, nr, px + k, py)) {
                rot = nr;
                px += k;
                return;
            }
        }
    }

    public void softDrop() {
        if (state != State.PLAYING) {
            return;
        }
        if (move(0, 1)) {
            score += 1;
        } else {
            lock();
        }
        timer = 0;
    }

    public void hardDrop() {
        if (state != State.PLAYING) {
            return;
        }
        int n = 0;
        while (move(0, 1)) {
            n++;
        }
        score += 2 * n;
        lock();
    }

    public int ghostY() {
        int y = py;
        while (!collides(type, rot, px, y + 1)) {
            y++;
        }
        return y;
    }

    private void lock() {
        for (int[] c : SHAPES[type][rot]) {
            int x = px + c[0];
            int y = py + c[1];
            if (y >= 0 && y < H && x >= 0 && x < W) {
                board[y][x] = type + 1;
            }
        }
        clearLines();
        timer = 0;
        spawn();
    }

    private void clearLines() {
        int cleared = 0;
        for (int y = H - 1; y >= 0; y--) {
            boolean full = true;
            for (int x = 0; x < W; x++) {
                if (board[y][x] == 0) {
                    full = false;
                    break;
                }
            }
            if (full) {
                cleared++;
                for (int yy = y; yy > 0; yy--) {
                    System.arraycopy(board[yy - 1], 0, board[yy], 0, W);
                }
                java.util.Arrays.fill(board[0], 0);
                y++; // check the same row again, it now holds what was above
            }
        }
        if (cleared > 0) {
            score += LINE_SCORE[cleared] * level;
            lines += cleared;
            level = lines / 10 + 1;
        }
    }

    /** Call every frame with the seconds that passed. */
    public void update(float dt) {
        if (state != State.PLAYING) {
            return;
        }
        double interval = Math.max(0.05, 0.8 - (level - 1) * 0.07);
        timer += dt;
        while (timer >= interval && state == State.PLAYING) {
            timer -= interval;
            if (!move(0, 1)) {
                lock();
                break;
            }
        }
    }
}
