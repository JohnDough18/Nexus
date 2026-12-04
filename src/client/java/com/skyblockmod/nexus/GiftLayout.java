package com.skyblockmod.nexus;
final class GiftLayout {
    static final int W=132,H=94;
    record Bounds(double x,double y,double w,double h,double scale){}
    static double base(int sw,int sh,int w,int h){return Math.max(.01,Math.min(1,Math.min((sw-8)/(w*1.5),(sh-8)/(h*1.5))));}
    static Bounds bounds(int sw,int sh,int w,int h,int scale,int px,int py){double s=base(sw,sh,w,h)*scale/100.0;return new Bounds(4+Math.max(0,sw-8-w*s)*px/100.0,4+Math.max(0,sh-8-h*s)*py/100.0,w*s,h*s,s);}
    static int percent(double pos,double free){return (int)Math.round(Math.max(0,Math.min(100,(pos-4)/Math.max(1,free)*100)));}
}
