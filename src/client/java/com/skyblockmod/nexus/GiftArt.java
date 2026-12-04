package com.skyblockmod.nexus;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

/** Lightweight pixel-art present: colored fills, one optional real item model, no new shader. */
final class GiftArt {
    private static void fill(GuiGraphicsExtractor g,int x,int y,int r,int b,int rgb,double a){if(r>x&&b>y&&a>0)g.fill(x,y,r,b,HudArt.alpha(rgb,a));}
    private static void centered(GuiGraphicsExtractor g,String s,int center,int y,int limit,int color,double a){var font=Minecraft.getInstance().font;if(s.isEmpty()||a<=.02||limit<=0)return;int width=font.width(s);if(width<=0)return;
        float scale=Math.min(1,limit/(float)width);if(scale>=.999f){g.text(font,s,center-width/2,y,HudArt.alpha(color,a),true);return;}
        var pose=g.pose();pose.pushMatrix();try{pose.translate(center-width*scale/2,y);pose.scale(scale,scale);g.text(font,s,0,0,HudArt.alpha(color,a),true);}finally{pose.popMatrix();}}
    private static void diamond(GuiGraphicsExtractor g,int x,int y,int radius,int rgb,double a){for(int i=-radius;i<=radius;i++){int w=radius-Math.abs(i);fill(g,x-w,y+i,x+w+1,y+i+1,rgb,a);}}
    private static int rgb(int r,int g,int b){return (r<<16)|(g<<8)|b;}
    private static double opacity(ModuleConfig.Preferences p,boolean mango,GiftTiming.Frame f){return f.alpha()*(mango?p.mangoOpacity:p.giftOpacity)/100.0*Nexus.theme().hudGlobalOpacity/100.0;}
    static void draw(GuiGraphicsExtractor g,ModuleConfig.Preferences p,boolean mango,RewardParser.Reward reward,ItemStack icon,GiftTiming.Frame f,int count){draw(g,p,mango,reward,icon,f,count,0);}
    static void draw(GuiGraphicsExtractor g,ModuleConfig.Preferences p,boolean mango,RewardParser.Reward reward,ItemStack icon,GiftTiming.Frame f,int count,double seconds){
        int w=mango?230:GiftLayout.W,h=mango?156:GiftLayout.H;double a=opacity(p,mango,f);if(a<.02||g.guiWidth()<10||g.guiHeight()<10)return;
        var bounds=GiftLayout.bounds(g.guiWidth(),g.guiHeight(),w,h,mango?p.mangoScale:p.giftScale,mango?p.mangoX:p.giftX,mango?p.mangoY:p.giftY);
        double scale=bounds.scale(),x=bounds.x(),y=bounds.y();
        double impact=Math.max(0,seconds-(p.mangoFade+3.6)/10.0);
        if(mango&&p.mangoShake&&seconds>= (p.mangoFade+3.6)/10.0){double force=7*Math.exp(-impact*5)*a;x+=Math.sin(impact*67)*force*scale;y+=Math.cos(impact*51)*force*.6*scale;}
        var pose=g.pose();pose.pushMatrix();try{pose.translate((float)x,(float)y);pose.scale((float)scale,(float)scale);
            int cx=w/2, gold=mango?0xffc45e:rgb(p.giftRibbonR,p.giftRibbonG,p.giftRibbonB),green=rgb(p.giftRed,p.giftGreen,p.giftBlue);
            double reveal=f.reveal(),open=f.open();
            if(mango){
                if(p.mangoParticles&&reveal>0)confetti(g,cx,65,impact,a);
                if(p.mangoFlash&&reveal>0&&impact<.28)fill(g,10,9,w-10,h-9,0xffcd76,a*.18*(1-impact/.28));
                int radius=26+(int)(open*23);for(int i=0;i<24;i++){double angle=i*Math.PI/12;int dx=(int)(Math.cos(angle)*radius),dy=(int)(Math.sin(angle)*radius);diamond(g,cx+dx,65+dy,i%3==0?2:1,gold,a*(.25+.75*reveal)*.7);}
                centered(g,"RARE DISCOVERY",cx,9,w-8,gold,a*reveal);
                fill(g,12,112,w-12,113,gold,a*reveal*.7);
            }else{
                int top=49,bottom=70,half=19;
                // Opening is a lifted lid with a visible dark interior; item rises from the box.
                fill(g,cx-half,top,cx+half,bottom,green,a);fill(g,cx-half,top,cx+half,top+6,0x17201b,a);
                fill(g,cx-half,top,cx-half+1,bottom,gold,a);fill(g,cx+half-1,top,cx+half,bottom,gold,a);fill(g,cx-half,bottom-1,cx+half,bottom,gold,a);
                fill(g,cx-3,top+6,cx+3,bottom,gold,a);fill(g,cx-half,top+8,cx+half,top+9,gold,a*.5);
                int lidY=top-4-(int)(open*23),lidX=cx+(int)(open*25);double la=a*(1-open*.8);
                fill(g,lidX-half-2,lidY,lidX+half+2,lidY+7,gold,la);fill(g,lidX-half-1,lidY+1,lidX+half+1,lidY+6,green,la);fill(g,lidX-3,lidY,lidX+3,lidY+7,gold,la);
                diamond(g,lidX-5,lidY-4,4,gold,la);diamond(g,lidX+5,lidY-4,4,gold,la);diamond(g,lidX,lidY-2,2,gold,la);
            }
            if(reveal>0){int iy=(mango?52:22)+(int)((1-reveal)*20);double ia=a*reveal;
                if(mango?p.mangoParticles:p.giftParticles){for(int i=0;i<8;i++){double angle=i*Math.PI/4;int rad=12+(int)(open*13);diamond(g,cx+(int)(Math.cos(angle)*rad),iy+10+(int)(Math.sin(angle)*rad),i%2==0?2:1,gold,ia*.65);}}
                // Vanilla item extraction has no alpha parameter; shrink with the fade to avoid a fully opaque lingering icon.
                // Always leave a visible emblem behind submitted models: submission does not prove the atlas actually drew an item.
                diamond(g,cx,iy+8,7,gold,ia*.85);diamond(g,cx,iy+8,4,0xffe7ae,ia*.9);
                boolean shown=false;
                if(icon!=null&&!icon.isEmpty()&&icon.get(net.minecraft.core.component.DataComponents.ITEM_MODEL)!=null&&ia>.08){
                    double is=(mango?3.2+.7*Math.exp(-impact*6):1.25)*Math.min(1,ia/.65);
                    // Draw the actual PNG directly for simple pack models; this bypasses deferred item-atlas extraction.
                    shown=GiftTextures.draw(g,GiftTextures.resolve(icon),cx,iy+8,Math.max(1,(int)Math.round(16*is)),ia);
                    if(!shown){pose.pushMatrix();try{pose.translate((float)(cx-8*is),(float)(iy+8-8*is));pose.scale((float)is,(float)is);shown=DrawGuard.draw("gift item model",()->{g.nextStratum();g.item(icon,0,0);});}finally{pose.popMatrix();}}
                }
                if(!shown&&reward.kind()!=RewardParser.Kind.ITEM){centered(g,reward.kind()==RewardParser.Kind.EXPERIENCE?"XP":"W",cx,iy+4,20,0x36271b,ia);}
                centered(g,reward.name(),cx,mango?120:74,w-6,gold,ia);centered(g,"x"+String.format(java.util.Locale.US,"%,d",reward.quantity())+(count>1?"  ("+(f.index()+1)+"/"+count+")":""),cx,mango?135:85,w-6,0xe6e6d8,ia);
            }
        }finally{pose.popMatrix();}
    }
    private static void confetti(GuiGraphicsExtractor g,int cx,int cy,double time,double a){
        int[] colors={0xffc45e,0xff7e35,0xffe6a6,0xb6e38d,0x9fb9ff,0xe5a4ed};
        for(int burst=0;burst<3;burst++){double t=time-burst*.32;if(t<0||t>2.1)continue;double fade=a*Math.min(1,(2.1-t)/.45);
            for(int i=0;i<24;i++){double angle=i*2.399963+burst*.61,speed=30+(i*19%61),vx=Math.cos(angle)*speed,vy=-30-Math.abs(Math.sin(angle))*speed;
                int x=cx+(int)(vx*t),y=cy+(int)(vy*t+48*t*t);int size=2+i%3;if(x<2||x>228||y<2||y>154)continue;
                fill(g,x,y,x+size,y+1+i%3,colors[(i+burst)%colors.length],fade);
            }
        }
    }
    static void fallback(GuiGraphicsExtractor g,ModuleConfig.Preferences p,boolean mango,RewardParser.Reward r,GiftTiming.Frame f){double a=opacity(p,mango,f);int w=g.guiWidth(),h=g.guiHeight();if(w<12||h<24)return;var b=GiftLayout.bounds(w,h,mango?230:GiftLayout.W,mango?156:GiftLayout.H,mango?p.mangoScale:p.giftScale,mango?p.mangoX:p.giftX,mango?p.mangoY:p.giftY);int center=(int)Math.round(b.x()+b.w()/2),y=(int)Math.round(b.y()+b.h()/2);centered(g,r.name()+" x"+r.quantity(),center,y,Math.min(140,w-4),0xffd27b,a);}
}
