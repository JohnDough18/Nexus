package com.skyblockmod.nexus;

/** Standard pet level requirements. Numeric data: https://hypixelskyblock.minecraft.wiki/w/Skeleton_Pet#Leveling */
final class PetCurve {
    // Common levels 2..100, then the extra 20 entries used by the legendary curve.
    private static final int[] COST={100,110,120,130,145,160,175,190,210,230,250,275,300,330,360,400,440,490,540,600,660,730,800,880,960,1050,1150,1260,1380,1510,1650,1800,1960,2130,2310,2500,2700,2920,3160,3420,3700,4000,4350,4750,5200,5700,6300,7000,7800,8700,9700,10800,12000,13300,14700,16200,17800,19500,21300,23200,25200,27400,29800,32400,35200,38200,41400,44800,48400,52200,56200,60400,64800,69400,74200,79200,84700,90700,97200,104200,111700,119700,128200,137200,146700,156700,167700,179700,192700,206700,221700,237700,254700,272700,291700,311700,333700,357700,383700,
        411700,441700,476700,516700,561700,611700,666700,726700,791700,861700,936700,1016700,1101700,1191700,1286700,1386700,1496700,1616700,1746700,1886700};
    private static final int[] OFFSETS={0,6,11,16,20};
    record Estimate(double total,double cap,double nextCap){}
    static long cumulative(int offset,int level){long n=0;for(int i=0;i<level-1;i++)n+=COST[offset+i];return n;}
    static Estimate infer(String name,int level,int maxLevel,double next,double shownCap,double tolerance){
        if(maxLevel!=100||level<1||level>=100||next<0||shownCap<=0||tolerance<0)return null;
        String key=name.toLowerCase(java.util.Locale.ROOT);
        if(key.contains("wisp")||key.contains("montezuma")||key.contains("rift ferret")||key.contains("bingo")||key.contains("precursor drone"))return null;
        Estimate result=null;
        for(int offset:OFFSETS){int exact=COST[offset+level-1];if(Math.abs(exact-shownCap)>tolerance+1e-6||next>exact+.1)continue;
            if(result!=null)return null; // never choose between multiple possible curves
            result=new Estimate(cumulative(offset,level)+Math.min(next,exact),cumulative(offset,100),exact);
        }
        return result;
    }
    /** Half the displayed increment, e.g. 1.5M -> 50,000. */
    static double tolerance(String raw){String s=raw.replace(",","").toLowerCase(java.util.Locale.ROOT);double unit=1;char last=s.charAt(s.length()-1);if(last=='k'||last=='m'||last=='b'){unit=last=='k'?1000:last=='m'?1000000:1000000000;s=s.substring(0,s.length()-1);}int dot=s.indexOf('.');return unit==1?0:unit*.5/Math.pow(10,dot<0?0:s.length()-dot-1);}
}
