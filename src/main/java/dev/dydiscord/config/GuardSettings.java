package dev.dydiscord.config;

import java.util.*;

/** 1.6.0: staff alerts from other plugins, the freeze alert, ticket transcripts and two linking rules. All start off. */
public record GuardSettings(StaffAlerts staffAlerts,int freezeSeconds,String transcriptChannel,int accountAgeDays,boolean joinReminder) {
    /** DyDiscordAPI.sendStaffAlert posts to channel; a blank channel refuses every alert. */
    public record StaffAlerts(boolean enabled,String channel,String pingRole) {}
    public static GuardSettings defaults(){return new GuardSettings(new StaffAlerts(false,"",""),0,"",0,false);}

    public static GuardSettings read(Map<String,Object> c,Map<String,Object> b,String console,String panel,String chat){
        String alerts=Settings.id(b,"staff-alerts.channel-id"),transcripts=Settings.id(b,"tickets.transcript-channel-id");
        // Alerts and transcripts are for staff; the public chat and panel channels and the console channel are refused.
        for(String shared:List.of(console,panel,chat))if(!shared.isEmpty()){if(alerts.equals(shared))throw Settings.invalid("staff-alerts.channel-id");if(transcripts.equals(shared))throw Settings.invalid("tickets.transcript-channel-id");}
        int freeze=Settings.number(b,"alerts.freeze-seconds",0,0,600);if(freeze>0&&freeze<10)throw Settings.invalid("alerts.freeze-seconds");
        return new GuardSettings(new StaffAlerts(Settings.bool(b,"staff-alerts.enabled",false),alerts,Settings.id(b,"staff-alerts.ping-role-id")),freeze,transcripts,
            Settings.number(c,"linking.min-discord-account-age-days",0,0,365),Settings.bool(c,"linking.join-reminder",false));
    }
}
