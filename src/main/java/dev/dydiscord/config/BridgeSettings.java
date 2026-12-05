package dev.dydiscord.config;

import java.util.*;

/** 1.5.0: staff chat, the player-count presence, the live channel topic and the console command blocklist. All start off. */
public record BridgeSettings(StaffChat staffChat,Presence presence,Topic topic,Set<String> blockedCommands) {
    /** /staffchat in game and one private Discord channel, in both directions. */
    public record StaffChat(boolean enabled,String channel) {}
    /** The bot's activity shows the online player count; type is playing, watching, listening or competing. */
    public record Presence(boolean enabled,String type) {}
    /** The topic of channel (the chat channel when blank) shows players, TPS and version; Discord allows two edits per ten minutes. */
    public record Topic(boolean enabled,String channel,int intervalMinutes) {}
    public static final List<String> ACTIVITIES=List.of("playing","watching","listening","competing");
    public BridgeSettings{blockedCommands=Set.copyOf(blockedCommands);}
    public static BridgeSettings defaults(){return new BridgeSettings(new StaffChat(false,""),new Presence(false,"watching"),new Topic(false,"",10),Set.of());}

    /** The command name Discord would run, without a leading slash or plugin namespace, in lower case. */
    public static String root(String command){
        String root=command.strip();if(root.startsWith("/"))root=root.substring(1);root=root.split(" ",2)[0].toLowerCase(Locale.ROOT);
        int namespace=root.lastIndexOf(':');return namespace>=0?root.substring(namespace+1):root;
    }
    /** True when the console channel must never run this command, whoever sends it. */
    public boolean blocked(String command){return !blockedCommands.isEmpty()&&blockedCommands.contains(root(command));}
    /** The channel whose topic is updated: channel-topic.channel-id, or the chat channel when that is blank. */
    public String topicChannel(String chat){return topic.channel().isEmpty()?chat:topic.channel();}

    public static BridgeSettings read(Map<String,Object> b,String console,String panel,String chat,String tickets){
        boolean staffOn=Settings.bool(b,"staff-chat.enabled",false);String staff=Settings.id(b,"staff-chat.channel-id");
        if(staffOn&&staff.isEmpty())throw Settings.invalid("staff-chat.channel-id");
        if(!staff.isEmpty()&&(staff.equals(console)||staff.equals(panel)||staff.equals(chat)||staff.equals(tickets)))throw Settings.invalid("staff-chat.channel-id");
        String type=Settings.choice(b,"presence.type","watching",Set.copyOf(ACTIVITIES));
        boolean topicOn=Settings.bool(b,"channel-topic.enabled",false);String topic=Settings.id(b,"channel-topic.channel-id");
        if(topicOn&&topic.isEmpty()&&chat.isEmpty())throw Settings.invalid("channel-topic.channel-id");
        Object raw=Settings.get(b,"console.commands.blocked-commands",List.of());
        if(!(raw instanceof List<?> entries)||entries.size()>50)throw Settings.invalid("console.commands.blocked-commands");
        Set<String> blocked=new LinkedHashSet<>();
        for(Object entry:entries){
            if(entry instanceof String blank&&blank.isEmpty())continue;
            if(!(entry instanceof String name)||!name.strip().matches("/?[A-Za-z0-9_:.?-]{1,100}"))throw Settings.invalid("console.commands.blocked-commands");
            String root=root(name);if(root.isEmpty())throw Settings.invalid("console.commands.blocked-commands");blocked.add(root);
        }
        return new BridgeSettings(new StaffChat(staffOn,staff),new Presence(Settings.bool(b,"presence.enabled",false),type),new Topic(topicOn,topic,Settings.number(b,"channel-topic.interval-minutes",10,10,1440)),blocked);
    }
}
