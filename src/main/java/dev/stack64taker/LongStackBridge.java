package dev.stack64taker;

import java.lang.reflect.Method;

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

    static {
        Method total = null;
        Method limit = null;
        Method grow = null;
        Method split = null;
        try {
            Class<?> longStacks = Class.forName("portb.biggerstacks.longstack.LongStacks");
            total = longStacks.getMethod("total", ItemStack.class);
            limit = longStacks.getMethod("limit", ItemStack.class);
            grow = longStacks.getMethod("grow", ItemStack.class, long.class);
            split = longStacks.getMethod("split", ItemStack.class, long.class);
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

    public static ItemStack split(ItemStack stack, long amount) {
        return isAvailable()
                ? (ItemStack) call(SPLIT, stack, amount)
                : stack.split((int) Math.min(amount, Integer.MAX_VALUE));
    }

    private static Object call(Method method, Object... arguments) {
        try {
            return method.invoke(null, arguments);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Bigger Stacks Long call failed", exception);
        }
    }
}
