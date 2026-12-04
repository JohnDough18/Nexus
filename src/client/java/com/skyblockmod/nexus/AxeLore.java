package com.skyblockmod.nexus;

import java.util.Locale;
import java.util.regex.Pattern;
import java.util.HashSet;

/** Pure parser for the server-provided Helix Chopper lore. Unknown fields are never treated as zero. */
final class AxeLore {
    static final long MAX_LOGS=800_000L;
    static final int MAX_ABSORB=10;
    private static final String[] ROMAN={"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
    private static final Pattern FORMAT=Pattern.compile("(?i)§[0-9A-FK-ORX]");
    private static final Pattern LOGS=Pattern.compile("(?i)^\\s*Logs\\s+Cut\\s*:\\s*([0-9]+(?:,[0-9]{3})*)\\s*$");
    private static final Pattern ABSORB=Pattern.compile("(?i)(?:^|,\\s*)Absorb\\s+(X|IX|VIII|VII|VI|V|IV|III|II|I)(?=\\s*(?:,|$))");
    record Reading(long logs,int absorb) {}
    static String clean(String s){return FORMAT.matcher(s).replaceAll("").replace('\u00a0',' ').strip();}
    static boolean supported(String name){return clean(name).toLowerCase(Locale.ROOT).contains("helix chopper");}
    static Reading parse(Iterable<String> lines){
        long logs=-1;int absorb=-1;
        for(String raw:lines){String s=clean(raw);var l=LOGS.matcher(s);if(l.matches())try{logs=Long.parseLong(l.group(1).replace(",",""));}catch(NumberFormatException ignored){}
            var k=ABSORB.matcher(s);if(k.find()){String token=k.group(1).toUpperCase(Locale.ROOT);for(int i=1;i<ROMAN.length;i++)if(ROMAN[i].equals(token)){absorb=i;break;}}
        }
        return new Reading(logs,absorb);
    }
    static String roman(int n){return n>=1&&n<=MAX_ABSORB?ROMAN[n]:"?";}
    static String logsText(long n){return n<0?"Logs: unavailable":String.format(Locale.US,"Logs: %,d/800,000",n);}
    static String absorbText(int n){return n<0?"Absorb: unavailable":"Absorb: "+roman(n)+"/X";}
    /** Once per identity and metric in a world session; first observation at cap also counts. */
    static final class Alerts {
        private final HashSet<String> sent=new HashSet<>();
        int check(String identity,Reading r,boolean logs,boolean absorb){int result=0;
            if(logs&&r.logs>=MAX_LOGS&&sent.add(identity+"\u0000logs"))result|=1;
            if(absorb&&r.absorb>=MAX_ABSORB&&sent.add(identity+"\u0000absorb"))result|=2;
            return result;
        }
        void clear(){sent.clear();}
    }
}
