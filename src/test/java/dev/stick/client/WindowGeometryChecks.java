package dev.stick.client;

import dev.stick.client.WindowGeometry.Bounds;
import java.util.Random;

public final class WindowGeometryChecks {
    public static void main(String[] args) {
        var base = new Bounds(50, 40, 100, 70);
        equal(new Bounds(50, 40, 100, 70), WindowGeometry.centered(100, 70, 32, 24, 200, 150));
        equal(new Bounds(4, 76, 100, 70), WindowGeometry.move(base, -999, 999, 32, 24, 200, 150));
        equal(new Bounds(50, 40, 146, 106), WindowGeometry.resize(base, 999, 999, 32, 24, 200, 150));
        equal(new Bounds(50, 40, 32, 24), WindowGeometry.resize(base, -999, -999, 32, 24, 200, 150));
        equal(new Bounds(65, 50, 100, 70), WindowGeometry.move(base, 15, 10, 32, 24, 200, 150));
        equal(new Bounds(50, 40, 75, 58), WindowGeometry.resize(base, -25, -12, 32, 24, 200, 150));
        equal(new Bounds(4, 4, 82, 62), WindowGeometry.fit(base, 32, 24, 90, 70));
        equal(new Bounds(0, 0, 9, 3), WindowGeometry.centered(100, 70, 32, 24, 9, 3));
        equal(new Bounds(0, 0, 0, 0), WindowGeometry.fit(base, 32, 24, 0, -3));
        equal(new Bounds(4, 76, 100, 70), WindowGeometry.move(base, Integer.MIN_VALUE, Integer.MAX_VALUE, 32, 24, 200, 150));
        equal(new Bounds(50, 40, 146, 24), WindowGeometry.resize(base, Integer.MAX_VALUE, Integer.MIN_VALUE, 32, 24, 200, 150));

        var edited = new Bounds(105, 50, 80, 60);
        equal(base, WindowGeometry.restore(edited, 100, 70, 32, 24, 200, 150, true, true));
        equal(new Bounds(60, 45, 80, 60), WindowGeometry.restore(edited, 100, 70, 32, 24, 200, 150, true, false));
        equal(new Bounds(105, 50, 91, 70), WindowGeometry.restore(edited, 100, 70, 32, 24, 200, 150, false, true));
        equal(edited, WindowGeometry.restore(edited, 100, 70, 32, 24, 200, 150, false, false));
        equal(new Bounds(0, 0, 9, 3), WindowGeometry.restore(edited, 100, 70, 32, 24, 9, 3, true, true));

        var random = new Random(0x571cL);
        for (int i = 0; i < 2048; i++) {
            int w = random.nextInt(2048), h = random.nextInt(2048);
            int minW = random.nextInt(512), minH = random.nextInt(512);
            int dx = random.nextInt(), dy = random.nextInt();
            var dirty = new Bounds(random.nextInt(), random.nextInt(), random.nextInt(), random.nextInt());
            var fitted = WindowGeometry.fit(dirty, minW, minH, w, h);
            var moved = WindowGeometry.move(fitted, dx, dy, minW, minH, w, h);
            var resized = WindowGeometry.resize(fitted, dx, dy, minW, minH, w, h);
            within(fitted, w, h, minW, minH);
            within(moved, w, h, minW, minH);
            within(resized, w, h, minW, minH);
            var restored = WindowGeometry.restore(moved, 110, 75, minW, minH, w, h, true, true);
            equal(WindowGeometry.centered(110, 75, minW, minH, w, h), restored);
            equal(restored, WindowGeometry.restore(restored, 110, 75, minW, minH, w, h, true, true));
            equal(fitted, WindowGeometry.fit(fitted, minW, minH, w, h));
            if (resized.x() != fitted.x() || resized.y() != fitted.y())
                throw new AssertionError("Resize moved its anchor");
            if (moved.width() != fitted.width() || moved.height() != fitted.height())
                throw new AssertionError("Move changed the size");
        }
        System.out.println("STICK window geometry checks passed (16 exact examples, 2048 bounded move/resize/restore cases)");
    }

    private static void within(Bounds b, int w, int h, int minW, int minH) {
        if (b.x() < 0 || b.y() < 0 || b.width() < Math.min(w, Math.max(1, minW))
                || b.height() < Math.min(h, Math.max(1, minH))
                || b.x() + b.width() > w || b.y() + b.height() > h)
            throw new AssertionError("Window exceeds its viewport or falls below usable minimum: " + b);
    }

    private static void equal(Bounds expected, Bounds actual) {
        if (!expected.equals(actual))
            throw new AssertionError("Expected " + expected + " but was " + actual);
    }
}
