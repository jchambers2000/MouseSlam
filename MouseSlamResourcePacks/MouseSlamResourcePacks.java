package com.mouseslam.resourcepacks;

import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class MouseSlamResourcePacks extends JavaPlugin implements Listener {
    private ResourcePackRequest request;
    private Map<UUID, String> names = Map.of();
    private long delay;
    private boolean required;

    @Override public void onEnable() {
        saveDefaultConfig();
        if (!getConfig().getBoolean("enabled", false)) {
            getLogger().info("Resource pack sending is disabled. Complete config.yml and set enabled: true.");
            return;
        }
        try {
            PackSettings settings = PackSettings.load(getConfig());
            required = settings.required();
            delay = settings.delay();
            names = settings.names();
            request = settings.request();
            getServer().getPluginManager().registerEvents(this, this);
            getLogger().info("Ready to send 5 packs in low-to-high priority order; required=" + required);
        } catch (IllegalArgumentException ex) {
            request = null;
            getLogger().severe("Invalid configuration; no resource packs will be sent: " + ex.getMessage());
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        getServer().getScheduler().runTaskLater(this, () -> {
            if (!player.isOnline()) return;
            try {
                player.sendResourcePacks(request);
                getLogger().info("Sent all 5 resource packs to " + player.getName());
            } catch (RuntimeException ex) {
                getLogger().log(java.util.logging.Level.WARNING, "Could not send resource packs to " + player.getName(), ex);
            }
        }, delay);
    }

    @EventHandler
    public void onStatus(PlayerResourcePackStatusEvent event) {
        String pack = names.get(event.getID());
        if (pack == null) return;
        String status = event.getStatus().name();
        getLogger().info(event.getPlayer().getName() + " | " + pack + " | " + status);
        if (required && switch (status) {
            case "DECLINED", "FAILED_DOWNLOAD", "FAILED_RELOAD", "INVALID_URL", "DISCARDED" -> true;
            default -> false;
        }) {
            Player player = event.getPlayer();
            getServer().getScheduler().runTask(this, () -> {
                if (player.isOnline()) player.kick(Component.text("MouseSlam requires all server resource packs. Enable server resource packs and reconnect."));
            });
        }
    }
}
