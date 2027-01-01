package dev.whereisit;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.function.IntConsumer;

public final class SettingsScreen extends Screen {
    private final Screen parent;
    private CyclingButtonWidget<Boolean> redToggle;
    private ButtonWidget keyButton;
    private boolean listening;

    public SettingsScreen(Screen parent) {
        super(Text.translatable("whereisit.settings.title"));
        this.parent = parent;
    }

    private int top() {
        return Math.max(18, height / 2 - 110);
    }

    @Override
    protected void init() {
        Config c = WhereIsItClient.config;
        int x = width / 2 - 100, y = top();

        addDrawableChild(new IntSlider(x, y, "max", 1, 10, c.maxHighlights, v -> {
            c.maxHighlights = v;
            redToggle.active = c.differentColours && v >= 2;
        }));
        addDrawableChild(toggle(x, y + 22, "colours", c.differentColours, v -> {
            c.differentColours = v;
            redToggle.active = v && c.maxHighlights >= 2;
        }));
        redToggle = addDrawableChild(toggle(x, y + 44, "red", c.redFurthest, v -> c.redFurthest = v));
        redToggle.active = c.differentColours && c.maxHighlights >= 2;
        addDrawableChild(new IntSlider(x, y + 66, "duration", 1, 60, c.highlightSeconds, v -> c.highlightSeconds = v));
        addDrawableChild(new IntSlider(x, y + 88, "fade", 0, 10, c.fadeSeconds, v -> c.fadeSeconds = v));
        addDrawableChild(toggle(x, y + 110, "persist", c.persist, v -> {
            c.persist = v;
            Memory.sync();
        }));
        addDrawableChild(toggle(x, y + 132, "pause", c.pauseTimerInScreens, v -> c.pauseTimerInScreens = v));
        addDrawableChild(toggle(x, y + 154, "locator", c.xpLocator, v -> c.xpLocator = v));
        keyButton = addDrawableChild(ButtonWidget.builder(keyLabel(), b -> {
            listening = true;
            b.setMessage(Text.translatable("whereisit.settings.press_key"));
        }).dimensions(x, y + 176, 200, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("gui.done"), b -> close())
                .dimensions(x, y + 200, 200, 20).build());
    }

    private CyclingButtonWidget<Boolean> toggle(int x, int y, String key, boolean initial,
                                                java.util.function.Consumer<Boolean> setter) {
        return CyclingButtonWidget.onOffBuilder(initial).build(x, y, 200, 20,
                Text.translatable("whereisit.settings." + key), (button, value) -> {
                    setter.accept(value);
                    WhereIsItClient.config.save();
                });
    }

    private Text keyLabel() {
        return Text.translatable("whereisit.settings.key", WhereIsItClient.findKey.getBoundKeyLocalizedText());
    }

    /** Writes to the same KeyBinding vanilla Controls uses, so the two stay in sync. */
    private void bind(InputUtil.Key key) {
        client.options.setKeyCode(WhereIsItClient.findKey, key);
        KeyBinding.updateKeysByCode();
        listening = false;
        keyButton.setMessage(keyLabel());
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!listening) return super.keyPressed(keyCode, scanCode, modifiers);
        bind(keyCode == GLFW.GLFW_KEY_ESCAPE ? InputUtil.UNKNOWN_KEY : InputUtil.fromKeyCode(keyCode, scanCode));
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!listening) return super.mouseClicked(mouseX, mouseY, button);
        bind(InputUtil.Type.MOUSE.createFromCode(button));
        return true;
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, top() - 12, 0xFFFFFF);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    private static final class IntSlider extends SliderWidget {
        private final String key;
        private final int min, max;
        private final IntConsumer setter;
        private int current;

        IntSlider(int x, int y, String key, int min, int max, int initial, IntConsumer setter) {
            super(x, y, 200, 20, Text.empty(), Math.max(0, Math.min(1, (initial - min) / (double) (max - min))));
            this.key = key;
            this.min = min;
            this.max = max;
            this.setter = setter;
            this.current = initial;
            updateMessage();
        }

        private int intValue() {
            return min + (int) Math.round(value * (max - min));
        }

        @Override
        protected void updateMessage() {
            setMessage(Text.translatable("whereisit.settings." + key, intValue()));
        }

        @Override
        protected void applyValue() {
            int v = intValue();
            if (v == current) return; // only write the file on real changes
            current = v;
            setter.accept(v);
            WhereIsItClient.config.save();
        }
    }
}
