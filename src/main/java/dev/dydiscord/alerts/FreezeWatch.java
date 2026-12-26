package dev.dydiscord.alerts;

import dev.dydiscord.DyDiscord;
import dev.dydiscord.alerts.Alerts.*;
import dev.dydiscord.util.PluginThreads;
import java.util.*;
import java.util.concurrent.*;

/**
 * Tells the alerts channel when the server thread stops ticking, and again when it continues. The other health alerts are
 * read on that thread, so they stay silent during a freeze; this one has its own thread. An empty server is left out,
 * because Minecraft itself stops ticking when nobody is online (pause-when-empty-seconds).
 */
public final class FreezeWatch {
    private final DyDiscord plugin;private dev.dydiscord.util.Tasks.Task heartbeat;private ScheduledExecutorService timer;
    private long beat,frozenBeat,reported=-1,last;private int players;private boolean beating,sent;
    public FreezeWatch(DyDiscord plugin){this.plugin=plugin;}

    /** Starts or stops the watch to match the settings; main thread, after startup and every reload. */
    public synchronized void refresh(){
        boolean wanted=plugin.settings().guard().freezeSeconds()>0&&!plugin.settings().features().alerts().channel().isEmpty();
        if(!wanted){close();return;}if(timer!=null)return;
        beating=false;reported=-1;heartbeat=plugin.tasks().globalTimer(()->beat(System.nanoTime(),plugin.getServer().getOnlinePlayers().size()),20,20);
        timer=Executors.newSingleThreadScheduledExecutor(PluginThreads.factory("DyDiscord-freeze-watch"));timer.scheduleWithFixedDelay(this::watch,1,1,TimeUnit.SECONDS);
    }
    public synchronized void close(){if(heartbeat!=null){heartbeat.cancel();heartbeat=null;}if(timer!=null){timer.shutdownNow();timer=null;}}
    private void watch(){
        try{
            if(!plugin.ready())return;var alerts=plugin.settings().features().alerts();
            Alert alert=check(System.nanoTime(),plugin.settings().guard().freezeSeconds(),alerts.cooldownMinutes());if(alert==null||plugin.bot()==null||!plugin.bot().usable())return;
            Alerts.post(plugin,alerts.channel(),alert.key().equals("alert-freeze")?alerts.pingRole():"",plugin.bot().text(alert.key(),alert.values()),alert.color());
        }catch(Exception failure){if(plugin.ready())plugin.error(failure);}
    }
    synchronized void beat(long nanos,int online){beat=nanos;players=online;beating=true;}
    /** The alert due now, or null. A freeze is reported once, at most every cooldown; its end is reported only when its start was. */
    synchronized Alert check(long nanos,int seconds,int cooldownMinutes){
        if(!beating||seconds<=0)return null;
        if(reported>=0&&beat!=frozenBeat){long lasted=TimeUnit.NANOSECONDS.toSeconds(beat-frozenBeat);reported=-1;return new Alert(Kind.FREEZE,"alert-recovered",Map.of("seconds",Long.toString(lasted)),0x55AA55);}
        long still=TimeUnit.NANOSECONDS.toSeconds(nanos-beat);
        if(reported>=0||still<seconds||players==0||sent&&nanos-last<TimeUnit.MINUTES.toNanos(cooldownMinutes))return null;
        reported=still;frozenBeat=beat;last=nanos;sent=true;return new Alert(Kind.FREEZE,"alert-freeze",Map.of("seconds",Long.toString(still)),0xFF5555);
    }
}
