package com.mouseslam.ai;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Locale;

final class Diagnostics {
    static String logs(Path path) throws IOException {
        // Never export raw lines. Only bounded, allowlisted aggregate counters.
        if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)) throw new IOException("No latest.log");
        try(RandomAccessFile f=new RandomAccessFile(path.toFile(),"r")) {
            int n=(int)Math.min(131072,f.length());byte[] bytes=new byte[n];
            f.seek(f.length()-n);f.readFully(bytes);
            return summarize(new String(bytes,StandardCharsets.UTF_8),n);
        }
    }
    static String summarize(String log,int bytes) {
        int warn=0,error=0,lag=0,datapack=0,structure=0,plugin=0,watchdog=0,pack=0;
        for(String ln:log.split("\\R")) {
            // Avoid counting arbitrary chat content as a diagnostic.
            if(!ln.matches("^\\[\\d{2}:\\d{2}:\\d{2}\\] \\[[^\\]]+/(WARN|ERROR)\\]:.*")) continue;
            boolean err=ln.contains("/ERROR]:");if(err)error++;else warn++;
            String l=ln.toLowerCase(Locale.ROOT);
            if(l.contains("can't keep up")||l.contains("running behind"))lag++;
            if(l.contains("data pack")||l.contains("datapack")||l.contains("failed to load function"))datapack++;
            if(l.contains("empty or non-existent pool"))structure++;
            if(l.contains("could not load plugin")||l.contains("error occurred while enabling")||l.contains("error occurred while disabling"))plugin++;
            if(l.contains("watchdog")||l.contains("server has not responded"))watchdog++;
            if(l.contains("resource pack")||l.contains("resourcepack"))pack++;
        }
        return "Last "+bytes+" bytes sampled; count of log warning/error records only (not complete incidents): warnings="+warn+
            ", errors="+error+", lag="+lag+", datapack="+datapack+", missing structure pools="+structure+
            ", plugin lifecycle="+plugin+", watchdog="+watchdog+", resource pack="+pack+
            ". Raw log content, names, addresses, chat, commands and stack traces are intentionally omitted.";
    }
}
