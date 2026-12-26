package dev.dydiscord.util;

import java.lang.management.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

/**
 * 1.6.0: runs the parts of onDisable that can wait (Discord, SQLite, busy workers) on helper threads under one total
 * time limit. The server thread waits for a step only until that step's limit or the total limit, whichever comes first.
 * A step that is still running then is interrupted, named in the log and left behind on its daemon thread.
 */
public final class Shutdown {
    public interface Step {void run()throws Exception;}
    /** The whole of onDisable ends within this time; the watchdogs of Spigot and Paper act after 60 seconds. */
    public static final long TOTAL_MILLIS=10_000;
    /** Kept free for closing the data files, however long Discord takes. */
    public static final long STORAGE_MILLIS=3_000;
    private final Logger logger;private final long end;private final List<String> late=new ArrayList<>();
    public Shutdown(Logger logger,long totalMillis){this.logger=logger;end=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(totalMillis);}
    public long remaining(){return Math.max(0,TimeUnit.NANOSECONDS.toMillis(end-System.nanoTime()));}
    /** Names of the steps that did not finish in time. */
    public List<String> late(){return List.copyOf(late);}
    public boolean run(String name,long limitMillis,long keepMillis,Step step){return all(Map.of(name,step),limitMillis,keepMillis);}
    /** Runs the steps side by side, so their waits do not add up; true when all of them finished in time. */
    public boolean all(Map<String,Step> steps,long limitMillis,long keepMillis){
        long limit=Math.max(1,Math.min(limitMillis,remaining()-keepMillis)),deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(limit);
        Map<String,Thread> running=new LinkedHashMap<>();
        steps.forEach((name,step)->{Thread thread=PluginThreads.factory("DyDiscord-shutdown-"+name.replace(' ','-')).newThread(()->{
            try{step.run();}catch(InterruptedException stopped){Thread.currentThread().interrupt();}catch(Throwable failure){logger.warning("Shutdown step \""+name+"\" failed: "+failure.getClass().getSimpleName()+".");}
        });running.put(name,thread);thread.start();});
        boolean complete=true,interrupted=false;
        for(var entry:running.entrySet()){
            // Thread.join(0) waits forever, so an exhausted limit still passes one millisecond.
            do try{entry.getValue().join(Math.max(1,TimeUnit.NANOSECONDS.toMillis(deadline-System.nanoTime())));}catch(InterruptedException early){interrupted=true;}
            while(entry.getValue().isAlive()&&System.nanoTime()<deadline);
            if(!entry.getValue().isAlive())continue;
            complete=false;late.add(entry.getKey());logger.warning("Shutdown step \""+entry.getKey()+"\" did not finish within "+limit+" ms and was left behind"+waiting(entry.getValue())+". The server continues to stop.");entry.getValue().interrupt();
        }
        if(interrupted)Thread.currentThread().interrupt();return complete;
    }
    /** Where the step waits and which thread holds the lock it needs; class and method names only. */
    private static String waiting(Thread thread){
        try{
            ThreadMXBean threads=ManagementFactory.getThreadMXBean();ThreadInfo info=threads.getThreadInfo(thread.getId(),64);if(info==null)return "";
            String text=frame(info);long owner=info.getLockOwnerId();if(owner<0)return text;
            ThreadInfo holder=threads.getThreadInfo(owner,64);return text+", held by "+info.getLockOwnerName()+(holder==null?"":frame(holder));
        }catch(RuntimeException|LinkageError unavailable){return "";}
    }
    private static String frame(ThreadInfo info){
        for(StackTraceElement element:info.getStackTrace())if(element.getClassName().startsWith("dev.dydiscord.")&&!element.getClassName().equals(Shutdown.class.getName()))return " at "+element.getClassName()+"."+element.getMethodName()+":"+element.getLineNumber();
        return "";
    }
}
