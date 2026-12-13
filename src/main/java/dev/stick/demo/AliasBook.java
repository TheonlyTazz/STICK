package dev.stick.demo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/** Local-only configuration for the playable showcase. No dependency on ICON. */
public final class AliasBook {
    private static final Pattern ALIAS=Pattern.compile("[a-z][a-z0-9_-]{0,20}");
    private static final Pattern ITEM=Pattern.compile("[a-z0-9_.-]+:[a-z0-9_.-]+(?:/[a-z0-9_.-]+)*");
    private static final int CAP=128;
    private final Path file;
    private Map<String,String> aliases;
    public AliasBook(Path file) throws IOException {
        this.file=file.toAbsolutePath().normalize();
        var loaded=new LinkedHashMap<String,String>();
        if (Files.exists(file)) {
            if(Files.size(file)>32_768) throw new IOException("Alias file exceeds 32 KiB");
            int count=0;
            for(String line:Files.readAllLines(file,StandardCharsets.UTF_8)) {
                if(line.isBlank())continue;
                int index=line.indexOf('=');
                if(index<0||++count>CAP)throw new IOException("Invalid alias file");
                String alias=normalize(line.substring(0,index)), item=line.substring(index+1);
                if(!validItem(item)||loaded.putIfAbsent(alias,item)!=null) throw new IOException("Invalid or duplicate saved alias");
            }
        }
        aliases=Map.copyOf(loaded);
    }
    public Map<String,String> aliases(){return aliases;}
    public static boolean validAlias(String value) {
        try {normalize(value);return true;} catch(IllegalArgumentException ex) {return false;}
    }
    public static String normalize(String value) {
        if(value==null)throw new IllegalArgumentException("Enter a short alias such as @gap.");
        String key=value.trim().toLowerCase(Locale.ROOT);
        if(key.startsWith("@"))key=key.substring(1);
        if(!ALIAS.matcher(key).matches())throw new IllegalArgumentException("Alias: 1–21 letters, digits, underscores or dashes, starting with a letter.");
        return key;
    }
    private static boolean validItem(String item){return item!=null&&item.length()<=112&&ITEM.matcher(item).matches()&&!item.contains("..");}
    public void save(String value,String item) throws IOException {
        String key=normalize(value);
        if(!validItem(item))throw new IllegalArgumentException("Choose a valid item.");
        var copy=new TreeMap<>(aliases);copy.put(key,item);
        if(copy.size()>CAP)throw new IllegalArgumentException("This demo allows up to 128 saved aliases.");
        var contents=new StringBuilder();
        copy.forEach((k,v)->contents.append(k).append('=').append(v).append('\n'));
        Files.createDirectories(file.getParent());
        Path tmp=Files.createTempFile(file.getParent(),"stick-aliases-",".tmp");
        try {
            Files.writeString(tmp,contents.toString(),StandardCharsets.UTF_8);
            try{Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException e){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}
        } finally {Files.deleteIfExists(tmp);}
        aliases=Map.copyOf(copy);
    }
}
