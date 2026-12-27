package com.mouseslam.sentinel;

import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.event.server.RemoteServerCommandEvent;
import org.bukkit.inventory.*;
import org.bukkit.plugin.java.JavaPlugin;
import java.io.IOException;
import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static com.mouseslam.sentinel.AuditEvent.Category.*;
import static com.mouseslam.sentinel.AuditEvent.Severity.*;

public final class SentinelPlugin extends JavaPlugin implements Listener {
    private static final String ADMIN="mouseslamsentinel.admin", RECEIVE="mouseslamsentinel.alerts";
    private static final long MINUTE=TimeUnit.MINUTES.toNanos(1);
    private final WindowCounter counters=new WindowCounter();
    private final Map<UUID,Map<String,Boolean>> perms=new HashMap<>();
    private final Map<String,Long> notices=new HashMap<>();
    private final Set<UUID> muted=new HashSet<>();
    private final Map<String,Long> lastQuery=new HashMap<>();
    private static final Set<String> CONTAINERS=Set.of("CHEST","BARREL","SHULKER_BOX","ENDER_CHEST",
        "HOPPER","DISPENSER","DROPPER","FURNACE","BLAST_FURNACE","SMOKER","BREWING","CRAFTER");
    private AuditStore store;
    private AuditEvent.Severity fileMin,consoleMin,liveMin;
    private int retention, blockThreshold,itemThreshold,modeThreshold,creativeThreshold;
    private long cooldown;
    private List<String> watched;
    private volatile boolean running;
    private int pendingQueries;

