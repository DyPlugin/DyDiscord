package dev.dydiscord.discord;

import dev.dydiscord.DyDiscord;
import dev.dydiscord.TestSupport;
import dev.dydiscord.config.Configuration;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.*;
import net.dv8tion.jda.api.entities.channel.concrete.*;
import net.dv8tion.jda.api.managers.Presence;
import net.dv8tion.jda.api.managers.channel.concrete.ThreadChannelManager;
import net.dv8tion.jda.api.requests.restaction.MessageCreateAction;
import net.dv8tion.jda.api.requests.restaction.pagination.ThreadChannelPaginationAction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class Release150DiscordTest {
    @TempDir Path folder;
    private DyDiscord host(Configuration config,Bot bot,TestSupport.Time time){
        DyDiscord plugin=mock(DyDiscord.class);when(plugin.settings()).thenAnswer(i->config.active().settings());when(plugin.messages()).thenAnswer(i->config.active().messages());when(plugin.ready()).thenReturn(true);when(plugin.clock()).thenReturn(time);when(plugin.bot()).thenReturn(bot);
        doAnswer(call->{try{return CompletableFuture.completedFuture(((Callable<?>)call.getArgument(0)).call());}catch(Exception failure){return CompletableFuture.failedFuture(failure);}}).when(plugin).submit(any());
        return plugin;
    }

    @Test void presenceIsOnlySentWhenItChangedOrTheClientIsNew()throws Exception{
        Configuration config=TestSupport.config(folder);Bot bot=mock(Bot.class);JDA first=mock(JDA.class),second=mock(JDA.class);Presence p1=mock(Presence.class),p2=mock(Presence.class);
        when(first.getPresence()).thenReturn(p1);when(second.getPresence()).thenReturn(p2);when(bot.client()).thenReturn(first);
        ServerActivity activity=new ServerActivity(host(config,bot,new TestSupport.Time()));
        activity.updatePresence("watching","3/20 players online");activity.updatePresence("watching","3/20 players online");verify(p1,times(1)).setActivity(any());
        activity.updatePresence("watching","4/20 players online");verify(p1,times(2)).setActivity(any());
        when(bot.client()).thenReturn(second);activity.updatePresence("watching","4/20 players online");verify(p2).setActivity(argThat(a->a.getName().equals("4/20 players online")&&a.getType()==Activity.ActivityType.WATCHING));
    }
    @Test void topicIsEditedOnlyWhenDueAndChanged()throws Exception{
        Configuration config=TestSupport.config(folder);config.change("bot.yml","channel-topic.channel-id","723456789012345678");config.change("bot.yml","channel-topic.enabled",true);
        Bot bot=mock(Bot.class);TestSupport.Time time=new TestSupport.Time();DyDiscord plugin=host(config,bot,time);
        TextChannel channel=mock(TextChannel.class);Guild guild=mock(Guild.class);SelfMember self=mock(SelfMember.class);when(channel.getGuild()).thenReturn(guild);when(guild.getSelfMember()).thenReturn(self);when(self.hasPermission(eq(channel),any(Permission[].class))).thenReturn(true);
        when(bot.channel("723456789012345678")).thenReturn(channel);var manager=mock(net.dv8tion.jda.api.managers.channel.concrete.TextChannelManager.class);when(channel.getManager()).thenReturn(manager);when(manager.setTopic(anyString())).thenReturn(manager);
        ServerActivity activity=new ServerActivity(plugin);var settings=config.active().settings().bridge();
        activity.updateTopic(settings,"🟢 3/20",false);verify(manager).setTopic("🟢 3/20");
        activity.updateTopic(settings,"🟢 3/20",false);time.advance(3600);activity.updateTopic(settings,"🟢 3/20",false);verify(manager,times(1)).setTopic(anyString());
        activity.updateTopic(settings,"🟢 4/20",false);verify(manager).setTopic("🟢 4/20");
        activity.updateTopic(settings,"🟢 5/20",false);verify(manager,never()).setTopic("🟢 5/20");
        time.advance(600);activity.updateTopic(settings,"🟢 5/20",false);verify(manager).setTopic("🟢 5/20");
    }

    @SuppressWarnings("unchecked")
    @Test void anArchivedTicketThreadIsReopenedInsteadOfStartingASecondTicket()throws Exception{
        Configuration config=TestSupport.config(folder);config.change("bot.yml","tickets.channel-id","523456789012345678");config.change("bot.yml","tickets.enabled",true);
        Bot bot=mock(Bot.class);DyDiscord plugin=host(config,bot,new TestSupport.Time());when(bot.usable()).thenReturn(true);
        JDA jda=mock(JDA.class);when(bot.client()).thenReturn(jda);when(jda.getThreadChannelById("1001")).thenReturn(null);
        TextChannel parent=mock(TextChannel.class);Guild guild=mock(Guild.class);SelfMember self=mock(SelfMember.class);when(parent.getGuild()).thenReturn(guild);when(guild.getSelfMember()).thenReturn(self);when(self.hasPermission(eq(parent),eq(Permission.MANAGE_THREADS))).thenReturn(true);
        when(bot.channel("523456789012345678")).thenReturn(parent);
        ThreadChannelPaginationAction privatePages=mock(ThreadChannelPaginationAction.class),publicPages=mock(ThreadChannelPaginationAction.class);when(privatePages.limit(100)).thenReturn(privatePages);when(publicPages.limit(100)).thenReturn(publicPages);
        when(parent.retrieveArchivedPrivateThreadChannels()).thenReturn(privatePages);when(parent.retrieveArchivedPublicThreadChannels()).thenReturn(publicPages);
        ThreadChannel thread=mock(ThreadChannel.class);when(thread.getId()).thenReturn("1001");when(thread.isArchived()).thenReturn(true);ThreadChannelManager manager=mock(ThreadChannelManager.class);when(thread.getManager()).thenReturn(manager);when(manager.setArchived(false)).thenReturn(manager);
        MessageCreateAction send=mock(MessageCreateAction.class);when(thread.sendMessage(any(net.dv8tion.jda.api.utils.messages.MessageCreateData.class))).thenReturn(send);when(send.setAllowedMentions(any())).thenReturn(send);
        when(bot.await(privatePages)).thenReturn(List.of(thread));
        TicketThreads tickets=new TicketThreads(plugin,bot);
        assertTrue(tickets.post("1001","more details"));verify(bot).await(manager);verify(bot).await(send);
        when(thread.isLocked()).thenReturn(true);assertFalse(tickets.post("1001","locked"),"a locked thread stays closed");
        when(bot.await(privatePages)).thenReturn(List.of());when(bot.await(publicPages)).thenReturn(List.of());assertFalse(tickets.post("2002","gone"));
    }
}
