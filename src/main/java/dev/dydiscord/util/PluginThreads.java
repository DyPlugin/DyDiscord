package dev.dydiscord.util;

import java.util.concurrent.ThreadFactory;

/** Bukkit's server context loader cannot discover relocated dependency services. */
public final class PluginThreads {
    private PluginThreads() {}
    public static ThreadFactory factory(String name){return action->{Thread thread=new Thread(action,name);thread.setDaemon(true);thread.setContextClassLoader(PluginThreads.class.getClassLoader());return thread;};}
    /** Gives an interrupted worker up to two seconds to store its last result before its data file is closed. */
    public static void finish(java.util.concurrent.ExecutorService worker){
        try{worker.awaitTermination(2,java.util.concurrent.TimeUnit.SECONDS);}catch(InterruptedException stopped){Thread.currentThread().interrupt();}
    }
}
