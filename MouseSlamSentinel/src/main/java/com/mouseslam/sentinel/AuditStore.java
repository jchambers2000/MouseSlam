package com.mouseslam.sentinel;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.*;
import java.util.logging.Logger;
import java.util.stream.Stream;
import static java.nio.file.StandardOpenOption.*;

// Exactly one writer/reader thread. Bukkit objects never cross this boundary.
final class AuditStore implements AutoCloseable {
    record Summary(long count, long critical, long high, long medium, List<AuditEvent> recent) {}
    private final Path root;
    private final ZoneId zone;
    private final int retention;
    private final Logger logger;
    private final ThreadPoolExecutor worker;
    final AtomicLong dropped=new AtomicLong(), failures=new AtomicLong(), written=new AtomicLong();
    private final AtomicLong lastWarning=new AtomicLong();
    AuditStore(Path root, ZoneId zone,int retention,int capacity,Logger logger) {
        this.root=root; this.zone=zone; this.retention=retention; this.logger=logger;
        worker=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(capacity),
          r->{Thread t=new Thread(r,"MouseSlamSentinel-IO"); t.setDaemon(true); return t;},new ThreadPoolExecutor.AbortPolicy());
    }
    private void warn(String s) {
        long now=System.currentTimeMillis(), before=lastWarning.get();
        if(now-before>=10_000 && lastWarning.compareAndSet(before,now)) logger.warning(s);
    }
    boolean submit(Runnable action) {
        try { worker.execute(action); return true; }
        catch(RejectedExecutionException ex) { dropped.incrementAndGet(); warn("Audit queue full or closed: records/requests dropped. Check /sentinel status."); return false; }
    }
    boolean record(AuditEvent event, AuditEvent.Severity minimum) {
        return submit(()->{
            try {
                append(event.category().folder(),event);
                if(event.severity().atLeast(minimum)) append("alerts",event);
                written.incrementAndGet();
            } catch(IOException ex) { failures.incrementAndGet(); warn("Could not persist audit event: "+ex.getClass().getSimpleName()+". Check disk and file permissions."); }
        });
    }
    private Path directory(String category) throws IOException {
        Path dir=root.resolve("logs").resolve(category);
        Files.createDirectories(dir);
        if(Files.isSymbolicLink(root.resolve("logs"))||Files.isSymbolicLink(dir))
            throw new IOException("Unexpected symbolic link in log path");
        return dir;
    }
    private void append(String category,AuditEvent e) throws IOException {
        Path file=directory(category).resolve(e.time().atZone(zone).toLocalDate()+".log");
        if(Files.isSymbolicLink(file)) throw new IOException("Symbolic link refused");
        Files.writeString(file,e.line(zone)+System.lineSeparator(),StandardCharsets.UTF_8,CREATE,APPEND);
    }
    private List<String> categories() {
        List<String> all=new ArrayList<>();
        for(var cat:AuditEvent.Category.values()) all.add(cat.folder());
        all.add("alerts"); return all;
    }
    void prepare() throws IOException { // Call once at startup, before records arrive.
        for(String c:categories()) directory(c);
        Files.createDirectories(root.resolve("review"));
        if(Files.isSymbolicLink(root.resolve("review"))) throw new IOException("Review directory is a symbolic link");
    }
    void cleanup() {
        submit(()->{
            LocalDate earliest=LocalDate.now(zone).minusDays(retention-1L);
            try {
                for(String category:categories()) {
                    try(Stream<Path> files=Files.list(directory(category))) {
                        for(Path f:files.toList()) {
                            String n=f.getFileName().toString();
                            if(!n.matches("\\d{4}-\\d{2}-\\d{2}\\.log") || !Files.isRegularFile(f,LinkOption.NOFOLLOW_LINKS)) continue;
                            try {
                                if(LocalDate.parse(n.substring(0,10)).isBefore(earliest)) Files.deleteIfExists(f);
                            } catch(DateTimeException ignored) {}
                        }
                    }
                }
            } catch(IOException ex) { failures.incrementAndGet(); warn("Log retention cleanup failed."); }
        });
    }
    private Path cursor(String identity) {
        if(!identity.equals("console")) UUID.fromString(identity);
        return root.resolve("review").resolve(identity+".txt");
    }
    Instant acknowledged(String identity) throws IOException {
        Path p=cursor(identity);
        if(!Files.exists(p,LinkOption.NOFOLLOW_LINKS)) return Instant.EPOCH;
        if(Files.isSymbolicLink(p)) throw new IOException("Review symlink refused");
        try { return Instant.parse(Files.readString(p,StandardCharsets.UTF_8).trim()); }
        catch(DateTimeException ex) {throw new IOException("Invalid review cursor",ex);}
    }
    void acknowledge(String identity,Instant through) throws IOException {
        final Path dest=cursor(identity);
        if(Files.isSymbolicLink(dest)) throw new IOException("Review symlink refused");
        Path tmp=Files.createTempFile(dest.getParent(),"review-",".tmp");
        try {
            Files.writeString(tmp,through.toString(),StandardCharsets.UTF_8,TRUNCATE_EXISTING);
            try { Files.move(tmp,dest,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING); }
            catch(AtomicMoveNotSupportedException ex) { Files.move(tmp,dest,StandardCopyOption.REPLACE_EXISTING); }
        } finally { Files.deleteIfExists(tmp); }
    }
    // Called only on writer thread, except deterministic tests after idle barrier.
    Summary search(boolean alertsOnly,int days,Predicate<AuditEvent> predicate,int limit) throws IOException {
        var last=new PriorityQueue<AuditEvent>(Comparator.comparing(AuditEvent::time));
        long count=0,critical=0,high=0,medium=0;
        LocalDate today=LocalDate.now(zone);
        List<String> cats=alertsOnly?List.of("alerts"):categories().stream().filter(s->!s.equals("alerts")).toList();
        for(String c:cats) for(int i=0;i<Math.min(days,retention);i++) {
            Path p=directory(c).resolve(today.minusDays(i)+".log");
            if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)) continue;
            try(BufferedReader reader=Files.newBufferedReader(p,StandardCharsets.UTF_8)) {
                String line;
                while((line=reader.readLine())!=null) {
                    var parsed=AuditEvent.parse(line);
                    if(parsed.isEmpty()||!predicate.test(parsed.get())) continue;
                    var e=parsed.get(); count++;
                    switch(e.severity()) {case CRITICAL->critical++;case HIGH->high++;case MEDIUM->medium++;default->{}}
                    if(limit>0) {
                        last.add(e);
                        if(last.size()>limit) last.poll();
                    }
                }
            }
        }
        return new Summary(count,critical,high,medium,last.stream().sorted(Comparator.comparing(AuditEvent::time).reversed()).toList());
    }
    int queued() {return worker.getQueue().size();}
    @Override public void close() {
        worker.shutdown();
        try {
            if(!worker.awaitTermination(10,TimeUnit.SECONDS)) {
                int lost=worker.shutdownNow().size(); dropped.addAndGet(lost);
                logger.warning("Audit writer did not drain in 10s; "+lost+" queued tasks were discarded.");
            }
        } catch(InterruptedException ex) {
            dropped.addAndGet(worker.shutdownNow().size()); Thread.currentThread().interrupt();
        }
    }
}
