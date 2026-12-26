package com.mouseslam.resourcepacks;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.ConfigurationSection;

record PackSettings(ResourcePackRequest request, Map<UUID, String> names, long delay, boolean required) {
    static PackSettings load(ConfigurationSection config) {
        boolean required = config.getBoolean("required", false);
        long delay = config.getLong("join-delay-ticks", 10L);
        if (delay < 1 || delay > 1200) throw new IllegalArgumentException("join-delay-ticks must be 1..1200");
        var entries = config.getMapList("packs");
        if (entries.size() != 6) throw new IllegalArgumentException("Exactly six pack entries are expected.");
        List<ResourcePackInfo> packs = new ArrayList<>();
        Map<UUID, String> identities = new HashMap<>();
        Set<String> labels = new HashSet<>();
        String last = "";
        for (var entry : entries) {
            String name = field(entry, "name");
            if (!name.matches("[a-z0-9-]+") || !labels.add(name))
                throw new IllegalArgumentException("Invalid or duplicate pack name: " + name);
            URI url = URI.create(field(entry, "url"));
            String scheme = url.getScheme();
            if (scheme == null || !(scheme.equalsIgnoreCase("https") || scheme.equalsIgnoreCase("http"))
                    || url.getHost() == null || url.getUserInfo() != null || url.getFragment() != null
                    || url.getHost().endsWith(".invalid"))
                throw new IllegalArgumentException("Pack " + name + " needs a valid direct HTTP(S) URL.");
            String sha1 = field(entry, "sha1").toLowerCase(Locale.ROOT);
            if (!sha1.matches("[0-9a-f]{40}"))
                throw new IllegalArgumentException("Pack " + name + " needs a 40-character SHA-1.");
            UUID id = UUID.nameUUIDFromBytes(("mouseslam:" + name + ":" + sha1)
                    .getBytes(StandardCharsets.UTF_8));
            identities.put(id, name);
            packs.add(ResourcePackInfo.resourcePackInfo(id, url, sha1));
            last = name;
        }
        if (!last.equals("compatibility") || !labels.equals(Set.of("true-ending", "dungeons-and-taverns", "withers-wrath", "incendium", "from-the-fog", "compatibility")))
            throw new IllegalArgumentException("Use the six documented pack names and place compatibility last.");
        Map<UUID, String> names = Map.copyOf(identities);
        ResourcePackRequest request = ResourcePackRequest.resourcePackRequest()
                .packs(packs)
                .replace(true)
                .required(required)
                .prompt(Component.text(config.getString("prompt", "Download MouseSlam resources?")))
                .build();
        return new PackSettings(request, names, delay, required);
    }

    private static String field(Map<?, ?> map, String key) {
        Object value = map.get(key);
        if (!(value instanceof String text) || text.isBlank())
            throw new IllegalArgumentException("Every pack requires a nonempty string '" + key + "'.");
        return text.trim();
    }

}
