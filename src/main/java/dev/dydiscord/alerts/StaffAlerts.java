package dev.dydiscord.alerts;

import dev.dydiscord.DyDiscord;
import dev.dydiscord.chat.ChatText;
import dev.dydiscord.config.GuardSettings;
import dev.dydiscord.discord.Cards;
import java.time.Instant;
import java.util.*;

/**
 * Short staff notices from other plugins, behind DyDiscordAPI.sendStaffAlert. offer() may be called from any thread: it
 * checks memory only and hands the Discord request to the I/O worker.
 */
public final class StaffAlerts {
    public static final int MAX_SOURCE=32,MAX_TEXT=500;
    static final int PER_SOURCE=10,TOTAL=30,WINDOW_SECONDS=60;
    private final DyDiscord plugin;private final Map<String,Deque<Instant>> sources=new HashMap<>();private final Deque<Instant> all=new ArrayDeque<>();
    public StaffAlerts(DyDiscord plugin){this.plugin=plugin;}

    /** True when the alert was queued for Discord; false when it is off, has no channel or text, the bot is not connected or the limit is reached. */
    public boolean offer(String source,String text){
        if(!plugin.ready())return false;var settings=plugin.settings().guard().staffAlerts();var bot=plugin.bot();
        if(!settings.enabled()||settings.channel().isEmpty()||bot==null||!bot.usable())return false;
        String from=ChatText.plain(source,MAX_SOURCE),body=ChatText.plain(text,MAX_TEXT);if(from.isEmpty()||body.isEmpty()||!admit(from))return false;
        var queued=plugin.submit(()->{post(settings,from,body);return null;});boolean refused=queued.isCompletedExceptionally();
        queued.exceptionally(failure->{if(!refused)plugin.error(failure);return null;});return !refused;
    }
    /** Ten alerts a minute from one source and thirty in all. */
    private synchronized boolean admit(String source){
        Instant now=plugin.clock().instant(),limit=now.minusSeconds(WINDOW_SECONDS);
        sources.values().removeIf(times->{prune(times,limit);return times.isEmpty();});prune(all,limit);
        Deque<Instant> times=sources.computeIfAbsent(source,key->new ArrayDeque<>());if(all.size()>=TOTAL||times.size()>=PER_SOURCE)return false;
        times.addLast(now);all.addLast(now);return true;
    }
    private static void prune(Deque<Instant> times,Instant limit){while(!times.isEmpty()&&!times.peekFirst().isAfter(limit))times.removeFirst();}
    /** I/O worker. */
    private void post(GuardSettings.StaffAlerts settings,String source,String text)throws Exception{
        var bot=plugin.bot();String body=ChatText.staffAlert(plugin.messages().get(true,bot.activeLanguage(),"staff-alert"),source,text);
        Alerts.post(plugin,settings.channel(),settings.pingRole(),body,Cards.AMBER);
    }
}
