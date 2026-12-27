package com.mouseslam.sentinel;

import java.util.*;
import static com.mouseslam.sentinel.AuditEvent.Severity.*;

final class CommandAudit {
    record Result(AuditEvent.Severity severity, String rule, String description) {}
    private static final Set<String> PRIV=Set.of("op","deop","lp","luckperms","perm","perms","permissions","promote","demote");
    private static final Set<String> POWER=Set.of("give","item","i","gamemode","gm","gmc","gma","gmsp","gms","creative","spectator","execute","sudo","function","data","fill","setblock","clone","summon","kill","clear","enchant","attribute","fly","god","stop","reload","ban","ban-ip","pardon","pardon-ip","whitelist","setworldspawn","worldedit","we","replace","set","regen","cut","paste","undo","redo");
    private static final Set<String> TELEPORT=Set.of("tp","teleport","tpo","tphere","tpohere","tppos","back");
    private static final Set<String> EFFECT=Set.of("effect","potioneffect");
    private static final Set<String> PRIVATE=Set.of("login","l","register","reg","changepassword","password","auth","2fa","msg","tell","w","whisper","r","reply","mail","broadcast","say","me","ai","npc","guide","aiadmin");
    private static final String SAFE="[A-Za-z0-9_:.@~^+\\-]{1,80}";
    private static String safe(String token) { return token.matches(SAFE) ? token : "[redacted]"; }
    private static String root(String token) {
        String name=token.toLowerCase(Locale.ROOT);
        int colon=name.lastIndexOf(':');
        return colon>=0?name.substring(colon+1):name;
    }
    static Result inspect(String raw) {
        String s=raw==null?"":raw.strip();
        // Normalize WorldEdit's double slash without losing recognition.
        while(s.startsWith("/")) s=s.substring(1);
        if(s.isBlank()) return new Result(INFO,"CMD","[empty]");
        String[] t=s.split("\\s+", 10);
        String label=safe(t[0].toLowerCase(Locale.ROOT));
        String r=root(t[0]);
        if(PRIVATE.contains(r)) return new Result(INFO,"CMD","/"+label+" [arguments redacted]");
        AuditEvent.Severity severity=PRIV.contains(r)?CRITICAL:POWER.contains(r)?HIGH:
            TELEPORT.contains(r)||EFFECT.contains(r)?MEDIUM:INFO;
        String rule=PRIV.contains(r)?"MS-003":
            Set.of("gamemode","gm","gmc","gma","gmsp","gms","creative","spectator").contains(r)?"MS-001":
            Set.of("give","item","i").contains(r)?"MS-002":
            POWER.contains(r)?"MS-004":TELEPORT.contains(r)?"MS-005":EFFECT.contains(r)?"MS-006":"CMD";
        // Unknown and nested commands: root only. Never save user-supplied NBT,
        // messages, execute tails, LP context values, API keys or book text.
        int limit=switch(r) {
            case "op","deop" -> 1;
            case "gamemode","gm" -> 2;
            case "give","item","i" -> 3;
            case "tp","teleport","tppos","tpo","tphere","tpohere" -> 5;
            case "effect","potioneffect" -> 5;
            default -> 0;
        };
        StringBuilder out=new StringBuilder("/").append(label);
        for(int i=1;i<t.length && i<=limit;i++) {
            String token=t[i];
            // Token containing selector/item component data may span spaces.
            // Redact the entire tail, not just the first fragment.
            if(!token.matches(SAFE)) {out.append(" [arguments redacted]"); return new Result(severity,rule,out.toString());}
            out.append(' ').append(token);
        }
        if(t.length>limit+1) out.append(" [arguments redacted]");
        return new Result(severity,rule,out.toString());
    }
}
