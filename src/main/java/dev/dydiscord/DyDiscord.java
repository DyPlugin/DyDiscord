package dev.dydiscord;

import dev.dydiscord.command.*;
import dev.dydiscord.config.*;
import dev.dydiscord.language.*;
import dev.dydiscord.storage.*;
import dev.dydiscord.linking.*;
import dev.dydiscord.discord.*;
import dev.dydiscord.console.*;
import dev.dydiscord.util.PluginThreads;
import dev.dydiscord.util.Shutdown;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.java.JavaPlugin;
import net.md_5.bungee.api.chat.*;
import java.time.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

public final class DyDiscord extends JavaPlugin implements Listener {
    private final Clock clock=Clock.systemUTC();
    private volatile dev.dydiscord.util.Tasks tasks;
    /** Created on first use, so instances built without a constructor in tests still schedule work. */
    public dev.dydiscord.util.Tasks tasks(){return scheduling();}
    private dev.dydiscord.util.Tasks scheduling(){dev.dydiscord.util.Tasks current=tasks;if(current==null)tasks=current=new dev.dydiscord.util.Tasks(this);return current;}
    private dev.dydiscord.moderation.CheatCheck cheatCheck;private dev.dydiscord.moderation.Reports reports;private dev.dydiscord.moderation.AccountSync accountSync;
    public dev.dydiscord.moderation.CheatCheck cheatCheck(){return cheatCheck;}public dev.dydiscord.moderation.AccountSync accountSync(){return accountSync;}
    private final ThreadPoolExecutor io=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(256),PluginThreads.factory("DyDiscord-io"),new ThreadPoolExecutor.AbortPolicy());
    private final Map<UUID,String> preferences=new ConcurrentHashMap<>();
    private final Map<UUID,Long> sessions=new ConcurrentHashMap<>();
    private Configuration configuration;private Store store;private Linking linking;private Audit audit;private Bot bot;private ConsoleBridge console;private dev.dydiscord.update.UpdateChecker updates;private dev.dydiscord.chat.ChatBridge chat;private dev.dydiscord.chat.ChatEvents chatEvents;
    private volatile String initializationLanguage="en";
    public String diagnosticLanguage(){return initializationLanguage;}
    private volatile boolean ready,closing,initializationFailed;
    /** Folia fires joins on several region threads at once, so the session counter must be atomic. */
    private final java.util.concurrent.atomic.AtomicLong sessionCounter=new java.util.concurrent.atomic.AtomicLong();
    private dev.dydiscord.roles.RoleEngine roles;private dev.dydiscord.roles.RoleCommands roleCommands;
    private dev.dydiscord.boost.BoostBridge boosts;private dev.dydiscord.boost.BoostStore boostStore;
    private dev.dydiscord.reward.LinkRewardStore rewardStore;private dev.dydiscord.reward.LinkRewardService linkRewards;
    private dev.dydiscord.community.CommunityCommands communityCommands;
    private dev.dydiscord.giveaway.GiveawayService giveaways;
    private AdminWarnings adminWarnings;
    /** bStats service ID of DyDiscord. */
    public static final int BSTATS_ID=34918;
    /** Links of online players, for placeholders and the API; storage stays on the I/O thread. */
    private final Map<UUID,Store.Link> onlineLinks=new ConcurrentHashMap<>();
    /** 1.4.0: tickets, health alerts and Discord -> Minecraft groups; the feature data file is only created when used. */
    private dev.dydiscord.storage.FeatureStore featureStore;private dev.dydiscord.support.Tickets tickets;private dev.dydiscord.alerts.Alerts alerts;private volatile dev.dydiscord.roles.DiscordGroups discordGroups;
    /** 1.5.0: staff chat, and the player-count presence with the live channel topic. */
    private dev.dydiscord.chat.StaffChat staffChat;private dev.dydiscord.discord.ServerActivity activity;
    public dev.dydiscord.chat.StaffChat staffChat(){return staffChat;}
    /** 1.6.0: staff alerts from other plugins and the freeze alert. */
    private volatile dev.dydiscord.alerts.StaffAlerts staffAlerts;private dev.dydiscord.alerts.FreezeWatch freezeWatch;
    public dev.dydiscord.alerts.StaffAlerts staffAlerts(){return staffAlerts;}
    public dev.dydiscord.support.Tickets tickets(){return tickets;}public dev.dydiscord.roles.DiscordGroups discordGroups(){return discordGroups;}
    private StatusCard statusCard;private dev.dydiscord.hook.PluginLogs pluginLogs;private dev.dydiscord.hook.PlaceholderHook placeholders;private dev.dydiscord.bstats.bukkit.Metrics metrics;
    private final Set<String> warnedTranslations=ConcurrentHashMap.newKeySet();
    private void translationWarnings(){long count=messages().missing().stream().filter(warnedTranslations::add).count();if(count>0)getLogger().warning(ConsoleDiagnostics.text(this,"error-translations-fallback",Map.of("count",Long.toString(count))));}
    @Override public void onEnable(){
        configuration=new Configuration(getDataFolder().toPath());Router root=new Router(this,false);
        Objects.requireNonNull(getCommand("dydiscord")).setExecutor(root);getCommand("dydiscord").setTabCompleter(root);
        Router adminShortcut=new Router(this,false,true);Objects.requireNonNull(getCommand("dyda")).setExecutor(adminShortcut);getCommand("dyda").setTabCompleter(adminShortcut);
        adminWarnings=new AdminWarnings(this);getServer().getPluginManager().registerEvents(root,this);
        Router shortcut=new Router(this,true);Objects.requireNonNull(getCommand("dylink")).setExecutor(shortcut);getCommand("dylink").setTabCompleter(shortcut);
        PluginCommand discord=getServer().getPluginCommand("discord");if(discord!=null&&discord.getPlugin()!=this)getLogger().warning("/discord is owned by another plugin. Use /dydiscord or /dydiscord:dydiscord.");
        getServer().getPluginManager().registerEvents(this,this);
        cheatCheck=new dev.dydiscord.moderation.CheatCheck(this);reports=new dev.dydiscord.moderation.Reports(this);accountSync=new dev.dydiscord.moderation.AccountSync(this);
        featureStore=new dev.dydiscord.storage.FeatureStore(getDataFolder().toPath().resolve("data/features.db"));tickets=new dev.dydiscord.support.Tickets(this,featureStore);alerts=new dev.dydiscord.alerts.Alerts(this);
        staffChat=new dev.dydiscord.chat.StaffChat(this);activity=new dev.dydiscord.discord.ServerActivity(this);staffAlerts=new dev.dydiscord.alerts.StaffAlerts(this);freezeWatch=new dev.dydiscord.alerts.FreezeWatch(this);
        for(var command:Map.of("cheatcheck",(TabExecutor)cheatCheck,"report",reports,"ticket",tickets,"staffchat",staffChat).entrySet()){PluginCommand registered=Objects.requireNonNull(getCommand(command.getKey()));registered.setExecutor(command.getValue());registered.setTabCompleter(command.getValue());}
        for(Listener listener:List.of(cheatCheck,accountSync,tickets,new dev.dydiscord.moderation.JoinGate(this)))getServer().getPluginManager().registerEvents(listener,this);
        for(Player p:getServer().getOnlinePlayers())sessions.put(p.getUniqueId(),sessionCounter.incrementAndGet());
        submit(()->{
            initializationLanguage=ConsoleDiagnostics.detectLanguage(getDataFolder().toPath());configuration.load();translationWarnings();store=new Store(getDataFolder().toPath().resolve("data/dydiscord.db"));preferences.putAll(store.preferences());store.accountListener(this::accountChanged);for(UUID online:sessions.keySet())store.byUuid(online).ifPresent(link->{if(sessions.containsKey(online))onlineLinks.put(online,link);});
            audit=new Audit(getDataFolder().toPath().resolve("logs"),clock);linking=new Linking(store,clock,new SecureRandom());bot=new Bot(this);console=new ConsoleBridge(this);chat=new dev.dydiscord.chat.ChatBridge(this);chatEvents=new dev.dydiscord.chat.ChatEvents(this);
            var groups=mainValue(()->new dev.dydiscord.roles.LuckPermsGroups(this));
            roles=new dev.dydiscord.roles.RoleEngine(store,this::settings,groups,new dev.dydiscord.roles.JdaRoleTransport(this),clock,e->error(e));roleCommands=new dev.dydiscord.roles.RoleCommands(this,roles);
            roles.validateSettings(settings());
            var writer=mainValue(()->new dev.dydiscord.roles.LuckPermsWriter(this));Bot client=bot;
            discordGroups=new dev.dydiscord.roles.DiscordGroups(this::settings,store,featureStore,new dev.dydiscord.roles.DiscordGroups.Members(){public boolean available(){return client.usable();}public Set<String> roles(String id)throws Exception{return client.memberRoles(id);}},writer,()->Set.copyOf(onlineLinks.keySet()),clock,this::groupWarning,e->error(e));
            try{boostStore=new dev.dydiscord.boost.BoostStore(getDataFolder().toPath().resolve("data/boosts.db"));boosts=new dev.dydiscord.boost.BoostBridge(new dev.dydiscord.boost.BukkitBoostHost(this),boostStore,clock);store.linkListener(boosts::signal);}catch(Exception failure){error(failure);getLogger().warning(ConsoleDiagnostics.text(this,"error-boost-data",Map.of()));}
            try{rewardStore=new dev.dydiscord.reward.LinkRewardStore(getDataFolder().toPath().resolve("data/rewards.db"));rewardStore.seedExisting(store);
            linkRewards=new dev.dydiscord.reward.LinkRewardService(new dev.dydiscord.reward.BukkitLinkRewardHost(this),rewardStore,clock);}catch(Exception failure){error(failure);getLogger().warning(ConsoleDiagnostics.text(this,"error-link-reward-data",Map.of()));}
            communityCommands=new dev.dydiscord.community.CommunityCommands(this);
            try{giveaways=new dev.dydiscord.giveaway.GiveawayService(this);}catch(Exception failure){error(failure);getLogger().warning(ConsoleDiagnostics.text(this,"error-giveaway-data",Map.of()));}
            statusCard=new StatusCard(this);pluginLogs=new dev.dydiscord.hook.PluginLogs(this);
            mainValue(()->{ready=true;getLogger().info("DyDiscord "+getDescription().getVersion()+" enabled!");console.attach();chatEvents.register();chat.start();statusCard.refresh();alerts.refresh();activity.refresh();freezeWatch.refresh();pluginLogs.hookAll();placeholders();startMetrics();return null;});
            roles.start();discordGroups.start();if(boosts!=null)boosts.start();updates=new dev.dydiscord.update.UpdateChecker(this);updates.refresh();bot.start();return null;
        }).exceptionally(e->{if(closing)return null;initializationFailed=true;warn("startup-failed");error(e);getLogger().severe(ConsoleDiagnostics.text(this,"error-startup",Map.of()));return null;});
        scheduling().globalTimer(()->{if(ready&&!closing)submit(()->{linking.cleanup();return null;});},200,200);
    }
    /**
     * Ends within {@link Shutdown#TOTAL_MILLIS}, whatever Discord, SQLite or a worker does. New work is refused first and
     * workers waiting for this thread are released, so none of them can hold a lock that shutdown needs. Everything that can
     * wait then runs on helper threads; the last {@link Shutdown#STORAGE_MILLIS} are kept for the data files.
     */
    @Override public void onDisable(){
        closing=true;ready=false;Shutdown shutdown=new Shutdown(getLogger(),Shutdown.TOTAL_MILLIS);
        if(mainWaits!=null)for(var waiting:mainWaits)waiting.completeExceptionally(new RejectedExecutionException());if(bot!=null)bot.cancelLogin();
        // Bukkit work stays on this thread; none of these calls waits.
        quietly(()->{if(cheatCheck!=null)cheatCheck.close();});quietly(()->{if(adminWarnings!=null)adminWarnings.close();});quietly(()->{if(alerts!=null)alerts.close();});quietly(()->{if(freezeWatch!=null)freezeWatch.close();});quietly(()->{if(roleCommands!=null)roleCommands.close();});
        quietly(()->{if(placeholders!=null){placeholders.unregister();placeholders=null;}});quietly(()->{if(metrics!=null)metrics.shutdown();});
        boolean configured=configuration!=null&&configuration.active()!=null,stopping=dev.dydiscord.chat.ShutdownNotice.stopping(getServer());
        Runnable card=configured&&statusCard!=null?prepared(statusCard::prepareOffline):null;
        Map<String,Shutdown.Step> notices=new LinkedHashMap<>();
        if(card!=null)notices.put("status card",card::run);if(configured&&activity!=null)notices.put("channel topic",activity::offline);if(configured&&bot!=null)notices.put("shutdown notice",()->bot.serverShutdownNotice(stopping));
        shutdown.all(notices,2500,Shutdown.STORAGE_MILLIS);
        Map<String,Shutdown.Step> workers=new LinkedHashMap<>();
        if(giveaways!=null)workers.put("giveaways",giveaways::close);if(roles!=null)workers.put("roles",roles::close);if(discordGroups!=null)workers.put("groups",discordGroups::close);if(linkRewards!=null)workers.put("link rewards",linkRewards::close);
        if(boosts!=null)workers.put("boost rewards",boosts::close);if(chat!=null)workers.put("chat",chat::close);if(updates!=null)workers.put("updates",updates::close);if(console!=null)workers.put("console relay",console::close);
        shutdown.all(workers,4000,Shutdown.STORAGE_MILLIS);
        if(bot!=null)shutdown.run("Discord connection",4500,Shutdown.STORAGE_MILLIS,bot::stop);
        if(io!=null){io.shutdown();if(!shutdown.run("data worker",2500,Shutdown.STORAGE_MILLIS,()->{if(!io.awaitTermination(2,TimeUnit.SECONDS)){io.shutdownNow();io.awaitTermination(2,TimeUnit.SECONDS);}}))io.shutdownNow();}
        // Closed last and side by side. A file that cannot be closed in time keeps every committed change in its write-ahead log.
        Map<String,Shutdown.Step> files=new LinkedHashMap<>();
        if(rewardStore!=null)files.put("rewards.db",rewardStore::close);if(boostStore!=null)files.put("boosts.db",boostStore::close);if(featureStore!=null)files.put("features.db",featureStore::close);if(store!=null)files.put("dydiscord.db",store::close);
        shutdown.all(files,Shutdown.STORAGE_MILLIS,0);
        getLogger().info("DyDiscord disabled!");
    }
    private void quietly(Runnable step){try{step.run();}catch(RuntimeException|LinkageError failure){error(failure);}}
    private Runnable prepared(java.util.function.Supplier<Runnable> step){try{return step.get();}catch(RuntimeException|LinkageError failure){return null;}}
    @EventHandler public void join(PlayerJoinEvent event){Player p=event.getPlayer();sessions.put(p.getUniqueId(),sessionCounter.incrementAndGet());UUID uuid=p.getUniqueId();String name=p.getName();if(updates!=null)updates.notify(p);if(roles!=null)roles.enqueue(uuid);if(discordGroups!=null)discordGroups.enqueue(uuid);if(ready)submit(()->{Optional<Store.Link> link=store.byUuid(uuid);if(link.isPresent()&&!link.get().name().equals(name)){store.updateName(uuid,name);link=store.byUuid(uuid);}link.ifPresent(found->{if(sessions.containsKey(uuid))onlineLinks.put(uuid,found);});if(link.isEmpty())remind(p);return null;}).exceptionally(e->{error(e);return null;});}
    /** Three seconds after joining, an unlinked player sees how to link; only while linking can work. */
    private void remind(Player p){if(settings().guard().joinReminder()&&settings().linking()&&bot!=null&&bot.usable())onMain(()->scheduling().entity(p,()->{if(p.isOnline()&&p.hasPermission("dydiscord.link"))message(p,"link-reminder",Map.of());},60));}
    @EventHandler public void providerEnabled(PluginEnableEvent event){if(ready){if(pluginLogs!=null)pluginLogs.hook(event.getPlugin());if(event.getPlugin().getName().equals("PlaceholderAPI"))placeholders();}if(event.getPlugin().getName().equalsIgnoreCase("LuckPerms")){if(roles!=null)roles.provider(new dev.dydiscord.roles.LuckPermsGroups(this));if(discordGroups!=null)discordGroups.writer(new dev.dydiscord.roles.LuckPermsWriter(this));}}
    @EventHandler public void providerDisabled(PluginDisableEvent event){if(discordGroups!=null&&event.getPlugin().getName().equalsIgnoreCase("LuckPerms"))discordGroups.writer(null);if(pluginLogs!=null)pluginLogs.unhook(event.getPlugin());if(event.getPlugin().getName().equals("PlaceholderAPI"))placeholders=null;if(roles!=null&&event.getPlugin().getName().equalsIgnoreCase("LuckPerms"))roles.provider(new dev.dydiscord.roles.GroupProvider(){public boolean available(){return false;}public Result groups(UUID uuid,Map<String,String> context){return Result.unknown("provider-unavailable");}});}
    @EventHandler public void leave(PlayerQuitEvent event){UUID uuid=event.getPlayer().getUniqueId();sessions.remove(uuid);if(onlineLinks!=null)onlineLinks.remove(uuid);if(updates!=null)updates.leave(uuid);if(linking!=null)submit(()->{linking.leave(uuid);return null;});}
    public void cancel(CommandSender sender){String actor=actor(sender);submit(()->{linking.cancel(actor);message(sender,"cancelled",Map.of());return null;}).exceptionally(e->{failed(sender,e);return null;});}
    public boolean ready(){return ready&&!closing;}public Settings settings(){return configuration.active().settings();}public Messages messages(){return configuration.active().messages();}
    public Configuration configuration(){return configuration;}
    public dev.dydiscord.roles.RoleEngine roles(){return roles;}
    public Optional<Store.Link> cachedLink(UUID uuid){return onlineLinks==null?Optional.empty():Optional.ofNullable(onlineLinks.get(uuid));}
    /** Keeps the online cache current and tells other plugins; runs on the storage thread that changed the link. */
    private void accountChanged(Store.Link link,boolean linked){
        if(onlineLinks==null)return;
        if(linked){if(sessions.containsKey(link.uuid()))onlineLinks.put(link.uuid(),link);}else onlineLinks.computeIfPresent(link.uuid(),(id,cached)->cached.version().equals(link.version())?null:cached);
        if(discordGroups!=null)discordGroups.enqueue(link.uuid());
        var account=dev.dydiscord.api.DyDiscordAPI.account(link);
        onMain(()->getServer().getPluginManager().callEvent(linked?new dev.dydiscord.api.event.AccountLinkEvent(account):new dev.dydiscord.api.event.AccountUnlinkEvent(account)));
    }
    /** Registers or removes the PlaceholderAPI expansion to match the settings; main thread only. */
    private void placeholders(){
        boolean wanted=settings().integrations().placeholders()&&getServer().getPluginManager().isPluginEnabled("PlaceholderAPI");
        if(wanted&&placeholders==null){try{dev.dydiscord.hook.PlaceholderHook hook=new dev.dydiscord.hook.PlaceholderHook(this);if(hook.register()){placeholders=hook;getLogger().info("PlaceholderAPI placeholders registered (%dydiscord_...%).");}}catch(LinkageError|RuntimeException unavailable){getLogger().warning("PlaceholderAPI placeholders could not be registered.");}}
        else if(!wanted&&placeholders!=null){placeholders.unregister();placeholders=null;}
    }
    private void startMetrics(){
        if(!settings().integrations().metrics()||metrics!=null)return;
        try{
            metrics=new dev.dydiscord.bstats.bukkit.Metrics(this,BSTATS_ID);
            metrics.addCustomChart(new dev.dydiscord.bstats.charts.SimplePie("language_mode",()->settings().language()));
            metrics.addCustomChart(new dev.dydiscord.bstats.charts.SimplePie("bot_language",()->settings().botLanguage()));
            metrics.addCustomChart(new dev.dydiscord.bstats.charts.SimplePie("chat_bridge",()->settings().chat().channel().isEmpty()?"Off":"On"));
            metrics.addCustomChart(new dev.dydiscord.bstats.charts.SimplePie("console_relay",()->settings().consoleEnabled()&&!settings().consoleChannel().isEmpty()?"On":"Off"));
            metrics.addCustomChart(new dev.dydiscord.bstats.charts.SimplePie("role_sync",()->settings().roleSync().enabled()?"On":"Off"));
            metrics.addCustomChart(new dev.dydiscord.bstats.charts.SimplePie("status_card",()->settings().integrations().statusCard()?"On":"Off"));
            metrics.addCustomChart(new dev.dydiscord.bstats.charts.SimplePie("plugin_logs",()->settings().integrations().logChannel().isEmpty()?"Off":"On"));
            metrics.addCustomChart(new dev.dydiscord.bstats.charts.SimplePie("placeholderapi",()->placeholders!=null?"Yes":"No"));
        }catch(RuntimeException failure){getLogger().warning("bStats could not start: "+failure.getMessage());}
    }
    /** Settings that apply without a restart outside the bot connection. */
    private void applyIntegrations(){if(discordGroups!=null)discordGroups.refresh();onMain(()->{if(statusCard!=null)statusCard.refresh();if(alerts!=null)alerts.refresh();if(activity!=null)activity.refresh();if(freezeWatch!=null)freezeWatch.refresh();placeholders();});}
    /** Console notes for Discord -> Minecraft group rules that are skipped; each is logged once until the next reload. */
    private void groupWarning(String key){
        String group=key.substring(key.indexOf(':')+1);
        getLogger().warning(switch(key.substring(0,key.indexOf(':'))){
            case "staff"->"Discord groups: \""+group+"\" looks like a staff group and is not granted. List it in discord-groups.staff-groups to allow it.";
            case "wildcard"->"Discord groups: \""+group+"\" has the * permission and is not granted unless it is listed in discord-groups.staff-groups.";
            default->"Discord groups: LuckPerms has no group \""+group+"\"; the rule is skipped.";});
    }
    public dev.dydiscord.boost.BoostBridge boosts(){return boosts;}
    public dev.dydiscord.reward.LinkRewardService linkRewards(){return linkRewards;}
    public dev.dydiscord.giveaway.GiveawayService giveaways(){return giveaways;}
    public dev.dydiscord.chat.ChatBridge chat(){return chat;}public dev.dydiscord.chat.ChatEvents chatEvents(){return chatEvents;}
    public Store store(){return store;}public Linking linking(){return linking;}public Audit audit(){return audit;}public Bot bot(){return bot;}public ConsoleBridge console(){return console;}public Clock clock(){return clock;}
    public String actor(CommandSender sender){return sender instanceof Player p?"mc:"+p.getUniqueId():"local:"+sender.getName();}
    public String language(CommandSender sender){return Messages.language(settings().language(),sender instanceof Player p?preferences.get(p.getUniqueId()):"auto",settings().botLanguage());}
    public <T> CompletableFuture<T> submit(Callable<T> action){
        CompletableFuture<T> result=new CompletableFuture<>();long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(30);
        if(closing){result.completeExceptionally(new RejectedExecutionException());return result;}
        try{io.execute(()->{if(closing||System.nanoTime()>deadline){result.completeExceptionally(new TimeoutException());return;}try{result.complete(action.call());}catch(Throwable e){result.completeExceptionally(e);}});}catch(RejectedExecutionException e){result.completeExceptionally(e);}return result;
    }
    public void onMain(Runnable action){if(closing)return;try{scheduling().global(()->{if(!closing)action.run();});}catch(IllegalStateException|org.bukkit.plugin.IllegalPluginAccessException e){if(!closing)error(e);}}
    /** Workers waiting for the server thread; onDisable releases them, because that thread will not run their work any more. */
    private final Set<CompletableFuture<?>> mainWaits=ConcurrentHashMap.newKeySet();
    public <T> T mainValue(Callable<T> action)throws Exception{
        CompletableFuture<T> future=new CompletableFuture<>();if(mainWaits!=null)mainWaits.add(future);
        try{
            if(closing)throw new RejectedExecutionException();long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
            onMain(()->{if(future.isDone()||System.nanoTime()>deadline){future.completeExceptionally(new TimeoutException());return;}try{future.complete(action.call());}catch(Exception e){future.completeExceptionally(e);}});
            try{return future.get(3,TimeUnit.SECONDS);}catch(TimeoutException e){future.cancel(false);throw e;}
        }finally{if(mainWaits!=null)mainWaits.remove(future);}
    }
    public boolean validOwner(Linking.Code code)throws Exception{if(code.session()==Linking.OFFLINE)return true;return mainValue(()->{Player p=getServer().getPlayer(code.uuid());return p!=null&&p.isOnline()&&sessions.getOrDefault(code.uuid(),-1L)==code.session()&&p.hasPermission("dydiscord.link");});}
    public boolean sessionValid(Linking.Code code){return code.session()==Linking.OFFLINE||sessions.getOrDefault(code.uuid(),-1L)==code.session();}
    public void notifyLinked(Store.Link link){if(roles!=null)roles.enqueue(link.uuid());if(accountSync!=null)accountSync.linked(link);if(linkRewards!=null)linkRewards.afterLinked(link).exceptionally(e->{error(e);return null;});onMain(()->{Player p=getServer().getPlayer(link.uuid());if(p!=null){message(p,"linked",Map.of("name",link.name(),"discord",discordName(link,language(p))));}});}
    public void message(CommandSender sender,String key,Map<String,String> values){
        if(!Bukkit.isPrimaryThread()){onMain(()->message(sender,key,values));return;}if(sender instanceof Player p&&!p.isOnline()||closing)return;
        if(configuration.active()==null){boolean tr=sender instanceof Player p&&p.getLocale()!=null&&p.getLocale().toLowerCase(Locale.ROOT).startsWith("tr");sender.sendMessage(initializationFailed?(tr?"DyDiscord başlatılamadı. Sunucu kaydındaki başlangıç hatasını kontrol edin.":"DyDiscord could not start. Check the startup error in the server log."):(tr?"DyDiscord hazırlanıyor. Biraz sonra tekrar deneyin.":"DyDiscord is initializing. Please try again shortly."));return;}
        String shown=initializationFailed?"startup-failed":key;
        String prefix=dev.dydiscord.util.Colors.color(settings().prefix());String text=(key.equals("invite")||prefix.isBlank()?"":prefix+" ")+(key.startsWith("setup-")?"§c":"")+messages().render(false,language(sender),shown,values);
        if(sender instanceof Player p){TextComponent component=new TextComponent(TextComponent.fromLegacyText(text));
            if(key.equals("invite"))component.setClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL,values.get("invite_url")));
            if(key.equals("update-available"))component.setClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL,values.get("url")));
            if(key.equals("panel-link"))component.setClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL,values.get("url")));
            if(key.equals("link-code")){component.setClickEvent(new ClickEvent(ClickEvent.Action.COPY_TO_CLIPBOARD,values.get("code")));component.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,new net.md_5.bungee.api.chat.hover.content.Text(messages().get(false,language(sender),"copy-code-hint"))));}
            if(key.equals("link-reminder"))component.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/dydiscord "+dev.dydiscord.command.Words.display("link",language(sender))));
            if(key.equals("confirm"))component.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,"/dydiscord "+dev.dydiscord.command.Words.display("confirm",language(sender))+" "+values.get("token")));
            if(key.equals("confirm"))component.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,new net.md_5.bungee.api.chat.hover.content.Text(messages().get(false,language(sender),"confirm-click-hint"))));
            if(key.equals("invite"))component.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,new net.md_5.bungee.api.chat.hover.content.Text(messages().get(false,language(sender),"invite-click-hint"))));
            p.spigot().sendMessage(component);
        }else sender.sendMessage(ChatColor.stripColor(text));
    }
    public void helpHeader(CommandSender sender){sender.sendMessage("§8§m          §r "+dev.dydiscord.util.Colors.color(settings().prefix())+" §8• §f"+messages().get(false,language(sender),"help")+" §8§m          ");}
    public void warn(String key){if(adminWarnings!=null)adminWarnings.warn(key);}
    public String error(Throwable failure){
        Throwable e=failure;for(int depth=0;depth<16&&(e instanceof CompletionException||e instanceof ExecutionException)&&e.getCause()!=null;depth++)e=e.getCause();
        SetupProblem problem=setupProblem(e);if(problem!=null&&configuration!=null&&configuration.active()!=null){warn(problem.key());return "setup";}
        String id=UUID.randomUUID().toString().substring(0,8);getLogger().warning(ConsoleDiagnostics.text(this,"error-console-event",Map.of("event",id,"reason",ConsoleDiagnostics.reason(this,e))));return id;
    }
    private static SetupProblem setupProblem(Throwable failure){for(int depth=0;failure!=null&&depth<16;depth++,failure=failure.getCause())if(failure instanceof SetupProblem problem)return problem;return null;}
    private void failed(CommandSender sender,Throwable failure){if(closing)return;Throwable e=failure;while(e.getCause()!=null&&(e instanceof CompletionException||e instanceof ExecutionException))e=e.getCause();SetupProblem problem=setupProblem(e);if(e instanceof Linking.Rejected r)message(sender,r.key,r.values);else if(problem!=null){error(e);message(sender,problem.key(),Map.of());}else if(e instanceof IllegalArgumentException)message(sender,"usage",Map.of());else message(sender,"failed",Map.of("event",error(e)));}
    public void execute(CommandSender sender,Definition d,String[] args){
        if(communityCommands!=null&&communityCommands.handles(d.key())){communityCommands.execute(sender,d,args);return;}
        if(d.key().startsWith("roles-")){roleCommands.execute(sender,d,args);return;}
        UUID uuid=sender instanceof Player p?p.getUniqueId():null;String name=sender.getName();String actor=actor(sender);String effectiveLanguage=language(sender);long session=uuid==null?-1:sessions.getOrDefault(uuid,-1L);
        if(d.key().equals("invite-show")){submit(()->{String invite=bot.invitation();message(sender,invite.isEmpty()?"invite-not-set":"invite",invite.isEmpty()?Map.of():Map.of("invite_url",invite));return null;}).exceptionally(e->{failed(sender,e);return null;});return;}
        submit(()->{
            if(!mainValue(()->sender.hasPermission(d.permission())&&(!(sender instanceof Player p)||p.isOnline()&&sessions.getOrDefault(uuid,-2L)==session)))throw new Linking.Rejected("no-permission");
            switch(d.key()){
                case "link"->{if(sessions.getOrDefault(uuid,-2L)!=session)throw new Linking.Rejected("invalid-code");Linking.Issued issued=linking.issue(uuid,name,session,settings(),bot.usable());message(sender,"link-code",Map.of("code",issued.code(),"minutes",Integer.toString(issued.seconds()/60)));String invite=bot.invitation();if(invite!=null&&!invite.isEmpty())message(sender,"invite",Map.of("invite_url",invite));}
                case "status"->{Optional<Store.Link> found=store.byUuid(uuid);if(found.isEmpty())message(sender,"not-linked",Map.of());else account(sender,found.get());}
                case "unlink","admin-unlink"->{Store.Link target;if(d.key().equals("admin-unlink")){if(args[1].length()>256||Arrays.stream(args).anyMatch(s->s.chars().anyMatch(Character::isISOControl)))throw new IllegalArgumentException();target=store.byUuid(UUID.fromString(args[0])).orElseThrow(()->new Linking.Rejected("not-linked"));}else target=store.byUuid(uuid).orElseThrow(()->new Linking.Rejected("not-linked"));String reason=d.key().equals("admin-unlink")?String.join(" ",Arrays.copyOfRange(args,1,args.length)):"";if(reason.length()>256)throw new IllegalArgumentException();String token=linking.confirm(actor,target,d.permission(),reason,settings().confirmationTimeout());message(sender,"confirm",Map.of("token",token,"seconds",Integer.toString(settings().confirmationTimeout())));}
                case "language"->{if(!Messages.CHOICES.contains(args[0]))throw new IllegalArgumentException();store.preference(uuid,args[0]);preferences.put(uuid,args[0]);message(sender,"language-saved",Map.of("language",messages().get(false,language(sender),"language-name-"+args[0])));if(!settings().language().equals("auto"))message(sender,"language-forced",Map.of("language",messages().get(false,effectiveLanguage,"language-name-"+settings().language())));}
                case "reload"->{try{Configuration.Snapshot preview=configuration.preview();bot.validateChanges(settings(),preview.settings());Settings before=settings();configuration.apply(preview);if(roles!=null)roles.refresh();if(boosts!=null)boosts.refresh();if(chat!=null)chat.invalidate();if(updates!=null)updates.refresh();if(giveaways!=null)giveaways.refresh();translationWarnings();linking.invalidate();console.invalidate();applyIntegrations();if(before.botEnabled()!=settings().botEnabled()){if(settings().botEnabled())bot.restart();else bot.stop();}else bot.connectIfConfigured();bot.reconcilePanelMode();if(bot.restartRequired())message(sender,"restart-required",Map.of());if(!bot.usable())message(sender,"discord-validation-pending",Map.of());message(sender,"reload-success",Map.of());getLogger().info("Configuration reloaded successfully!");}catch(Exception e){message(sender,"reload-invalid",Map.of());error(e);}}
                case "admin-status","doctor"->{for(String line:bot.diagnostics(d.key().equals("doctor"),effectiveLanguage))message(sender,"status-line",Map.of("status",line));}
                case "bot-restart"->{linking.invalidate();console.invalidate();bot.restart();message(sender,"saved",Map.of());}
                case "panel-send","panel-refresh"->{bot.refreshPanel();message(sender,"saved",Map.of());}
                case "role-list"->{for(String id:settings().roles())message(sender,"status-line",Map.of("status",id+" "+bot.roleName(id)));}
                default->change(sender,actor,d.key(),args);
            }return null;
        }).exceptionally(e->{failed(sender,e);return null;});
    }
    private String discordName(Store.Link link,String language){return link.discordName().isBlank()?messages().get(false,language,"discord-account"):link.discordName();}
    private void account(CommandSender sender,Store.Link link){message(sender,"account",Map.of("name",link.name(),"discord",discordName(link,language(sender))));}
    public void confirm(CommandSender sender,String token){String actor=actor(sender);submit(()->{
        Linking.Confirmation pending=linking.pending(token,actor).orElseThrow(()->new Linking.Rejected("confirmation-invalid"));boolean permitted=mainValue(()->sender.hasPermission(pending.permission())&&(!(sender instanceof Player p)||p.isOnline()));
        boolean success=linking.remove(token,actor,permission->{try{return permitted&&permission.equals(pending.permission())&&mainValue(()->sender.hasPermission(permission)&&(!(sender instanceof Player p)||p.isOnline()));}catch(Exception e){return false;}},confirmation->{if(confirmation.permission().equals("dydiscord.admin.unlink"))try{audit.write(actor,"unlink",confirmation.target().uuid().toString(),"accepted reason="+console.buffer().sanitize(confirmation.reason()));}catch(Exception e){throw new CompletionException(e);}});
        message(sender,success?"unlinked":"confirmation-invalid",Map.of());return null;
    }).exceptionally(e->{failed(sender,e);return null;});}
    private void change(CommandSender sender,String actor,String key,String[] args)throws Exception{
        String file="bot.yml",path;Object value;Settings before=settings();
        switch(key){
            case "invite"->{file="config.yml";path="discord.invite-url";Settings.validateInvite(args[0]);value=args[0];}
            case "bot-language"->{path="bot.language";if(!Messages.CHOICES.contains(args[0]))throw new IllegalArgumentException();value=args[0];}
            case "prefix"->{file="config.yml";path="prefix";value=String.join(" ",args);}
            case "bot-guild"->{path="guild-id";if(!Settings.snowflake(args[0]))throw new IllegalArgumentException();value=args[0];}
            case "chat-channel"->{path="chat.channel-id";if(!Settings.snowflake(args[0]))throw new IllegalArgumentException();value=args[0];}
            case "global-language"->{file="config.yml";path="lang";if(!Messages.CHOICES.contains(args[0]))throw new IllegalArgumentException();value=args[0];}
            case "bot-enable","bot-disable"->{path="enabled";value=key.equals("bot-enable");if((boolean)value&&(before.token().isBlank()||before.guild().isEmpty()))throw new Linking.Rejected("bot-setup-incomplete");}
            case "panel-enable","panel-disable"->{path="panel.enabled";value=key.equals("panel-enable");}
            case "panel-channel","console-channel"->{if(!Settings.snowflake(args[0]))throw new IllegalArgumentException();path=key.equals("panel-channel")?"panel.channel-id":"console.channel-id";value=args[0];if(key.equals("panel-channel")&&args[0].equals(before.consoleChannel())||key.equals("console-channel")&&args[0].equals(before.panelChannel()))throw new IllegalArgumentException();}
            case "console-enable","console-disable"->{path="console.enabled";value=key.equals("console-enable");if((boolean)value)bot.validateChannel(before.consoleChannel(),true);}
            case "commands-enable","commands-disable"->{path="console.commands.enabled";value=key.equals("commands-enable");if((boolean)value)bot.validateChannel(before.consoleChannel(),true);}
            case "administrator-on","administrator-off"->{path="console.commands.allow-administrator";value=key.equals("administrator-on");}
            case "role-add","role-remove"->{if(!Settings.snowflake(args[0])||!bot.usable())throw new IllegalArgumentException();if(key.equals("role-add"))bot.validateRole(args[0]);Set<String> roles=new TreeSet<>(before.roles());if(key.equals("role-add"))roles.add(args[0]);else roles.remove(args[0]);path="console.commands.allowed-role-ids";value=new ArrayList<>(roles);}
            default->throw new IllegalArgumentException();
        }
        if(Objects.equals(Settings.get(Configuration.read(configuration.folder().resolve(file)),path,null),value)){message(sender,"setting-unchanged",Map.of());return;}
        if(key.startsWith("console")||key.startsWith("commands")||key.startsWith("role")||key.startsWith("administrator"))audit.write(actor,"policy-change",path,"accepted");
        configuration.change(file,path,value,candidate->bot.validateChanges(before,candidate));if(roles!=null)roles.refresh();if(boosts!=null)boosts.refresh();if(chat!=null)chat.invalidate();translationWarnings();linking.invalidate();console.invalidate();applyIntegrations();
        if(before.panelEnabled()!=settings().panelEnabled()||!before.panelChannel().equals(settings().panelChannel())||!before.panelImage().equals(settings().panelImage()))bot.reconcilePanelMode();
        boolean languageRestart=key.equals("global-language")&&bot.usable()&&before.needsRestart(settings());
        if(key.startsWith("bot-")||languageRestart){if(settings().botEnabled())bot.restart();else bot.stop();}
        if(before.needsRestart(settings())&&!key.startsWith("bot-")&&!languageRestart)message(sender,"restart-required",Map.of());message(sender,"saved",Map.of());
    }
}
