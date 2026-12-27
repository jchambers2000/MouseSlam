package com.mouseslam.sentinel;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

record AuditEvent(Instant time, Category category, Severity severity, String rule,
                  String actor, String uuid, String evidence, String detail) {
    enum Severity { INFO, MEDIUM, HIGH, CRITICAL;
        boolean atLeast(Severity other) { return ordinal() >= other.ordinal(); }
    }
    enum Category {
        COMMANDS, GAMEMODE, TELEPORT, EFFECTS, PERMISSIONS, INVENTORY, GRIEF, SESSIONS, SYSTEM;
        String folder() { return name().toLowerCase(Locale.ROOT); }
    }
    // Remove line breaks, control/format chars (including Minecraft formatting)
    // and delimiters so untrusted strings cannot forge audit records.
    static String clean(String raw, int max) {
        if (raw == null) return "-";
        StringBuilder b = new StringBuilder();
        for (int i=0; i<raw.length() && b.length()<max;) {
            int cp=raw.codePointAt(i); i+=Character.charCount(cp);
            int kind=Character.getType(cp);
            if (Character.isISOControl(cp) || kind==Character.FORMAT ||
                kind==Character.LINE_SEPARATOR || kind==Character.PARAGRAPH_SEPARATOR ||
                cp=='|' || cp==0xA7) b.append('_');
            else b.appendCodePoint(cp);
        }
        return b.toString();
    }
    String line(ZoneId zone) {
        return String.join(" | ", DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(time.atZone(zone)),
                severity.name(), category.folder(), clean(rule,48), clean(actor,80),
                clean(uuid,40), clean(evidence,48), clean(detail,1000));
    }
    static Optional<AuditEvent> parse(String line) {
        String[] a=line.split(" \\| ",8);
        if(a.length!=8) return Optional.empty();
        try {
            return Optional.of(new AuditEvent(OffsetDateTime.parse(a[0]).toInstant(),
                Category.valueOf(a[2].toUpperCase(Locale.ROOT)),Severity.valueOf(a[1]),
                a[3],a[4],a[5],a[6],a[7]));
        } catch (RuntimeException ex) { return Optional.empty(); }
    }
    boolean matchesActor(String name) { return actor.equalsIgnoreCase(name) || uuid.equalsIgnoreCase(name); }
}
