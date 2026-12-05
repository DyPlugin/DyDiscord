package dev.dydiscord.discord;

import dev.dydiscord.DyDiscord;
import dev.dydiscord.config.BridgeSettings;
import dev.dydiscord.language.Messages;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Activity;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 1.5.0: the bot's activity shows the online player count, and a channel topic shows players, TPS and version.
 * One reading a minute on the global thread serves both; nothing is sent to Discord unless the text changed.
 */
public final class ServerActivity {
    /** What one reading shows. tps is -1 where the server does not report it. */
    public record Reading(int online,int maximum,double tps,String version) {}
    private final DyDiscord plugin;private final AtomicBoolean topicBusy=new AtomicBoolean();
    private dev.dydiscord.util.Tasks.Task task;
    /** The presence last set and the client it was set on; a reconnect creates a new client without it. */
    private volatile String presence;private volatile JDA presenceClient;
    private volatile String topic,topicChannel;private volatile Instant nextTopic=Instant.EPOCH;
    public ServerActivity(DyDiscord plugin){this.plugin=plugin;}

    /** Starts or stops the minute timer to match the settings; main thread, after startup and every reload. */
    public synchronized void refresh(){
        BridgeSettings settings=plugin.settings().bridge();boolean wanted=settings.presence().enabled()||settings.topic().enabled();
        if(!settings.presence().enabled()&&presence!=null)clearPresence();
        if(!settings.topic().enabled()){topic=null;topicChannel=null;nextTopic=Instant.EPOCH;}
        if(wanted&&task==null)task=plugin.tasks().globalTimer(this::tick,200,1200);
        else if(!wanted&&task!=null){task.cancel();task=null;}
    }
    public synchronized void close(){if(task!=null){task.cancel();task=null;}}

    /** The player-count activity text from the active Discord language. */
    public static String presenceText(Messages messages,String lang,Reading reading){return clip(messages.render(true,lang,"presence-players",values(reading)),128);}
    /** The topic text; Discord allows at most 1024 characters. */
    public static String topicText(Messages messages,String lang,Reading reading,boolean online){return clip(online?messages.render(true,lang,"channel-topic",values(reading)):messages.get(true,lang,"channel-topic-offline"),1024);}
    private static Map<String,String> values(Reading reading){return Map.of("online",Integer.toString(reading.online()),"max",Integer.toString(reading.maximum()),"tps",reading.tps()<0?"-":String.format(Locale.ROOT,"%.1f",Math.min(20,reading.tps())),"version",reading.version());}
    private static String clip(String text,int limit){String plain=text.replace('\n',' ').strip();return plain.length()>limit?plain.substring(0,limit-1)+"…":plain;}
    public static Activity activity(String type,String text){return switch(type){case "playing"->Activity.playing(text);case "listening"->Activity.listening(text);case "competing"->Activity.competing(text);default->Activity.watching(text);};}

    private void tick(){
        if(!plugin.ready()||plugin.bot()==null||!plugin.bot().usable())return;
        BridgeSettings settings=plugin.settings().bridge();if(!settings.presence().enabled()&&!settings.topic().enabled())return;
        ServerInfo.Snapshot server=ServerInfo.capture(plugin);Reading reading=new Reading(server.online(),server.maximum(),dev.dydiscord.util.Tps.current(plugin.getServer()),server.version());
        String lang=plugin.bot().activeLanguage();
        if(settings.presence().enabled())updatePresence(settings.presence().type(),presenceText(plugin.messages(),lang,reading));
        if(settings.topic().enabled())updateTopic(settings,topicText(plugin.messages(),lang,reading,true),false);
    }
    /** Gateway update, not REST; skipped when the same text is already shown on the current client. */
    void updatePresence(String type,String text){
        JDA client=plugin.bot().client();if(client==null)return;String key=type+"\n"+text;
        if(key.equals(presence)&&client==presenceClient)return;
        client.getPresence().setActivity(activity(type,text));presence=key;presenceClient=client;
    }
    private void clearPresence(){JDA client=plugin.bot()==null?null:plugin.bot().client();if(client!=null&&client==presenceClient)client.getPresence().setActivity(null);presence=null;presenceClient=null;}

    /** Due, changed topics only; the REST edit runs on the I/O worker. */
    void updateTopic(BridgeSettings settings,String text,boolean force){
        String channel=settings.topicChannel(plugin.settings().chat().channel());if(channel.isEmpty())return;
        Instant now=plugin.clock().instant();
        if(!force&&(text.equals(topic)&&channel.equals(topicChannel)||now.isBefore(nextTopic))||!topicBusy.compareAndSet(false,true))return;
        nextTopic=now.plusSeconds(settings.topic().intervalMinutes()*60L);
        plugin.submit(()->{try{publishTopic(channel,text);topic=text;topicChannel=channel;}finally{topicBusy.set(false);}return null;})
            .exceptionally(e->{topicBusy.set(false);plugin.error(e);return null;});
    }
    private void publishTopic(String channelId,String text)throws Exception{
        TextChannel channel=plugin.bot().channel(channelId);
        if(!channel.getGuild().getSelfMember().hasPermission(channel,Permission.VIEW_CHANNEL,Permission.MANAGE_CHANNEL))throw new IllegalStateException("Channel topic needs Manage Channels");
        if(text.equals(channel.getTopic()))return;
        plugin.bot().await(channel.getManager().setTopic(text));
    }
    /** Shows Offline in the topic during a normal shutdown, within one and a half seconds. */
    public void offline(){
        close();
        try{
            if(plugin.settings()==null||!plugin.settings().bridge().topic().enabled()||plugin.bot()==null||!plugin.bot().usable())return;
            String channel=plugin.settings().bridge().topicChannel(plugin.settings().chat().channel());if(channel.isEmpty())return;
            String text=topicText(plugin.messages(),plugin.bot().activeLanguage(),new Reading(0,0,-1,""),false);
            var worker=Executors.newSingleThreadExecutor(dev.dydiscord.util.PluginThreads.factory("DyDiscord-channel-topic"));
            try{worker.submit(()->{publishTopic(channel,text);return null;}).get(1500,TimeUnit.MILLISECONDS);}
            catch(Exception failure){plugin.getLogger().info("The channel topic could not be marked offline before shutdown.");}
            finally{worker.shutdownNow();}
        }catch(RuntimeException ignored){/* Shutdown continues. */}
    }
}
