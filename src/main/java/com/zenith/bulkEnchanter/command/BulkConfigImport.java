package com.zenith.bulkEnchanter.command;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

public final class BulkConfigImport {
    private BulkConfigImport() {}
    public static URI attachment(String text) {
        var uri=URI.create(text.strip());
        if(!"https".equals(uri.getScheme()) || !Set.of("cdn.discordapp.com","media.discordapp.net").contains(uri.getHost()) || uri.getUserInfo()!=null)
            throw new IllegalArgumentException("Use a Discord HTTPS attachment URL");
        return uri;
    }
    public static List<String> commands(String document) {
        var commands=document.lines().map(String::strip).filter(s->s.startsWith(".")).map(s->s.substring(1)).toList();
        if(commands.isEmpty())throw new IllegalArgumentException("No dot-prefixed commands found");
        if(commands.size()>2000)throw new IllegalArgumentException("Maximum 2000 commands per import");
        for(var command:commands) {
            if(!command.startsWith("bulkEnchanter "))throw new IllegalArgumentException("Only bulkEnchanter configuration commands may be imported");
            var operation=command.substring("bulkEnchanter ".length()).split("\\s+",2)[0];
            if(!Set.of("set","addOutput","delOutput","addEnchant","delEnchant","setRatio","delRatio").contains(operation))
                throw new IllegalArgumentException("Not an importable configuration command: "+command);
        }
        return commands;
    }
    public static String download(String url) throws Exception {
        var request=HttpRequest.newBuilder(attachment(url)).timeout(Duration.ofSeconds(30)).GET().build();
        var response=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build().send(request,HttpResponse.BodyHandlers.ofString());
        if(response.statusCode()!=200)throw new IllegalArgumentException("Attachment download failed: HTTP "+response.statusCode());
        if(response.body().length()>1_000_000)throw new IllegalArgumentException("Configuration document exceeds 1 MB");
        return response.body();
    }
}
