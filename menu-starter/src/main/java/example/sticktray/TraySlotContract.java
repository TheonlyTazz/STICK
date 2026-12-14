package example.sticktray;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/** Shared by the actual menu, client screen and no-game Gradle binding check. */
final class TraySlotContract {
    static final int TRAY=0, FIRST_PLAYER=1, END=37;
    static final Map<String,Integer> BINDINGS=createBindings();
    static final List<List<String>> ROWS=IntStream.range(0,4)
        .mapToObj(row->IntStream.range(row*9,row*9+9).mapToObj(TraySlotContract::playerBinding).toList()).toList();

    private TraySlotContract() {}
    private static String playerBinding(int position) {return "p-"+position;}
    private static Map<String,Integer> createBindings() {
        var names=new LinkedHashMap<String,Integer>();
        names.put("tray",TRAY);
        for(int i=FIRST_PLAYER;i<END;i++) names.put(playerBinding(i-FIRST_PLAYER),i);
        return Map.copyOf(names);
    }
}
