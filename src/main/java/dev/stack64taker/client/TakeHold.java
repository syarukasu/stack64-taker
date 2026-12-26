package dev.stack64taker.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

import dev.stack64taker.LongStackBridge;
import dev.stack64taker.Stack64Taker;
import dev.stack64taker.TakeAmounts;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * 取り出しキーを押してから離すまでの操作。
 * すぐ離せば設定数を取り、押したままホイールや数字で個数を変えられる。
 * 押している間は取る分をカーソルに描くだけで、実際に取るのは離した時の一度だけ。
 */
@Mod.EventBusSubscriber(modid = Stack64Taker.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class TakeHold {
    /** 短押しで説明がちらつかないよう、これより長く押した時だけ表示する。 */
    private static final long SHOW_AFTER_MILLIS = 200L;
    /** 操作方法は、何もせずに待っている時だけ出す。 */
    private static final long HELP_AFTER_MILLIS = 1000L;
    private static final int MAX_TYPED_LENGTH = 23;
    private static final int LIFT = 12;

    /** 押している間に止めたボタン。離した側だけが画面に届かないようにする。 */
    private static final Set<Integer> SWALLOWED_BUTTONS = new HashSet<>();

    private static TakeHold current;
    private static boolean renderingAmount;

    private final AbstractContainerScreen<?> screen;
    private final ItemStack item;
    private final LongSupplier available;
    private final LongConsumer take;
    private final long startedAt = Util.getMillis();
    private long amount = Stack64TakerClientConfig.getTakeAmount();
    private String typed = "";
    private double scrolled;
    private boolean changed;

    private TakeHold(AbstractContainerScreen<?> screen, ItemStack item, LongSupplier available, LongConsumer take) {
        this.screen = screen;
        this.item = item;
        this.available = available;
        this.take = take;
    }

    /**
     * 別のアイテムを持っていれば何も取れないので始めない。キーの自動リピートでは、始まっている操作を続ける。
     *
     * @param item 取るアイテム。個数は問わない
     * @param available 今そこにある個数。押している間にも変わる
     */
    public static void begin(AbstractContainerScreen<?> screen, ItemStack item, LongSupplier available, LongConsumer take) {
        ItemStack carried = screen.getMenu().getCarried();
        if (active(screen) == null && (carried.isEmpty() || ItemStack.isSameItemSameTags(carried, item))) {
            current = new TakeHold(screen, item.copyWithCount(1), available, take);
        }
    }

    /** 今離したら実際に取れる個数。 */
    private long obtainable(long requested) {
        long room = LongStackBridge.cursorLimit(item) - LongStackBridge.total(screen.getMenu().getCarried());
        return Math.max(0L, Math.min(requested, Math.min(available.getAsLong(), room)));
    }

    /** 画面が変わっていれば、残っている操作は捨てる。 */
    private static TakeHold active(Screen screen) {
        if (current != null && current.screen != screen) {
            current = null;
        }
        return current;
    }

    private OptionalLong amount() {
        return typed.isEmpty() ? OptionalLong.of(amount) : TakeAmounts.parse(typed);
    }

    private void type(char character) {
        if (typed.length() < MAX_TYPED_LENGTH) {
            typed += character;
            changed = true;
        }
    }

    private void scroll(double delta) {
        OptionalLong start = amount();
        // 細かい値を返すホイールやタッチパッドでは、1目盛り分たまるまで動かさない。
        scrolled += delta;
        int notches = (int) scrolled;
        scrolled -= notches;
        if (notches == 0 || start.isEmpty()) {
            return;
        }
        // 見えている数から動かし、在庫で止める。設定数が在庫より大きくても空回りしない。
        long most = obtainable(Long.MAX_VALUE);
        if (most <= 0L) {
            return;
        }
        long factor = Screen.hasShiftDown() ? 10L : 2L;
        long result = Math.min(start.getAsLong(), most);
        for (int i = Math.abs(notches); i > 0; i--) {
            if (notches > 0) {
                result = Math.min(TakeAmounts.multiply(result, factor), most);
            } else if (result == most) {
                // 全部から下げる時は、半端な数の半分ではなく切りのよい数にする。
                result = TakeAmounts.powerBelow(result, factor);
            } else {
                result = TakeAmounts.divide(result, factor);
            }
        }
        amount = result;
        typed = "";
        changed = true;
    }

    private static void release() {
        TakeHold hold = current;
        current = null;
        // 「2^」のような途中の入力では何も取らない。
        hold.amount().ifPresent(result -> {
            if (hold.changed) {
                Stack64TakerClientConfig.setTakeAmount(result);
            }
            hold.take.accept(result);
        });
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onScroll(ScreenEvent.MouseScrolled.Pre event) {
        TakeHold hold = active(event.getScreen());
        if (hold != null) {
            hold.scroll(event.getScrollDelta());
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
        SWALLOWED_BUTTONS.remove(event.getButton());
        // 押している間に他のボタンでスロットを動かさない。右クリックは取り消し。
        if (active(event.getScreen()) != null && !Stack64TakerKeyMappings.isTakeAmountMouseAction(event.getButton())) {
            if (event.getButton() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                current = null;
            }
            SWALLOWED_BUTTONS.add(event.getButton());
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMouseReleased(ScreenEvent.MouseButtonReleased.Pre event) {
        if (SWALLOWED_BUTTONS.remove(event.getButton())) {
            event.setCanceled(true);
            return;
        }
        if (active(event.getScreen()) != null && Stack64TakerKeyMappings.isTakeAmountMouseAction(event.getButton())) {
            release();
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onKeyReleased(ScreenEvent.KeyReleased.Pre event) {
        if (active(event.getScreen()) != null
                && Stack64TakerKeyMappings.isTakeAmountKeyAction(event.getKeyCode(), event.getScanCode())) {
            release();
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onKeyPressed(ScreenEvent.KeyPressed.Pre event) {
        TakeHold hold = active(event.getScreen());
        if (hold == null) {
            return;
        }
        // 数字キーのホットバー交換など、画面側の操作は全て止める。
        event.setCanceled(true);
        int key = event.getKeyCode();
        if (Stack64TakerKeyMappings.isTakeAmountKeyAction(key, event.getScanCode())) {
            return;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            current = null;
        } else if (key == GLFW.GLFW_KEY_BACKSPACE && !hold.typed.isEmpty()) {
            hold.typed = hold.typed.substring(0, hold.typed.length() - 1);
        } else if (key >= GLFW.GLFW_KEY_0 && key <= GLFW.GLFW_KEY_9 && !Screen.hasShiftDown()) {
            hold.type((char) ('0' + key - GLFW.GLFW_KEY_0));
        } else if (key >= GLFW.GLFW_KEY_KP_0 && key <= GLFW.GLFW_KEY_KP_9) {
            hold.type((char) ('0' + key - GLFW.GLFW_KEY_KP_0));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onCharTyped(ScreenEvent.CharacterTyped.Pre event) {
        TakeHold hold = active(event.getScreen());
        if (hold != null) {
            // ^の位置は配列で違うため、キーではなく文字で受け取る。
            if (event.getCodePoint() == '^') {
                hold.type('^');
            }
            event.setCanceled(true);
        }
    }

    private boolean isShown() {
        return changed || Util.getMillis() - startedAt >= SHOW_AFTER_MILLIS;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTooltip(RenderTooltipEvent.Pre event) {
        // 個数表示とアイテムの説明を重ねない。
        if (!renderingAmount && current != null && current.screen == Minecraft.getInstance().screen && current.isShown()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onRender(ScreenEvent.Render.Post event) {
        TakeHold hold = active(event.getScreen());
        if (hold == null) {
            return;
        }
        hold.renderCursor(event.getGuiGraphics(), event.getMouseX(), event.getMouseY());
        if (!hold.isShown()) {
            return;
        }
        List<Component> lines = new ArrayList<>();
        hold.describe(lines);
        if (!hold.changed && Util.getMillis() - hold.startedAt >= HELP_AFTER_MILLIS) {
            for (String help : List.of("scroll", "type", "release")) {
                lines.add(Component.translatable("screen.stack64_taker.hold." + help).withStyle(ChatFormatting.GRAY));
            }
        }
        renderingAmount = true;
        try {
            event.getGuiGraphics().renderTooltip(
                    Minecraft.getInstance().font, lines, Optional.empty(), event.getMouseX(), event.getMouseY());
        } finally {
            renderingAmount = false;
        }
    }

    /** 既に持っている分と合わせた数を、下のスロットの数字と重ならないよう少し持ち上げて描く。 */
    private void renderCursor(GuiGraphics graphics, int mouseX, int mouseY) {
        long taken = obtainable(amount().orElse(0L));
        if (taken <= 0L) {
            return;
        }
        ItemStack stack = item.copy();
        LongStackBridge.grow(stack, taken + LongStackBridge.total(screen.getMenu().getCarried()) - 1L);
        graphics.pose().pushPose();
        // バニラがカーソルのアイテムを描く高さ。すぐ後に描く説明はこれより手前になる。
        graphics.pose().translate(0.0F, 0.0F, 232.0F);
        graphics.renderItem(stack, mouseX - 8, mouseY - 8 - LIFT);
        graphics.renderItemDecorations(Minecraft.getInstance().font, stack, mouseX - 8, mouseY - 8 - LIFT);
        graphics.pose().popPose();
    }

    private void describe(List<Component> lines) {
        OptionalLong result = amount();
        if (result.isEmpty()) {
            lines.add(Component.literal(typed + "_").withStyle(ChatFormatting.RED));
            return;
        }
        long value = result.getAsLong();
        String text = String.format(Locale.ROOT, "%,d", value);
        if (typed.indexOf('^') >= 0) {
            text = typed + " = " + text;
        } else if (value >= 1024L && Long.bitCount(value) == 1) {
            text += " (2^" + Long.numberOfTrailingZeros(value) + ")";
        }
        lines.add(Component.translatable("screen.stack64_taker.hold.amount", text).withStyle(ChatFormatting.YELLOW));
        long obtainable = obtainable(value);
        if (obtainable < value) {
            lines.add(number("screen.stack64_taker.hold.obtainable", obtainable).withStyle(ChatFormatting.GOLD));
        }
        long carried = LongStackBridge.total(screen.getMenu().getCarried());
        if (carried > 0L) {
            lines.add(number("screen.stack64_taker.hold.total", carried + obtainable).withStyle(ChatFormatting.WHITE));
        }
    }

    private static MutableComponent number(String key, long number) {
        return Component.translatable(key, String.format(Locale.ROOT, "%,d", number));
    }
}
