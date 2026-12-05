package dev.dydiscord;

import dev.dydiscord.chat.*;
import dev.dydiscord.config.*;
import dev.dydiscord.console.LogBuffer;
import dev.dydiscord.discord.*;
import dev.dydiscord.language.Messages;
import org.bukkit.Server;
import org.bukkit.command.Command;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class Release150Test {
    @TempDir Path folder;
    static Settings read(Map<String,Object> bot)throws Exception{return Settings.read(Release140Test.yaml("/config.yml"),bot,null);}
    static Map<String,Object> bot()throws Exception{return Release140Test.yaml("/bot.yml");}
    static void put(Map<String,Object> root,String path,Object value){Release140Test.put(root,path,value);}

    @Test void everyNewOptionStartsOffAndMatchesTheBundledFile()throws Exception{
        Settings settings=TestSupport.settings();
        assertEquals(BridgeSettings.defaults(),settings.bridge());
        assertFalse(settings.bridge().staffChat().enabled());assertFalse(settings.bridge().presence().enabled());assertFalse(settings.bridge().topic().enabled());
        assertEquals("watching",settings.bridge().presence().type());assertEquals(10,settings.bridge().topic().intervalMinutes());assertTrue(settings.bridge().blockedCommands().isEmpty());
        assertFalse(settings.chat().mentions());assertTrue(settings.chat().blockedWords().isEmpty());
        assertFalse(settings.bridge().blocked("stop"));
    }
    @Test void staffChatNeedsAChannelOfItsOwnAndARestartLikeTickets()throws Exception{
        var noChannel=bot();put(noChannel,"staff-chat.enabled",true);assertThrows(IllegalArgumentException.class,()->read(noChannel));
        var console=bot();put(console,"console.channel-id","723456789012345678");put(console,"staff-chat.channel-id","723456789012345678");assertThrows(IllegalArgumentException.class,()->read(console));
        var chat=bot();put(chat,"chat.channel-id","723456789012345679");put(chat,"staff-chat.channel-id","723456789012345679");assertThrows(IllegalArgumentException.class,()->read(chat));
        var off=bot();put(off,"bot.prefix-commands-enabled",false);put(off,"console.commands.enabled",false);put(off,"chat.discord-to-minecraft",false);
        Settings before=read(off);assertFalse(before.contentIntentRequested());
        put(off,"staff-chat.channel-id","823456789012345678");put(off,"staff-chat.enabled",true);Settings after=read(off);
        assertTrue(after.contentIntentRequested());assertTrue(before.needsRestart(after));
        var presence=bot();put(presence,"presence.enabled",true);put(presence,"channel-topic.enabled",true);put(presence,"channel-topic.channel-id","923456789012345678");
        assertFalse(TestSupport.settings().needsRestart(read(presence)),"presence and topic apply on reload");
    }
    @Test void invalidPresenceTopicAndBlocklistValuesAreRefused()throws Exception{
        var type=bot();put(type,"presence.type","streaming");assertThrows(IllegalArgumentException.class,()->read(type));
        var topic=bot();put(topic,"channel-topic.enabled",true);assertThrows(IllegalArgumentException.class,()->read(topic),"no topic channel and no chat channel");
        var withChat=bot();put(withChat,"channel-topic.enabled",true);put(withChat,"chat.channel-id","723456789012345670");assertEquals("723456789012345670",read(withChat).bridge().topicChannel(read(withChat).chat().channel()));
        var interval=bot();put(interval,"channel-topic.interval-minutes",5);assertThrows(IllegalArgumentException.class,()->read(interval));
        var blocked=bot();put(blocked,"console.commands.blocked-commands",List.of("op me"));assertThrows(IllegalArgumentException.class,()->read(blocked));
        var words=bot();put(words,"chat.blocked-words",List.of("x".repeat(65)));assertThrows(IllegalArgumentException.class,()->read(words));
    }
    @Test void blockedConsoleCommandsIgnoreSlashCaseAndNamespace()throws Exception{
        var b=bot();put(b,"console.commands.blocked-commands",List.of("","/STOP","minecraft:op"));BridgeSettings bridge=read(b).bridge();
        assertEquals(Set.of("stop","op"),bridge.blockedCommands());
        for(String command:List.of("stop","/stop now","Stop","minecraft:stop","op Steve","bukkit:op Steve"))assertTrue(bridge.blocked(command),command);
        for(String command:List.of("list","opinion","say stop"))assertFalse(bridge.blocked(command),command);
        assertEquals("op",BridgeSettings.root("/minecraft:OP Steve"));
    }
    @Test void newSettingsAreAddedToOldFilesAndOwnerValuesStay()throws Exception{
        Configuration config=TestSupport.config(folder);Path bot=folder.resolve("bot.yml");
        var old=new LinkedHashMap<>(Configuration.read(bot));for(String key:List.of("staff-chat","presence","channel-topic"))old.remove(key);
        @SuppressWarnings("unchecked") var chat=(Map<String,Object>)old.get("chat");chat.remove("mentions");chat.remove("blocked-words");chat.put("attachments",true);
        @SuppressWarnings("unchecked") var console=(Map<String,Object>)old.get("console");@SuppressWarnings("unchecked") var commands=(Map<String,Object>)console.get("commands");commands.remove("blocked-commands");
        Files.writeString(bot,new org.yaml.snakeyaml.Yaml().dump(old));config.load();
        String text=Files.readString(bot);for(String key:List.of("staff-chat:","presence:","channel-topic:","  mentions: false","blocked-words:","blocked-commands:"))assertTrue(text.contains(key),key);
        assertTrue(config.active().settings().chat().attachments(),"owner value kept");assertEquals(BridgeSettings.defaults(),config.active().settings().bridge());
    }

    @Test void blockedWordsMatchWholeWordsInAnyCase(){
        List<String> words=List.of("badword","two words");
        assertTrue(ChatText.blocked("this is a BadWord!",words));assertTrue(ChatText.blocked("badword",words));assertTrue(ChatText.blocked("say two words now",words));
        assertFalse(ChatText.blocked("badwords are fine",words));assertFalse(ChatText.blocked("notbadword",words));assertFalse(ChatText.blocked("anything",List.of()));
    }
    @Test void mentionsBecomeRealDiscordMentionsOnlyForTheNamedPlayers(){
        assertEquals(List.of("Steve_1","Alex"),ChatText.mentionNames("hi @Steve_1 and @Alex, also @Steve_1 again, mail@example and @ab"));
        String discord=ChatText.discord("{rank}{name} **»** {message}","","Bob","hey @Steve_1 and @Steve_12");
        String mentioned=ChatText.mention(discord,Map.of("Steve_1","123456789012345678"));
        assertTrue(mentioned.contains("<@123456789012345678> and"),mentioned);assertTrue(mentioned.contains("Steve\\_12"),"a longer name is not touched: "+mentioned);
        assertEquals(discord,ChatText.mention(discord,Map.of()));
    }
    @Test void thePlainFastPathGivesTheSameResultAsTheFullCleanup(){
        for(String text:List.of("hello world","Hello, World! 123","emoji 😀 ok","a  b"," lead","trail ","&ccolored","§atext","tab\tx","zero​width","nbsp x","ünïcödé текст","x".repeat(900))){
            String expected=ChatText.plain("\u0000"+text,800).replaceFirst("^ ?","");
            assertEquals(expected.isEmpty()?"":expected,ChatText.plain(text,800),text);
        }
        assertEquals("",ChatText.plain("hello",0));
    }
    @Test void logSanitizingStillRedactsSecretsAndCountsBytes(){
        LogBuffer buffer=new LogBuffer();buffer.token("abc.def.secret-token-value");
        String clean=buffer.sanitize("§c@everyone Token abc.def.secret-token-value https://discord.com/api/webhooks/123/secretpart code ABCDEFGH `x` authorization: Bot xyz\u001b[31m");
        assertFalse(clean.contains("secret-token-value"));assertFalse(clean.contains("secretpart"));assertFalse(clean.contains("ABCDEFGH"));assertTrue(clean.contains("@​everyone"));assertFalse(clean.contains("`"));assertFalse(clean.contains("\u001b"));assertFalse(clean.contains("§c"));
        for(String text:List.of("abc","ü","€","😀","a😀b"))assertEquals(text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length,lengthOf(text),text);
        buffer.offer("hello");assertTrue(buffer.drain().contains("hello"));
    }
    private static int lengthOf(String text){try{var method=LogBuffer.class.getDeclaredMethod("utf8",String.class);method.setAccessible(true);return (int)method.invoke(null,text);}catch(ReflectiveOperationException e){throw new AssertionError(e);}}

    private DyDiscord host(Configuration config)throws Exception{
        DyDiscord plugin=mock(DyDiscord.class);when(plugin.settings()).thenAnswer(i->config.active().settings());when(plugin.messages()).thenAnswer(i->config.active().messages());when(plugin.ready()).thenReturn(true);when(plugin.clock()).thenReturn(new TestSupport.Time());
        doAnswer(call->{try{return CompletableFuture.completedFuture(((Callable<?>)call.getArgument(0)).call());}catch(Exception failure){return CompletableFuture.failedFuture(failure);}}).when(plugin).submit(any());
        doAnswer(call->{((Runnable)call.getArgument(0)).run();return null;}).when(plugin).onMain(any());
        return plugin;
    }
    @Test void staffChatReachesStaffInGameAndTheStaffChannel()throws Exception{
        Configuration config=TestSupport.config(folder);config.change("bot.yml","staff-chat.channel-id","823456789012345678");
        DyDiscord plugin=host(config);Server server=mock(Server.class);when(plugin.getServer()).thenReturn(server);
        Player alex=mock(Player.class),staff=mock(Player.class),guest=mock(Player.class);when(alex.getName()).thenReturn("Alex");when(alex.getUniqueId()).thenReturn(UUID.randomUUID());
        for(Player p:List.of(alex,staff))when(p.hasPermission(StaffChat.PERMISSION)).thenReturn(true);doReturn(List.of(alex,staff,guest)).when(server).getOnlinePlayers();
        Bot bot=mock(Bot.class);when(plugin.bot()).thenReturn(bot);when(bot.usable()).thenReturn(true);when(bot.text(anyString(),anyMap())).thenAnswer(call->config.active().messages().render(true,"en",call.getArgument(0),call.getArgument(1)));
        StaffChat chat=new StaffChat(plugin);Command command=mock(Command.class);
        chat.onCommand(alex,command,"sc",new String[]{"raid","at","spawn"});verify(plugin).message(alex,"staffchat-disabled",Map.of());verify(bot,never()).staffChat(anyString(),anyString());
        config.change("bot.yml","staff-chat.enabled",true);
        chat.onCommand(alex,command,"sc",new String[]{});verify(plugin).message(alex,"staffchat-usage",Map.of());
        chat.onCommand(alex,command,"sc",new String[]{"raid","at","spawn"});
        Map<String,String> values=Map.of("player","Alex","message","raid at spawn");
        verify(plugin).message(alex,"staffchat-format",values);verify(plugin).message(staff,"staffchat-format",values);verify(plugin,never()).message(eq(guest),anyString(),anyMap());
        verify(bot).staffChat("823456789012345678","**Alex** » raid at spawn");
        chat.receive("1","Mod","on my way");verify(plugin).message(staff,"staffchat-discord-format",Map.of("name","Mod","message","on my way"));verify(plugin,never()).message(eq(guest),eq("staffchat-discord-format"),anyMap());
        Player denied=mock(Player.class);chat.onCommand(denied,command,"sc",new String[]{"hi"});verify(plugin).message(denied,"no-permission",Map.of());
        ConsoleCommandSender console=mock(ConsoleCommandSender.class);when(console.getName()).thenReturn("CONSOLE");when(console.hasPermission(anyString())).thenReturn(true);
        chat.onCommand(console,command,"sc",new String[]{"restart","soon"});verify(plugin).message(console,"staffchat-format",Map.of("player","CONSOLE","message","restart soon"));
    }

    @Test void presenceAndTopicTextsAreLocalizedAndBounded()throws Exception{
        Messages messages=TestSupport.config(folder).active().messages();var reading=new ServerActivity.Reading(12,100,19.97,"1.21.4");
        assertEquals("12/100 players online",ServerActivity.presenceText(messages,"en",reading));
        assertEquals("12/100 oyuncu çevrimiçi",ServerActivity.presenceText(messages,"tr",reading));
        assertEquals("🟢 12/100 players online · TPS 20.0 · Minecraft 1.21.4",ServerActivity.topicText(messages,"en",reading,true));
        assertTrue(ServerActivity.topicText(messages,"en",new ServerActivity.Reading(1,2,-1,"x"),true).contains("TPS -"));
        assertTrue(ServerActivity.topicText(messages,"de",reading,false).contains("offline"));
        assertEquals(net.dv8tion.jda.api.entities.Activity.ActivityType.WATCHING,ServerActivity.activity("watching","x").getType());
        assertEquals(net.dv8tion.jda.api.entities.Activity.ActivityType.PLAYING,ServerActivity.activity("playing","x").getType());
        assertEquals(net.dv8tion.jda.api.entities.Activity.ActivityType.LISTENING,ServerActivity.activity("listening","x").getType());
        assertEquals(net.dv8tion.jda.api.entities.Activity.ActivityType.COMPETING,ServerActivity.activity("competing","x").getType());
    }

    @Test void statusCardIsNotEditedWhileNothingChanged(){
        var server=new ServerInfo.Snapshot("Survival","1.21.4",3,50);
        String first=dev.dydiscord.discord.StatusCardAccess.signature("1","en",new StatusCard.Snapshot(server,19.96),true),same=dev.dydiscord.discord.StatusCardAccess.signature("1","en",new StatusCard.Snapshot(server,19.99),true);
        assertEquals(first,same,"TPS is compared as shown");
        assertNotEquals(first,dev.dydiscord.discord.StatusCardAccess.signature("1","en",new StatusCard.Snapshot(new ServerInfo.Snapshot("Survival","1.21.4",4,50),20),true));
        assertNotEquals(first,dev.dydiscord.discord.StatusCardAccess.signature("1","en",new StatusCard.Snapshot(server,20),false));
    }
    @Test void cardsHaveAHeadingDividerAndFooter(){
        var card=Cards.titled("🎫 Ticket: Alex","hello","<t:1:f>",0x55AAFF);
        assertEquals(4,card.getComponents().size());assertEquals(0x55AAFF,card.getAccentColorRaw());
        String text=card.getComponents().stream().filter(c->c instanceof net.dv8tion.jda.api.components.textdisplay.TextDisplay).map(c->((net.dv8tion.jda.api.components.textdisplay.TextDisplay)c).getContent()).reduce("",(a,b)->a+b+"\n");
        assertTrue(text.startsWith("### 🎫 Ticket: Alex\nhello\n-# <t:1:f>"),text);
        var log=Cards.log("**Alex** claimed land",0x55AA55,"DyClaim",Instant.ofEpochSecond(100));
        assertTrue(log.getComponents().stream().anyMatch(c->c instanceof net.dv8tion.jda.api.components.textdisplay.TextDisplay t&&t.getContent().equals("-# DyClaim · <t:100:t>")));
        assertEquals(0x55AA55,Whois.card("🟢 Online now","🟢 Online now","Player lookup").getAccentColorRaw());
        assertEquals(Cards.BLURPLE,Whois.card("Last seen: unknown","🟢 Online now","Player lookup").getAccentColorRaw());
    }

    @Test void everyLanguageShipsTheNewTextsWithTheSamePlaceholders()throws Exception{
        List<String> game=List.of("staffchat-usage","staffchat-disabled","staffchat-format","staffchat-discord-format");
        List<String> discord=List.of("staffchat-to-discord","presence-players","channel-topic","channel-topic-offline","status-card-uptime","whois-title");
        var english=Release140Test.yaml("/messages_en.yml");var englishDiscord=Release140Test.yaml("/discord/messages_en.yml");
        for(String lang:Messages.LANGUAGES){var texts=Release140Test.yaml("/messages_"+lang+".yml");var bot=Release140Test.yaml("/discord/messages_"+lang+".yml");
            for(String key:game){assertTrue(texts.get(key) instanceof String,lang+" "+key);assertEquals(Messages.placeholders((String)english.get(key)),Messages.placeholders((String)texts.get(key)),lang+" "+key);assertTrue(Messages.releaseKey(key),key);if(!lang.equals("en")&&key.equals("staffchat-disabled"))assertNotEquals(english.get(key),texts.get(key));}
            for(String key:discord){assertTrue(bot.get(key) instanceof String,lang+" "+key);assertEquals(Messages.placeholders((String)englishDiscord.get(key)),Messages.placeholders((String)bot.get(key)),lang+" "+key);assertTrue(Messages.releaseKey(key),key);if(!lang.equals("en")&&key.equals("presence-players"))assertNotEquals(englishDiscord.get(key),bot.get(key));}
        }
    }
    @Test void staffChatCommandAndPermissionAreDeclared()throws Exception{
        var descriptor=Release140Test.yaml("/plugin.yml");
        @SuppressWarnings("unchecked") var commands=(Map<String,Map<String,Object>>)descriptor.get("commands");assertEquals("dydiscord.staffchat",commands.get("staffchat").get("permission"));
        for(Object alias:(List<?>)commands.get("staffchat").get("aliases"))assertTrue(alias.toString().matches("[a-z]+"),"ASCII top-level alias");
        @SuppressWarnings("unchecked") var permissions=(Map<String,Map<String,Object>>)descriptor.get("permissions");@SuppressWarnings("unchecked") var admin=(Map<String,Object>)permissions.get("dydiscord.admin").get("children");
        assertEquals(true,admin.get("dydiscord.staffchat"));assertEquals(false,permissions.get("dydiscord.staffchat").get("default"));
    }
}
