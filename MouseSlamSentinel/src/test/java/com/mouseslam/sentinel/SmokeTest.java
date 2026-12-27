package com.mouseslam.sentinel;

import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.*;
import static com.mouseslam.sentinel.AuditEvent.Severity.*;
import static com.mouseslam.sentinel.AuditEvent.Category.*;

public final class SmokeTest {
    private static int count;
    static void check(boolean ok,String label) {
        if(!ok) throw new AssertionError(label);
        count++; System.out.println("PASS "+label);
    }
    static void idle(AuditStore store) throws Exception {
        CountDownLatch barrier=new CountDownLatch(1);
        if(!store.submit(barrier::countDown)||!barrier.await(5,TimeUnit.SECONDS))
            throw new AssertionError("Worker barrier failed");
    }
    public static void main(String[] args) throws Exception {
        var cmd=CommandAudit.inspect("/minecraft:gamemode creative ExamplePlayer");
        check(cmd.severity()==HIGH,"namespaced gamemode alert");
        check(cmd.description().equals("/minecraft:gamemode creative ExamplePlayer"),"safe gamemode details retained");
        check(CommandAudit.inspect("/lp user ExamplePlayer parent set admin").severity()==CRITICAL,"LP privilege alert");
        check(!CommandAudit.inspect("/lp user ExamplePlayer parent set admin").description().contains("ExamplePlayer"),"LP arguments redacted");
        check(CommandAudit.inspect("/minecraft:op ExamplePlayer").severity()==CRITICAL,"OP namespaced alert");
        check(CommandAudit.inspect("/tp @s 211 50.5 -581").description().contains("211 50.5 -581"),"coordinate retention");
        check(CommandAudit.inspect("/minecraft:effect give @p minecraft:night_vision 300").severity()==MEDIUM,"effect alert");
        check(!CommandAudit.inspect("/login secret123").description().contains("secret123"),"password redaction");
        check(!CommandAudit.inspect("/essentials:msg ExamplePlayer private-message").description().contains("private-message"),"message redaction");
        check(!CommandAudit.inspect("/give ExamplePlayer book[custom_data={token:'secret'}]").description().contains("secret"),"item NBT redaction");
        check(!CommandAudit.inspect("/execute as @p run say private").description().contains("private"),"nested command redaction");
        check(CommandAudit.inspect("//set stone").severity()==HIGH,"WorldEdit double-slash alert");
        check(!CommandAudit.inspect("/someplugin setkey secret123").description().contains("secret123"),"unknown command arguments redacted");
        check(!AuditEvent.clean("hi\nforge | \u001b\u00a7a",100).contains("\n"),"log line injection stopped");
        check(!AuditEvent.clean("hi | fake",100).contains("|"),"log delimiter injection stopped");
        WindowCounter w=new WindowCounter();
        check(w.add("a",0,60,2,3).isEmpty(),"under threshold");
        check(w.add("a",1,60,1,3).orElseThrow()==3,"exact threshold");
        check(w.add("a",2,60,100,3).isEmpty(),"no duplicate detection per window");
        check(w.add("b",2,60,3,3).isPresent(),"independent actor windows");
        check(w.add("a",60,60,3,3).isPresent(),"new detection window");
        w.clearPrefix("a");check(w.add("a",61,60,3,3).isPresent(),"logout clears window");
        Path dir=Files.createTempDirectory("sentinel-smoke-");
        ZoneId zone=ZoneId.of("America/Chicago");
        Logger logger=Logger.getLogger("SentinelSmokeTest");
        try {
            Instant now=Instant.now();
            var event=new AuditEvent(now,COMMANDS,HIGH,"MS-002","ExamplePlayer",UUID.randomUUID().toString(),"COMMAND_ATTEMPT","/gamemode creative");
            check(AuditEvent.parse(event.line(zone)).orElseThrow().equals(event),"event serialization round-trip");
            try(AuditStore store=new AuditStore(dir,zone,2,16,logger)) {
                store.prepare();
                check(store.record(event,MEDIUM),"asynchronous event accepted");
                store.record(new AuditEvent(now.plusNanos(1),SESSIONS,INFO,"JOIN","ExamplePlayer",event.uuid(),"OBSERVED","join"),MEDIUM);
                idle(store);
                Path daily=dir.resolve("logs/commands/"+now.atZone(zone).toLocalDate()+".log");
                check(Files.readString(daily).contains("/gamemode creative"),"categorized daily log written");
                check(store.search(true,2,e->true,10).count()==1,"only alert-level records in alerts folder");
                check(store.search(false,2,e->e.matchesActor("exampleplayer"),10).count()==2,"case-insensitive investigation avoids duplicate alerts");
                check(store.search(false,2,e->e.matchesActor(event.uuid()),1).recent().size()==1,"UUID query and bounded results");
                check(store.acknowledged(event.uuid()).equals(Instant.EPOCH),"new reviewer defaults to unreviewed");
                store.acknowledge(event.uuid(),now);
                check(store.acknowledged(event.uuid()).equals(now),"review cursor atomically persisted");
                check(store.search(true,2,e->e.time().isAfter(now),10).count()==0,"ack cutoff removes reviewed alert");
                var yesterday=now.atZone(zone).toLocalDate().minusDays(1).atTime(12,0).atZone(zone).toInstant();
                var old=now.atZone(zone).toLocalDate().minusDays(3).atTime(12,0).atZone(zone).toInstant();
                store.record(new AuditEvent(yesterday,GRIEF,MEDIUM,"MS-011","UNKNOWN","-","ACCEPTED_EVENT","test"),MEDIUM);
                store.record(new AuditEvent(old,GRIEF,MEDIUM,"MS-011","UNKNOWN","-","ACCEPTED_EVENT","old"),MEDIUM);
                idle(store);
                check(Files.exists(dir.resolve("logs/grief/"+yesterday.atZone(zone).toLocalDate()+".log")),"separate daily file");
                Files.writeString(dir.resolve("logs/grief/keep.txt"),"not a log");
                store.cleanup(); idle(store);
                check(!Files.exists(dir.resolve("logs/grief/"+old.atZone(zone).toLocalDate()+".log")),"retention removes expired daily log");
                check(Files.exists(dir.resolve("logs/grief/keep.txt")),"retention preserves unrelated files");
                check(store.search(true,2,e->true,10).count()==2,"retention leaves recent alerts");
                check(store.failures.get()==0,"no I/O failures");
            }
            try(AuditStore reopened=new AuditStore(dir,zone,2,4,logger)) {
                reopened.prepare();
                check(reopened.acknowledged(event.uuid()).equals(now),"review survives restart");
                CountDownLatch started=new CountDownLatch(1), release=new CountDownLatch(1);
                reopened.submit(()->{started.countDown();try {release.await(5,TimeUnit.SECONDS);}catch(InterruptedException ex){Thread.currentThread().interrupt();}});
                check(started.await(5,TimeUnit.SECONDS),"worker saturation fixture");
                try {
                    for(int i=0;i<4;i++) check(reopened.submit(()->{}),"bounded queue slot "+i);
                    check(!reopened.submit(()->{}),"full queue rejected without blocking");
                    check(reopened.dropped.get()==1,"dropped task counter visible");
                } finally {release.countDown();}
            }
        } finally {
            try(var stream=Files.walk(dir)){for(Path p:stream.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
        }
        System.out.println("PASS: "+count+" checks");
    }
}
