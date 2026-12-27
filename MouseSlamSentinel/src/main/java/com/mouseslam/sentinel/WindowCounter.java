package com.mouseslam.sentinel;

import java.util.*;

// Main-thread fixed windows, monotonic time. One detection per window.
final class WindowCounter {
    private record Window(long start, long total, boolean fired) {}
    private final Map<String,Window> windows=new HashMap<>();
    OptionalLong add(String key, long now, long duration, int amount, int threshold) {
        if(amount<=0 || threshold<=0) return OptionalLong.empty();
        Window prior=windows.get(key);
        if(prior==null || now-prior.start>=duration) prior=new Window(now,0,false);
        long total=Math.min(Integer.MAX_VALUE,prior.total+amount);
        boolean fire=!prior.fired && total>=threshold;
        windows.put(key,new Window(prior.start,total,prior.fired||fire));
        return fire?OptionalLong.of(total):OptionalLong.empty();
    }
    void prune(long now,long duration) { windows.values().removeIf(w->now-w.start>=duration); }
    void clearPrefix(String prefix) { windows.keySet().removeIf(k->k.startsWith(prefix)); }
}
