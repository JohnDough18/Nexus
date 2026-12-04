package com.skyblockmod.nexus;

/** Decisecond preferences; time-based animation, independent of frame rate. */
final class GiftTiming {
    record Frame(double alpha,double open,double reveal,int index,boolean ended){}
    static double clamp(double x){return Math.max(0,Math.min(1,x));}
    static double ease(double x){x=clamp(x);return x*x*(3-2*x);}
    static long duration(int count,int in,int opening,int hold,int out){return (long)(in+opening+Math.max(1,count)*hold+out)*100_000_000L;}
    static Frame frame(long elapsed,int count,int in,int opening,int hold,int out){
        count=Math.max(1,count);double t=Math.max(0,elapsed)/1e8,end=in+opening+count*hold+out;
        if(t>=end)return new Frame(0,1,1,count-1,true);
        double alpha=ease(t/in)*ease((end-t)/out),open=ease((t-in)/opening),r=ease((t-in-opening*.45)/(opening*.55));
        double shown=Math.max(0,t-in-opening);int i=Math.min(count-1,(int)(shown/hold));
        if(i>0)r*=ease((shown-i*hold)/Math.min(2,hold*.4));
        return new Frame(alpha,open,r,i,false);
    }
}
