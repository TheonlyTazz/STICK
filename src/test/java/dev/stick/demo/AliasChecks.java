package dev.stick.demo;

import java.nio.file.Files;
public final class AliasChecks {
    public static void main(String[] args) throws Exception {
        var dir=Files.createTempDirectory("stick-test-");
        var p=dir.resolve("nested/aliases.txt");
        try {
            var b=new AliasBook(p);
            if(!b.aliases().isEmpty())throw new AssertionError("fresh book");
            if(AliasBook.validAlias("><")||!AliasBook.validAlias("@gap"))throw new AssertionError("validation");
            b.save("@gap","minecraft:enchanted_golden_apple");
            if(!new AliasBook(p).aliases().get("gap").equals("minecraft:enchanted_golden_apple"))throw new AssertionError("round trip");
            b.save("Gap","minecraft:apple");
            if(!new AliasBook(p).aliases().get("gap").equals("minecraft:apple"))throw new AssertionError("atomic replacement");
            try{b.save("ok","https://bad");throw new AssertionError("invalid item accepted");}catch(IllegalArgumentException expected){}
            if(new AliasBook(p).aliases().size()!=1)throw new AssertionError("invalid input wrote data");
            System.out.println("STICK: alias storage checks passed");
        } finally {
            if(Files.exists(p))Files.delete(p);
            if(Files.exists(p.getParent()))Files.delete(p.getParent());
            Files.delete(dir);
        }
    }
}
