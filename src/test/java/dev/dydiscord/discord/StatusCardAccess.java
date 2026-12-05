package dev.dydiscord.discord;

/** Test access to package-private status card helpers. */
public final class StatusCardAccess {
    private StatusCardAccess(){}
    public static String signature(String channel,String lang,StatusCard.Snapshot snapshot,boolean online){return StatusCard.signature(channel,lang,snapshot,online);}
}
