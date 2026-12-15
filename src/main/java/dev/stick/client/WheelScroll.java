package dev.stick.client;

import java.util.Objects;

/** Convert discrete wheel notches and high-resolution gestures into bounded logical pixels. */
final class WheelScroll {
    private static final double PIXELS_PER_NOTCH=25.0;
    private static final double MAX_PIXELS_PER_EVENT=250.0;
    private Object viewport;
    private double fraction;
    private int direction;

    int pixels(Object target,double vertical) {
        if(!Double.isFinite(vertical) || vertical==0) return 0;
        int nextDirection=vertical<0 ? 1 : -1;
        if(!Objects.equals(viewport,target) || direction!=nextDirection) fraction=0;
        viewport=target;
        direction=nextDirection;
        double total=Math.min(Math.abs(vertical)*PIXELS_PER_NOTCH,MAX_PIXELS_PER_EVENT)+fraction;
        int whole=(int)total;
        fraction=total-whole;
        return nextDirection*whole;
    }

    void reset() {
        viewport=null;
        fraction=0;
        direction=0;
    }
}
