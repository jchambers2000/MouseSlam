package com.mouseslam.ai;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

final class Policy {
    static final String LUNA = "gpt-6-luna", SOL = "gpt-6-sol", MOD = "omni-moderation-latest";
    // Rates in microdollars per token; historical example USD/million: Luna 0.10/0.50, Sol 2/10.
    record Model(String id, double input, double output) {}
    static Model model(String id) {
        return switch (id) {
            case LUNA -> new Model(id,.10,.50);
            case SOL -> new Model(id,2,10);
            default -> throw new IllegalArgumentException("Unsupported model; review prices and update plugin first.");
        };
    }
    static long cost(Model m,long input,long output) {
        if(input<0 || output<0 || input>10_000_000 || output>10_000_000) throw new IllegalArgumentException("Invalid token counts");
        return (long)Math.ceil((input*m.input()+output*m.output())*1.25);
    }
    static long reserve(Model m,String instructions,String prompt,int output) {
        // Conservative approximation: each UTF-8 byte as token + 2048 protocol tokens.
        return cost(m,instructions.getBytes(StandardCharsets.UTF_8).length+
                prompt.getBytes(StandardCharsets.UTF_8).length+2048L,output);
    }
    static String limit(String s,int max) {
        if(s==null) return "";
        if(s.length()<=max) return s;
        int end=max;
        if(Character.isHighSurrogate(s.charAt(end-1))) end--;
        return s.substring(0,end);
    }
    static final Pattern SECRETS = Pattern.compile("(?i)\\b(?:sk-[a-z0-9_-]{8,}|bearer\\s+[^\\s]+|(?:api[_ -]?key|token|password|secret)\\s*[:=]\\s*[^\\s]+)");
    static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    static final Pattern IPV4 = Pattern.compile("(?<![\\d.])(?:\\d{1,3}\\.){3}\\d{1,3}(?![\\d.])");
    static final Pattern URL = Pattern.compile("(?i)https?://[^\\s]+");
    static String sanitize(String s,String key,int max) {
        if(s==null) return "";
        // Replace exact configured secret even if it does not match the generic pattern.
        if(key!=null&&!key.isBlank()) s=s.replace(key,"[REDACTED]");
        s=SECRETS.matcher(s).replaceAll("[REDACTED]");
        s=EMAIL.matcher(s).replaceAll("[EMAIL]");
        s=IPV4.matcher(s).replaceAll("[IP]");
        s=URL.matcher(s).replaceAll("[URL]");
        s=s.replaceAll("[\\p{Cc}\\p{Cf}&&[^\\n\\t]]"," ").replace("§","").strip();
        return limit(s,max);
    }
    static String money(long micros) { return String.format(java.util.Locale.ROOT,"$%.4f",micros/1_000_000.0); }
}
