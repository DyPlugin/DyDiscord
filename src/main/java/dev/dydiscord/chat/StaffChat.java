package dev.dydiscord.chat;

import dev.dydiscord.DyDiscord;
import dev.dydiscord.discord.IngressLimit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import java.util.*;

/**
 * 1.5.0 staff chat: /staffchat in game reaches every online player with dydiscord.staffchat and the staff Discord
 * channel; messages written in that channel reach the same players. Nothing is written to the server console, so a
 * public console channel never shows staff chat.
 */
public final class StaffChat implements TabExecutor {
    public static final String PERMISSION="dydiscord.staffchat";
    public static final int MAX_MESSAGE=500;
    private final DyDiscord plugin;private final IngressLimit outgoing,incoming;
    public StaffChat(DyDiscord plugin){this.plugin=plugin;outgoing=new IngressLimit(plugin.clock(),5,2);incoming=new IngressLimit(plugin.clock(),5,2);}

    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){
        if(!plugin.ready()){plugin.message(sender,"busy",Map.of());return true;}
        if(!sender.hasPermission(PERMISSION)){plugin.message(sender,"no-permission",Map.of());return true;}
        if(!plugin.settings().bridge().staffChat().enabled()){plugin.message(sender,"staffchat-disabled",Map.of());return true;}
        String text=ChatText.plain(String.join(" ",args),MAX_MESSAGE);if(text.isEmpty()){plugin.message(sender,"staffchat-usage",Map.of());return true;}
        String name=ChatText.plain(sender.getName(),64);
        if(!outgoing.admit(sender instanceof Player p?p.getUniqueId().toString():"console")){plugin.message(sender,"rate-limit",Map.of());return true;}
        broadcast("staffchat-format",Map.of("player",name,"message",text),sender instanceof Player p?p:null);
        if(!(sender instanceof Player))plugin.message(sender,"staffchat-format",Map.of("player",name,"message",text));
        var bot=plugin.bot();if(bot==null||!bot.usable())return true;
        String body=bot.text("staffchat-to-discord",Map.of("player",name,"message",text));
        plugin.submit(()->{bot.staffChat(plugin.settings().bridge().staffChat().channel(),body);return null;}).exceptionally(e->{plugin.error(e);return null;});
        return true;
    }
    /** A message from the staff Discord channel; called on the Discord event thread. */
    public void receive(String authorId,String author,String content){
        if(!plugin.ready()||!plugin.settings().bridge().staffChat().enabled()||!incoming.admit(authorId))return;
        String name=ChatText.plain(author,64),text=ChatText.plain(content,MAX_MESSAGE);if(text.isEmpty())return;
        plugin.onMain(()->broadcast("staffchat-discord-format",Map.of("name",name,"message",text),null));
    }
    /** Every online staff member, the sender included; command or main thread. */
    private void broadcast(String key,Map<String,String> values,Player sender){
        boolean reached=false;
        for(Player player:plugin.getServer().getOnlinePlayers())if(player.hasPermission(PERMISSION)){plugin.message(player,key,values);if(player.equals(sender))reached=true;}
        if(sender!=null&&!reached)plugin.message(sender,key,values);
    }
    @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){return List.of();}
}
