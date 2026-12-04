package com.skyblockmod.nexus;

/** Delayed once-per-identity alerts. Mark sent only when a popup is eligible to appear. */
final class NoticeTiming {
    private final AxeLore.Alerts sent=new AxeLore.Alerts();
    private String identity;
    private long logsSince=Long.MIN_VALUE,absorbSince=Long.MIN_VALUE;
    void cancel(){identity=null;logsSince=absorbSince=Long.MIN_VALUE;}
    void clear(){cancel();sent.clear();}
    int update(String id,AxeLore.Reading reading,boolean logs,boolean absorb,long now,long delay){
        if(!id.equals(identity)){cancel();identity=id;}
        boolean l=logs&&reading.logs()>=AxeLore.MAX_LOGS,k=absorb&&reading.absorb()>=AxeLore.MAX_ABSORB;
        logsSince=l?(logsSince==Long.MIN_VALUE?now:logsSince):Long.MIN_VALUE;absorbSince=k?(absorbSince==Long.MIN_VALUE?now:absorbSince):Long.MIN_VALUE;
        return sent.check(id,reading,l&&now-logsSince>=delay,k&&now-absorbSince>=delay);
    }
    static double fade(long remaining,long duration){if(remaining<=0)return 0;return Math.max(0,Math.min(1,Math.min(remaining/300_000_000.0,(duration-remaining)/180_000_000.0)));}
}
