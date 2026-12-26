package dev.dydiscord.discord;

import dev.dydiscord.DyDiscord;
import dev.dydiscord.config.*;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.concrete.*;
import net.dv8tion.jda.api.utils.messages.MessageCreateBuilder;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Discord side of support tickets: one thread per ticket in the tickets channel. Every method blocks on Discord and runs on the plugin I/O worker. */
public final class TicketThreads {
    private final DyDiscord plugin;private final Bot bot;
    public TicketThreads(DyDiscord plugin,Bot bot){this.plugin=plugin;this.bot=bot;}

    /** Thread title from the template; the player name is plain text, at most 100 characters in all. */
    public static String title(String template,String player){String value=template.replace("{player}",player).replaceAll("[\\p{Cntrl}]"," ").strip();if(value.isEmpty())value=player;return value.length()>100?value.substring(0,100):value;}
    /** Opens a thread for a new ticket with its first message and returns the thread ID. Private when possible and wanted. */
    public String open(String player,String text)throws Exception{
        FeatureSettings.Tickets settings=plugin.settings().features().tickets();
        TextChannel channel=bot.channel(settings.channel());Member self=channel.getGuild().getSelfMember();
        boolean privateThread=settings.privateThreads()&&self.hasPermission(channel,Permission.CREATE_PRIVATE_THREADS);
        if(!self.hasPermission(channel,Permission.VIEW_CHANNEL,Permission.MESSAGE_SEND_IN_THREADS)||!privateThread&&!self.hasPermission(channel,Permission.CREATE_PUBLIC_THREADS))throw new IllegalStateException("Ticket channel permissions unavailable");
        var action=channel.createThreadChannel(title(plugin.messages().get(true,bot.activeLanguage(),"ticket-thread-name"),player),privateThread);
        if(privateThread)action=action.setInvitable(false);
        ThreadChannel thread=bot.await(action);
        String role=settings.pingRole();
        String title=title(plugin.messages().get(true,bot.activeLanguage(),"ticket-thread-name"),player);
        var message=new MessageCreateBuilder().setComponents(Cards.titled("🎫 "+title,(role.isEmpty()?"":"<@&"+role+">\n")+text,"<t:"+plugin.clock().instant().getEpochSecond()+":f>",0x55AAFF)).useComponentsV2().setAllowedMentions(List.of());
        if(!role.isEmpty())message.mentionRoles(role);
        bot.await(thread.sendMessage(message.build()));
        return thread.getId();
    }
    /**
     * The open thread of a ticket. Discord archives quiet threads after a while and JDA only caches active ones, so a
     * ticket left alone for a day used to look closed and the player's next message opened a second ticket. An
     * archived thread that is not locked is now found among the channel's recent archived threads and reopened.
     */
    private ThreadChannel open(String threadId)throws Exception{
        var jda=bot.client();if(jda==null||!bot.usable())return null;ThreadChannel thread=jda.getThreadChannelById(threadId);
        if(thread==null)thread=archived(threadId);
        if(thread==null||thread.isLocked())return null;
        if(thread.isArchived())bot.await(thread.getManager().setArchived(false));
        return thread;
    }
    private ThreadChannel archived(String threadId)throws Exception{
        String parent=plugin.settings().features().tickets().channel();if(parent.isEmpty())return null;TextChannel channel=bot.channel(parent);
        boolean canPrivate=channel.getGuild().getSelfMember().hasPermission(channel,Permission.MANAGE_THREADS);
        for(var pages:canPrivate?List.of(channel.retrieveArchivedPrivateThreadChannels(),channel.retrieveArchivedPublicThreadChannels()):List.of(channel.retrieveArchivedPrivateJoinedThreadChannels(),channel.retrieveArchivedPublicThreadChannels()))
            for(ThreadChannel candidate:bot.await(pages.limit(100)))if(candidate.getId().equals(threadId))return candidate;
        return null;
    }
    /** Adds the player's message to an open ticket thread; false when the thread was closed, archived or deleted. */
    public boolean post(String threadId,String text)throws Exception{
        ThreadChannel thread=open(threadId);if(thread==null)return false;
        bot.await(thread.sendMessage(dev.dydiscord.discord.PanelView.create(Cards.log(text,0x55AAFF,"",plugin.clock().instant()))).setAllowedMentions(List.of()));return true;
    }
    /** Posts the closing note and archives the thread; it is locked too when the bot can manage threads. */
    public void close(String threadId,String text)throws Exception{
        ThreadChannel thread=open(threadId);if(thread==null)return;
        bot.await(thread.sendMessage(dev.dydiscord.discord.PanelView.create(Cards.log(text,0xAAAAAA,"",plugin.clock().instant()))).setAllowedMentions(List.of()));
        transcript(thread);
        var manager=thread.getManager().setArchived(true);if(thread.getGuild().getSelfMember().hasPermission(thread.getParentChannel(),Permission.MANAGE_THREADS))manager=manager.setLocked(true);
        bot.await(manager);
    }
    /** Copies the thread to tickets.transcript-channel-id as a text file; a failure is logged and never keeps the ticket open. */
    private void transcript(ThreadChannel thread)throws InterruptedException{
        String target=plugin.settings().guard().transcriptChannel();if(target.isEmpty())return;
        try{
            TextChannel channel=bot.channel(target);
            if(!channel.getGuild().getSelfMember().hasPermission(channel,Permission.VIEW_CHANNEL,Permission.MESSAGE_SEND,Permission.MESSAGE_ATTACH_FILES))throw new IllegalStateException("Transcript channel permissions unavailable");
            List<net.dv8tion.jda.api.entities.Message> messages=thread.getIterableHistory().takeAsync(Transcript.MAX_MESSAGES).get(20,TimeUnit.SECONDS);
            var file=net.dv8tion.jda.api.utils.FileUpload.fromData(Transcript.text(thread.getName(),messages).getBytes(java.nio.charset.StandardCharsets.UTF_8),Transcript.fileName(thread.getName(),thread.getId()));
            String text=bot.text("ticket-transcript",java.util.Map.of("title",thread.getName(),"count",Integer.toString(messages.size())));
            bot.await(channel.sendMessage(Transcript.card(text,file)).setAllowedMentions(List.of()));
        }catch(InterruptedException stopping){throw stopping;}
        catch(Exception failure){plugin.error(failure);}
    }
    /** True for threads of the configured tickets channel. */
    public boolean ticketThread(ThreadChannel thread,Settings settings){String channel=settings.features().tickets().channel();return !channel.isEmpty()&&thread!=null&&thread.getParentChannel()!=null&&channel.equals(thread.getParentChannel().getId());}
}
