package clienttetris.game;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/** Plain-main headless checks for TetrisBoard. Run: javac + java, exits non-zero on failure. */
public class BoardCheck {
    static int failures = 0;

    static void check(boolean ok, String name) {
        System.out.println((ok ? "PASS  " : "FAIL  ") + name);
        if (!ok) failures++;
    }

    static void clearGrid(TetrisBoard b) {
        for (int r = 0; r < TetrisBoard.ROWS; r++)
            for (int c = 0; c < TetrisBoard.COLS; c++) b.setCell(r, c, 0);
    }

    public static void main(String[] args) {
        // 1. shapes: 4 distinct cells everywhere, inside the box, and I matches SRS state R1
        boolean shapesOk = true;
        for (int t = 1; t <= 7; t++) {
            for (int r = 0; r < 4; r++) {
                int[][] cs = TetrisBoard.cells(t, r);
                Set<String> seen = new HashSet<>();
                for (int[] c : cs) {
                    seen.add(c[0] + "," + c[1]);
                    if (c[0] < 0 || c[0] > 3 || c[1] < 0 || c[1] > 3) shapesOk = false;
                }
                if (seen.size() != 4) shapesOk = false;
            }
        }
        check(shapesOk, "all 28 piece states have 4 distinct in-box cells");
        Set<String> i1 = new HashSet<>();
        for (int[] c : TetrisBoard.cells(TetrisBoard.I, 1)) i1.add(c[0] + "," + c[1]);
        check(i1.equals(Set.of("2,0", "2,1", "2,2", "2,3")), "I piece R1 matches SRS (column 2)");
        Set<String> t1 = new HashSet<>();
        for (int[] c : TetrisBoard.cells(TetrisBoard.T, 1)) t1.add(c[0] + "," + c[1]);
        check(t1.equals(Set.of("1,0", "1,1", "2,1", "1,2")), "T piece R1 matches SRS (points right)");

        // 2. 7-bag: every aligned group of 7 spawns contains all 7 types
        TetrisBoard b = new TetrisBoard(1, new Random(42));
        int[] seq = new int[70];
        for (int i = 0; i < 70; i++) {
            seq[i] = b.currentType();
            b.hardDrop();
            clearGrid(b);
            if (b.isGameOver()) { check(false, "game over during bag test"); break; }
        }
        boolean bagOk = true;
        for (int g = 0; g < 10; g++) {
            Set<Integer> s = new HashSet<>();
            for (int k = 0; k < 7; k++) s.add(seq[g * 7 + k]);
            if (s.size() != 7) bagOk = false;
        }
        check(bagOk, "7-bag randomizer: each 7-piece group has all 7 types");

        // 3. single line clear + scoring
        b = new TetrisBoard(1, new Random(1));
        clearGrid(b);
        for (int c = 4; c < 10; c++) b.setCell(21, c, 3);
        b.forcePiece(TetrisBoard.I, 0, 0, 0); // horizontal I: cells at box row 1, x 0..3
        int dropTo = b.ghostY();
        b.hardDrop();
        // I at box row 1: lands with cells on row 21 => curY = 20, dist = 20
        check(b.lines() == 1, "single line cleared");
        check(b.score() == 100 + 2 * dropTo, "single scoring = 100*level + 2/cell hard drop (got " + b.score() + ")");
        boolean rowGone = true;
        for (int c = 0; c < 10; c++) if (b.cell(21, c) != 0) rowGone = false;
        check(rowGone, "bottom row empty after clear");

        // 4. tetris
        b = new TetrisBoard(1, new Random(2));
        clearGrid(b);
        for (int r = 18; r < 22; r++) for (int c = 0; c < 9; c++) b.setCell(r, c, 2);
        b.forcePiece(TetrisBoard.I, 1, 7, 0); // vertical I, cells at x = 7+2 = 9
        int gy = b.ghostY();
        b.hardDrop();
        check(b.lines() == 4, "tetris clears 4 lines");
        check(b.score() == 800 + 2 * gy, "tetris scoring = 800 (got " + b.score() + ")");
        check(b.level() == 1, "level stays 1 below 10 lines");

        // 5. gravity above a cleared line shifts down correctly
        b = new TetrisBoard(1, new Random(3));
        clearGrid(b);
        for (int c = 0; c < 10; c++) b.setCell(21, c, 4);
        b.setCell(20, 5, 7); // lone block above full row
        b.forcePiece(TetrisBoard.O, 0, 0, 0);
        b.hardDrop();
        // O lands on row 21 (full) -> actually blocked by full row, sits on rows 19-20 and row 21 stays full -> clear 1 line.
        check(b.lines() == 1, "full row cleared even when piece rests on it");
        check(b.cell(21, 5) == 7, "block above cleared row fell one row");

        // 6. rotation round trip in open space (all non-O)
        boolean rtOk = true;
        for (int t = 1; t <= 7; t++) {
            if (t == TetrisBoard.O) continue;
            b = new TetrisBoard(1, new Random(5));
            clearGrid(b);
            b.forcePiece(t, 0, 3, 8);
            int x0 = b.currentX(), y0 = b.currentY();
            for (int k = 0; k < 4; k++) if (!b.rotate(1)) rtOk = false;
            if (b.currentRotation() != 0 || b.currentX() != x0 || b.currentY() != y0) rtOk = false;
            for (int k = 0; k < 4; k++) if (!b.rotate(-1)) rtOk = false;
            if (b.currentRotation() != 0 || b.currentX() != x0 || b.currentY() != y0) rtOk = false;
        }
        check(rtOk, "4x CW and 4x CCW return to start in open space");

        // 7. wall kicks: vertical I flush against the left wall must be able to rotate flat
        b = new TetrisBoard(1, new Random(6));
        clearGrid(b);
        b.forcePiece(TetrisBoard.I, 3, -1, 8); // R3 cells at x = 1 -> col 0 (against left wall)
        boolean ok = b.rotate(1) && b.currentRotation() == 0;
        boolean inBounds = true;
        for (int[] c : TetrisBoard.cells(TetrisBoard.I, 0)) {
            int x = b.currentX() + c[0];
            if (x < 0 || x > 9) inBounds = false;
        }
        check(ok && inBounds, "I piece kicks off left wall when rotating");
        b = new TetrisBoard(1, new Random(6));
        clearGrid(b);
        b.forcePiece(TetrisBoard.T, 1, 8, 8); // T R1 cells x in {1,2} -> cols 9,10? 8+2=10 out of bounds, invalid start
        // use a legal start instead: T R1 at x=7 (cells cols 8,9) against right wall
        b.forcePiece(TetrisBoard.T, 1, 7, 8);
        check(b.rotate(1) && b.currentRotation() == 2, "T kicks off right wall when rotating");

        // 8. hold
        b = new TetrisBoard(1, new Random(7));
        int first = b.currentType();
        int nextT = b.next().get(0);
        check(b.hold() && b.holdType() == first && b.currentType() == nextT, "hold stores piece and spawns next");
        check(!b.hold(), "cannot hold twice in a row");
        b.hardDrop();
        int curBefore = b.currentType();
        check(b.hold() && b.currentType() == first && b.holdType() == curBefore, "hold swaps after a lock");

        // 9. lock delay and reset
        b = new TetrisBoard(1, new Random(8));
        clearGrid(b);
        b.forcePiece(TetrisBoard.O, 0, 3, 20); // O cells rows 20,21 -> grounded
        b.tick(499);
        check(!b.isGameOver() && b.cell(21, 4) == 0, "no lock before 500ms");
        b.move(-1); // successful move while grounded resets timer
        b.tick(499);
        check(b.cell(21, 3) == 0 && b.cell(21, 4) == 0, "move reset the lock timer");
        b.tick(10);
        check(b.cell(21, 3) == TetrisBoard.O || b.cell(21, 2) == TetrisBoard.O, "locks after delay elapses");

        // 10. gravity
        boolean mono = true;
        for (int l = 1; l < 20; l++) if (!(TetrisBoard.gravityMs(l + 1) < TetrisBoard.gravityMs(l))) mono = false;
        check(mono && Math.abs(TetrisBoard.gravityMs(1) - 1000) < 1e-6, "gravity speeds up every level, level 1 = 1000ms");
        b = new TetrisBoard(1, new Random(9));
        clearGrid(b);
        int y0 = b.currentY();
        b.tick(1001);
        check(b.currentY() == y0 + 1, "piece falls one row after 1s at level 1");

        // 11. level up
        b = new TetrisBoard(1, new Random(10));
        clearGrid(b);
        for (int n = 0; n < 10; n++) {
            clearGrid(b);
            for (int c = 4; c < 10; c++) b.setCell(21, c, 3);
            b.forcePiece(TetrisBoard.I, 0, 0, 0);
            b.hardDrop();
        }
        check(b.lines() == 10 && b.level() == 2, "level 2 after 10 lines");

        // 12. game over: blocked spawn
        b = new TetrisBoard(1, new Random(11));
        for (int r = 0; r < 4; r++) for (int c = 0; c < 9; c++) b.setCell(r, c, 2); // leave col 9 open so rows don't clear
        b.forcePiece(TetrisBoard.O, 0, 3, 8);
        b.hardDrop();
        check(b.isGameOver(), "game over when the next piece cannot spawn");
        check(!b.move(1) && !b.rotate(1) && !b.hold(), "no input accepted after game over");

        // 13. pause freezes the sim
        b = new TetrisBoard(1, new Random(12));
        clearGrid(b);
        b.togglePause();
        int yy = b.currentY();
        b.tick(5000);
        check(b.currentY() == yy && !b.move(1), "pause freezes gravity and input");

        // 14. soft drop and ghost
        b = new TetrisBoard(1, new Random(13));
        clearGrid(b);
        int sd0 = b.score();
        b.softDrop();
        check(b.score() == sd0 + 1, "soft drop awards 1 point");
        check(b.ghostY() >= b.currentY(), "ghost is at or below the piece");

        // 15. fuzz: random inputs never throw or corrupt the grid
        boolean fuzzOk = true;
        try {
            Random rnd = new Random(99);
            for (int game = 0; game < 200; game++) {
                b = new TetrisBoard(1, new Random(game));
                for (int step = 0; step < 3000 && !b.isGameOver(); step++) {
                    switch (rnd.nextInt(8)) {
                        case 0: b.move(-1); break;
                        case 1: b.move(1); break;
                        case 2: b.rotate(1); break;
                        case 3: b.rotate(-1); break;
                        case 4: b.softDrop(); break;
                        case 5: if (rnd.nextInt(6) == 0) b.hardDrop(); break;
                        case 6: if (rnd.nextInt(4) == 0) b.hold(); break;
                        default: b.tick(rnd.nextInt(80)); break;
                    }
                    for (int[] c : TetrisBoard.cells(b.currentType(), b.currentRotation())) {
                        int x = b.currentX() + c[0], y = b.currentY() + c[1];
                        if (!b.isGameOver() && (x < 0 || x >= 10 || y >= 22 || (y >= 0 && b.cell(y, x) != 0))) fuzzOk = false;
                    }
                }
            }
        } catch (Throwable t) {
            t.printStackTrace();
            fuzzOk = false;
        }
        check(fuzzOk, "fuzz: 200 random games, piece never overlaps or leaves the grid");

        System.out.println(failures == 0 ? "\nALL PASSED" : "\n" + failures + " FAILED");
        System.exit(failures == 0 ? 0 : 1);
    }
}
