package clienttetris.client;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Tiny properties-file config stored in .minecraft/config/client-tetris.properties. */
public class TetrisConfig {
    public int highScore = 0;
    public int startLevel = 1;
    public boolean showGhost = true;
    public boolean showControls = true;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("client-tetris.properties");
    }

    public void load() {
        Path f = file();
        if (!Files.exists(f)) {
            save();
            return;
        }
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(f)) {
            p.load(r);
        } catch (IOException e) {
            System.out.println("[ClientTetris] Failed to read config: " + e.getMessage());
            return;
        }
        highScore = parseInt(p.getProperty("tetris.high-score"), highScore);
        startLevel = Math.max(1, Math.min(15, parseInt(p.getProperty("tetris.start-level"), startLevel)));
        showGhost = parseBool(p.getProperty("tetris.show-ghost"), showGhost);
        showControls = parseBool(p.getProperty("tetris.show-controls"), showControls);
    }

    public void save() {
        Properties p = new Properties();
        p.setProperty("tetris.high-score", Integer.toString(highScore));
        p.setProperty("tetris.start-level", Integer.toString(startLevel));
        p.setProperty("tetris.show-ghost", Boolean.toString(showGhost));
        p.setProperty("tetris.show-controls", Boolean.toString(showControls));
        try (Writer w = Files.newBufferedWriter(file())) {
            p.store(w, "ClientTetris config");
        } catch (IOException e) {
            System.out.println("[ClientTetris] Failed to write config: " + e.getMessage());
        }
    }

    private static int parseInt(String s, int def) {
        try {
            return s == null ? def : Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static boolean parseBool(String s, boolean def) {
        return s == null ? def : Boolean.parseBoolean(s.trim());
    }
}
