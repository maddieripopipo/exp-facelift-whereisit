package dev.whereisit;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ShulkerBoxScreenHandler;
import net.minecraft.util.ActionResult;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.BlockPos;

import java.util.HashMap;
import java.util.Map;

/** Links the clicked block to the screen the server then opens, and snapshots it. */
public final class ContainerTracker {
    private record Target(String dim, BlockPos pos, long time) {}

    private static Target pending;
    private static Target active;
    private static Screen activeScreen;

    public static void register() {
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!world.isClient) return ActionResult.PASS;
            BlockPos pos = hit.getBlockPos();
            boolean placing = player.shouldCancelInteraction()
                    && (!player.getMainHandStack().isEmpty() || !player.getOffHandStack().isEmpty());
            pending = !placing && Memory.isTracked(world.getBlockState(pos).getBlock())
                    ? new Target(world.getRegistryKey().getValue().toString(), pos.toImmutable(), System.currentTimeMillis())
                    : null;
            return ActionResult.PASS;
        });
        // Entity containers and item-opened GUIs must not inherit a block position
        UseEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClient) pending = null;
            return ActionResult.PASS;
        });
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (world.isClient && !(MinecraftClient.getInstance().crosshairTarget instanceof net.minecraft.util.hit.BlockHitResult b
                    && Memory.isTracked(world.getBlockState(b.getBlockPos()).getBlock()))) pending = null;
            return TypedActionResult.pass(player.getStackInHand(hand));
        });
    }

    public static void onScreenInit(Screen screen) {
        if (!(screen instanceof HandledScreen<?> handled) || !isStorage(handled.getScreenHandler())) return;
        if (screen != activeScreen) { // init also runs on window resize
            activeScreen = screen;
            active = pending != null && System.currentTimeMillis() - pending.time() < 5000 ? pending : null;
            pending = null;
        }
        if (active != null) ScreenEvents.remove(screen).register(s -> capture(handled));
    }

    private static boolean isStorage(ScreenHandler h) {
        return h instanceof GenericContainerScreenHandler || h instanceof ShulkerBoxScreenHandler;
    }

    /** Snapshots the screen if it is the tracked one. Returns its position, else null. */
    public static BlockPos capture(HandledScreen<?> screen) {
        var world = MinecraftClient.getInstance().world;
        ScreenHandler handler = screen.getScreenHandler();
        // revision 0 = contents not synced yet; don't record a false "empty"
        if (screen != activeScreen || active == null || world == null || handler.getRevision() == 0
                || !world.getRegistryKey().getValue().toString().equals(active.dim())) return null;

        BlockPos pos = active.pos();
        BlockState state = world.getBlockState(pos);
        if (!Memory.isTracked(state.getBlock())) return null;
        BlockPos other = Memory.partner(state, pos);
        int size = other.equals(pos) ? 27 : 54;
        if (handler.slots.size() - 36 != size) return null; // plugin menu, not this block

        Map<String, Integer> items = new HashMap<>();
        for (int i = 0; i < size; i++) {
            ItemStack stack = handler.slots.get(i).getStack();
            if (!stack.isEmpty()) {
                items.merge(Registries.ITEM.getId(stack.getItem()).toString(), stack.getCount(), Integer::sum);
            }
        }
        Memory.record(active.dim(), pos, other, state.getBlock(), items);
        return other.asLong() < pos.asLong() ? other : pos; // canonical half
    }
}
