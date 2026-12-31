package dev.whereisit;

import dev.whereisit.mixin.HandledScreenAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public final class Finder {
    private static final List<Supplier<ItemStack>> sources = new ArrayList<>();
    private static final String[] COMPASS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

    public static void addSource(Supplier<ItemStack> source) {
        sources.add(source);
    }

    public static void find(MinecraftClient client, Screen screen) {
        if (client.player == null || client.world == null || (screen != null && isTyping(screen))) return;
        // In-world: main hand. In a GUI: whatever is under the mouse.
        ItemStack stack = screen == null ? client.player.getMainHandStack() : hovered(screen);
        if (stack.isEmpty()) {
            if (screen == null) client.player.sendMessage(Text.literal("Hold an item to search for it"), true);
            return;
        }

        // Refresh the open container first so results aren't stale
        BlockPos open = screen instanceof HandledScreen<?> h ? ContainerTracker.capture(h) : null;
        String id = Registries.ITEM.getId(stack.getItem()).toString();
        BlockPos from = client.player.getBlockPos();
        List<Memory.Entry> found = Memory.find(client.world, id, from);

        boolean alsoOpen = open != null && found.removeIf(e -> e.pos().equals(open));
        // XP ping if it's stored somewhere, low noteblock "bonk" if not
        boolean stored = alsoOpen || !found.isEmpty();
        client.getSoundManager().play(PositionedSoundInstance.master(
                stored ? SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP : SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(),
                stored ? 1.0f : 0.6f));
        if (found.isEmpty()) {
            Highlighter.show(client, List.of(), Text.empty().append(stack.getName())
                    .append(alsoOpen ? ": only in this container" : ": not found in remembered chests")
                    .formatted(Formatting.GRAY));
            return;
        }

        List<Memory.Entry> top = found.subList(0, Math.min(found.size(), WhereIsItClient.config.maxHighlights));
        Memory.Entry nearest = top.get(0);
        BlockPos p = nearest.pos();
        int dx = p.getX() - from.getX(), dy = p.getY() - from.getY(), dz = p.getZ() - from.getZ();
        // Minecraft yaw convention: 0 = south, 90 = west
        double angle = Math.toDegrees(Math.atan2(-dx, dz));
        String dir = dx == 0 && dz == 0 ? "" : " " + COMPASS[Math.floorMod((int) Math.round(angle / 45), 8)];
        if (dy != 0) dir += (dy > 0 ? " ↑" : " ↓") + Math.abs(dy);
        long dist = Math.round(Math.sqrt(p.getSquaredDistance(from)));

        int matches = found.size() + (alsoOpen ? 1 : 0);
        String info = ": " + matches + (matches == 1 ? " match" : " matches") + (alsoOpen ? " (incl. this one)" : "")
                + " · " + dist + "m" + dir + " · " + nearest.count(id) + " last seen";
        Highlighter.show(client, top, Text.empty().append(stack.getName()).append(info));
    }

    private static ItemStack hovered(Screen screen) {
        if (screen instanceof HandledScreen<?>) {
            Slot slot = ((HandledScreenAccessor) screen).whereisit$focusedSlot();
            if (slot != null && slot.hasStack()) return slot.getStack();
        }
        for (Supplier<ItemStack> source : sources) {
            try {
                ItemStack s = source.get();
                if (s != null && !s.isEmpty()) return s;
            } catch (Throwable t) { // an optional mod's API changed: don't crash the game
                WhereIsItClient.LOG.warn("Item viewer lookup failed", t);
            }
        }
        return ItemStack.EMPTY;
    }

    /** Stops the key firing while typing in anvil / creative search fields. */
    private static boolean isTyping(Screen screen) {
        return screen.children().stream().anyMatch(c -> c instanceof TextFieldWidget f && f.isActive());
    }
}
