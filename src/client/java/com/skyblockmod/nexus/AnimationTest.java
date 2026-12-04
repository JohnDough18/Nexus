package com.skyblockmod.nexus;

/** Reusable preview timing, independent of achievement/reward state. All times monotonic. */
final class AnimationTest {
    private long start,duration,delay; private boolean active,started;
    void begin(long now,long delay,long duration){this.start=now;this.delay=Math.max(0,delay);this.duration=Math.max(1,duration);active=true;started=false;}
    void cancel(){active=false;started=false;}
    boolean active(long now){return active&&now-start<delay+duration;}
    boolean tick(long now){if(!active(now)){cancel();return false;}if(started||now-start<delay)return false;started=true;return true;}
    double fade(long now){return active(now)&&now-start>=delay?NoticeTiming.fade(delay+duration-(now-start),duration):0;}
    long remaining(long now){return active(now)?Math.max(0,delay-(now-start)):0;}
}
