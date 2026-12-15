package dev.stick.client;

public final class WindowColumnChecks {
    public static void main(String[] args) {
        var rows=new int[]{28,20,68,20};
        int fixed=8+8+3*6+28+20+20;
        for(int viewport=1;viewport<=250;viewport++) {
            var p=WindowColumn.fit(viewport,16,6,rows,2,20,16384,0);
            equal(p.height(0),28);
            equal(p.height(1),20);
            equal(p.height(3),20);
            equal(p.height(2),Math.max(20,viewport-fixed));
            equal(p.contentHeight(),Math.max(viewport,fixed+20));
            equal(rows[2],68);
        }
        var capped=WindowColumn.fit(200,16,6,rows,2,20,64,0);
        equal(capped.height(2),64);
        equal(capped.contentHeight(),200);
        var minimum=WindowColumn.fit(100,16,6,rows,2,22,10,160);
        equal(minimum.height(2),22);
        equal(minimum.contentHeight(),160);
        System.out.println("Window column sizing passed: 250 heights, bounded fill and outer scrolling.");
    }

    private static void equal(int got,int wanted) {
        if(got!=wanted) throw new AssertionError("Expected "+wanted+" but saw "+got);
    }
}
