package com.mouseslam.ai;

import com.google.gson.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;

final class Store {
    static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    record Consent(boolean ai, boolean moderation) {}
    record Turn(String question,String answer,long time) {}
    record Flag(String player,List<String> categories,long time) {}
    static final long TTL = 7L*24*3600*1000;
    static final int MAX_USERS=1000, MAX_MEMORIES=200, MAX_FLAGS=100;
    static final class Data {
        int schema=1;
        String month=YearMonth.now(ZoneOffset.UTC).toString(), day=LocalDate.now(ZoneOffset.UTC).toString();
        long charged=0, input=0, output=0, requests=0, replies=0, moderationRequests=0;
        Map<String,Integer> daily=new HashMap<>();
        Map<String,Consent> consents=new HashMap<>();
        Map<String,List<Turn>> memories=new LinkedHashMap<>();
        List<Flag> flags=new ArrayList<>();
    }
    private final Path file;
    private Data d;
    volatile boolean failed=false;
    private volatile Map<String,Consent> consentView=Map.of();
    Store(Path file) throws IOException {
        this.file=file;
        if(Files.exists(file)) {
            if(!Files.isRegularFile(file)||Files.size(file)>4_000_000) throw new IOException("Invalid state size");
            try {
                JsonObject raw=JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                for(String k:List.of("schema","month","day","charged","input","output","requests","replies","moderationRequests","daily","consents","memories","flags"))
                    if(!raw.has(k)||raw.get(k).isJsonNull()) throw new IOException("State missing field "+k);
                d=GSON.fromJson(raw,Data.class);
                validate();
            } catch(RuntimeException e){ throw new IOException("Malformed AI state",e); }
        } else {d=new Data(); save();}
        rotate();
        purge();
        consentView=Map.copyOf(d.consents);
        save();
    }
    private void validate() throws IOException {
        if(d.schema!=1||d.charged<0||d.input<0||d.output<0||d.requests<0||d.replies<0||
           d.moderationRequests<0||d.charged>1_000_000_000L||d.replies>d.requests||
           d.consents.size()>MAX_USERS||d.daily.size()>MAX_USERS||d.memories.size()>MAX_MEMORIES||d.flags.size()>MAX_FLAGS)
            throw new IOException("Invalid state");
        YearMonth.parse(d.month); LocalDate.parse(d.day);
        for(var e:d.daily.entrySet()) if(e.getValue()==null||e.getValue()<0||e.getValue()>10000) throw new IOException("Invalid daily count");
        for(var e:d.consents.entrySet()) if(e.getValue()==null) throw new IOException("Invalid consent");
        for(var list:d.memories.values()) {
            if(list==null||list.size()>4) throw new IOException("Invalid memories");
            for(Turn t:list) if(t==null||t.question()==null||t.answer()==null||t.question().length()>500||t.answer().length()>700) throw new IOException("Invalid turn");
        }
        for(Flag f:d.flags) if(f==null||f.player()==null||f.categories()==null||f.categories().size()>20) throw new IOException("Invalid flag");
    }
    private void save() throws IOException {
        if(failed) throw new IOException("AI state unavailable");
        Path tmp=null;
        try {
            byte[] bytes=GSON.toJson(d).getBytes(StandardCharsets.UTF_8);
            if(bytes.length>4_000_000) throw new IOException("State size limit");
            Files.createDirectories(file.toAbsolutePath().getParent());
            tmp=Files.createTempFile(file.toAbsolutePath().getParent(),"state-",".tmp");
            try(FileChannel channel=FileChannel.open(tmp,StandardOpenOption.WRITE)) {
                ByteBuffer b=ByteBuffer.wrap(bytes);
                while(b.hasRemaining()) channel.write(b);
                channel.force(true);
            }
            Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } catch(IOException | RuntimeException e) { failed=true; throw new IOException("AI state write failed",e); }
        finally {if(tmp!=null) try {Files.deleteIfExists(tmp);}catch(IOException ignored){}}
    }
    private void rotate() throws IOException {
        String month=YearMonth.now(ZoneOffset.UTC).toString(),day=LocalDate.now(ZoneOffset.UTC).toString();
        if(d.month.compareTo(month)>0||d.day.compareTo(day)>0) {failed=true;throw new IOException("Clock moved backwards");}
        boolean changed=false;
        if(!d.month.equals(month)) {
            d.month=month;d.charged=d.input=d.output=d.requests=d.replies=d.moderationRequests=0;changed=true;
        }
        if(!d.day.equals(day)) {d.day=day;d.daily.clear();changed=true;}
        if(changed) save();
    }
    private void purge() {
        long cutoff=System.currentTimeMillis()-TTL;
        d.memories.values().forEach(l -> l.removeIf(t->t.time()<cutoff));
        d.memories.values().removeIf(List::isEmpty);
        d.flags.removeIf(f->f.time()<cutoff);
    }
    Consent consent(String id) {return consentView.getOrDefault(id,new Consent(false,false));}
    synchronized void setConsent(String id,boolean ai,boolean mod) throws IOException {
        if(!d.consents.containsKey(id)&&d.consents.size()>=MAX_USERS) throw new IOException("Consent capacity");
        if(!ai&&!mod) d.consents.remove(id); else d.consents.put(id,new Consent(ai,mod));
        consentView=Map.copyOf(d.consents); // effective immediately, including revocations
        if(!ai) forgetInternal(id);
        if(!mod) d.flags.removeIf(f->f.player().equals(id));
        save();
    }
    private void forgetInternal(String id) {d.memories.keySet().removeIf(k->k.startsWith(id+"|"));}
    synchronized void forget(String id) throws IOException {forgetInternal(id);save();}
    synchronized List<Turn> memory(String id,String npc) {
        purge();return List.copyOf(d.memories.getOrDefault(id+"|"+npc,List.of()));
    }
    synchronized void remember(String id,String npc,String question,String answer) throws IOException {
        rememberIfCurrent(id,npc,question,answer,()->true);
    }
    synchronized void rememberIfCurrent(String id,String npc,String question,String answer,java.util.function.BooleanSupplier current) throws IOException {
        if(!current.getAsBoolean()||!consent(id).ai()) return;
        purge();String k=id+"|"+npc;
        List<Turn> turns=d.memories.remove(k);
        if(turns==null) turns=new ArrayList<>();
        turns.add(new Turn(Policy.limit(question,500),Policy.limit(answer,700),System.currentTimeMillis()));
        while(turns.size()>4) turns.removeFirst();
        d.memories.put(k,turns);
        while(d.memories.size()>MAX_MEMORIES) d.memories.remove(d.memories.keySet().iterator().next());
        save();
    }
    synchronized void forgetNpc(String npc) throws IOException { d.memories.keySet().removeIf(k->k.endsWith("|"+npc));save(); }
    record Reservation(String month,long amount) {}
    synchronized Reservation reserve(String actor,long amount,long cap,int limit) throws IOException {
        if(failed) throw new IOException("AI state unavailable");
        rotate();purge();
        if(amount<=0||amount>cap||d.charged>cap-amount) return null;
        if(!d.daily.containsKey(actor)&&d.daily.size()>=MAX_USERS) return null;
        int n=d.daily.getOrDefault(actor,0);
        if(n>=limit) return null;
        d.daily.put(actor,n+1);d.charged+=amount;d.requests++;
        save(); // reservation durable before any outbound request
        return new Reservation(d.month,amount);
    }
    synchronized void reconcile(Reservation r,Policy.Model model,long input,long output) throws IOException {
        // UTC boundary: conservatively attribute a late completed request to the current month as well.
        rotate();
        long actual=Policy.cost(model,input,output);
        if(d.month.equals(r.month())) d.charged=Math.addExact(d.charged-r.amount(),actual);
        else {d.charged=Math.addExact(d.charged,actual);d.requests++;}
        d.input+=input;d.output+=output;d.replies++;
        save();
    }
    synchronized void moderationAttempt() throws IOException {rotate();d.moderationRequests++;save();}
    synchronized void flag(String player,List<String> categories) throws IOException {
        flagIfCurrent(player,categories,()->true);
    }
    synchronized void flagIfCurrent(String player,List<String> categories,java.util.function.BooleanSupplier current) throws IOException {
        if(!current.getAsBoolean()||!consent(player).moderation()) return;
        purge();d.flags.add(new Flag(player,List.copyOf(categories),System.currentTimeMillis()));
        while(d.flags.size()>MAX_FLAGS) d.flags.removeFirst();save();
    }
    synchronized void maintenance() throws IOException {rotate();purge();save();}
    synchronized List<Flag> flags() {purge();return List.copyOf(d.flags);}
    synchronized String usage(long cap) throws IOException {
        rotate();
        return "UTC "+d.month+" | estimated/reserved "+Policy.money(d.charged)+" / "+Policy.money(cap)+
          " | requests "+d.requests+" | reconciled "+d.replies+" | input "+d.input+" | output "+d.output+
          " | moderation calls "+d.moderationRequests;
    }
}
