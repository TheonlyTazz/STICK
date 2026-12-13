package dev.stick.client;

/** Fallback colors, used only when a resolved stylesheet does not set the property. */
record ControlPalette(int fill,int outline,int ink) {
    private static final int PAPER=0xfff5efff, EDGE=0xff423955;
    private static final ControlPalette DEFAULT=new ControlPalette(0,EDGE,PAPER);
    private static final ControlPalette BUTTON=new ControlPalette(0xff302942,EDGE,PAPER);
    private static final ControlPalette CHECKED_BUTTON=new ControlPalette(0xff493950,0xff977544,PAPER);
    private static final ControlPalette FIELD=new ControlPalette(0xff171322,EDGE,PAPER);
    private static final ControlPalette DISABLED_BUTTON=new ControlPalette(0xff211d2a,0xff3a3345,0xffaaa0b9);
    private static final ControlPalette DISABLED_FIELD=new ControlPalette(0xff211d2a,0xff3a3345,0xffaaa0b9);

    static ControlPalette forWidget(boolean button,boolean field,boolean disabled) {
        return forWidget(button,field,disabled,false);
    }

    static ControlPalette forWidget(boolean button,boolean field,boolean disabled,boolean checked) {
        if(button)return disabled ? DISABLED_BUTTON : checked ? CHECKED_BUTTON : BUTTON;
        if(field)return disabled ? DISABLED_FIELD : FIELD;
        return DEFAULT;
    }
}
