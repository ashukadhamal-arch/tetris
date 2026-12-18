package clienttetris.game;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/**
 * Pure Tetris game logic. No Minecraft imports, so it can be unit tested headlessly.
 *
 * Grid is indexed [row][col], row 0 at the top. The top HIDDEN rows are the spawn buffer
 * and are not drawn. Cell values: 0 = empty, 1..7 = locked piece type (I,O,T,S,Z,J,L).
 *
 * Follows the modern guideline: 7-bag randomizer, SRS rotation and wall kicks, hold,
 * ghost piece, lock delay with move-reset, and standard line-clear scoring.
 */
public class TetrisBoard {
    public static final int COLS = 10;
    public static final int VISIBLE_ROWS = 20;
    public static final int HIDDEN = 2;
    public static final int ROWS = VISIBLE_ROWS + HIDDEN;
    public static final int NEXT_COUNT = 3;

    public static final int I = 1, O = 2, T = 3, S = 4, Z = 5, J = 6, L = 7;

    private static final long LOCK_DELAY_MS = 500;
    private static final int MAX_LOCK_RESETS = 15;

    /** Base (rotation 0) cells as {x, y} inside the piece's bounding box. Index = type - 1. */
    private static final int[][][] BASE = {
        {{0, 1}, {1, 1}, {2, 1}, {3, 1}},   // I (4x4 box)
        {{1, 0}, {2, 0}, {1, 1}, {2, 1}},   // O (4x4 box, never rotates)
        {{1, 0}, {0, 1}, {1, 1}, {2, 1}},   // T (3x3 box)
        {{1, 0}, {2, 0}, {0, 1}, {1, 1}},   // S
        {{0, 0}, {1, 0}, {1, 1}, {2, 1}},   // Z
        {{0, 0}, {0, 1}, {1, 1}, {2, 1}},   // J
        {{2, 0}, {0, 1}, {1, 1}, {2, 1}},   // L
    };
    private static final int[] BOX = {4, 4, 3, 3, 3, 3, 3};

    /** SRS kick offsets (dx, dy with y pointing UP, as in the guideline). Index = from*2 (CW) or from*2+1 (CCW). */
    private static final int[][] KICKS_JLSTZ = {
        {0, 0, -1, 0, -1, 1, 0, -2, -1, -2},  // 0>>1
        {0, 0, 1, 0, 1, 1, 0, -2, 1, -2},     // 0>>3
        {0, 0, 1, 0, 1, -1, 0, 2, 1, 2},      // 1>>2
        {0, 0, 1, 0, 1, -1, 0, 2, 1, 2},      // 1>>0
        {0, 0, 1, 0, 1, 1, 0, -2, 1, -2},     // 2>>3
        {0, 0, -1, 0, -1, 1, 0, -2, -1, -2},  // 2>>1
        {0, 0, -1, 0, -1, -1, 0, 2, -1, 2},   // 3>>0
        {0, 0, -1, 0, -1, -1, 0, 2, -1, 2},   // 3>>2
    };
    private static final int[][] KICKS_I = {
        {0, 0, -2, 0, 1, 0, -2, -1, 1, 2},    // 0>>1
        {0, 0, -1, 0, 2, 0, -1, 2, 2, -1},    // 0>>3
        {0, 0, -1, 0, 2, 0, -1, 2, 2, -1},    // 1>>2
        {0, 0, 2, 0, -1, 0, 2, 1, -1, -2},    // 1>>0
        {0, 0, 2, 0, -1, 0, 2, 1, -1, -2},    // 2>>3
        {0, 0, 1, 0, -2, 0, 1, -2, -2, 1},    // 2>>1
        {0, 0, 1, 0, -2, 0, 1, -2, -2, 1},    // 3>>0
        {0, 0, -2, 0, 1, 0, -2, -1, 1, 2},    // 3>>2
    };

    /** SHAPES[type-1][rotation] = four {x, y} cells. Built once by rotating the base shape clockwise. */
    private static final int[][][][] SHAPES = new int[7][4][4][2];

    static {
        for (int t = 0; t < 7; t++) {
            int n = BOX[t];
            int[][] cur = BASE[t];
            for (int r = 0; r < 4; r++) {
                for (int c = 0; c < 4; c++) SHAPES[t][r][c] = cur[c].clone();
                if (t == O - 1) continue; // O looks identical in every rotation
                int[][] next = new int[4][2];
                for (int c = 0; c < 4; c++) {
                    next[c][0] = n - 1 - cur[c][1];
                    next[c][1] = cur[c][0];
                }
                cur = next;
            }
        }
    }

