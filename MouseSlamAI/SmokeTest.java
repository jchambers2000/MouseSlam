package com.mouseslam.ai;
import com.google.gson.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public final class SmokeTest {
    static int passed;
    static void check(boolean ok,String name) {if(!ok)throw new AssertionError(name);passed++;System.out.println("PASS "+name);}
    public static void main(String[] args) throws Exception {
        Path dir=Files.createTempDirectory("mouseslamai-test-");
        try {
            String secret="dummy-redaction-fixture";
            String cleaned=Policy.sanitize("test "+secret+" 192.0.2.25 user@site.example https://example.com/t",secret,500);
            check(!cleaned.contains(secret)&&!cleaned.contains("192.0.2")&&!cleaned.contains("@")&&!cleaned.contains("https"),"redaction of key, IP, email and URL");
            check(Policy.cost(Policy.model(Policy.LUNA),1000,1000)==750,"Luna price plus 25 percent margin");
            check(Policy.cost(Policy.model(Policy.SOL),1000,1000)==15000,"Sol price plus 25 percent margin");
            try{Policy.model("unknown-model");throw new AssertionError("unpriced models");}catch(IllegalArgumentException ok){check(true,"unpriced model rejected");}
            long reserve=Policy.reserve(Policy.model(Policy.LUNA),"system","question",500);
            check(reserve>=Policy.cost(Policy.model(Policy.LUNA),2048+14,500),"reserve is bounded conservative approximation");
            JsonObject body=OpenAI.request(Policy.LUNA,"instructions","hello",500);
            check(!body.get("store").getAsBoolean()&&body.get("max_output_tokens").getAsInt()==500&&body.get("service_tier").getAsString().equals("default")&&!body.has("tools")&&body.getAsJsonObject("reasoning").get("effort").getAsString().equals("none"),"Responses request has storage off, output cap and no tools");
            var result=OpenAI.parse(JsonParser.parseString("""
                {"status":"completed","output":[{"type":"reasoning"},{"type":"message","content":[{"type":"output_text","text":"Hello!"}]}],"usage":{"input_tokens":100,"output_tokens":10}}
                """).getAsJsonObject());
            check(result.text().equals("Hello!")&&result.input()==100&&result.output()==10&&!result.incomplete(),"Responses JSON fixture");
            var partial=OpenAI.parse(JsonParser.parseString("""
                {"status":"incomplete","output":[{"type":"message","content":[{"type":"refusal","refusal":"Cannot help."}]}]}
                """).getAsJsonObject());
            check(partial.incomplete()&&partial.input()==-1&&partial.text().contains("Cannot help"),"missing usage remains uncertain and refusal parsed");
            check(OpenAI.parseModeration(JsonParser.parseString("""
                {"results":[{"flagged":true,"categories":{"harassment":true,"hate":false}}]}
                """).getAsJsonObject()).equals(List.of("harassment")),"moderation flagged fixture");
            check(OpenAI.parseModeration(JsonParser.parseString("""
                {"results":[{"flagged":false,"categories":{}}]}
                """).getAsJsonObject()).isEmpty(),"moderation clean fixture");
            String log=Diagnostics.summarize("[19:00:01] [Server thread/WARN]: Empty or non-existent pool private-xyz "+secret+
                "\n[19:00:02] [Server thread/INFO]: typed secret\n[19:00:03] [Server thread/ERROR]: Failed to load function private-abc",150);
            check(log.contains("warnings=1")&&log.contains("errors=1")&&log.contains("missing structure pools=1")&&!log.contains(secret)&&!log.contains("private-"),"logs export only allowlisted counts");
            Path state=dir.resolve("state.json");Store s=new Store(state);
            String u=UUID.randomUUID().toString(),v=UUID.randomUUID().toString();
            check(!s.consent(u).ai()&&!s.consent(u).moderation(),"privacy default off");
            s.setConsent(u,true,false);s.setConsent(v,false,true);
            check(s.consent(u).ai()&&!s.consent(u).moderation()&&!s.consent(v).ai()&&s.consent(v).moderation(),"independent consent");
            for(int i=0;i<6;i++)s.remember(u,"lore","q"+i,"a"+i);
            check(s.memory(u,"lore").size()==4&&s.memory(u,"lore").getFirst().question().equals("q2"),"bounded per-player memory");
            check(s.memory(v,"lore").isEmpty(),"NPC memory isolated by player");
            s.rememberIfCurrent(u,"stale","q","a",()->false);
            check(s.memory(u,"stale").isEmpty(),"revoked or cleared in-flight memory rejected");
            s.flag(v,List.of("harassment"));s.flag(u,List.of("hate"));
            check(s.flags().size()==1,"flags require moderation consent");
            var hold=s.reserve(u,1000,2000,2);
            check(hold!=null&&s.reserve(u,1001,2000,2)==null,"monthly cap refuses over-reservation");
            Store restart=new Store(state);
            check(restart.usage(2000).contains("$0.0010")&&restart.memory(u,"lore").size()==4&&restart.flags().size()==1,"reservation and memory survive restart");
            restart.reconcile(hold,Policy.model(Policy.LUNA),100,10);
            check(restart.usage(2000).contains("reconciled 1"),"reconciliation from actual usage");
            check(restart.reserve(u,500,2000,2)!=null&&restart.reserve(u,100,2000,2)==null,"daily limit persisted");
            restart.setConsent(u,false,false);restart.setConsent(v,false,false);
            check(restart.memory(u,"lore").isEmpty()&&restart.flags().isEmpty(),"revoking clears associated data");
            restart.setConsent(u,true,false);restart.remember(u,"lore","q","a");restart.forget(u);
            check(restart.memory(u,"lore").isEmpty(),"forget clears memory");
            Store concurrent=new Store(dir.resolve("parallel.json"));
            try(var workers=Executors.newFixedThreadPool(4)){
                List<Future<Store.Reservation>> fs=new ArrayList<>();
                for(int i=0;i<10;i++){String id="test"+i;fs.add(workers.submit(()->concurrent.reserve(id,100,300,10)));}
                int count=0;for(var f:fs)if(f.get()!=null)count++;
                check(count==3,"concurrent reservations cannot exceed cutoff");
            }
            RateGate gate=new RateGate();
            check(gate.allow("a",15,2)&&!gate.allow("a",15,2)&&gate.allow("b",15,2)&&!gate.allow("c",15,2),"cooldown and global gate");
            Files.writeString(dir.resolve("bad.json"),"{}");
            try{new Store(dir.resolve("bad.json"));throw new AssertionError("invalid ledger");}catch(java.io.IOException ok){check(true,"corrupt ledger fails closed");}
            check(!Files.readString(state).contains(secret),"secret not in state fixture");
            System.out.println("ALL "+passed+" CHECKS PASSED (offline fixtures; no API or live player calls)");
        } finally {
            try(var paths=Files.walk(dir)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
        }
    }
}
