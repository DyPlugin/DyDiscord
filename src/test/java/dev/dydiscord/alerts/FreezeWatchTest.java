package dev.dydiscord.alerts;

import dev.dydiscord.DyDiscord;
import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class FreezeWatchTest {
    private final FreezeWatch watch=new FreezeWatch(mock(DyDiscord.class));
    private static long at(long seconds){return TimeUnit.SECONDS.toNanos(seconds)-1_000_000_000_000L;}

    @Test void aFreezeIsReportedOnceAndSoIsItsEnd(){
        assertNull(watch.check(at(100),15,30),"no tick yet: the server is still starting");
        watch.beat(at(100),3);assertNull(watch.check(at(114),15,30));
        var alert=watch.check(at(115),15,30);assertEquals("alert-freeze",alert.key());assertEquals(Map.of("seconds","15"),alert.values());assertNull(watch.check(at(116),15,30));
        watch.beat(at(140),3);var end=watch.check(at(141),15,30);assertEquals("alert-recovered",end.key());assertEquals(Map.of("seconds","40"),end.values());assertNull(watch.check(at(142),15,30));
    }
    @Test void theCooldownKeepsAStutteringServerQuiet(){
        watch.beat(at(0),1);assertNotNull(watch.check(at(20),15,30));watch.beat(at(21),1);assertEquals("alert-recovered",watch.check(at(22),15,30).key());
        assertNull(watch.check(at(60),15,30));watch.beat(at(61),1);assertNull(watch.check(at(62),15,30),"an unreported freeze has no end notice");
        assertEquals("alert-freeze",watch.check(at(20+1800),15,30).key());
    }
    @Test void anEmptyOrPausedServerAndADisabledWatchStaySilent(){
        watch.beat(at(0),0);assertNull(watch.check(at(500),15,30),"Minecraft pauses an empty server");
        watch.beat(at(500),1);assertNull(watch.check(at(900),0,30));
    }
}
