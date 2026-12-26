package com.mouseslam.resourcepacks;

import java.io.File;
import java.util.ArrayList;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;

public final class PackSettingsSmokeTest {
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
        System.out.println("PASS: " + label);
    }

    private static void rejects(YamlConfiguration yaml, String label) {
        try {
            PackSettings.load(yaml);
        } catch (IllegalArgumentException expected) {
            check(true, label);
            return;
        }
        throw new AssertionError("Expected rejection: " + label);
    }

    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        var yaml = new YamlConfiguration();
        yaml.load(new File(args[0]));
        check(!yaml.getBoolean("enabled"), "default disabled");
        check(!yaml.getBoolean("required"), "default optional");
        rejects(yaml, "unconfigured overlay URL rejected");
        var entries = new ArrayList<>(yaml.getMapList("packs"));
        ((Map<Object, Object>) entries.getLast()).put("url", "https://example.com/overlay.zip");
        ((Map<Object, Object>) entries.getLast()).put("sha1", "0000000000000000000000000000000000000000");
        yaml.set("packs", entries);
        var settings = PackSettings.load(yaml);
        check(settings.request().packs().size() == 6, "six valid packs");
        check(settings.request().packs().stream().map(p -> settings.names().get(p.id())).toList()
            .equals(java.util.List.of("true-ending","dungeons-and-taverns","withers-wrath","incendium","from-the-fog","compatibility")),
            "ordered packs; compatibility last");
        check(settings.request().replace(), "replace stale server stack");
        check(!settings.request().required(), "optional request");
        check(settings.request().packs().stream().allMatch(p -> p.hash().matches("[0-9a-f]{40}")), "SHA-1 hashes");
        check(settings.request().packs().equals(PackSettings.load(yaml).request().packs()), "deterministic UUIDs");
        yaml.set("required", true);
        check(PackSettings.load(yaml).request().required(), "required mode");
        java.util.Collections.swap(entries, 4, 5);
        yaml.set("packs", entries);
        rejects(yaml, "wrong overlay priority rejected");
        java.util.Collections.swap(entries, 4, 5);
        ((Map<Object, Object>) entries.getLast()).put("sha1", "bad");
        yaml.set("packs", entries);
        rejects(yaml, "malformed hash rejected");
    }
}
