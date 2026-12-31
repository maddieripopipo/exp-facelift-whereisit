package dev.whereisit;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.loader.api.FabricLoader;
import dev.whereisit.compat.EmiCompat;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.util.WorldSavePath;
import java.util.Locale;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class WhereIsItClient implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("whereisit");
    public static Config config;
    public static KeyBinding findKey;

    @Override
    public void onInitializeClient() {
        config = Config.load();
        findKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.whereisit.find", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_Y, "category.whereisit"));
        ContainerTracker.register();
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                client.execute(() -> Memory.open(scope(client))));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            Memory.close();
            Highlighter.clear();
        }));
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            ContainerTracker.onScreenInit(screen);
            if (screen instanceof OptionsScreen) {
                Screens.getButtons(screen).add(ButtonWidget.builder(Text.translatable("whereisit.options"),
                        b -> client.setScreen(new SettingsScreen(screen))).dimensions(5, 5, 90, 20).build());
            }
            ScreenEvents.afterRender(screen).register((sc, context, mouseX, mouseY, delta) ->
                    Highlighter.renderOverlay(context));
            // Vanilla keybinds don't fire inside screens, so match them here
            ScreenKeyboardEvents.afterKeyPress(screen).register((sc, key, scancode, mods) -> {
                if (findKey.matchesKey(key, scancode)) Finder.find(client, sc);
            });
            ScreenMouseEvents.afterMouseClick(screen).register((sc, x, y, button) -> {
                if (findKey.matchesMouse(button)) Finder.find(client, sc);
            });
        });
        // Guarded so EMI classes are never loaded when it is absent
        if (FabricLoader.getInstance().isModLoaded("emi")) Finder.addSource(EmiCompat::hovered);
        ClientTickEvents.END_CLIENT_TICK.register(Highlighter::tick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            boolean pressed = false;
            while (findKey.wasPressed()) pressed = true; // drain; only fills with no screen open
            if (pressed && client.currentScreen == null) Finder.find(client, null);
        });
        HudRenderCallback.EVENT.register(Highlighter::renderHud);
        WorldRenderEvents.LAST.register(Highlighter::render);
    }

    /** Save-folder name in singleplayer, server address in multiplayer. */
    private static String scope(MinecraftClient client) {
        if (client.isIntegratedServerRunning() && client.getServer() != null) {
            return "sp:" + client.getServer().getSavePath(WorldSavePath.ROOT).toAbsolutePath().normalize().getFileName();
        }
        ServerInfo server = client.getCurrentServerEntry();
        return server == null ? null : "mp:" + server.address.toLowerCase(Locale.ROOT);
    }
}
