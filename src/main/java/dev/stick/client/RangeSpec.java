package dev.stick.client;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.regex.Pattern;

/** A finite decimal grid from authored minimum to maximum. No floating-point text reaches the controller. */
record RangeSpec(BigDecimal min, BigDecimal step, int steps, int selected, String suffix) {
    private static final Pattern DECIMAL = Pattern.compile("-?[0-9]{1,9}(?:\\.[0-9]{1,6})?");
    private static final int MAX_STEPS = 10_000;

    static RangeSpec read(Map<String, String> attrs) {
        BigDecimal min = decimal(attrs.get("min"), "min");
        BigDecimal max = decimal(attrs.get("max"), "max");
        BigDecimal step = decimal(attrs.getOrDefault("step", "1"), "step");
        BigDecimal value = decimal(attrs.get("value"), "value");
        if (min.compareTo(max) >= 0 || step.signum() <= 0)
            throw new IllegalArgumentException("range-field requires min < max and a positive step");
        BigDecimal span = max.subtract(min);
        BigDecimal[] division = span.divideAndRemainder(step);
        if (division[1].signum() != 0 || division[0].compareTo(BigDecimal.valueOf(MAX_STEPS)) > 0)
            throw new IllegalArgumentException("range-field requires 1–10000 whole steps between min and max");
        int steps = division[0].intValueExact();
        int selected = value.max(min).min(max).subtract(min).divide(step, 0, RoundingMode.HALF_UP).intValueExact();
        String suffix = attrs.getOrDefault("suffix", "");
        if (suffix.length() > 16 || suffix.codePoints().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("range-field suffix must be at most 16 characters, with no control characters");
        return new RangeSpec(min, step, steps, selected, suffix);
    }

    private static BigDecimal decimal(String raw, String name) {
        if (raw == null || raw.length() > 17 || !DECIMAL.matcher(raw).matches())
            throw new IllegalArgumentException("range-field " + name + " requires a plain decimal (up to 9 integer and 6 fractional digits)");
        return new BigDecimal(raw);
    }

    int snap(double fraction) {
        if (!Double.isFinite(fraction)) throw new IllegalArgumentException("Non-finite range gesture");
        return (int) Math.round(Math.clamp(fraction, 0.0, 1.0) * steps);
    }

    String number(int index) {
        if (index < 0 || index > steps) throw new IllegalArgumentException("Invalid range index");
        return min.add(step.multiply(BigDecimal.valueOf(index))).stripTrailingZeros().toPlainString();
    }
}
