package dev.dydiscord.util;

import org.bukkit.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ChatRulesTest {
    /** Paper 26.4 marks both constants for removal; a missing one ends in NoSuchFieldError when it is read. */
    @Test void aRemovedConstantIsFoundByNameAndAnUnknownRuleCountsAsOn(){
        var found=ChatRules.find(()->{throw new NoSuchFieldError("SHOW_DEATH_MESSAGES");},"unknown_rule","showDeathMessages");assertSame(GameRule.SHOW_DEATH_MESSAGES,found);
        World world=mock(World.class);when(world.getGameRuleValue(found)).thenReturn(false);assertFalse(ChatRules.on(world,found));when(world.getGameRuleValue(found)).thenReturn(true);assertTrue(ChatRules.on(world,found));
        var missing=ChatRules.find(()->{throw new NoSuchFieldError("SHOW_DEATH_MESSAGES");},"unknown_rule");assertNull(missing);assertTrue(ChatRules.on(world,missing));
    }
}
