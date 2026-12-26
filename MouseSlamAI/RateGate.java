package com.mouseslam.ai;
import java.util.*;
final class RateGate {
    private final Map<String,Long> last=new HashMap<>();
    private final ArrayDeque<Long> global=new ArrayDeque<>();
    synchronized boolean allow(String id,int cooldown,int perMinute) {
        long now=System.nanoTime();
        long window=60_000_000_000L;
        while(!global.isEmpty()&&now-global.peekFirst()>=window)global.removeFirst();
        last.entrySet().removeIf(e->now-e.getValue()>=Math.max(window,cooldown*1_000_000_000L));
        Long prev=last.get(id);
        if(global.size()>=perMinute||(prev!=null&&now-prev<cooldown*1_000_000_000L)||last.size()>=1024&&!last.containsKey(id))return false;
        last.put(id,now);global.addLast(now);return true;
    }
}
