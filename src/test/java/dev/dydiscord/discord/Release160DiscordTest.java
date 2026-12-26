package dev.dydiscord.discord;

import dev.dydiscord.*;
import dev.dydiscord.config.Configuration;
import dev.dydiscord.console.*;
import dev.dydiscord.storage.Store;
import net.dv8tion.jda.api.*;
import net.dv8tion.jda.api.entities.*;
import net.dv8tion.jda.api.entities.channel.concrete.*;
import net.dv8tion.jda.api.managers.channel.concrete.ThreadChannelManager;
import net.dv8tion.jda.api.requests.RestAction;
import net.dv8tion.jda.api.requests.restaction.MessageCreateAction;
import net.dv8tion.jda.api.requests.restaction.pagination.MessagePaginationAction;
import net.dv8tion.jda.api.utils.messages.MessageCreateData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class Release160DiscordTest {
    @TempDir Path folder;
    private Configuration connected()throws Exception{Configuration config=TestSupport.config(folder);config.change("bot.yml","token","synthetic-test-token");config.change("bot.yml","guild-id","123456789012345678");config.change("bot.yml","enabled",true);return config;}
    private DyDiscord host(Configuration config)throws Exception{
        DyDiscord plugin=mock(DyDiscord.class);Store store=mock(Store.class);when(store.panel()).thenReturn(Optional.empty());when(plugin.store()).thenReturn(store);when(plugin.settings()).thenAnswer(i->config.active().settings());when(plugin.messages()).thenAnswer(i->config.active().messages());
        when(plugin.ready()).thenReturn(true);when(plugin.clock()).thenReturn(new TestSupport.Time());ConsoleBridge console=mock(ConsoleBridge.class);when(console.buffer()).thenReturn(new LogBuffer());when(plugin.console()).thenReturn(console);return plugin;
    }
    /** Starts the bot with a login that ends when the latch opens. */
    private JDA start(Bot bot,CountDownLatch answer,JDA client){
        when(client.getRegisteredListeners()).thenReturn(List.of());JDABuilder builder=mock(JDABuilder.class,RETURNS_SELF);doAnswer(call->{answer.await();return client;}).when(builder).build();
        try(var builders=mockStatic(JDABuilder.class)){builders.when(()->JDABuilder.createLight(anyString(),anyCollection())).thenReturn(builder);bot.start();}return client;
    }
    @Test void aSlowLoginFreesTheWorkerAndTheBotConnectsWhenDiscordAnswers()throws Exception{
        DyDiscord plugin=host(connected());Bot bot=new Bot(plugin);bot.loginMillis=100;CountDownLatch answer=new CountDownLatch(1);JDA client=mock(JDA.class);
        long start=System.nanoTime();start(bot,answer,client);assertTrue(System.nanoTime()-start<TimeUnit.SECONDS.toNanos(5));
        assertEquals(Bot.State.STARTING,bot.state());assertNull(bot.client());verify(plugin).warn("setup-login-waiting");
        long session=bot.generation();bot.connectIfConfigured();assertEquals(session,bot.generation(),"a reload does not start a second login");
        answer.countDown();for(int i=0;i<200&&bot.client()==null;i++)Thread.sleep(10);assertSame(client,bot.client());verify(client,never()).shutdownNow();
    }
    @Test void aLoginThatAnswersAfterARestartIsClosedAgain()throws Exception{
        DyDiscord plugin=host(connected());Bot bot=new Bot(plugin);bot.loginMillis=100;CountDownLatch answer=new CountDownLatch(1);JDA client=start(bot,answer,mock(JDA.class));
        bot.stop();assertEquals(Bot.State.DISABLED,bot.state());answer.countDown();verify(client,timeout(5_000)).shutdownNow();assertNull(bot.client());
    }

    private static Message message(String author,String text,String card,int minute){
        Message message=mock(Message.class);User user=mock(User.class);when(user.getName()).thenReturn(author);when(message.getAuthor()).thenReturn(user);when(message.getContentDisplay()).thenReturn(text);when(message.getTimeCreated()).thenReturn(OffsetDateTime.parse("2026-12-20T14:0"+minute+":00Z"));
        doReturn(card==null?List.of():List.of(Cards.text(card))).when(message).getComponents();when(message.getAttachments()).thenReturn(List.of());return message;
    }
    @Test void aTranscriptListsTheMessagesInOrderIncludingThePlayersCards(){
        String text=Transcript.text("Ticket: Alex",List.of(message("mod","Fixed\nnow",null,2),message("DyDiscord","","**Alex**: help",1)));
        assertEquals("Ticket: Alex (UTC)\n\n[2026-12-20 14:01] DyDiscord: **Alex**: help\n[2026-12-20 14:02] mod: Fixed\n    now\n",text);
        assertEquals("Ticket-Alex-1001.txt",Transcript.fileName("Ticket: Alex","1001"));assertEquals("ticket-1001.txt",Transcript.fileName("Тикет","1001"));
    }
    @Test void closingATicketPostsTheTranscriptAndAFailureStillClosesIt()throws Exception{
        Configuration config=connected();DyDiscord plugin=host(config);Bot bot=mock(Bot.class);when(plugin.bot()).thenReturn(bot);when(bot.usable()).thenReturn(true);when(bot.text(anyString(),anyMap())).thenAnswer(call->config.active().messages().render(true,"en",call.getArgument(0),call.getArgument(1)));
        JDA client=mock(JDA.class);when(bot.client()).thenReturn(client);ThreadChannel thread=mock(ThreadChannel.class);when(client.getThreadChannelById("1001")).thenReturn(thread);when(thread.getName()).thenReturn("Ticket: Alex");when(thread.getId()).thenReturn("1001");
        when(thread.sendMessage(any(MessageCreateData.class))).thenReturn(mock(MessageCreateAction.class,RETURNS_SELF));ThreadChannelManager manager=mock(ThreadChannelManager.class,RETURNS_SELF);when(thread.getManager()).thenReturn(manager);
        Guild guild=mock(Guild.class);SelfMember self=mock(SelfMember.class);when(thread.getGuild()).thenReturn(guild);when(guild.getSelfMember()).thenReturn(self);
        MessagePaginationAction history=mock(MessagePaginationAction.class);when(thread.getIterableHistory()).thenReturn(history);var first=List.of(message("mod","Fixed",null,2));when(history.takeAsync(Transcript.MAX_MESSAGES)).thenReturn(CompletableFuture.completedFuture(first));
        TextChannel archive=mock(TextChannel.class);when(archive.getGuild()).thenReturn(guild);when(bot.channel("823456789012345678")).thenReturn(archive);List<MessageCreateData> sent=new ArrayList<>();
        when(archive.sendMessage(any(MessageCreateData.class))).thenAnswer(call->{sent.add(call.getArgument(0));return mock(MessageCreateAction.class,RETURNS_SELF);});
        TicketThreads tickets=new TicketThreads(plugin,bot);
        tickets.close("1001","closed");verify(thread,never()).getIterableHistory();
        config.change("bot.yml","tickets.transcript-channel-id","823456789012345678");
        tickets.close("1001","closed");assertTrue(sent.isEmpty(),"no Attach Files permission");verify(plugin).error(any(IllegalStateException.class));verify(manager,times(2)).setArchived(true);
        when(self.hasPermission(archive,Permission.VIEW_CHANNEL,Permission.MESSAGE_SEND,Permission.MESSAGE_ATTACH_FILES)).thenReturn(true);
        tickets.close("1001","closed");assertEquals(1,sent.size());assertTrue(TestSupport.v2Text(sent.get(0)).contains("transcript with 1 messages"),TestSupport.v2Text(sent.get(0)));assertEquals("Ticket-Alex-1001.txt",sent.get(0).getAllDistinctFiles().iterator().next().getName());verify(manager,times(3)).setArchived(true);
    }
    @Test void aStaffAlertIsPostedWithOnlyTheConfiguredRoleMentioned()throws Exception{
        Configuration config=connected();DyDiscord plugin=host(config);Bot bot=mock(Bot.class);when(plugin.bot()).thenReturn(bot);when(bot.usable()).thenReturn(true);when(bot.activeLanguage()).thenReturn("en");
        doAnswer(call->{try{return CompletableFuture.completedFuture(((Callable<?>)call.getArgument(0)).call());}catch(Exception failure){return CompletableFuture.failedFuture(failure);}}).when(plugin).submit(any());
        config.change("bot.yml","staff-alerts.enabled",true);config.change("bot.yml","staff-alerts.channel-id","823456789012345678");config.change("bot.yml","staff-alerts.ping-role-id","923456789012345678");
        Guild guild=mock(Guild.class);SelfMember self=mock(SelfMember.class);when(guild.getSelfMember()).thenReturn(self);TextChannel channel=mock(TextChannel.class);when(channel.getGuild()).thenReturn(guild);when(bot.channel("823456789012345678")).thenReturn(channel);
        when(self.hasPermission(channel,Permission.VIEW_CHANNEL,Permission.MESSAGE_SEND)).thenReturn(true);List<MessageCreateData> sent=new ArrayList<>();when(channel.sendMessage(any(MessageCreateData.class))).thenAnswer(call->{sent.add(call.getArgument(0));return mock(MessageCreateAction.class,RETURNS_SELF);});
        assertTrue(new dev.dydiscord.alerts.StaffAlerts(plugin).offer("DyMarket","Alex sold 64 diamonds <@&123456789012345678>"));
        assertEquals(1,sent.size());String text=TestSupport.v2Text(sent.get(0));assertTrue(text.contains("<@&923456789012345678>"),text);assertTrue(text.contains("**DyMarket**: Alex sold 64 diamonds"),text);assertFalse(text.contains("<@&123456789012345678>"),text);
        assertEquals(Set.of("923456789012345678"),sent.get(0).getMentionedRoles());assertTrue(sent.get(0).getAllowedMentions().isEmpty());verify(plugin,never()).error(any());
    }
}