    @Override public void onEnable() {
        saveDefaultConfig();
        try {
            ZoneId zone=ZoneId.of(getConfig().getString("timezone","America/Chicago"));
            retention=bounded("retention-days",90,1,365);
            int capacity=bounded("queue-capacity",8192,128,65536);
            blockThreshold=bounded("thresholds.blocks-broken-per-minute",100,1,100000);
            itemThreshold=bounded("thresholds.estimated-items-withdrawn-per-minute",256,1,1000000);
            modeThreshold=bounded("thresholds.gamemode-changes-per-minute",3,1,1000);
            creativeThreshold=bounded("thresholds.creative-slot-changes-per-minute",12,1,100000);
            cooldown=TimeUnit.SECONDS.toNanos(bounded("alerts.live-cooldown-seconds",30,0,3600));
            fileMin=severity("alerts.file-minimum","MEDIUM");
            consoleMin=severity("alerts.console-minimum","HIGH");
            liveMin=severity("alerts.live-minimum","HIGH");
            watched=getConfig().getStringList("monitor.watched-permissions").stream()
                .filter(p->p.matches("[A-Za-z0-9_.:*\\-]{1,128}")).distinct().limit(100).toList();
            store=new AuditStore(getDataFolder().toPath(),zone,retention,capacity,getLogger());
            store.prepare();
            running=true;
            getServer().getPluginManager().registerEvents(this,this);
            Objects.requireNonNull(getCommand("sentinel")).setExecutor(this::command);
            getServer().getScheduler().runTaskTimer(this,this::poll,100L,100L);
            getServer().getScheduler().runTaskTimer(this,store::cleanup,20L,72000L);
            store.cleanup();
            for(Player p:Bukkit.getOnlinePlayers()) baseline(p);
            emit(SYSTEM,INFO,"SYSTEM","SERVER","-","OBSERVED","Sentinel started; local files only");
            getLogger().info("Sentinel ready. Alerts require explicit "+RECEIVE+"; /sentinel status");
        } catch(Exception ex) {
            getLogger().severe("Sentinel refused startup: "+ex.getClass().getSimpleName()+": "+ex.getMessage());
            getServer().getPluginManager().disablePlugin(this);
        }
    }
    @Override public void onDisable() {
        if(store!=null) {
            if(running) emit(SYSTEM,INFO,"SYSTEM","SERVER","-","OBSERVED","Sentinel stopping");
            running=false;store.close();
        }
    }
    private int bounded(String path,int fallback,int min,int max) {
        int v=getConfig().getInt(path,fallback);
        if(v<min||v>max) throw new IllegalArgumentException(path+" must be "+min+".."+max);
        return v;
    }
    private AuditEvent.Severity severity(String path,String fallback) {
        return AuditEvent.Severity.valueOf(getConfig().getString(path,fallback).toUpperCase(Locale.ROOT));
    }
    private boolean enabled(String name) {return getConfig().getBoolean("monitor."+name,true);}
    private static String pos(Location l) {
        if(l==null) return "-";
        return (l.getWorld()==null?"?":l.getWorld().getName())+" "+l.getBlockX()+","+l.getBlockY()+","+l.getBlockZ();
    }
    private static String item(ItemStack i) {
        return i==null||i.getType().isAir()?"empty":i.getType().name()+" x"+i.getAmount();
    }
    private static int amount(ItemStack i) {return i==null||i.getType().isAir()?0:i.getAmount();}
    private static NamedTextColor color(AuditEvent.Severity s) {
        return switch(s) {case CRITICAL->NamedTextColor.DARK_RED;case HIGH->NamedTextColor.RED;case MEDIUM->NamedTextColor.YELLOW;default->NamedTextColor.GRAY;};
    }
    private void emit(AuditEvent.Category cat,AuditEvent.Severity sev,String rule,Player p,String evidence,String detail) {
        emit(cat,sev,rule,p.getName(),p.getUniqueId().toString(),evidence,detail);
    }
    private void emit(AuditEvent.Category cat,AuditEvent.Severity sev,String rule,String actor,String uuid,String evidence,String detail) {
        if(!running) return;
        var e=new AuditEvent(Instant.now(),cat,sev,rule,actor,uuid,evidence,detail);
        boolean saved=store.record(e,fileMin); // queued, not yet durable
        if(!sev.atLeast(consoleMin)&&!sev.atLeast(liveMin)) return;
        String key=(uuid.equals("-")?actor:uuid)+":"+rule+":"+sev+":"+evidence;
        long now=System.nanoTime();
        Long old=notices.get(key);
        if(old!=null && now-old<cooldown) return;
        notices.put(key,now);
        String message="[Sentinel] "+sev+" "+rule+" "+AuditEvent.clean(actor,80)
            +" ["+evidence+"] "+AuditEvent.clean(detail,240)+(saved?"":" (LOG QUEUE FULL)");
        if(sev.atLeast(consoleMin)) getLogger().warning(message);
        if(sev.atLeast(liveMin)) for(Player recipient:Bukkit.getOnlinePlayers())
            if(recipient.hasPermission(RECEIVE)&&!muted.contains(recipient.getUniqueId())) recipient.sendMessage(Component.text(message,color(sev)));
    }
    private void threshold(Player p,String rule,AuditEvent.Category cat,String label,int amount,int threshold,String evidence) {
        String key=p.getUniqueId()+":"+rule;
        counters.add(key,System.nanoTime(),MINUTE,amount,threshold).ifPresent(total->
            emit(cat,HIGH,rule,p,evidence,label+": "+total+" in <=60s at "+pos(p.getLocation())+"; review context"));
    }
    private void auditCommand(CommandSender sender,String command,boolean cancelled) {
        var r=CommandAudit.inspect(command);
        String evidence=cancelled?"CANCELLED_COMMAND":"COMMAND_ATTEMPT";
        if(sender instanceof Player p) emit(COMMANDS,r.severity(),r.rule(),p,evidence,r.description());
        else emit(COMMANDS,r.severity(),r.rule(),sender.getName(),"-",evidence,r.description());
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=false)
    public void playerCommand(PlayerCommandPreprocessEvent e) {
        if(enabled("commands")) auditCommand(e.getPlayer(),e.getMessage(),e.isCancelled());
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=false)
    public void serverCommand(ServerCommandEvent e) {
        if(enabled("console-commands") && !(e instanceof RemoteServerCommandEvent)) auditCommand(e.getSender(),e.getCommand(),e.isCancelled());
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=false)
    public void remoteCommand(RemoteServerCommandEvent e) {
        if(enabled("console-commands")) auditCommand(e.getSender(),e.getCommand(),e.isCancelled());
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void gamemode(PlayerGameModeChangeEvent e) {
        if(!enabled("gamemode")) return;
        Player p=e.getPlayer();
        GameMode next=e.getNewGameMode();
        var sev=next==GameMode.CREATIVE||next==GameMode.SPECTATOR?HIGH:INFO;
        emit(GAMEMODE,sev,"MS-001",p,"ACCEPTED_EVENT",p.getGameMode()+" -> "+next+" cause="+e.getCause()+" at "+pos(p.getLocation()));
        threshold(p,"MS-009",GAMEMODE,"Repeated game mode changes",1,modeThreshold,"ACCEPTED_EVENT_WINDOW");
        // A subsequent state read corroborates the accepted event. Rapid same-tick
        // transitions can disappear before this check; the accepted record remains.
        Bukkit.getScheduler().runTask(this,()->{
            if(p.isOnline() && p.getGameMode()==next)
                emit(GAMEMODE,INFO,"MODE_CONFIRM",p,"OBSERVED_STATE","verified current mode="+next);
        });
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void teleport(PlayerTeleportEvent e) {
        if(!enabled("teleport")) return;
        var sev=e.getCause()==PlayerTeleportEvent.TeleportCause.COMMAND?MEDIUM:INFO;
        emit(TELEPORT,sev,"MS-005",e.getPlayer(),"ACCEPTED_EVENT","cause="+e.getCause()+" from="+pos(e.getFrom())+" to="+pos(e.getTo()));
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void potion(EntityPotionEffectEvent e) {
        if(!enabled("potion-effects")||!(e.getEntity() instanceof Player p)||!e.getCause().name().equals("COMMAND")) return;
        emit(EFFECTS,MEDIUM,"MS-006",p,"ACCEPTED_EVENT","target="+p.getName()+" action="+e.getAction()+" effect="+e.getModifiedType()
            +(e.getNewEffect()!=null?" durationTicks="+e.getNewEffect().getDuration()+" amplifier="+e.getNewEffect().getAmplifier():""));
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void creative(PlayerInventorySlotChangeEvent e) {
        if(!enabled("creative-inventory")||e.getPlayer().getGameMode()!=GameMode.CREATIVE) return;
        Player p=e.getPlayer();
        emit(INVENTORY,INFO,"CREATIVE_SLOT",p,"OBSERVED_SLOT_CHANGE","slot="+e.getSlot()+" "+item(e.getOldItemStack())+" -> "+item(e.getNewItemStack()));
        threshold(p,"MS-007",INVENTORY,"Creative inventory slot activity (not proof of creation)",1,creativeThreshold,"OBSERVED_WINDOW");
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void blockBreak(BlockBreakEvent e) {
        if(!enabled("blocks")) return;
        Block b=e.getBlock();
        emit(GRIEF,INFO,"BLOCK_BREAK",e.getPlayer(),"ACCEPTED_EVENT",b.getType().name()+" at "+pos(b.getLocation()));
        threshold(e.getPlayer(),"MS-008",GRIEF,"High block-break volume",1,blockThreshold,"ACCEPTED_EVENT_WINDOW");
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void blockPlace(BlockPlaceEvent e) {
        if(!enabled("blocks")) return;
        Block b=e.getBlockPlaced();
        emit(GRIEF,INFO,"BLOCK_PLACE",e.getPlayer(),"ACCEPTED_EVENT",b.getType().name()+" at "+pos(b.getLocation()));
    }
    private static boolean storage(Inventory inv) {
        return CONTAINERS.contains(inv.getType().name()) && inv.getLocation()!=null;
    }
    private static int estimatedWithdrawal(String action, ItemStack current) {
        int n=amount(current);
        return switch(action){
            case "PICKUP_ALL","MOVE_TO_OTHER_INVENTORY","DROP_ALL_SLOT","HOTBAR_SWAP","HOTBAR_MOVE_AND_READD","SWAP_WITH_CURSOR"->n;
            case "PICKUP_HALF"->(n+1)/2;
            case "PICKUP_ONE","DROP_ONE_SLOT"->Math.min(1,n);
            default->0;
        };
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void container(InventoryClickEvent e) {
        if(!enabled("containers")||e instanceof InventoryCreativeEvent||!(e.getWhoClicked() instanceof Player p)) return;
        Inventory top=e.getView().getTopInventory(), clicked=e.getClickedInventory();
        if(!storage(top)||clicked==null) return;
        String action=e.getAction().name();
        boolean inTop=e.getRawSlot()>=0&&e.getRawSlot()<top.getSize();
        if(action.equals("NOTHING")) return;
        if(!inTop&&!action.equals("MOVE_TO_OTHER_INVENTORY")&&!action.equals("COLLECT_TO_CURSOR")) return;
        int quantity=inTop?estimatedWithdrawal(action,e.getCurrentItem()):0;
        emit(INVENTORY,INFO,"CONTAINER_CLICK",p,"INTERACTION_ESTIMATE",
             top.getType()+" at "+pos(top.getLocation())+" action="+action+" slot="+e.getRawSlot()
             +" before="+item(e.getCurrentItem())+" cursor="+item(e.getCursor())+" estimatedWithdrawal="+quantity);
        if(quantity>0) threshold(p,"MS-010",INVENTORY,"Estimated container withdrawal volume",quantity,itemThreshold,"ESTIMATED_WINDOW");
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void drag(InventoryDragEvent e) {
        if(!enabled("containers")||!(e.getWhoClicked() instanceof Player p)) return;
        Inventory top=e.getView().getTopInventory();
        if(storage(top)&&e.getRawSlots().stream().anyMatch(slot->slot<top.getSize()))
            emit(INVENTORY,INFO,"CONTAINER_DRAG",p,"INTERACTION_ESTIMATE",top.getType()+" at "+pos(top.getLocation())+" drag item="+item(e.getOldCursor()));
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void explosion(EntityExplodeEvent e) {
        if(!enabled("explosions")) return;
        Entity entity=e.getEntity();
        String detail="entity="+entity.getType()+" affectedBlockList="+e.blockList().size()+" at "+pos(e.getLocation());
        if(entity instanceof TNTPrimed t && t.getSource() instanceof Player p)
            emit(GRIEF,MEDIUM,"MS-011",p,"ACCEPTED_EVENT",detail+" reported TNT source");
        else emit(GRIEF,MEDIUM,"MS-011",String.valueOf(entity.getType()),"-","ACCEPTED_EVENT",detail+" player source unknown");
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void blockExplosion(BlockExplodeEvent e) {
        if(enabled("explosions")) emit(GRIEF,MEDIUM,"MS-011","UNKNOWN","-","ACCEPTED_EVENT",
            "block explosion at "+pos(e.getBlock().getLocation())+" affectedBlockList="+e.blockList().size());
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void animalDeath(EntityDeathEvent e) {
        if(!enabled("animal-deaths")||e.isCancelled()) return;
        LivingEntity animal=e.getEntity();
        boolean tame=animal instanceof Tameable t&&t.isTamed();
        if(!(animal instanceof Animals||animal instanceof Tameable)||(!tame&&animal.customName()==null)) return;
        String detail="named/tamed animal died type="+animal.getType()+" tamed="+tame+" at "+pos(animal.getLocation());
        Player p=animal.getKiller();
        if(p!=null) emit(GRIEF,MEDIUM,"MS-012",p,"ACCEPTED_EVENT",detail+" reported killer");
        else emit(GRIEF,MEDIUM,"MS-012","UNKNOWN","-","ACCEPTED_EVENT",detail+" player killer unknown");
    }
    private Map<String,Boolean> snapshot(Player p) {
        Map<String,Boolean> m=new HashMap<>();
        m.put("operator",p.isOp());
        for(String permission:watched) m.put(permission,p.hasPermission(permission));
        return m;
    }
    private void baseline(Player p) {
        if(!enabled("permissions")) return;
        var m=snapshot(p);perms.put(p.getUniqueId(),m);
        List<String> granted=m.entrySet().stream().filter(Map.Entry::getValue).map(Map.Entry::getKey).sorted().toList();
        emit(PERMISSIONS,INFO,"BASELINE",p,"OBSERVED_STATE","effective true="+String.join(",",granted));
    }
    private void poll() {
        if(!running)return;
        long now=System.nanoTime();
        counters.prune(now,MINUTE);
        notices.values().removeIf(t->now-t>Math.max(cooldown,MINUTE));
        lastQuery.values().removeIf(t->now-t>MINUTE);
        if(!enabled("permissions")) return;
        for(Player p:Bukkit.getOnlinePlayers()) {
            Map<String,Boolean> current=snapshot(p), old=perms.put(p.getUniqueId(),current);
            if(old==null) continue;
            for(var e:current.entrySet()) if(!Objects.equals(e.getValue(),old.get(e.getKey()))) {
                emit(PERMISSIONS,e.getValue()?CRITICAL:MEDIUM,"MS-003",p,"OBSERVED_STATE_CHANGE",
                    e.getKey()+" "+old.get(e.getKey())+" -> "+e.getValue()+" (actor who modified it unknown)");
            }
        }
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void join(PlayerJoinEvent e) {
        Player p=e.getPlayer();
        if(enabled("sessions")) emit(SESSIONS,INFO,"JOIN",p,"OBSERVED","join mode="+p.getGameMode()+" at "+pos(p.getLocation()));
        baseline(p);
        if(enabled("gamemode")&&(p.getGameMode()==GameMode.CREATIVE||p.getGameMode()==GameMode.SPECTATOR))
            emit(GAMEMODE,HIGH,"MS-001",p,"OBSERVED_STATE","joined in "+p.getGameMode());
        if(getConfig().getBoolean("alerts.join-briefing",true)&&p.hasPermission(RECEIVE)) briefing(p);
    }
    @EventHandler(priority=EventPriority.MONITOR)
    public void quit(PlayerQuitEvent e) {
        Player p=e.getPlayer(); UUID id=p.getUniqueId();
        if(enabled("sessions")) emit(SESSIONS,INFO,"QUIT",p,"OBSERVED","disconnect at "+pos(p.getLocation()));
        perms.remove(id);counters.clearPrefix(id+":");lastQuery.remove(id.toString()); muted.remove(id);
    }
    private String identity(CommandSender s) { return s instanceof Player p?p.getUniqueId().toString(): "console"; }
    private boolean staff(CommandSender s) {return s instanceof ConsoleCommandSender||(s instanceof Player && s.hasPermission(ADMIN));}
    private void send(CommandSender s,String msg) {s.sendMessage(Component.text("[Sentinel] "+msg));}
    @FunctionalInterface private interface IOQuery { List<String> run() throws IOException; }
    private void query(CommandSender s,boolean interactive,IOQuery fn) {
        String id=identity(s);long now=System.nanoTime();
        if(interactive) {
            Long old=lastQuery.get(id);
            if(old!=null&&now-old<TimeUnit.SECONDS.toNanos(2)){send(s,"Please wait two seconds between queries.");return;}
            lastQuery.put(id,now);
        }
        if(pendingQueries>=3) {send(s,"Audit reader busy; use /sentinel alerts again shortly.");return;}
        pendingQueries++;
        boolean accepted=store.submit(()->{
            List<String> result;
            try {result=fn.run();}
            catch(Exception ex){result=List.of("Could not read/write review data: "+ex.getClass().getSimpleName());}
            List<String> output=result;
            if(running) try {
                Bukkit.getScheduler().runTask(this,()->{
                    pendingQueries--;
                    if(s instanceof Player p&&!p.isOnline()) return;
                    if(interactive&&!staff(s)) return;
                    if(!interactive&&s instanceof Player p&&!p.hasPermission(RECEIVE)) return;
                    for(String line:output) send(s,line);
                });
            } catch(RuntimeException ignored) { /* Paper can shut down during asynchronous read. */ }
        });
        if(!accepted){pendingQueries--;send(s,"Audit reader queue full.");}
    }
    private void briefing(Player p) {
        String id=identity(p);
        query(p,false,()->{
            Instant after=store.acknowledged(id);
            var results=store.search(true,retention,e->e.time().isAfter(after),0);
            return List.of("Unreviewed alerts: "+results.count()+" ("+results.critical()+" critical, "
                +results.high()+" high, "+results.medium()+" medium). Use /sentinel alerts.");
        });
    }
    private List<String> format(AuditStore.Summary summary) {
        List<String> lines=new ArrayList<>();
        lines.add("Matches: "+summary.count()+"; newest "+summary.recent().size()+" shown. Full history in local logs.");
        for(var e:summary.recent()) lines.add(e.time()+" "+e.severity()+" "+e.rule()+" "+AuditEvent.clean(e.actor(),32)
            +" ["+e.evidence()+"] "+AuditEvent.clean(e.detail(),180));
        return lines;
    }
    private boolean command(CommandSender sender,Command command,String label,String[] args) {
        if(!staff(sender)){send(sender,"No permission.");return true;}
        String action=args.length==0?"help":args[0].toLowerCase(Locale.ROOT);
        switch(action) {
            case "status" -> send(sender,"Running="+running+"; saved events="+store.written.get()
                +"; queued tasks="+store.queued()+"; dropped tasks="+store.dropped.get()+"; write/cleanup failures="+store.failures.get()
                +"; retention="+retention+" days");
            case "alerts" -> {
                if(args.length>2){send(sender,"Usage: /sentinel alerts [medium|high|critical|all]");break;}
                String filter=args.length==2?args[1].toUpperCase(Locale.ROOT):"ALL";
                if(!Set.of("ALL","INFO","MEDIUM","HIGH","CRITICAL").contains(filter)){send(sender,"Invalid severity.");break;}
                var minimum=filter.equals("ALL")?INFO:AuditEvent.Severity.valueOf(filter);
                String id=identity(sender);
                query(sender,true,()-> {
                    Instant after=store.acknowledged(id);
                    return format(store.search(true,retention,e->e.time().isAfter(after)&&e.severity().atLeast(minimum),12));
                });
            }
            case "investigate" -> {
                if(args.length<2||args.length>3||!args[1].matches("[A-Za-z0-9_\\-]{1,36}")){send(sender,"Usage: /sentinel investigate <player|uuid> [1-7 days]");break;}
                String who=args[1];int days;
                try {days=args.length==3?Integer.parseInt(args[2]):1;}
                catch(NumberFormatException ex){send(sender,"Days must be 1-7.");break;}
                if(days<1||days>7){send(sender,"Days must be 1-7.");break;}
                int span=days;
                query(sender,true,()->format(store.search(false,span,e->e.matchesActor(who),15)));
            }
            case "acknowledge","ack" -> {
                if(args.length!=2||!args[1].equalsIgnoreCase("all")){send(sender,"Usage: /sentinel acknowledge all");break;}
                String id=identity(sender);Instant through=Instant.now();
                query(sender,true,()->{store.acknowledge(id,through);return List.of("Marked your alerts through "+through+" reviewed. Log files unchanged.");});
            }
            case "toggle" -> {
                if(!(sender instanceof Player p)||!p.hasPermission(RECEIVE)){send(sender,"Live notification permission required.");break;}
                boolean changed=muted.add(p.getUniqueId());
                if(!changed) muted.remove(p.getUniqueId());
                send(sender,"Live alerts "+(changed?"muted for this session":"enabled")+". File logging continues.");
            }
            case "test" -> {
                if(sender instanceof Player p) emit(SYSTEM,HIGH,"TEST",p,"SYNTHETIC_TEST","Manual alert test. No suspicious action occurred.");
                else emit(SYSTEM,HIGH,"TEST",sender.getName(),"-","SYNTHETIC_TEST","Manual alert test. No suspicious action occurred.");
                send(sender,"Test alert generated; check status and alerts folder.");
            }
            case "reload" -> send(sender,"Configuration changes require a normal Paper restart.");
            default -> send(sender,"/sentinel status | alerts [severity] | investigate <player> [days] | acknowledge all | toggle | test");
        }
        return true;
    }
}
