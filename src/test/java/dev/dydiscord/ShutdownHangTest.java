package dev.dydiscord;

import dev.dydiscord.config.*;
import dev.dydiscord.console.ConsoleBridge;
import dev.dydiscord.console.LogBuffer;
import dev.dydiscord.discord.Bot;
import dev.dydiscord.linking.Linking;
import dev.dydiscord.storage.Store;
import net.dv8tion.jda.api.*;
import org.bukkit.Server;
import org.bukkit.scheduler.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.logging.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Server shutdown while a worker is stuck. Each case blocked onDisable without a limit, or until a timeout, in 1.5.0. */
class ShutdownHangTest {
    @TempDir Path folder;
    private final CountDownLatch release=new CountDownLatch(1);
    private final List<String> log=Collections.synchronizedList(new ArrayList<>());
    private Configuration config;private DyDiscord plugin;private Store store;private ThreadPoolExecutor io;

    static void set(Object target,Class<?> type,String name,Object value)throws Exception{var field=type.getDeclaredField(name);field.setAccessible(true);field.set(target,value);}
    static Object get(Object target,Class<?> type,String name)throws Exception{var field=type.getDeclaredField(name);field.setAccessible(true);return field.get(target);}

    @BeforeEach void plugin()throws Exception{
        config=TestSupport.config(folder);config.change("bot.yml","token","synthetic-test-token");config.change("bot.yml","guild-id","123456789012345678");config.change("bot.yml","enabled",true);
        plugin=mock(DyDiscord.class,CALLS_REAL_METHODS);Logger logger=Logger.getAnonymousLogger();logger.setUseParentHandlers(false);
        logger.addHandler(new Handler(){public void publish(LogRecord entry){log.add(entry.getMessage());}public void flush(){}public void close(){}});doReturn(logger).when(plugin).getLogger();
        Server server=mock(Server.class);BukkitScheduler scheduler=mock(BukkitScheduler.class);when(server.getScheduler()).thenReturn(scheduler);doReturn(server).when(plugin).getServer();
        // The server thread is busy with onDisable, so scheduled work never runs.
        when(scheduler.runTask(any(),any(Runnable.class))).thenReturn(mock(BukkitTask.class));
        io=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(256),dev.dydiscord.util.PluginThreads.factory("DyDiscord-io"));store=new Store(folder.resolve("data/dydiscord.db"));
        set(plugin,DyDiscord.class,"configuration",config);set(plugin,DyDiscord.class,"clock",new TestSupport.Time());set(plugin,DyDiscord.class,"io",io);set(plugin,DyDiscord.class,"store",store);set(plugin,DyDiscord.class,"ready",true);
        // A mock skips field initializers.
        set(plugin,DyDiscord.class,"mainWaits",ConcurrentHashMap.newKeySet());
    }
    @AfterEach void finish()throws Exception{release.countDown();io.shutdownNow();io.awaitTermination(5,TimeUnit.SECONDS);store.close();}

    /** Runs onDisable on a thread that stands for the server thread; -1 when it is still blocked after the limit. */
    private long disable(long limitMillis)throws Exception{
        Thread server=new Thread(plugin::onDisable,"test-server-thread");server.setDaemon(true);long start=System.nanoTime();server.start();server.join(limitMillis);
        return server.isAlive()?-1:TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);
    }
    private void hold(String thread,Object monitor,CountDownLatch held){Thread holder=new Thread(()->{synchronized(monitor){held.countDown();try{release.await();}catch(InterruptedException stopped){/* test end */}}},thread);holder.setDaemon(true);holder.start();}

    @Test void aLoginThatDiscordDoesNotAnswerCannotHoldTheServerThread()throws Exception{
        ConsoleBridge console=mock(ConsoleBridge.class);when(console.buffer()).thenReturn(new LogBuffer());set(plugin,DyDiscord.class,"console",console);
        Bot bot=new Bot(plugin);set(plugin,DyDiscord.class,"bot",bot);
        JDA late=mock(JDA.class);when(late.getRegisteredListeners()).thenReturn(List.of());CountDownLatch waiting=new CountDownLatch(1);
        JDABuilder builder=mock(JDABuilder.class,RETURNS_SELF);doAnswer(call->{waiting.countDown();boolean interrupted=false;while(true)try{release.await();break;}catch(InterruptedException ignored){interrupted=true;}if(interrupted)Thread.currentThread().interrupt();return late;}).when(builder).build();
        io.execute(()->{try(var builders=mockStatic(JDABuilder.class)){builders.when(()->JDABuilder.createLight(anyString(),anyCollection())).thenReturn(builder);bot.start();}});
        assertTrue(waiting.await(20,TimeUnit.SECONDS));assertEquals(Bot.State.STARTING,bot.state());
        long took=disable(15_000);
        assertNotEquals(-1,took,"onDisable is blocked by the login");assertTrue(took<5_000,"took "+took+" ms");assertTrue(log.contains("DyDiscord disabled!"),log.toString());assertEquals(Bot.State.DISABLED,bot.state());
        release.countDown();verify(late,timeout(5_000)).shutdownNow();assertNull(get(bot,Bot.class,"jda"),"a client that arrives after shutdown is closed again");
    }
    @Test void aWorkerInsideTheDatabaseCannotHoldTheServerThreadAndSavedDataStays()throws Exception{
        UUID player=UUID.randomUUID();store.link(player,"223456789012345678","Alex","alex",java.time.Instant.parse("2026-12-01T00:00:00Z"),()->true);
        CountDownLatch held=new CountDownLatch(1);hold("DyDiscord-stuck-worker",store,held);assertTrue(held.await(5,TimeUnit.SECONDS));
        long took=disable(20_000);
        assertNotEquals(-1,took,"onDisable is blocked by the store lock");assertTrue(took<11_000,"took "+took+" ms");assertTrue(log.contains("DyDiscord disabled!"),log.toString());
        Store reopened=new Store(folder.resolve("data/dydiscord.db"));try{assertEquals("Alex",reopened.byUuid(player).orElseThrow().name());}finally{reopened.close();}
    }
    @Test void aConfirmationWaitingForTheServerThreadIsReleasedWhenTheServerStops()throws Exception{
        Linking linking=new Linking(store,new TestSupport.Time(),new SecureRandom());set(plugin,DyDiscord.class,"linking",linking);
        Bot bot=new Bot(plugin);set(plugin,DyDiscord.class,"bot",bot);
        Store.Link link=store.link(UUID.randomUUID(),"223456789012345678","Alex","alex",java.time.Instant.parse("2026-10-01T00:00:00Z"),()->true);
        String token=linking.confirm("mc:x",link,"dydiscord.unlink","",60);CountDownLatch inside=new CountDownLatch(1);AtomicReference<Object> outcome=new AtomicReference<>();
        // The worker holds the Linking lock and waits for the server thread; the server thread wants the same lock.
        io.execute(()->{try{linking.remove(token,"mc:x",permission->{inside.countDown();try{return plugin.mainValue(()->true);}catch(Exception refused){return false;}},audit->{});outcome.set("removed");}catch(Exception refused){outcome.set(refused);}});
        assertTrue(inside.await(5,TimeUnit.SECONDS));Thread.sleep(100);
        long took=disable(20_000);
        assertNotEquals(-1,took);assertTrue(took<2_000,"the server thread waited "+took+" ms for a worker that was waiting for it");assertInstanceOf(Linking.Rejected.class,outcome.get());
        Store reopened=new Store(folder.resolve("data/dydiscord.db"));try{assertTrue(reopened.byUuid(link.uuid()).isPresent(),"a refused confirmation removes nothing");}finally{reopened.close();}
    }
}
