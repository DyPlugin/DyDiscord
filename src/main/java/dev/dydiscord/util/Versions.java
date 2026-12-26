package dev.dydiscord.util;

/** The Minecraft version inside a Bukkit version: 1.20.4-R0.1-SNAPSHOT on Spigot, 26.4.1.build.79-alpha on Paper since 26.1. */
public final class Versions {
    private Versions(){}
    public static String minecraft(String bukkitVersion){return bukkitVersion==null?"":bukkitVersion.replaceFirst("[.-](?:R\\d|build).*","");}
}
