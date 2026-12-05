package dev.dydiscord;

import dev.dydiscord.chat.*;
import dev.dydiscord.config.*;
import dev.dydiscord.discord.Bot;
import dev.dydiscord.storage.Store;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 1.5.0 chat: @mentions of linked players, blocked words and player heads on event cards. */
class Release150ChatTest {
    static final String CHANNEL="423456789012345678",GUILD="123456789012345678",STEVE_DISCORD="223456789012345678";
    @TempDir Path folder;Configuration config;DyDiscord plugin;Bot bot;ChatBridge bridge;TestSupport.Time time;Player alice,steve;Server server;

    private Player player(String name){Player p=mock(Player.class);when(p.getName()).thenReturn(name);when(p.getUniqueId()).thenReturn(UUID.randomUUID());when(p.isOnline()).thenReturn(true);when(p.hasPermission(anyString())).thenReturn(true);when(p.getMetadata(anyString())).thenReturn(List.of());when(p.canSee(any(Player.class))).thenReturn(true);return p;}
    @BeforeEach void setup()throws Exception{
        config=TestSupport.config(folder);config.change("bot.yml","guild-id",GUILD);config.change("bot.yml","chat.channel-id",CHANNEL);
        plugin=mock(DyDiscord.class);bot=mock(Bot.class);time=new TestSupport.Time();when(plugin.clock()).thenReturn(time);when(plugin.settings()).thenAnswer(i->config.active().settings());when(plugin.messages()).thenAnswer(i->config.active().messages());when(plugin.bot()).thenReturn(bot);when(plugin.ready()).thenReturn(true);
        when(bot.usable()).thenReturn(true);when(bot.content()).thenReturn(true);when(bot.alive(7)).thenReturn(true);when(bot.generation()).thenReturn(7L);when(bot.applied()).thenAnswer(i->config.active().settings());when(bot.activeLanguage()).thenReturn("en");when(plugin.getLogger()).thenReturn(java.util.logging.Logger.getLogger("chat-150"));
        server=mock(Server.class);when(plugin.getServer()).thenReturn(server);alice=player("Alice");steve=player("Steve_1");doReturn(List.of(alice,steve)).when(server).getOnlinePlayers();
        when(server.getPlayerExact("Steve_1")).thenReturn(steve);when(server.getPlayerExact("Alice")).thenReturn(alice);
        UUID steveId=steve.getUniqueId(),aliceId=alice.getUniqueId();when(plugin.cachedLink(steveId)).thenReturn(Optional.of(new Store.Link(steveId,STEVE_DISCORD,"Steve_1",Instant.EPOCH,"1")));when(plugin.cachedLink(aliceId)).thenReturn(Optional.empty());
        when(plugin.getDataFolder()).thenReturn(folder.toFile());doAnswer(i->{((Runnable)i.getArgument(0)).run();return null;}).when(plugin).onMain(any());
        bridge=new ChatBridge(plugin);when(plugin.chat()).thenReturn(bridge);bridge.preference(alice.getUniqueId()).get(5,TimeUnit.SECONDS);
    }
    @AfterEach void close(){bridge.close();}
    private ChatBridge.Outgoing sent()throws Exception{bridge.flush();var payload=ArgumentCaptor.forClass(ChatBridge.Outgoing.class);verify(bot,atLeastOnce()).sendChat(payload.capture(),any());return payload.getValue();}

    @Test void mentionsAreOffByDefaultAndStayPlainText()throws Exception{
        bridge.minecraft(alice,"hey @Steve_1");ChatBridge.Outgoing out=sent();
        assertFalse(out.text().contains("<@"));assertTrue(out.mentions().isEmpty());
    }
    @Test void aLinkedOnlinePlayerIsPingedAndOnlyThatUserMayBeMentioned()throws Exception{
        config.change("bot.yml","chat.mentions",true);
        bridge.minecraft(alice,"hey @Steve_1 and @Alice and @Nobody");ChatBridge.Outgoing out=sent();
        assertTrue(out.text().contains("<@"+STEVE_DISCORD+">"),out.text());assertEquals(List.of(STEVE_DISCORD),out.mentions());
        assertFalse(out.text().contains("<@"+"Alice"));
    }
    @Test void hiddenPlayersAreNeverPinged()throws Exception{
        config.change("bot.yml","chat.mentions",true);var flag=mock(org.bukkit.metadata.MetadataValue.class);when(flag.asBoolean()).thenReturn(true);when(steve.hasMetadata("vanished")).thenReturn(true);when(steve.getMetadata("vanished")).thenReturn(List.of(flag));
        bridge.minecraft(alice,"hey @Steve_1");ChatBridge.Outgoing out=sent();assertTrue(out.mentions().isEmpty());assertFalse(out.text().contains("<@"));
    }
    @Test void webhookChatCarriesTheMentionInItsBody()throws Exception{
        config.change("bot.yml","chat.mentions",true);config.change("bot.yml","chat.webhook.enabled",true);
        bridge.minecraft(alice,"@Steve_1 look");ChatBridge.Outgoing out=sent();assertTrue(out.body().startsWith("<@"+STEVE_DISCORD+">"),out.body());assertEquals(List.of(STEVE_DISCORD),out.mentions());
    }
    @Test void blockedWordsAreNotRelayedToDiscord()throws Exception{
        config.change("bot.yml","chat.blocked-words",List.of("secretbase"));
        bridge.minecraft(alice,"meet at the SecretBase");assertEquals(0,bridge.queued());
        bridge.minecraft(alice,"meet at spawn");assertEquals(1,bridge.queued());
    }
    @Test void eventCardsShowThePlayerHeadOnlyWithWebhookChat()throws Exception{
        config.change("bot.yml","chat.events.join.enabled",true);
        bridge.event("join",alice,"");ChatBridge.Outgoing plain=sent();assertNull(plain.author());
        config.change("bot.yml","chat.webhook.enabled",true);reset(bot);when(bot.usable()).thenReturn(true);when(bot.alive(7)).thenReturn(true);when(bot.generation()).thenReturn(7L);when(bot.activeLanguage()).thenReturn("en");
        time.advance(5);bridge.event("join",alice,"");ChatBridge.Outgoing head=sent();
        assertEquals("Alice",head.author());assertTrue(head.avatar().contains(alice.getUniqueId().toString()));assertNull(head.username(),"events never go through the webhook");
    }
}
