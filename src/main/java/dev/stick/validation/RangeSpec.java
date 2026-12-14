package dev.stick.validation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.regex.Pattern;

/** Internal, Minecraft-independent contract shared by widget rendering and sample validation. */
public record RangeSpec(BigDecimal min, BigDecimal step, int steps, int selected, String suffix) {
    private static final Pattern DECIMAL = Pattern.compile("-?[0-9]{1,9}(?:\\.[0-9]{1,6})?");
    private static final int MAX_STEPS = 10_000;

    /** Diagnostic text must remain static; editor reports never echo authored numeric values or labels. */
    public static final class Invalid extends IllegalArgumentException {
        private final String attribute;

        private Invalid(String attribute, String message) {
            super(message);
            this.attribute = attribute;
        }

        public String attribute() { return attribute; }
    }

    public static RangeSpec read(Map<String, String> attrs) {
        BigDecimal min = decimal(attrs.get("min"), "min");
        BigDecimal max = decimal(attrs.get("max"), "max");
        BigDecimal step = decimal(attrs.getOrDefault("step", "1"), "step");
        BigDecimal value = decimal(attrs.get("value"), "value");
        if (min.compareTo(max) >= 0)
            throw new Invalid("max", "range-field max must be greater than min");
        if (step.signum() <= 0)
            throw new Invalid("step", "range-field step must be positive");
        BigDecimal span = max.subtract(min);
        BigDecimal[] division = span.divideAndRemainder(step);
        if (division[1].signum() != 0 || division[0].compareTo(BigDecimal.valueOf(MAX_STEPS)) > 0)
            throw new Invalid("step", "range-field requires 1–10000 whole steps between min and max");
        int steps = division[0].intValueExact();
        int selected = value.max(min).min(max).subtract(min).divide(step, 0, RoundingMode.HALF_UP).intValueExact();
        String suffix = attrs.getOrDefault("suffix", "");
        if (suffix.length() > 16 || suffix.codePoints().anyMatch(Character::isISOControl))
            throw new Invalid("suffix", "range-field suffix must be at most 16 characters, with no control characters");
        String label = attrs.get("label");
        if (label == null || label.isBlank() || label.length() > 1024)
            throw new Invalid("label", "range-field requires a readable label");
        return new RangeSpec(min, step, steps, selected, suffix);
    }

    private static BigDecimal decimal(String raw, String name) {
        if (raw == null || raw.length() > 17 || !DECIMAL.matcher(raw).matches())
            throw new Invalid(name, "range-field " + name + " requires a plain decimal (up to 9 integer and 6 fractional digits)");
        return new BigDecimal(raw);
    }

    public int snap(double fraction) {
        if (!Double.isFinite(fraction)) throw new IllegalArgumentException("Non-finite range gesture");
        return (int) Math.round(Math.clamp(fraction, 0.0, 1.0) * steps);
    }

    public String number(int index) {
        if (index < 0 || index > steps) throw new IllegalArgumentException("Invalid range index");
        return min.add(step.multiply(BigDecimal.valueOf(index))).stripTrailingZeros().toPlainString();
    }
}
