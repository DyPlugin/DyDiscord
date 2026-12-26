package dev.dydiscord.util;

import org.bukkit.GameRule;
import org.bukkit.World;
import java.util.function.Supplier;

/**
 * The two game rules that decide whether vanilla announces a death or an advancement. The API marks its GameRule constants
 * for removal since 1.21.11 and renamed the rules, so a missing constant falls back to the names. A server that knows
 * neither name counts as "on", because the event itself already carries the message.
 */
public final class ChatRules {
    private ChatRules(){}
    private static final GameRule<Boolean> DEATHS=find(()->GameRule.SHOW_DEATH_MESSAGES,"showDeathMessages","show_death_messages"),
        ADVANCEMENTS=find(()->GameRule.ANNOUNCE_ADVANCEMENTS,"announceAdvancements","show_advancement_messages");
    public static boolean deaths(World world){return on(world,DEATHS);}
    public static boolean advancements(World world){return on(world,ADVANCEMENTS);}
    static boolean on(World world,GameRule<Boolean> rule){return rule==null||!Boolean.FALSE.equals(world.getGameRuleValue(rule));}
    @SuppressWarnings("unchecked") static GameRule<Boolean> find(Supplier<GameRule<Boolean>> constant,String... names){
        try{return constant.get();}catch(LinkageError removed){for(String name:names)try{GameRule<?> rule=GameRule.getByName(name);if(rule!=null)return (GameRule<Boolean>)rule;}catch(LinkageError|RuntimeException unknown){/* next name */}return null;}
    }
}
