package clienttetris.client;

import clienttetris.game.TetrisBoard;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;

public class TetrisScreen extends Screen {
    // ARGB. Alpha must be set or 1.21.x draws the colour invisible.
    private static final int[] COLORS = {
        0,
        0xFF00E5EE, // I cyan
        0xFFF5D90A, // O yellow
        0xFFA020F0, // T purple
        0xFF2ECC40, // S green
        0xFFE02828, // Z red
        0xFF2050E8, // J blue
        0xFFFF8C1A, // L orange
    };
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFFAAAAAA;
    private static final int GOLD = 0xFFFFD84A;

    private TetrisBoard board;
    private long lastFrame;
    private boolean scoreSaved;

    public TetrisScreen() {
        super(Component.literal("Tetris"));
        newGame();
    }

    private void newGame() {
        board = new TetrisBoard(ClientTetris.CONFIG.startLevel);
        lastFrame = System.currentTimeMillis();
        scoreSaved = false;
    }

    /** Keep the world running behind the game, like the chat screen does. */
    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- input ----
    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        switch (key) {
            case GLFW.GLFW_KEY_LEFT:
            case GLFW.GLFW_KEY_A:
                board.move(-1);
                return true;
            case GLFW.GLFW_KEY_RIGHT:
            case GLFW.GLFW_KEY_D:
                board.move(1);
                return true;
            case GLFW.GLFW_KEY_DOWN:
            case GLFW.GLFW_KEY_S:
                board.softDrop();
                return true;
            case GLFW.GLFW_KEY_UP:
            case GLFW.GLFW_KEY_W:
            case GLFW.GLFW_KEY_X:
                board.rotate(1);
                return true;
            case GLFW.GLFW_KEY_Z:
            case GLFW.GLFW_KEY_LEFT_CONTROL:
                board.rotate(-1);
                return true;
            case GLFW.GLFW_KEY_SPACE:
                board.hardDrop();
                return true;
            case GLFW.GLFW_KEY_C:
            case GLFW.GLFW_KEY_LEFT_SHIFT:
            case GLFW.GLFW_KEY_RIGHT_SHIFT:
                board.hold();
                return true;
            case GLFW.GLFW_KEY_P:
                board.togglePause();
                return true;
            case GLFW.GLFW_KEY_R:
                if (board.isGameOver()) {
                    newGame();
                    return true;
                }
                return false;
            default:
                return super.keyPressed(event); // Esc closes
        }
    }

    // ---- frame ----
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        long now = System.currentTimeMillis();
        long dt = Math.min(100, now - lastFrame); // clamp so alt-tabbing doesn't dump the stack
        lastFrame = now;
        board.tick(dt);
        saveScoreIfOver();

        int cell = Math.max(6, Math.min(24, (this.height - 30) / TetrisBoard.VISIBLE_ROWS));
        int boardW = TetrisBoard.COLS * cell;
        int boardH = TetrisBoard.VISIBLE_ROWS * cell;
        int ox = (this.width - boardW) / 2;
        int oy = (this.height - boardH) / 2;

        // Backdrop + well
        g.fill(ox - 6, oy - 6, ox + boardW + 6, oy + boardH + 6, 0xCC000000);
        g.fill(ox, oy, ox + boardW, oy + boardH, 0xFF10121A);
        // Faint grid
        for (int c = 1; c < TetrisBoard.COLS; c++) g.fill(ox + c * cell, oy, ox + c * cell + 1, oy + boardH, 0x14FFFFFF);
        for (int r = 1; r < TetrisBoard.VISIBLE_ROWS; r++) g.fill(ox, oy + r * cell, ox + boardW, oy + r * cell + 1, 0x14FFFFFF);

        // Locked blocks
        for (int r = TetrisBoard.HIDDEN; r < TetrisBoard.ROWS; r++) {
            for (int c = 0; c < TetrisBoard.COLS; c++) {
                int v = board.cell(r, c);
                if (v != 0) drawBlock(g, ox + c * cell, oy + (r - TetrisBoard.HIDDEN) * cell, cell, COLORS[v], 0xFF);
            }
        }

        // Ghost + active piece
        if (!board.isGameOver()) {
            int type = board.currentType();
            int[][] shape = TetrisBoard.cells(type, board.currentRotation());
            if (ClientTetris.CONFIG.showGhost) {
                int gy = board.ghostY();
                for (int[] p : shape) {
                    int row = gy + p[1] - TetrisBoard.HIDDEN;
                    if (row >= 0) drawBlock(g, ox + (board.currentX() + p[0]) * cell, oy + row * cell, cell, COLORS[type], 0x44);
                }
            }
            for (int[] p : shape) {
                int row = board.currentY() + p[1] - TetrisBoard.HIDDEN;
                if (row >= 0) drawBlock(g, ox + (board.currentX() + p[0]) * cell, oy + row * cell, cell, COLORS[type], 0xFF);
            }
        }

        // Hold (left)
        int panelW = 5 * cell;
        int lx = ox - 12 - panelW;
        label(g, "HOLD", lx, oy);
        miniBox(g, lx, oy + 12, panelW, 3 * cell);
        if (board.holdType() != 0) drawMini(g, board.holdType(), lx, oy + 12, panelW, 3 * cell, cell, board.holdUsed() ? 0x66 : 0xFF);

        // Next + stats (right)
        int rx = ox + boardW + 12;
        label(g, "NEXT", rx, oy);
        List<Integer> next = board.next();
        for (int i = 0; i < next.size(); i++) {
            int by = oy + 12 + i * (5 * cell / 2 + 4);
            miniBox(g, rx, by, panelW, 5 * cell / 2);
            drawMini(g, next.get(i), rx, by, panelW, 5 * cell / 2, cell * 3 / 4 + 1, 0xFF);
        }
        int sy = oy + 12 + next.size() * (5 * cell / 2 + 4) + 6;
        statLine(g, "SCORE", Integer.toString(board.score()), rx, sy);
        statLine(g, "LINES", Integer.toString(board.lines()), rx, sy + 22);
        statLine(g, "LEVEL", Integer.toString(board.level()), rx, sy + 44);
        statLine(g, "BEST", Integer.toString(Math.max(ClientTetris.CONFIG.highScore, board.score())), rx, sy + 66);

        // Line-clear flash text
        if (board.lastClearAgeMs() < 1200 && board.lastClearCount() > 0) {
            String[] names = {"", "SINGLE", "DOUBLE", "TRIPLE", "TETRIS!"};
            centered(g, names[Math.min(4, board.lastClearCount())], ox + boardW / 2, oy + boardH / 2 - 4, GOLD);
        }

        // Key hints, bottom-left
        if (ClientTetris.CONFIG.showControls) {
            String[] hints = {"A/D or Arrows: move", "W/Up/X: rotate", "Z: rotate back", "S/Down: soft drop",
                "Space: hard drop", "C/Shift: hold", "P: pause", "Esc: quit"};
            int hy = oy + boardH - hints.length * 10;
            for (int i = 0; i < hints.length; i++) g.drawString(this.font, hints[i], 4, hy + i * 10, GRAY, false);
        }

        // Overlays
        if (board.isPaused()) overlay(g, ox, oy, boardW, boardH, "PAUSED", "P to resume");
        else if (board.isGameOver()) overlay(g, ox, oy, boardW, boardH, "GAME OVER", "R to play again");
    }

    private void saveScoreIfOver() {
        if (board.isGameOver() && !scoreSaved) {
            scoreSaved = true;
            if (board.score() > ClientTetris.CONFIG.highScore) {
                ClientTetris.CONFIG.highScore = board.score();
                ClientTetris.CONFIG.save();
            }
        }
    }

    @Override
    public void onClose() {
        // Count a quit mid-game too, so a good run isn't lost.
        if (board.score() > ClientTetris.CONFIG.highScore) {
            ClientTetris.CONFIG.highScore = board.score();
            ClientTetris.CONFIG.save();
        }
        super.onClose();
    }

    // ---- drawing helpers ----
    private static int withAlpha(int argb, int alpha) {
        return (alpha << 24) | (argb & 0x00FFFFFF);
    }

    private static int shade(int argb, double f) {
        int r = Math.min(255, (int) (((argb >> 16) & 0xFF) * f));
        int gr = Math.min(255, (int) (((argb >> 8) & 0xFF) * f));
        int b = Math.min(255, (int) ((argb & 0xFF) * f));
        return 0xFF000000 | (r << 16) | (gr << 8) | b;
    }

    /** One bevelled block. alpha < 0xFF is used for the ghost and the greyed-out hold piece. */
    private void drawBlock(GuiGraphics g, int x, int y, int size, int color, int alpha) {
        if (alpha < 0xFF) {
            g.fill(x + 1, y + 1, x + size - 1, y + size - 1, withAlpha(color, alpha));
            return;
        }
        g.fill(x, y, x + size, y + size, shade(color, 0.55));
        g.fill(x, y, x + size - 1, y + size - 1, shade(color, 1.25));
        g.fill(x + 1, y + 1, x + size - 1, y + size - 1, color);
    }

    private void miniBox(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xCC000000);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF10121A);
    }

    /** Draw a piece centred in a box, using its tight bounding box rather than the SRS 4x4/3x3 frame. */
    private void drawMini(GuiGraphics g, int type, int bx, int by, int bw, int bh, int size, int alpha) {
        int[][] shape = TetrisBoard.cells(type, 0);
        int minX = 9, maxX = -1, minY = 9, maxY = -1;
        for (int[] p : shape) {
            minX = Math.min(minX, p[0]);
            maxX = Math.max(maxX, p[0]);
            minY = Math.min(minY, p[1]);
            maxY = Math.max(maxY, p[1]);
        }
        int w = (maxX - minX + 1) * size, h = (maxY - minY + 1) * size;
        int x0 = bx + (bw - w) / 2, y0 = by + (bh - h) / 2;
        for (int[] p : shape) drawBlock(g, x0 + (p[0] - minX) * size, y0 + (p[1] - minY) * size, size, COLORS[type], alpha);
    }

    private void label(GuiGraphics g, String s, int x, int y) {
        g.drawString(this.font, s, x, y, GRAY, false);
    }

    private void statLine(GuiGraphics g, String name, String value, int x, int y) {
        g.drawString(this.font, name, x, y, GRAY, false);
        g.drawString(this.font, value, x, y + 10, WHITE, true);
    }

    private void centered(GuiGraphics g, String s, int cx, int y, int color) {
        g.drawString(this.font, s, cx - this.font.width(s) / 2, y, color, true);
    }

    private void overlay(GuiGraphics g, int ox, int oy, int w, int h, String title, String sub) {
        g.fill(ox, oy, ox + w, oy + h, 0xAA000000);
        centered(g, title, ox + w / 2, oy + h / 2 - 12, WHITE);
        centered(g, sub, ox + w / 2, oy + h / 2 + 2, GRAY);
    }
}
