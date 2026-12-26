package com.mouseslam.ai;

import com.google.gson.*;
import java.net.URI;
import java.net.http.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

final class OpenAI {
    static final int MAX_RESPONSE=512*1024;
    private final String key;
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    OpenAI(String key){this.key=key;}
    static JsonObject request(String model,String instructions,String input,int max) {
        JsonObject body=new JsonObject();
        body.addProperty("model",model);body.addProperty("instructions",instructions);
        body.addProperty("input",input);body.addProperty("max_output_tokens",max);body.addProperty("store",false);body.addProperty("service_tier","default");
        JsonObject reasoning=new JsonObject();reasoning.addProperty("effort","none");body.add("reasoning",reasoning);
        return body;
    }
    static final class ApiException extends IOException {
        final int status;
        ApiException(int status){super("HTTP "+status);this.status=status;}
    }
    private JsonObject post(String path,JsonObject body) throws IOException,InterruptedException {
        // Fixed origin, no redirects, no tools, no raw response/error logging.
        HttpRequest req=HttpRequest.newBuilder(URI.create("https://api.openai.com/v1/"+path))
          .timeout(Duration.ofSeconds(25)).header("Authorization","Bearer "+key)
          .header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        HttpResponse<byte[]> res=client.send(req,HttpResponse.BodyHandlers.ofByteArray());
        if(res.statusCode()!=200) throw new ApiException(res.statusCode());
        if(res.body().length>MAX_RESPONSE) throw new IOException("Response too large");
        try {return JsonParser.parseString(new String(res.body(),StandardCharsets.UTF_8)).getAsJsonObject();}
        catch(RuntimeException e){throw new IOException("Unexpected response format");}
    }
    record Result(String text,long input,long output,boolean incomplete) {}
    static Result parse(JsonObject root) {
        StringBuilder text=new StringBuilder();
        for(JsonElement e:root.getAsJsonArray("output")) {
            JsonObject item=e.getAsJsonObject();
            if(!"message".equals(item.get("type").getAsString())||!item.has("content")) continue;
            for(JsonElement ce:item.getAsJsonArray("content")) {
                JsonObject c=ce.getAsJsonObject();String type=c.get("type").getAsString();
                if("output_text".equals(type)&&c.has("text")) text.append(c.get("text").getAsString()).append('\n');
                else if("refusal".equals(type)&&c.has("refusal")) text.append(c.get("refusal").getAsString()).append('\n');
            }
        }
        long input=-1,output=-1;
        if(root.has("usage")&&root.get("usage").isJsonObject()) {
            JsonObject u=root.getAsJsonObject("usage");
            if(u.has("input_tokens")&&u.has("output_tokens")) {
                input=u.get("input_tokens").getAsLong();output=u.get("output_tokens").getAsLong();
            }
        }
        boolean incomplete=!root.has("status")||!"completed".equals(root.get("status").getAsString());
        return new Result(text.toString().strip(),input,output,incomplete);
    }
    Result respond(Policy.Model model,String instructions,String prompt,int max) throws IOException,InterruptedException {
        try {return parse(post("responses",request(model.id(),instructions,prompt,max)));}
        catch(JsonParseException|IllegalStateException|NullPointerException|UnsupportedOperationException e){throw new IOException("Unexpected response format");}
    }
    static List<String> parseModeration(JsonObject root) {
        JsonObject r=root.getAsJsonArray("results").get(0).getAsJsonObject();
        if(!r.get("flagged").getAsBoolean()) return List.of();
        List<String> categories=new ArrayList<>();
        for(var e:r.getAsJsonObject("categories").entrySet()) {
            if(e.getValue().isJsonPrimitive()&&e.getValue().getAsBoolean())
                categories.add(Policy.limit(e.getKey().replaceAll("[^a-zA-Z0-9_/-]",""),64));
        }
        if(categories.isEmpty()) categories.add("flagged");
        return List.copyOf(categories.subList(0,Math.min(20,categories.size())));
    }
    List<String> moderate(String model,String input) throws IOException,InterruptedException {
        JsonObject body=new JsonObject();body.addProperty("model",model);body.addProperty("input",input);
        return parseModeration(post("moderations",body));
    }
}
