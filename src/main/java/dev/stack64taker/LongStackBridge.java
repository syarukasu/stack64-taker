package dev.stack64taker;

import java.lang.reflect.Method;

import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.slf4j.LoggerFactory;

/**
 * Bigger Stacks Longが入っていれば、intを超える個数のItemStackを扱う。
 * 必須依存にしないため反射で呼び、無い環境では通常のint個数だけを使う。
 */
public final class LongStackBridge {
    /** ItemStack.getCount()で安全に扱える最大数。2つ足してもintを超えない。 */
    public static final int MAX_INT_STACK = 1_073_741_823;

    private static final Method TOTAL;
    private static final Method LIMIT;
    private static final Method GROW;
    private static final Method SPLIT;
    /** Bigger Stacks Long 1.1.0から。 */
    private static final Method TAKE;

    static {
        Method total = null;
        Method limit = null;
        Method grow = null;
        Method split = null;
        Method take = null;
        try {
            Class<?> longStacks = Class.forName("portb.biggerstacks.longstack.LongStacks");
            total = longStacks.getMethod("total", ItemStack.class);
            limit = longStacks.getMethod("limit", ItemStack.class);
            grow = longStacks.getMethod("grow", ItemStack.class, long.class);
            split = longStacks.getMethod("split", ItemStack.class, long.class);
            take = findTake(longStacks);
        } catch (ClassNotFoundException absent) {
            // Bigger Stacks Longが無い環境。
        } catch (ReflectiveOperationException | LinkageError changed) {
            LoggerFactory.getLogger("Stack64Taker/LongStackBridge")
                    .warn("Bigger Stacks Long was found but its API does not match; amounts stay within int", changed);
        }
        // 一部だけ使うと個数が食い違うので、全部揃った時だけ有効にする。
        boolean complete = split != null;
        TOTAL = complete ? total : null;
        LIMIT = complete ? limit : null;
        GROW = complete ? grow : null;
        SPLIT = split;
        TAKE = take;
    }

    private static Method findTake(Class<?> longStacks) {
        try {
            return longStacks.getMethod("take", Slot.class, long.class);
        } catch (NoSuchMethodException older) {
            return null;
        }
    }

    private LongStackBridge() {
    }

    public static boolean isAvailable() {
        return SPLIT != null;
    }

    public static long total(ItemStack stack) {
        return isAvailable() ? (long) call(TOTAL, stack) : stack.getCount();
    }

    /** カーソルに持てる最大数。 */
    public static long cursorLimit(ItemStack stack) {
        return isAvailable() ? Math.max((long) call(LIMIT, stack), MAX_INT_STACK) : MAX_INT_STACK;
    }

    /** 呼出側がcursorLimitの範囲内であることを保証する。 */
    public static void grow(ItemStack stack, long amount) {
        if (isAvailable()) {
            call(GROW, stack, amount);
        } else {
            stack.grow(Math.toIntExact(amount));
        }
    }

    /**
     * スロットから取り出す。intを超えて入っているスロットには中身の写しを見せているものもあり、
     * getItem()を減らしても実物は減らないため、必ずBigger Stacks Long側の処理を通す。
     */
    public static ItemStack take(Slot slot, long amount) {
        ItemStack stack = slot.getItem();
        if (total(stack) <= stack.getCount()) {
            return slot.remove((int) Math.min(amount, stack.getCount()));
        }
        if (TAKE != null) {
            return (ItemStack) call(TAKE, slot, amount);
        }
        ItemStack taken = (ItemStack) call(SPLIT, stack, amount);
        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        }
        return taken;
    }

    private static Object call(Method method, Object... arguments) {
        try {
            return method.invoke(null, arguments);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Bigger Stacks Long call failed", exception);
        }
    }
}
