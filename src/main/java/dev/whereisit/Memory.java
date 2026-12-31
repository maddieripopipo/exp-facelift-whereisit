package dev.whereisit;

import com.google.gson.Gson;
import net.minecraft.block.BarrelBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.block.enums.ChestType;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.BlockPos;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Snapshots for the current world/server. Dimension is stored on each entry. */
public final class Memory {
    public static final class Entry {
        String dim;
        long pos;
        long other; // equals pos unless double chest
        String block;
        Map<String, Integer> items;

        public BlockPos pos() { return BlockPos.fromLong(pos); }
        public BlockPos other() { return BlockPos.fromLong(other); }
        boolean overlaps(String d, long x, long y) {
            return dim.equals(d) && (pos == x || pos == y || other == x || other == y);
        }
        public int count(String item) { return items.getOrDefault(item, 0); }
    }

    private static final Gson GSON = new Gson();
    private static final Map<String, List<Entry>> scopes = new HashMap<>(); // survives rejoin in session-only mode
    private static List<Entry> entries = new ArrayList<>();
    private static Path file; // null = don't persist

    /** null scope (server can't be identified) gets a throwaway list, so nothing can leak. */
    public static void open(String scope) {
        file = null;
        if (scope == null) {
            entries = new ArrayList<>();
            return;
        }
        String name = scope.replaceAll("[^a-zA-Z0-9.-]", "_");
        file = Config.DIR.resolve("memory").resolve(
                name.substring(0, Math.min(name.length(), 60)) + "_" + Integer.toHexString(scope.hashCode()) + ".json");
        entries = scopes.computeIfAbsent(scope, k -> new ArrayList<>());
        sync();
    }

    /** Merges the file under what's in memory, so toggling persistence never wipes saved data. */
    public static void sync() {
        if (file == null || !WhereIsItClient.config.persist) return;
        List<Entry> disk = load();
        disk.removeIf(d -> entries.stream().anyMatch(e -> e.overlaps(d.dim, d.pos, d.other)));
        entries.addAll(disk);
        if (!entries.isEmpty()) save();
    }

    public static void close() {
        entries = new ArrayList<>();
        file = null;
    }

    private static List<Entry> load() {
        List<Entry> out = new ArrayList<>();
        if (file == null || !Files.exists(file)) return out;
        try {
            Entry[] read = GSON.fromJson(Files.readString(file), Entry[].class);
            if (read != null) {
                for (Entry e : read) {
                    if (e != null && e.dim != null && e.block != null && e.items != null) out.add(e);
                }
            }
        } catch (Exception ex) {
            WhereIsItClient.LOG.warn("Unreadable memory file {}, keeping a .bad copy", file, ex);
            try {
                Files.move(file, file.resolveSibling(file.getFileName() + ".bad"), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
            }
        }
        return out;
    }

    private static void save() {
        if (file == null || !WhereIsItClient.config.persist) return;
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(entries));
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING); // no half-written files
        } catch (IOException ex) {
            WhereIsItClient.LOG.warn("Couldn't save memory", ex);
        }
    }

    /** Trapped chests extend ChestBlock; ender chests do not, so they are ignored. */
    public static boolean isTracked(Block b) {
        return b instanceof ChestBlock || b instanceof BarrelBlock || b instanceof ShulkerBoxBlock;
    }

    public static BlockPos partner(BlockState state, BlockPos pos) {
        if (state.getBlock() instanceof ChestBlock && state.get(ChestBlock.CHEST_TYPE) != ChestType.SINGLE) {
            return pos.offset(ChestBlock.getFacing(state));
        }
        return pos;
    }

    public static void record(String dim, BlockPos a, BlockPos b, Block block, Map<String, Integer> items) {
        long x = a.asLong(), y = b.asLong();
        // Drop anything overlapping either half: handles re-opens, chest merges and splits
        entries.removeIf(e -> e.overlaps(dim, x, y));
        if (!items.isEmpty()) {
            Entry e = new Entry();
            e.dim = dim;
            e.pos = Math.min(x, y);
            e.other = Math.max(x, y);
            e.block = Registries.BLOCK.getId(block).toString();
            e.items = items;
            entries.add(e);
        }
        save();
    }

    /** Nearest first. Lazily prunes entries whose block is gone, in loaded chunks only. */
    public static List<Entry> find(ClientWorld world, String item, BlockPos from) {
        String dim = world.getRegistryKey().getValue().toString();
        if (entries.removeIf(e -> e.dim.equals(dim) && isStale(world, e))) save();
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries) {
            if (e.dim.equals(dim) && e.count(item) > 0) out.add(e);
        }
        out.sort(Comparator.comparingDouble(e -> e.pos().getSquaredDistance(from)));
        return out;
    }

    private static boolean isStale(ClientWorld world, Entry e) {
        for (BlockPos p : new BlockPos[]{e.pos(), e.other()}) {
            if (!world.getChunkManager().isChunkLoaded(p.getX() >> 4, p.getZ() >> 4)) continue;
            BlockState s = world.getBlockState(p);
            if (!Registries.BLOCK.getId(s.getBlock()).toString().equals(e.block)) return true;
            // Catches a double chest that split, or a single that gained a neighbour
            BlockPos expected = e.pos == e.other ? p : p.equals(e.pos()) ? e.other() : e.pos();
            if (!partner(s, p).equals(expected)) return true;
        }
        return false;
    }
}
