package dev.stack64taker;

import java.math.BigInteger;
import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 取り出し数の入力(5000、5,000、2^40)をlongへ変換する。 */
public final class TakeAmounts {
    private static final Pattern POWER = Pattern.compile("(\\d{1,19})\\^(\\d{1,3})");
    private static final Pattern NUMBER = Pattern.compile("\\d{1,40}");
    private static final BigInteger MAX = BigInteger.valueOf(Long.MAX_VALUE);

    private TakeAmounts() {
    }

    /** 1以上の数として読めなければ空。longを超える値(2^63以上)はlongの最大値にする。 */
    public static OptionalLong parse(String text) {
        if (text == null) {
            return OptionalLong.empty();
        }
        String plain = text.replaceAll("[,\\s]", "");
        BigInteger value;
        Matcher power = POWER.matcher(plain);
        if (power.matches()) {
            value = new BigInteger(power.group(1)).pow(Integer.parseInt(power.group(2)));
        } else if (NUMBER.matcher(plain).matches()) {
            value = new BigInteger(plain);
        } else {
            return OptionalLong.empty();
        }
        return value.signum() > 0 ? OptionalLong.of(value.min(MAX).longValue()) : OptionalLong.empty();
    }

    /** longを超える場合はlongの最大値にする。 */
    public static long multiply(long amount, long factor) {
        return amount > Long.MAX_VALUE / factor ? Long.MAX_VALUE : amount * factor;
    }

    /** 端数は切り捨て、1未満にはしない。 */
    public static long divide(long amount, long divisor) {
        return Math.max(1L, amount / divisor);
    }

    /** amountより小さい最大のbaseの累乗。1未満にはしない。 */
    public static long powerBelow(long amount, long base) {
        long power = 1L;
        while (power <= (amount - 1L) / base) {
            power *= base;
        }
        return power;
    }
}