    /** Cells of a piece in a given rotation, as {x, y} offsets inside its box. */
    public static int[][] cells(int type, int rotation) {
        return SHAPES[type - 1][((rotation % 4) + 4) % 4];
    }

    // ---- state ----
    private final int[][] grid = new int[ROWS][COLS];
    private final Random random;
    private final List<Integer> bag = new ArrayList<>();
    private final Deque<Integer> queue = new ArrayDeque<>();

    private int curType, curRot, curX, curY;
    private int holdType = 0;
    private boolean holdUsed = false;

    private int score, lines, level, startLevel;
    private boolean gameOver, paused;

    private double gravityAcc;      // ms accumulated toward the next gravity step
    private long lockTimer;         // ms spent resting on the stack
    private int lockResets;
    private int lastClearCount;     // lines cleared by the most recent lock, for UI flashes
    private long lastClearAgeMs = Long.MAX_VALUE;

    public TetrisBoard(int startLevel) {
        this(startLevel, new Random());
    }

    public TetrisBoard(int startLevel, Random random) {
        this.random = random;
        this.startLevel = Math.max(1, startLevel);
        this.level = this.startLevel;
        fillQueue();
        spawn();
    }

    // ---- randomizer ----
    private void fillQueue() {
        while (queue.size() < NEXT_COUNT + 1) {
            if (bag.isEmpty()) {
                for (int t = 1; t <= 7; t++) bag.add(t);
                Collections.shuffle(bag, random);
            }
            queue.addLast(bag.remove(bag.size() - 1));
        }
    }

    private void spawn() {
        curType = queue.pollFirst();
        fillQueue();
        curRot = 0;
        curX = 3;
        curY = 0;
        gravityAcc = 0;
        lockTimer = 0;
        lockResets = 0;
        // Guideline: a piece spawns one row lower immediately if there is room.
        if (collides(curType, curRot, curX, curY)) {
            gameOver = true;
            return;
        }
        if (!collides(curType, curRot, curX, curY + 1)) curY++;
    }

    // ---- collision ----
    private boolean collides(int type, int rot, int px, int py) {
        for (int[] c : cells(type, rot)) {
            int x = px + c[0], y = py + c[1];
            if (x < 0 || x >= COLS || y >= ROWS) return true;
            if (y >= 0 && grid[y][x] != 0) return true;
        }
        return false;
    }

    private boolean grounded() {
        return collides(curType, curRot, curX, curY + 1);
    }

    // ---- input actions (all return true if something changed) ----
    public boolean move(int dx) {
        if (!canAct()) return false;
        if (collides(curType, curRot, curX + dx, curY)) return false;
        curX += dx;
        onSuccessfulManeuver();
        return true;
    }

    /** Soft drop by one row, +1 point per row. */
    public boolean softDrop() {
        if (!canAct()) return false;
        if (collides(curType, curRot, curX, curY + 1)) return false;
        curY++;
        score += 1;
        gravityAcc = 0;
        return true;
    }

    public void hardDrop() {
        if (!canAct()) return;
        int dist = 0;
        while (!collides(curType, curRot, curX, curY + 1)) {
            curY++;
            dist++;
        }
        score += 2 * dist;
        lock();
    }

    /** dir = +1 clockwise, -1 counter-clockwise. */
    public boolean rotate(int dir) {
        if (!canAct() || curType == O) return false;
        int from = curRot;
        int to = ((from + dir) % 4 + 4) % 4;
        int[][] table = curType == I ? KICKS_I : KICKS_JLSTZ;
        int idx = from * 2 + (dir > 0 ? 0 : 1);
        for (int k = 0; k < 5; k++) {
            int dx = table[idx][k * 2];
            int dyUp = table[idx][k * 2 + 1];
            int nx = curX + dx;
            int ny = curY - dyUp; // table is y-up, our grid is y-down
            if (!collides(curType, to, nx, ny)) {
                curRot = to;
                curX = nx;
                curY = ny;
                onSuccessfulManeuver();
                return true;
            }
        }
        return false;
    }

    public boolean hold() {
        if (!canAct() || holdUsed) return false;
        int prev = holdType;
        holdType = curType;
        if (prev == 0) {
            spawn();
        } else {
            curType = prev;
            curRot = 0;
            curX = 3;
            curY = 0;
            gravityAcc = 0;
            lockTimer = 0;
            lockResets = 0;
            if (collides(curType, curRot, curX, curY)) gameOver = true;
            else if (!collides(curType, curRot, curX, curY + 1)) curY++;
        }
        holdUsed = true;
        return true;
    }

