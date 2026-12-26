package dev.dydiscord;

import dev.dydiscord.alerts.StaffAlerts;
import dev.dydiscord.api.DyDiscordAPI;
import dev.dydiscord.config.*;
import dev.dydiscord.discord.Bot;
import dev.dydiscord.language.Messages;
import dev.dydiscord.linking.Linking;
import dev.dydiscord.storage.*;
import dev.dydiscord.support.Tickets;
import dev.dydiscord.util.*;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.logging.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class Release160Test {
    @TempDir Path folder;
    private static final String CHANNEL="823456789012345678";
    static Settings read(Map<String,Object> config,Map<String,Object> bot)throws Exception{return Settings.read(config,bot,null);}
    static Map<String,Object> bot()throws Exception{return Release140Test.yaml("/bot.yml");}
    static Map<String,Object> config()throws Exception{return Release140Test.yaml("/config.yml");}
    static Map<String,Object> with(Map<String,Object> root,Object... pairs){for(int i=0;i<pairs.length;i+=2)Release140Test.put(root,(String)pairs[i],pairs[i+1]);return root;}

    // Settings and texts

    @Test void everyNewFeatureStartsOffAndMatchesTheBundledFiles()throws Exception{
        assertEquals(GuardSettings.defaults(),TestSupport.settings().guard());assertEquals(GuardSettings.defaults(),read(Map.of(),Map.of()).guard());
        var on=read(with(config(),"linking.min-discord-account-age-days",30,"linking.join-reminder",true),with(bot(),"staff-alerts.enabled",true,"staff-alerts.channel-id",CHANNEL,"alerts.freeze-seconds",15,"tickets.transcript-channel-id",CHANNEL)).guard();
        assertEquals(new GuardSettings(new GuardSettings.StaffAlerts(true,CHANNEL,""),15,CHANNEL,30,true),on);
        assertTrue(read(config(),with(bot(),"staff-alerts.enabled",true)).guard().staffAlerts().enabled(),"a missing channel refuses alerts, it does not stop the plugin");
        assertFalse(TestSupport.settings().needsRestart(read(config(),with(bot(),"staff-alerts.enabled",true,"alerts.freeze-seconds",15))),"applies on reload");
    }
    @Test void invalidNewSettingsAreRefusedByName()throws Exception{
        for(String path:List.of("staff-alerts.channel-id","tickets.transcript-channel-id"))for(String shared:List.of("console.channel-id","panel.channel-id","chat.channel-id")){
            var failure=assertThrows(IllegalArgumentException.class,()->read(config(),with(bot(),shared,CHANNEL,path,CHANNEL)),path+" = "+shared);assertTrue(failure.getMessage().endsWith(path),failure.getMessage());}
        for(Object value:List.of(-1,5,601,"15"))assertThrows(IllegalArgumentException.class,()->read(config(),with(bot(),"alerts.freeze-seconds",value)),value.toString());
        for(Object value:List.of(-1,366,1.5))assertThrows(IllegalArgumentException.class,()->read(with(config(),"linking.min-discord-account-age-days",value),bot()),value.toString());
        assertThrows(IllegalArgumentException.class,()->read(with(config(),"linking.join-reminder","yes"),bot()));
    }
    @Test void oldFilesGainTheNewSettingsAndTextsWhileOwnerValuesStay()throws Exception{
        Configuration config=TestSupport.config(folder);
        Path bot=folder.resolve("bot.yml"),main=folder.resolve("config.yml"),texts=folder.resolve("messages_tr.yml"),discord=folder.resolve("discord/messages_de.yml");
        var oldBot=new LinkedHashMap<>(Configuration.read(bot));oldBot.remove("staff-alerts");((Map<?,?>)oldBot.get("alerts")).remove("freeze-seconds");((Map<?,?>)oldBot.get("tickets")).remove("transcript-channel-id");with(oldBot,"alerts.low-tps",12);Files.writeString(bot,new org.yaml.snakeyaml.Yaml().dump(oldBot));
        var oldMain=new LinkedHashMap<>(Configuration.read(main));for(String key:List.of("min-discord-account-age-days","join-reminder"))((Map<?,?>)oldMain.get("linking")).remove(key);with(oldMain,"linking.code-length",9);Files.writeString(main,new org.yaml.snakeyaml.Yaml().dump(oldMain));
        var oldTexts=new LinkedHashMap<>(Configuration.read(texts));for(String key:List.of("setup-login-waiting","link-account-too-new","link-reminder"))oldTexts.remove(key);oldTexts.put("linked","&aBENİM METNİM {name} {discord}");Files.writeString(texts,new org.yaml.snakeyaml.Yaml().dump(oldTexts));
        var oldDiscord=new LinkedHashMap<>(Configuration.read(discord));for(String key:List.of("staff-alert","alert-freeze","alert-recovered","ticket-transcript","link-account-too-new"))oldDiscord.remove(key);Files.writeString(discord,new org.yaml.snakeyaml.Yaml().dump(oldDiscord));
        config.load();
        Settings settings=config.active().settings();assertEquals(GuardSettings.defaults(),settings.guard());assertEquals(12,settings.features().alerts().lowTps());assertEquals(9,settings.codeLength());
        for(String key:List.of("staff-alerts:","freeze-seconds: 0","transcript-channel-id:"))assertTrue(Files.readString(bot).contains(key),key);
        for(String key:List.of("min-discord-account-age-days: 0","join-reminder: false"))assertTrue(Files.readString(main).contains(key),key);
        assertEquals("&aBENİM METNİM {name} {discord}",Configuration.read(texts).get("linked"));assertTrue(Configuration.read(texts).get("link-reminder").toString().contains("/discord eşle"));
        assertTrue(Configuration.read(discord).get("alert-freeze").toString().contains("Sekunden"));
    }
    @Test void everyLanguageShipsTheNewTextsWithTheSamePlaceholders()throws Exception{
        for(var surface:Map.of("",List.of("setup-login-waiting","link-account-too-new","link-reminder"),"discord/",List.of("link-account-too-new","staff-alert","alert-freeze","alert-recovered","ticket-transcript")).entrySet()){
            var english=Release140Test.yaml("/"+surface.getKey()+"messages_en.yml");
            for(String lang:Messages.LANGUAGES){var texts=Release140Test.yaml("/"+surface.getKey()+"messages_"+lang+".yml");for(String key:surface.getValue()){
                assertTrue(texts.get(key) instanceof String,lang+" "+key);assertEquals(Messages.placeholders((String)english.get(key)),Messages.placeholders((String)texts.get(key)),lang+" "+key);assertTrue(Messages.releaseKey(key),key);
                if(!lang.equals("en")&&!key.equals("staff-alert"))assertNotEquals(english.get(key),texts.get(key),lang+" "+key);
            }}
        }
    }

    // Minecraft 26.4

    @Test void theMinecraftVersionIsReadFromSpigotAndPaperVersions(){
        for(var entry:Map.of("1.20-R0.1-SNAPSHOT","1.20","1.20.4-R0.1-SNAPSHOT","1.20.4","26.4.1.build.79-alpha","26.4.1","26.4.1-R0.1-SNAPSHOT","26.4.1","26.4-rc-1-R0.1-SNAPSHOT","26.4-rc-1","26.4.1","26.4.1").entrySet())assertEquals(entry.getValue(),Versions.minecraft(entry.getKey()));
        assertEquals("",Versions.minecraft(null));
    }
    @Test void deathAndAdvancementRulesAreOnUnlessTheWorldTurnsThemOff(){
        World world=mock(World.class);assertTrue(ChatRules.deaths(world));assertTrue(ChatRules.advancements(world));
        when(world.getGameRuleValue(GameRule.SHOW_DEATH_MESSAGES)).thenReturn(false);when(world.getGameRuleValue(GameRule.ANNOUNCE_ADVANCEMENTS)).thenReturn(false);assertFalse(ChatRules.deaths(world));assertFalse(ChatRules.advancements(world));
    }
    @Test void noCommandOrAliasReplacesAVanillaCommand()throws Exception{
        Set<String> vanilla=Set.of(("advancement attribute ban ban-ip banlist bossbar clear clone damage data datapack debug debugconfig debugmobspawning debugpath defaultgamemode deop dialog difficulty effect enchant execute experience fetchprofile fill fillbiome forceload function gamemode gamerule give help item jfr kick kill list locate loot me msg op pardon pardon-ip particle perf place playsound publish random raid recipe reload return ride rotate save-all save-off save-on say schedule scoreboard seed serverpack setblock setidletimeout setworldspawn spawn_armor_trims spawnpoint spectate spreadplayers stop stopsound stopwatch summon swing tag team teammsg teleport tell tellraw test tick time title tm tp transfer trigger unpublish version w warden_spawn_tracker waypoint weather whitelist worldborder xp").split(" "));
        @SuppressWarnings("unchecked") var commands=(Map<String,Map<String,Object>>)Release140Test.yaml("/plugin.yml").get("commands");
        for(var command:commands.entrySet()){assertFalse(vanilla.contains(command.getKey()),command.getKey());for(Object alias:(List<?>)command.getValue().getOrDefault("aliases",List.of()))assertFalse(vanilla.contains(alias.toString()),alias.toString());}
        assertEquals("1.20",Release140Test.yaml("/plugin.yml").get("api-version").toString());
    }

    // Linking

    /** A Discord ID created at the given time. */
    static String discordId(Instant created){return Long.toUnsignedString((created.toEpochMilli()-1_420_070_400_000L)<<22|5);}
    @Test void aYoungDiscordAccountIsRefusedWithoutUsingUpTheCode()throws Exception{
        TestSupport.Time time=new TestSupport.Time();Store store=new Store(folder.resolve("links.db"));
        try{
            Linking linking=new Linking(store,time,new SecureRandom());Settings off=read(config(),bot()),on=read(with(config(),"linking.min-discord-account-age-days",7,"linking.max-attempts",1),bot());
            String young=discordId(time.instant().minus(Duration.ofDays(6))),old=discordId(time.instant().minus(Duration.ofDays(7)));UUID player=UUID.randomUUID();
            String code=linking.issue(player,"Alex",1,on,true).code();
            for(int i=0;i<3;i++){var refused=assertThrows(Linking.Rejected.class,()->linking.redeem(code,young,on,true,c->true));assertEquals("link-account-too-new",refused.key);assertEquals(Map.of("days","7"),refused.values);}
            assertEquals(player,linking.redeem(code,old,on,true,c->true).uuid());
            UUID other=UUID.randomUUID();assertEquals(other,linking.redeem(linking.issue(other,"Bob",1,off,true).code(),young,off,true,c->true).uuid(),"off by default");
        }finally{store.close();}
    }

    @Test void theJoinReminderReachesOnlyOnlinePlayersWhoMayLinkWhileTheBotIsConnected()throws Exception{
        Configuration config=TestSupport.config(folder);Bot bot=mock(Bot.class);DyDiscord plugin=mock(DyDiscord.class,CALLS_REAL_METHODS);var field=DyDiscord.class.getDeclaredField("bot");field.setAccessible(true);field.set(plugin,bot);
        doAnswer(i->config.active().settings()).when(plugin).settings();doAnswer(i->{((Runnable)i.getArgument(0)).run();return null;}).when(plugin).onMain(any());doNothing().when(plugin).message(any(),anyString(),anyMap());
        Tasks tasks=mock(Tasks.class);var cached=DyDiscord.class.getDeclaredField("tasks");cached.setAccessible(true);cached.set(plugin,tasks);when(tasks.entity(any(),any(),anyLong())).thenAnswer(i->{((Runnable)i.getArgument(1)).run();return null;});
        Player player=mock(Player.class);var remind=DyDiscord.class.getDeclaredMethod("remind",Player.class);remind.setAccessible(true);when(player.isOnline()).thenReturn(true);when(player.hasPermission("dydiscord.link")).thenReturn(true);when(bot.usable()).thenReturn(true);
        remind.invoke(plugin,player);verifyNoInteractions(tasks);
        config.change("config.yml","linking.join-reminder",true);when(bot.usable()).thenReturn(false);remind.invoke(plugin,player);verifyNoInteractions(tasks);
        when(bot.usable()).thenReturn(true);when(player.hasPermission("dydiscord.link")).thenReturn(false);remind.invoke(plugin,player);when(player.hasPermission("dydiscord.link")).thenReturn(true);when(player.isOnline()).thenReturn(false);remind.invoke(plugin,player);verify(plugin,never()).message(any(),anyString(),anyMap());
        when(player.isOnline()).thenReturn(true);remind.invoke(plugin,player);verify(plugin).message(player,"link-reminder",Map.of());verify(tasks,times(3)).entity(eq(player),any(),eq(60L));
    }

    // Staff alerts

    private DyDiscord host(Configuration config,Bot bot,TestSupport.Time time){
        DyDiscord plugin=mock(DyDiscord.class);when(plugin.settings()).thenAnswer(i->config.active().settings());when(plugin.messages()).thenAnswer(i->config.active().messages());when(plugin.ready()).thenReturn(true);when(plugin.isEnabled()).thenReturn(true);when(plugin.clock()).thenReturn(time);when(plugin.bot()).thenReturn(bot);
        when(bot.activeLanguage()).thenReturn("en");when(bot.usable()).thenReturn(true);return plugin;
    }
    @Test void theStaffAlertApiMatchesTheSignatureOtherPluginsCall()throws Exception{
        var method=Class.forName("dev.dydiscord.api.DyDiscordAPI").getMethod("sendStaffAlert",String.class,String.class);
        assertEquals(boolean.class,method.getReturnType());assertTrue(java.lang.reflect.Modifier.isStatic(method.getModifiers())&&java.lang.reflect.Modifier.isPublic(method.getModifiers()));
        try(var bukkit=mockStatic(Bukkit.class)){
            PluginManager plugins=mock(PluginManager.class);bukkit.when(Bukkit::getPluginManager).thenReturn(plugins);assertEquals(false,method.invoke(null,"DyMarket","x"),"DyDiscord is not installed");
            DyDiscord plugin=mock(DyDiscord.class);when(plugin.isEnabled()).thenReturn(true);when(plugins.getPlugin("DyDiscord")).thenReturn(plugin);assertFalse(DyDiscordAPI.sendStaffAlert("DyMarket","x"),"still starting");
            StaffAlerts alerts=mock(StaffAlerts.class);when(alerts.offer("DyMarket","x")).thenReturn(true);when(plugin.staffAlerts()).thenReturn(alerts);assertEquals(true,method.invoke(null,"DyMarket","x"));
        }
    }
    @Test void staffAlertsAreRefusedWhileOffWithoutChannelOrDisconnected()throws Exception{
        Configuration config=TestSupport.config(folder);Bot bot=mock(Bot.class);DyDiscord plugin=host(config,bot,new TestSupport.Time());when(plugin.submit(any())).thenAnswer(i->new CompletableFuture<>());StaffAlerts alerts=new StaffAlerts(plugin);
        assertFalse(alerts.offer("DyMarket","text"),"off by default");
        config.change("bot.yml","staff-alerts.enabled",true);assertFalse(alerts.offer("DyMarket","text"),"no channel");
        config.change("bot.yml","staff-alerts.channel-id",CHANNEL);
        when(bot.usable()).thenReturn(false);assertFalse(alerts.offer("DyMarket","text"),"not connected");when(bot.usable()).thenReturn(true);
        for(String blank:Arrays.asList(null,""," ","§a")){assertFalse(alerts.offer("DyMarket",blank));assertFalse(alerts.offer(blank,"text"));}
        when(plugin.ready()).thenReturn(false);assertFalse(alerts.offer("DyMarket","text"),"stopping");when(plugin.ready()).thenReturn(true);
        verify(plugin,never()).submit(any());assertTrue(alerts.offer("DyMarket","text"));verify(plugin).submit(any());
        when(plugin.submit(any())).thenAnswer(i->CompletableFuture.failedFuture(new RejectedExecutionException()));assertFalse(alerts.offer("DyMarket","text"),"a full queue refuses the alert");verify(plugin,never()).error(any());
    }
    @Test void staffAlertsOnlyQueueAndLimitEachSourceAndTheTotal()throws Exception{
        Configuration config=TestSupport.config(folder);config.change("bot.yml","staff-alerts.enabled",true);config.change("bot.yml","staff-alerts.channel-id",CHANNEL);
        Bot bot=mock(Bot.class);TestSupport.Time time=new TestSupport.Time();DyDiscord plugin=host(config,bot,time);when(plugin.submit(any())).thenAnswer(i->new CompletableFuture<>());StaffAlerts alerts=new StaffAlerts(plugin);
        int sent=0;for(int i=0;i<15;i++)if(alerts.offer("DyMarket","text "+i))sent++;assertEquals(10,sent);
        for(int source=0;source<5;source++)for(int i=0;i<10;i++)if(alerts.offer("Plugin"+source,"text"))sent++;assertEquals(30,sent);
        time.advance(59);assertFalse(alerts.offer("DyMarket","text"));time.advance(1);assertTrue(alerts.offer("DyMarket","text"));
        verify(bot,never()).channel(anyString());
    }
    @Test void aStaffAlertIsPlainTextWithoutFormattingOrMentions(){
        String text=dev.dydiscord.chat.ChatText.staffAlert("**{source}**: {text}","Dy*Market","@everyone <@&123456789012345678> **bold** [x](https://a.example) `code` {source}");
        assertTrue(text.startsWith("**Dy\\*Market**: "),text);assertFalse(text.contains("@everyone"),text);assertFalse(text.contains("<@"),text);assertFalse(text.contains("**bold"),text);assertFalse(text.contains("[x]("),text);assertFalse(text.contains("`"),text);
        assertTrue(dev.dydiscord.chat.ChatText.plain("x".repeat(5000),StaffAlerts.MAX_TEXT).length()<=StaffAlerts.MAX_TEXT);
    }

    // Tickets

    @Test void ticketRepliesSurviveAPlayerWhoLeavesDuringTheJoin()throws Exception{
        Configuration config=TestSupport.config(folder);config.change("bot.yml","tickets.channel-id","523456789012345678");config.change("bot.yml","tickets.enabled",true);
        FeatureStore store=new FeatureStore(folder.resolve("features.db"));
        try{
            DyDiscord plugin=host(config,mock(Bot.class),new TestSupport.Time());doAnswer(call->{try{return CompletableFuture.completedFuture(((Callable<?>)call.getArgument(0)).call());}catch(Exception failure){return CompletableFuture.failedFuture(failure);}}).when(plugin).submit(any());
            UUID uuid=UUID.randomUUID();Player player=mock(Player.class);when(player.getUniqueId()).thenReturn(uuid);Tickets tickets=new Tickets(plugin,store);var join=new org.bukkit.event.player.PlayerJoinEvent(player,"joined");
            store.queueReply(uuid,"Mod","first");store.queueReply(uuid,"Mod","second");
            doAnswer(call->((Callable<?>)call.getArgument(0)).call()).when(plugin).mainValue(any());tickets.join(join);verify(plugin,never()).message(any(),anyString(),anyMap());
            doThrow(new RejectedExecutionException()).when(plugin).mainValue(any());tickets.join(join);
            doAnswer(call->((Callable<?>)call.getArgument(0)).call()).when(plugin).mainValue(any());when(player.isOnline()).thenReturn(true);tickets.join(join);
            var order=inOrder(plugin);order.verify(plugin).message(player,"ticket-reply",Map.of("staff","Mod","message","first"));order.verify(plugin).message(player,"ticket-reply",Map.of("staff","Mod","message","second"));assertTrue(store.takeReplies(uuid).isEmpty());
        }finally{store.close();}
    }

    // Shutdown helper

    private final List<String> log=Collections.synchronizedList(new ArrayList<>());
    private Logger logger(){Logger logger=Logger.getAnonymousLogger();logger.setUseParentHandlers(false);logger.addHandler(new Handler(){public void publish(LogRecord entry){log.add(entry.getMessage());}public void flush(){}public void close(){}});return logger;}
    @Test void stuckShutdownStepsShareOneTotalLimitAndAreNamed()throws Exception{
        CountDownLatch release=new CountDownLatch(1);Object lock=new Object();CountDownLatch held=new CountDownLatch(1);
        Thread holder=new Thread(()->{synchronized(lock){held.countDown();try{release.await();}catch(InterruptedException stopped){/* test end */}}},"DyDiscord-io");holder.setDaemon(true);holder.start();assertTrue(held.await(5,TimeUnit.SECONDS));
        try{
            Shutdown shutdown=new Shutdown(logger(),600);long start=System.nanoTime();AtomicBoolean ran=new AtomicBoolean();
            assertFalse(shutdown.all(Map.of("first",()->release.await(),"second",()->release.await()),5_000,300));
            assertFalse(shutdown.run("locked",5_000,100,()->{synchronized(lock){ran.set(true);}}));
            assertFalse(shutdown.run("late",5_000,0,()->release.await()));assertFalse(shutdown.run("later",5_000,0,()->release.await()),"an exhausted limit is not an endless join");
            long took=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);assertTrue(took<2_500,"took "+took+" ms");assertEquals(0,shutdown.remaining());assertFalse(ran.get());
            assertEquals(5,shutdown.late().size());assertTrue(log.stream().anyMatch(line->line.contains("\"locked\"")&&line.contains("held by DyDiscord-io at dev.dydiscord.Release160Test")),log.toString());
        }finally{release.countDown();}
    }
    @Test void aFailingShutdownStepDoesNotStopTheOthers(){
        AtomicInteger ran=new AtomicInteger();Shutdown shutdown=new Shutdown(logger(),5_000);
        assertTrue(shutdown.all(Map.of("bad",()->{throw new IllegalStateException("secret");},"good",ran::incrementAndGet),2_000,0));assertTrue(shutdown.run("next",2_000,0,ran::incrementAndGet));
        assertEquals(2,ran.get());assertTrue(log.stream().anyMatch(line->line.contains("\"bad\" failed: IllegalStateException")));assertTrue(log.stream().noneMatch(line->line.contains("secret")));
    }
    @Test void anInterruptedServerThreadStillWaitsForTheStepsAndKeepsItsFlag(){
        Shutdown shutdown=new Shutdown(logger(),5_000);AtomicBoolean done=new AtomicBoolean();Thread.currentThread().interrupt();
        assertTrue(shutdown.run("slow",3_000,0,()->{Thread.sleep(200);done.set(true);}));assertTrue(done.get());assertTrue(Thread.interrupted());
    }
}
