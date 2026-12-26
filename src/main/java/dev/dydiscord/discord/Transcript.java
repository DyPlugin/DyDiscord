package dev.dydiscord.discord;

import net.dv8tion.jda.api.components.container.Container;
import net.dv8tion.jda.api.components.textdisplay.TextDisplay;
import net.dv8tion.jda.api.entities.Message;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Plain-text copy of a ticket thread, oldest message first; times are UTC. */
public final class Transcript {
    public static final int MAX_MESSAGES=1000;
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneOffset.UTC);
    private Transcript(){}
    /** messages comes newest first, as Discord returns it. */
    static String text(String title,List<Message> messages){
        StringBuilder out=new StringBuilder(title).append(" (UTC)\n\n");
        for(int i=messages.size()-1;i>=0;i--){
            Message message=messages.get(i);out.append('[').append(TIME.format(message.getTimeCreated())).append("] ").append(message.getAuthor().getName()).append(": ").append(body(message).replace("\n","\n    ")).append('\n');
        }
        return out.toString();
    }
    /** The player's messages are cards sent by the bot, so the text of cards is read as well. */
    private static String body(Message message){
        List<String> parts=new ArrayList<>();if(!message.getContentDisplay().isBlank())parts.add(message.getContentDisplay());
        for(var top:message.getComponents())if(top instanceof Container card)for(var child:card.getComponents())if(child instanceof TextDisplay text)parts.add(text.getContent());
        for(Message.Attachment file:message.getAttachments())parts.add(file.getUrl());
        return String.join("\n",parts);
    }
    static net.dv8tion.jda.api.utils.messages.MessageCreateData card(String text,net.dv8tion.jda.api.utils.FileUpload file){
        return new net.dv8tion.jda.api.utils.messages.MessageCreateBuilder().setComponents(Container.of(TextDisplay.of(text),net.dv8tion.jda.api.components.filedisplay.FileDisplay.fromFile(file)).withAccentColor(0xAAAAAA)).useComponentsV2().setAllowedMentions(List.of()).build();
    }
    static String fileName(String title,String threadId){String safe=title.replaceAll("[^A-Za-z0-9_-]+","-").replaceAll("^-+|-+$","");return (safe.isEmpty()?"ticket":safe.length()>60?safe.substring(0,60):safe)+"-"+threadId+".txt";}
}
