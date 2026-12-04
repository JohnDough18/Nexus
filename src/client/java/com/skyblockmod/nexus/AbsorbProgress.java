package com.skyblockmod.nexus;

import java.util.Locale;
import java.util.regex.Pattern;

/** Separate stacking enchantment counter; never use the capped Mega Frenzy Logs Cut value. */
final class AbsorbProgress {
    static final long[] THRESHOLDS={-1,0,1000,5000,25000,100000,250000,1000000,2500000,10000000,25000000};
    static final long MAX=25_000_000L;
    private static final Pattern LORE=Pattern.compile("(?i)^\\s*(?:Absorb(?:\\s+(?:logs(?:\\s+(?:cut|broken))?|progress|counter))?|Logs\\s+(?:cut|broken)\\s*\\(Absorb\\))\\s*:\\s*([0-9,]+)(?:\\s*/\\s*[0-9,]+)?\\s*$");
    static long minimum(int level){return level>=1&&level<=10?THRESHOLDS[level]:-1;}
    static long next(int level){return level>=1&&level<=10?THRESHOLDS[Math.min(10,level+1)]:-1;}
    static boolean consistent(long count,int level){return minimum(level)>=0&&count>=minimum(level)&&(level==10||count<next(level));}
    static long lore(Iterable<String> lines,int level){for(String line:lines){var m=LORE.matcher(AxeLore.clean(line));if(m.matches())try{long v=Long.parseLong(m.group(1).replace(",",""));if(consistent(v,level))return v;}catch(NumberFormatException ignored){}}return -1;}
    static String compact(long n){if(n>=1_000_000)return String.format(Locale.US,"%.2fM",n/1e6).replaceAll("0+M$","M").replace(".M","M");if(n>=1000)return String.format(Locale.US,"%.1fk",n/1e3).replace(".0k","k");return Long.toString(n);}
    static String display(int level,long count){if(level<1)return "Absorb logs: --";if(count>=0)return "Absorb logs: "+String.format(Locale.US,"%,d",count)+"/25M";if(level==10)return "Absorb logs: 25M+";return "Absorb logs: "+compact(minimum(level))+"+ /25M";}
    // Mode 0 preserves lifetime-to-max; mode 1 measures the current tier interval.
    static String display(int level,long count,int mode){
        if(mode!=1)return display(level,count);
        if(minimum(level)<0)return "Next: --";
        if(level==10)return "Next: MAXED";
        long span=next(level)-minimum(level);
        if(count<0)return "Next: --/"+compact(span);
        long gained=Math.max(0,Math.min(span,count-minimum(level)));
        return "Next: "+String.format(Locale.US,"%,d",gained)+"/"+compact(span);
    }
    static double fraction(int level,long count,int mode){
        if(mode!=1)return fraction(level,count);
        if(minimum(level)<0)return -1;
        if(level==10)return 1;
        if(count<0)return -1;
        return Math.max(0,Math.min(1,(count-minimum(level))/(double)(next(level)-minimum(level))));
    }
    static String tierText(int level,int mode,boolean label){
        if(minimum(level)<0)return label?"Absorb: unavailable":"--";
        return (label?"Absorb: ":"")+AxeLore.roman(level)+"/"+(mode==1?AxeLore.roman(Math.min(10,level+1)):"X");
    }
    static double fraction(int level,long count){return level<1?-1:Math.min(1,(count>=0?count:minimum(level))/(double)MAX);}
}
