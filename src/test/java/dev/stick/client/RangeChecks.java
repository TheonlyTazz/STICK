package dev.stick.client;

import dev.stick.template.TemplateEngine;
import dev.stick.validation.RangeSpec;
import dev.stick.tool.BindingLint;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RangeChecks {
    public static void main(String[] args) {
        var timeout = spec("5","300","1","25");
        eq(295, timeout.steps());
        eq(20, timeout.selected());
        eq("25", timeout.number(timeout.selected()));
        eq("5", timeout.number(timeout.snap(-1)));
        eq("300", timeout.number(timeout.snap(1.5)));
        for (int i = 0; i <= timeout.steps(); i++) {
            eq(i, timeout.snap((double) i / timeout.steps()));
            eq(Integer.toString(i + 5), timeout.number(i));
        }
        var speed = spec("0.1","4","0.1","0.35");
        eq(39, speed.steps());
        eq("0.4", speed.number(speed.selected()));
        for (int i = 0; i <= speed.steps(); i++) {
            eq(i, speed.snap((double) i / speed.steps()));
            eq(0, new BigDecimal(speed.number(i)).compareTo(BigDecimal.valueOf(i + 1L, 1)));
        }
        var wide = spec("-0.005","0.005","0.000001","0.000000");
        eq("0", wide.number(wide.selected()));
        int last = -1;
        for (int i = 0; i <= 20_000; i++) {
            int v = wide.snap(i / 20_000.0);
            if (v < last || v > 10_000) throw new AssertionError("Nonmonotonic grid at " + i);
            last = v;
        }
        eq("0.005", wide.number(last));
        eq(0, spec("5","300","1","-1").selected());
        eq(295, spec("5","300","1","301").selected());
        rejects(() -> spec("5","5","1","5"));
        rejects(() -> spec("5","6","0","5"));
        rejects(() -> spec("1","4","2","1"));
        rejects(() -> spec("0","10001","1","1"));
        rejects(() -> spec("0","4","1","1e1"));
        rejects(() -> spec("0","4","1","NaN"));
        rejects(() -> spec("0","4","1","x".repeat(1024)));
        rejects(() -> spec("-1000000000","0","1","0"));
        rejects(() -> wide.snap(Double.NaN));
        rejects(() -> wide.number(-1));
        rejects(() -> RangeSpec.read(Map.of("min","0","max","1","value","0","suffix","bad\n")));
        WidgetTextKeys.validate("range-field", Map.of("label","Speed","label-key","demo.speed",
                "help","Adjust speed","help-key","demo.adjust"), "", false);
        var report = BindingLint.check(new TemplateEngine(id -> "<panel><range-field key=\"speed\" model=\"speeed\" min=\"0\" max=\"4\" value=\"1\" label=\"Speed\" /></panel>"),
                "stick:range", new BindingLint.Bindings(Set.of(),Set.of("speed"),Set.of(),Set.of()),
                List.of(new BindingLint.Sample("default",Map.of())));
        eq(1, report.problems().size());
        eq("model", report.problems().getFirst().attribute());
        eq("speed", report.problems().getFirst().suggestion());
        System.out.println("Range checks: exact integer/decimal stepping, 20,001 pointer samples, authored bounds and model diagnostics");
    }

    private static RangeSpec spec(String min,String max,String step,String value) {
        return RangeSpec.read(Map.of("min",min,"max",max,"step",step,"value",value,"label","Amount"));
    }

    private static void eq(Object expected,Object actual) {
        if (!expected.equals(actual)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }

    private static void rejects(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Expected invalid range");
    }
}
