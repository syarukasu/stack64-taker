package dev.stack64taker.client;

import java.util.Locale;
import java.util.OptionalLong;
import java.util.function.LongUnaryOperator;

import org.lwjgl.glfw.GLFW;

import dev.stack64taker.Stack64Taker;
import dev.stack64taker.TakeAmounts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

public final class Stack64TakerAmountScreen extends Screen {
    private static final long[] AMOUNTS = {1, 16, 32, 64, 128, 256, 1024};
    private static final int[] EXPONENTS = {16, 20, 24, 30, 32, 40, 62};
    private static final int PRESET_WIDTH = 42;
    private static final int GAP = 4;
    private static final int ROW_WIDTH = (PRESET_WIDTH + GAP) * AMOUNTS.length - GAP;

    private final Screen parent;
    private EditBox amountBox;
    private Button saveButton;

    public Stack64TakerAmountScreen(Screen parent) {
        super(Component.translatable("screen.stack64_taker.amount.title"));
        this.parent = parent;
    }

    public static void open(Screen parent) {
        Minecraft.getInstance().setScreen(new Stack64TakerAmountScreen(parent));
    }

    private int top() {
        return height / 2 - 84;
    }

    @Override
    protected void init() {
        int centerX = width / 2;
        int left = centerX - ROW_WIDTH / 2;
        int top = top();
        // 画面サイズ変更でもinitは呼ばれるので、入力途中の値を残す。
        String typed = amountBox == null
                ? Long.toString(Stack64TakerClientConfig.getTakeAmount())
                : amountBox.getValue();

        amountBox = new EditBox(
                font,
                centerX - 80,
                top + 16,
                160,
                20,
                Component.translatable("screen.stack64_taker.amount.input"));
        amountBox.setMaxLength(26);
        amountBox.setFilter(value -> value.matches("[0-9,^]*"));
        amountBox.setResponder(value -> updateSaveButton());
        amountBox.setValue(typed);
        amountBox.moveCursorToEnd();
        amountBox.setHighlightPos(0);
        addRenderableWidget(amountBox);
        setInitialFocus(amountBox);

        for (int i = 0; i < AMOUNTS.length; i++) {
            addPreset(Long.toString(AMOUNTS[i]), left + i * (PRESET_WIDTH + GAP), top + 54, PRESET_WIDTH);
        }
        for (int i = 0; i < EXPONENTS.length; i++) {
            addPreset("2^" + EXPONENTS[i], left + i * (PRESET_WIDTH + GAP), top + 78, PRESET_WIDTH);
        }

        addWideButton(0, Component.literal("\u00f710"), button -> step(amount -> TakeAmounts.divide(amount, 10)));
        addWideButton(1, Component.literal("\u00f72"), button -> step(amount -> TakeAmounts.divide(amount, 2)));
        addWideButton(2, Component.literal("\u00d72"), button -> step(amount -> TakeAmounts.multiply(amount, 2)));
        addWideButton(3, Component.literal("\u00d710"), button -> step(amount -> TakeAmounts.multiply(amount, 10)));
        addWideButton(
                4,
                Component.translatable("screen.stack64_taker.amount.max"),
                button -> amountBox.setValue(Long.toString(Stack64Taker.MAX_TAKE_AMOUNT)));

        saveButton = addRenderableWidget(Button.builder(
                Component.translatable("screen.stack64_taker.amount.save"),
                button -> saveAndClose())
                .bounds(centerX - 82, top + 130, 80, 20)
                .build());
        addRenderableWidget(Button.builder(
                Component.translatable("gui.cancel"),
                button -> Minecraft.getInstance().setScreen(parent))
                .bounds(centerX + 2, top + 130, 80, 20)
                .build());
        updateSaveButton();
    }

    private void addPreset(String text, int x, int y, int buttonWidth) {
        addRenderableWidget(Button.builder(Component.literal(text), button -> amountBox.setValue(text))
                .bounds(x, y, buttonWidth, 20)
                .build());
    }

    /** 3段目の5等分ボタン。 */
    private void addWideButton(int column, Component label, Button.OnPress action) {
        int buttonWidth = (ROW_WIDTH - 4 * GAP) / 5;
        addRenderableWidget(Button.builder(label, action)
                .bounds((width - ROW_WIDTH) / 2 + column * (buttonWidth + GAP), top() + 102, buttonWidth, 20)
                .build());
    }

    private void step(LongUnaryOperator change) {
        TakeAmounts.parse(amountBox.getValue())
                .ifPresent(amount -> amountBox.setValue(Long.toString(change.applyAsLong(amount))));
    }

    private void updateSaveButton() {
        if (saveButton != null) {
            saveButton.active = TakeAmounts.parse(amountBox.getValue()).isPresent();
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            Minecraft.getInstance().setScreen(parent);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER
                || keyCode == GLFW.GLFW_KEY_KP_ENTER
                || Stack64TakerKeyMappings.isSetAmountKeyAction(keyCode, scanCode)
                || Stack64TakerKeyMappings.isTakeAmountKeyAction(keyCode, scanCode)) {
            saveAndClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (Stack64TakerKeyMappings.isSetAmountMouseAction(button)
                || Stack64TakerKeyMappings.isTakeAmountMouseAction(button)) {
            saveAndClose();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);

        int centerX = width / 2;
        int top = top();
        graphics.drawCenteredString(font, title, centerX, top, 0xFFFFFF);
        OptionalLong amount = TakeAmounts.parse(amountBox.getValue());
        if (amount.isPresent()) {
            graphics.drawCenteredString(font, String.format(Locale.ROOT, "= %,d", amount.getAsLong()), centerX, top + 41, 0xFFFFFF);
        } else {
            graphics.drawCenteredString(
                    font,
                    Component.translatable("screen.stack64_taker.amount.invalid"),
                    centerX,
                    top + 41,
                    0xFF5555);
        }
        int y = top + 156;
        for (FormattedCharSequence line : font.split(
                Component.translatable(
                        "screen.stack64_taker.amount.hint",
                        String.format(Locale.ROOT, "%,d", Stack64Taker.MAX_TAKE_AMOUNT)),
                ROW_WIDTH)) {
            graphics.drawCenteredString(font, line, centerX, y, 0xA0A0A0);
            y += font.lineHeight + 1;
        }
    }

    private void saveAndClose() {
        // 読めない入力のままでは閉じず、以前の設定も変えない。
        TakeAmounts.parse(amountBox.getValue()).ifPresent(amount -> {
            Stack64TakerClientConfig.setTakeAmount(amount);
            Minecraft.getInstance().setScreen(parent);
        });
    }
}
