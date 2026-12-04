package com.skyblockmod.nexus;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** Bounded, cached pixel runs for simple flat item icons. No GPU texture binding. */
final class GiftPixels {
    static final int MAX_SIDE=32;
    record Run(int x0,int x1,int y,int argb){}
    record Image(int width,int height,List<Run> runs,int visiblePixels){}
    static Image from(BufferedImage src){
        int sw=src.getWidth(),sh=src.getHeight();
        double scale=Math.min(1,MAX_SIDE/(double)Math.max(sw,sh));
        int w=Math.max(1,(int)Math.round(sw*scale)),h=Math.max(1,(int)Math.round(sh*scale));
        var runs=new ArrayList<Run>();int visible=0;
        for(int y=0;y<h;y++){
            int sy=Math.min(sh-1,(int)((y+.5)*sh/h));
            int last=0,start=0;
            for(int x=0;x<=w;x++){
                int color=x==w?0:src.getRGB(Math.min(sw-1,(int)((x+.5)*sw/w)),sy);
                if((color>>>24)==0)color=0;else visible++;
                if(color!=last){if(last!=0)runs.add(new Run(start,x,y,last));last=color;start=x;}
            }
        }
        return new Image(w,h,List.copyOf(runs),visible);
    }
    static int fade(int argb,double alpha){return ((int)Math.round((argb>>>24)*Math.max(0,Math.min(1,alpha)))<<24)|(argb&0xffffff);}
}
