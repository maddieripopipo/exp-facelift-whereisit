package dev.whereisit;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.List;

public final class Highlighter {
    private static List<Box> boxes = List.of();
    private static String dim = "";
    private static int ticks;
    private static Text deferred; // actionbar is hidden behind screens, so repeat it on close
    private static Text overlay;
    private static long overlayUntil;

    public static void show(MinecraftClient client, List<Memory.Entry> entries, Text message) {
        boxes = entries.stream().map(e -> new Box(e.pos()).union(new Box(e.other()))).toList();
        dim = client.world.getRegistryKey().getValue().toString();
        ticks = WhereIsItClient.config.highlightSeconds * 20;
        client.player.sendMessage(message, true);
        deferred = client.currentScreen != null ? message : null;
        overlay = deferred;
        overlayUntil = System.currentTimeMillis() + 2500;
    }

    public static void clear() {
        boxes = List.of();
        deferred = null;
        overlay = null;
        ticks = 0;
    }

    public static void tick(MinecraftClient client) {
        if (client.player == null || client.isPaused()) return;
        if (client.currentScreen == null && deferred != null) {
            client.player.sendMessage(deferred, true);
            deferred = null;
        }
        if (ticks > 0 && (client.currentScreen == null || !WhereIsItClient.config.pauseTimerInScreens)) ticks--;
    }

    /** Drawn over the open screen, above items and tooltips. */
    public static void renderOverlay(DrawContext context) {
        if (overlay == null || System.currentTimeMillis() > overlayUntil) return;
        TextRenderer font = MinecraftClient.getInstance().textRenderer;
        int mid = context.getScaledWindowWidth() / 2, half = font.getWidth(overlay) / 2 + 5;
        context.getMatrices().push();
        context.getMatrices().translate(0, 0, 500);
        context.fill(mid - half, 4, mid + half, 19, 0xD0000000);
        context.drawCenteredTextWithShadow(font, overlay, mid, 8, 0xFFFFFF);
        context.getMatrices().pop();
    }

    /** Dot on the XP bar: left/right of where you're looking, pinned to the ends if behind. */
    public static void renderHud(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!WhereIsItClient.config.xpLocator || ticks <= 0 || boxes.isEmpty() || client.player == null || client.world == null
                || client.options.hudHidden
                || !client.world.getRegistryKey().getValue().toString().equals(dim)) return;
        Vec3d to = boxes.get(0).getCenter().subtract(client.player.getLerpedPos(tickDelta));
        float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        float rel = MathHelper.wrapDegrees(yaw - client.player.getYaw(tickDelta));
        int offset = Math.abs(rel) < 10 ? 0 : Math.round(MathHelper.clamp(rel, -90, 90) / 90f * 88);
        int x = context.getScaledWindowWidth() / 2 + offset;
        int y = context.getScaledWindowHeight() - 29; // XP bar top
        context.fill(x - 3, y - 1, x + 4, y + 6, 0xFF000000);
        context.fill(x - 2, y, x + 3, y + 5, WhereIsItClient.config.differentColours ? 0xFF55FF55 : 0xFF60C0FF);
    }

    public static void render(WorldRenderContext ctx) {
        if (ticks <= 0 || boxes.isEmpty()
                || !ctx.world().getRegistryKey().getValue().toString().equals(dim)) return;

        float fade = Math.min(1f, ticks / (float) Math.max(1, WhereIsItClient.config.fadeSeconds * 20));
        float wave = 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 250.0); // 0..1
        MatrixStack matrices = ctx.matrixStack();
        Vec3d cam = ctx.camera().getPos();
        float fogStart = RenderSystem.getShaderFogStart();
        RenderSystem.setShaderFogStart(Float.MAX_VALUE);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getRenderTypeLinesProgram);
        RenderSystem.lineWidth(3f);

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        buffer.begin(VertexFormat.DrawMode.LINES, VertexFormats.LINES);
        for (int i = 0; i < boxes.size(); i++) { // boxes are nearest-first
            boolean colours = WhereIsItClient.config.differentColours;
            boolean green = colours && i == 0;
            boolean red = colours && WhereIsItClient.config.redFurthest && i > 0 && i == boxes.size() - 1;
            int dark = green ? 0x00A030 : red ? 0xB00000 : 0x1040C0;
            int light = green ? 0x80FF80 : red ? 0xFF7070 : 0x60C0FF;
            float r = mix(dark >> 16, light >> 16, wave), g = mix(dark >> 8, light >> 8, wave), bl = mix(dark, light, wave);
            Box local = boxes.get(i).offset(-cam.x, -cam.y, -cam.z);
            WorldRenderer.drawBox(matrices, buffer, local.expand(0.01), r, g, bl, fade);
            WorldRenderer.drawBox(matrices, buffer, local.expand(0.06), r, g, bl, fade * (0.2f + 0.3f * wave)); // halo
        }
        tessellator.draw();

        RenderSystem.lineWidth(1f);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.setShaderFogStart(fogStart);
    }

    private static float mix(int a, int b, float t) {
        return MathHelper.lerp(t, a & 255, b & 255) / 255f;
    }
}
