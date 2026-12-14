package dev.stick.client;

import java.util.Map;
import net.minecraft.network.chat.Component;

final class RangeDemo {
    private static String savedTimeout = "25", savedSpeed = "1";
    private String timeout = savedTimeout, speed = savedSpeed;
    private static final StickUi.Definition VIEW = new StickUi.Definition(
            Component.literal("STICK | Camera tuning"), "stick:demo/range", "stick:themes/stone");

    static void open() {
        var demo = new RangeDemo();
        StickUi.open(VIEW, new StickUi.Controller(demo::view, Map.of(
                "timeout", value -> demo.timeout = value, "speed", value -> demo.speed = value
        ), Map.of("save", arg -> {
            savedTimeout = demo.timeout;
            savedSpeed = demo.speed;
        }, "discard", arg -> {
            demo.timeout = savedTimeout;
            demo.speed = savedSpeed;
        })));
    }

    private Map<String, ?> view() {
        return Map.of("timeout", timeout, "speed", speed, "savedTimeout", savedTimeout, "savedSpeed", savedSpeed,
                "changed", !timeout.equals(savedTimeout) || !speed.equals(savedSpeed));
    }
}
