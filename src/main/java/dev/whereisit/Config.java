package dev.whereisit;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

public final class Config {
    public static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("whereisit");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public boolean persist = true;           // false = session-only memory
    public int highlightSeconds = 10;
    public int fadeSeconds = 3;
    public int maxHighlights = 3;         // 1-10
    public boolean redFurthest = false;
    public boolean differentColours = true;
    public boolean pauseTimerInScreens = true;
    public boolean xpLocator = false; // buggy, ugly, and should be avoided </3

    public void save() {
        try {
            Files.createDirectories(DIR);
            Files.writeString(DIR.resolve("config.json"), GSON.toJson(this));
        } catch (Exception e) {
            WhereIsItClient.LOG.warn("Couldn't save config", e);
        }
    }

    public static Config load() {
        Path file = DIR.resolve("config.json");
        try {
            Path old = DIR.resolveSibling("rexmember"); // carry over pre-rename data
            if (!Files.exists(DIR) && Files.exists(old)) Files.move(old, DIR);
            if (Files.exists(file)) {
                Config c = GSON.fromJson(Files.readString(file), Config.class);
                if (c != null) {
                    c.maxHighlights = Math.max(1, Math.min(10, c.maxHighlights));
                    return c;
                }
            } else {
                Files.createDirectories(DIR);
                Files.writeString(file, GSON.toJson(new Config()));
            }
        } catch (Exception e) {
            WhereIsItClient.LOG.warn("Bad config, using defaults", e);
        }
        return new Config();
    }
}