    public void togglePause() {
        if (!gameOver) paused = !paused;
    }

    private boolean canAct() {
        return !gameOver && !paused;
    }

    private void onSuccessfulManeuver() {
        // Moving or rotating while resting on the stack buys more time, up to a cap.
        if (grounded() && lockResets < MAX_LOCK_RESETS) {
            lockTimer = 0;
            lockResets++;
        }
    }

    // ---- time ----
    /** Advance the simulation. Call every frame with the elapsed milliseconds. */
    public void tick(long dtMs) {
        if (!canAct()) return;
        if (lastClearAgeMs != Long.MAX_VALUE) lastClearAgeMs += dtMs;

        if (grounded()) {
            lockTimer += dtMs;
            if (lockTimer >= LOCK_DELAY_MS) lock();
            return;
        }
        lockTimer = 0;
        gravityAcc += dtMs;
        double interval = gravityMs(level);
        // Cap steps per tick so a lag spike can't teleport the piece through the floor and skip lock delay.
        int steps = 0;
        while (gravityAcc >= interval && steps < 5) {
            gravityAcc -= interval;
            if (collides(curType, curRot, curX, curY + 1)) break;
            curY++;
            steps++;
        }
        if (steps == 5) gravityAcc = 0;
    }

    /** Milliseconds per row for a level, using the guideline gravity curve. */
    public static double gravityMs(int level) {
        int l = Math.min(Math.max(level, 1), 20);
        return Math.pow(0.8 - (l - 1) * 0.007, l - 1) * 1000.0;
    }

    // ---- locking and clearing ----
    private void lock() {
        for (int[] c : cells(curType, curRot)) {
            int x = curX + c[0], y = curY + c[1];
            if (y >= 0 && y < ROWS && x >= 0 && x < COLS) grid[y][x] = curType;
        }
        // Lock out: the whole piece sits inside the hidden buffer.
        boolean visible = false;
        for (int[] c : cells(curType, curRot)) {
            if (curY + c[1] >= HIDDEN) visible = true;
        }

        int cleared = clearLines();
        lastClearCount = cleared;
        lastClearAgeMs = cleared > 0 ? 0 : Long.MAX_VALUE;
        if (cleared > 0) {
            lines += cleared;
            score += lineScore(cleared) * level;
            level = startLevel + lines / 10;
        }
        holdUsed = false;

        if (!visible) {
            gameOver = true;
            return;
        }
        spawn();
    }

    private static int lineScore(int n) {
        switch (n) {
            case 1: return 100;
            case 2: return 300;
            case 3: return 500;
            default: return 800;
        }
    }

    private int clearLines() {
        int cleared = 0;
        for (int r = ROWS - 1; r >= 0; r--) {
            boolean full = true;
            for (int c = 0; c < COLS; c++) {
                if (grid[r][c] == 0) {
                    full = false;
                    break;
                }
            }
            if (full) {
                for (int rr = r; rr > 0; rr--) System.arraycopy(grid[rr - 1], 0, grid[rr], 0, COLS);
                java.util.Arrays.fill(grid[0], 0);
                cleared++;
                r++; // re-check this row, it now holds what was above
            }
        }
        return cleared;
    }

    // ---- read-only views for the renderer ----
    public int cell(int row, int col) { return grid[row][col]; }
    public int currentType() { return curType; }
    public int currentRotation() { return curRot; }
    public int currentX() { return curX; }
    public int currentY() { return curY; }
    public int holdType() { return holdType; }
    public boolean holdUsed() { return holdUsed; }
    public int score() { return score; }
    public int lines() { return lines; }
    public int level() { return level; }
    public boolean isGameOver() { return gameOver; }
    public boolean isPaused() { return paused; }
    public int lastClearCount() { return lastClearCount; }
    public long lastClearAgeMs() { return lastClearAgeMs; }

    public List<Integer> next() {
        List<Integer> out = new ArrayList<>(NEXT_COUNT);
        int i = 0;
        for (int t : queue) {
            if (i++ >= NEXT_COUNT) break;
            out.add(t);
        }
        return out;
    }

    /** Row at which the current piece would land if hard dropped. */
    public int ghostY() {
        int y = curY;
        while (!collides(curType, curRot, curX, y + 1)) y++;
        return y;
    }

    // ---- test hooks ----
    /** Package-private: lets tests place blocks directly. */
    void setCell(int row, int col, int value) { grid[row][col] = value; }
    void forcePiece(int type, int rot, int x, int y) { curType = type; curRot = rot; curX = x; curY = y; lockTimer = 0; lockResets = 0; }
}
