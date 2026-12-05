package dev.dydiscord.console;
import java.util.*;
import java.util.regex.*;

/** Appender enqueue never performs disk or network I/O. UTF-16 pairs remain intact. */
public final class LogBuffer {
    // Compiled once: sanitize runs for every relayed console line, often on the main thread. Same passes, same order as before.
    private static final Pattern ANSI=Pattern.compile("\u001b\\[[0-9;]*[a-zA-Z]"),COLOR=Pattern.compile("[§&][0-9a-fk-orA-FK-OR]"),
        TOKEN_COMMAND=Pattern.compile("(?i)(\\b(?:dyda|(?:dydiscord|discord)\\s+(?:admin|yonetim|yönetim))\\s+bot\\s+token\\s+)[^\\s]+"),
        AUTHORIZATION=Pattern.compile("(?i)(authorization\\s*[:=]\\s*)([^\\r\\n]+)"),
        BOT_TOKEN=Pattern.compile("\\b[A-Za-z0-9_-]{20,}\\.[A-Za-z0-9_-]{6,}\\.[A-Za-z0-9_-]{20,}\\b"),
        WEBHOOK=Pattern.compile("(?i)(https://[^\\s]+/(?:webhooks|interactions)/[0-9]+/)[^\\s]+"),
        TOKEN_VALUE=Pattern.compile("(?i)(token\\s*[:=]\\s*)[^\\s]+"),
        CODE=Pattern.compile("\\b[A-HJ-NP-Z2-9]{6,16}\\b"),
        CONTROL=Pattern.compile("[\\p{Cntrl}&&[^\\n\\t]]");
    private final Deque<String> lines=new ArrayDeque<>();private int bytes;private long dropped;private volatile String token="";
    public void token(String token){this.token=token;}
    public String sanitize(String text){
        String t=COLOR.matcher(ANSI.matcher(text).replaceAll("")).replaceAll("");
        if(!token.isEmpty())t=t.replace(token,"[REDACTED]");
        t=TOKEN_COMMAND.matcher(t).replaceAll("$1[REDACTED]");
        t=AUTHORIZATION.matcher(t).replaceAll("$1[REDACTED]");
        t=BOT_TOKEN.matcher(t).replaceAll("[REDACTED]");
        t=WEBHOOK.matcher(t).replaceAll("$1[REDACTED]");
        t=TOKEN_VALUE.matcher(t).replaceAll("$1[REDACTED]");
        t=CODE.matcher(t).replaceAll("[REDACTED]");
        return CONTROL.matcher(t.replace("`","ˋ").replace("@","@​")).replaceAll("");
    }
    public synchronized void offer(String text){
        String safe=sanitize(text);if(safe.length()>16384)safe=safe.substring(0,Character.isHighSurrogate(safe.charAt(16383))?16383:16384);
        for(String line:safe.split("\n",-1))for(String part:split(line,1500)){
            int size=utf8(part);
            while(!lines.isEmpty()&&(lines.size()>=2000||bytes+size>1024*1024)){String removed=lines.removeFirst();bytes-=utf8(removed);dropped++;}
            lines.addLast(part);bytes+=size;
        }
    }
    /** UTF-8 length without encoding the string. */
    static int utf8(String text){int size=0;for(int i=0;i<text.length();i++){char c=text.charAt(i);if(c<0x80)size++;else if(c<0x800)size+=2;else if(Character.isHighSurrogate(c)&&i+1<text.length()&&Character.isLowSurrogate(text.charAt(i+1))){size+=4;i++;}else size+=3;}return size;}
    public synchronized String drain(){StringBuilder out=new StringBuilder();if(dropped>0){out.append("[DyDiscord: ").append(dropped).append(" lines dropped]\n");dropped=0;}
        while(!lines.isEmpty()&&out.length()+lines.peekFirst().length()+1<=1900){String line=lines.removeFirst();bytes-=utf8(line);out.append(line).append('\n');}return out.isEmpty()?"":"```text\n"+out+"```";
    }
    public synchronized int size(){return lines.size();}
    public synchronized void clear(){lines.clear();bytes=0;dropped=0;}
    public static List<String> split(String line,int limit){List<String> parts=new ArrayList<>();if(line.isEmpty())return List.of("");for(int i=0;i<line.length();){int end=Math.min(i+limit,line.length());if(end<line.length()&&Character.isHighSurrogate(line.charAt(end-1)))end--;parts.add(line.substring(i,end));i=end;}return parts;}
}
