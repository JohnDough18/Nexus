package com.skyblockmod.nexus;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;

/** One renderer for editor previews and live overlays. All opacity is local to each layer. */
final class HudArt {
    static final int W=160,H=84,NW=204,NH=56;
    private HudArt(){}
    static int alpha(int rgb,double fraction){return ((int)Math.round(255*Math.max(0,Math.min(1,fraction)))<<24)|(rgb&0xffffff);}
    static boolean ornate(ModuleConfig.Preferences p,Nexus.Theme t){return p.hudStyle==2||(p.hudStyle==0&&t.hudOrnate);}
    private static void fill(GuiGraphicsExtractor g,int x,int y,int r,int b,int c){if(r>x&&b>y&&(c>>>24)>0)g.fill(x,y,r,b,c);}
    private static void diamond(GuiGraphicsExtractor g,int x,int y,int c){for(int i=-2;i<=2;i++)fill(g,x-(2-Math.abs(i)),y+i,x+(3-Math.abs(i)),y+i+1,c);}
    private static void frame(GuiGraphicsExtractor g,int w,int h,boolean panel,boolean border,boolean ornate,int bg,int rim){
        if(panel){fill(g,2,0,w-2,h,bg);fill(g,0,2,2,h-2,bg);fill(g,w-2,2,w,h-2,bg);}
        if(!border)return;
        fill(g,3,0,w-3,1,rim);fill(g,3,h-1,w-3,h,rim);fill(g,0,3,1,h-3,rim);fill(g,w-1,3,w,h-3,rim);
        if(ornate){int fine=alpha(rim,(rim>>>24)/255.0*.42);fill(g,9,2,w-9,3,fine);fill(g,9,h-3,w-9,h-2,fine);for(int x:new int[]{2,w-8})for(int y:new int[]{2,h-8}){fill(g,x,y,x+6,y+1,rim);fill(g,x,y,x+1,y+6,rim);diamond(g,x+2,y+2,rim);}diamond(g,w/2,2,rim);diamond(g,w/2,h-3,rim);}
    }
    private static void text(GuiGraphicsExtractor g,Font font,String value,int l,int r,int y,int color,boolean shadow,int scale,int align){
        if((color>>>24)<5||r<=l)return;float s=scale/100f;int limit=(int)((r-l)/s);while(!value.isEmpty()&&font.width(value)>limit)value=value.substring(0,value.length()-1);if(value.isEmpty())return;
        float tw=font.width(value)*s;float x=align==1?l+(r-l-tw)/2:align==2?r-tw:l;var pose=g.pose();pose.pushMatrix();try{pose.translate(x,y);pose.scale(s,s);g.text(font,value,0,0,color,shadow);}finally{pose.popMatrix();}
    }
    static void overlay(GuiGraphicsExtractor g,Font f,ModuleConfig.Module m,ModuleConfig.Preferences p,Nexus.Theme t,AxeLore.Reading reading,double x,double y,double base){
        if(!p.hudEnabled)return;var pose=g.pose();pose.pushMatrix();try{pose.translate((float)x,(float)y);pose.scale((float)(base*p.hudScale/100),(float)(base*p.heightScale()/100));
            double opacity=p.hudOpacity/100.0*t.hudGlobalOpacity/100;int accent=alpha(Nexus.color(t.hudAccentColor),opacity),ink=alpha(Nexus.color(t.iconColor),opacity),max=alpha(Nexus.color(t.enabledModuleColor),opacity);
            frame(g,W,H,p.hudPanel,p.hudBorder,ornate(p,t),alpha(Nexus.color(t.hudPanelColor),opacity*p.hudPanelOpacity/100),alpha(Nexus.color(t.hudAccentColor),opacity*p.hudBorderOpacity/100));
            int pad=p.hudPadding,l=pad,r=W-pad,y0=pad;int step=(int)Math.ceil(9*p.hudTextScale/100.0)+p.hudSpacing;
            if(p.hudIcon){NexusScreen.hudMedallion(g,l,y0,p.hudIconSize,m.icon,t,Nexus.color(t.hudAccentColor),opacity);l+=p.hudIconSize+3;}
            if(p.hudTitle)text(g,f,m.label,l,r,y0,accent,p.hudShadow,p.hudTextScale,p.hudAlignment);
            if(p.hudTitle||p.hudIcon)y0+=Math.max(p.hudIcon?p.hudIconSize:0,step)+1;
            if(m==ModuleConfig.Module.AXE){
                long logs=reading==null?-1:reading.logs();int absorb=reading==null?-1:reading.absorb();
                if(p.trackAxeLogs&&p.hudShowLogs){String s=p.hudLabels?AxeLore.logsText(logs):logs<0?"--":String.format(java.util.Locale.US,"%,d/800,000",logs);y0=metric(g,f,p,s,pad,r,y0,step,logs<0?-1:logs/(double)AxeLore.MAX_LOGS,ink,max,accent);}
                if(p.trackAxeAbsorb&&p.hudShowAbsorb){String s=AbsorbProgress.tierText(absorb,p.hudAbsorbMode,p.hudLabels);y0=metric(g,f,p,s,pad,r,y0,step,absorb<0?-1:AbsorbProgress.fraction(absorb,AxeTracker.absorbCount(),p.hudAbsorbMode),ink,max,accent);if(p.hudAbsorbCount&&y0+9<=H-pad)text(g,f,AbsorbProgress.display(absorb,AxeTracker.absorbCount(),p.hudAbsorbMode),pad,r,y0,ink,p.hudShadow,Math.min(p.hudTextScale,90),p.hudAlignment);}
            }else if(m==ModuleConfig.Module.DRAGON){
                var pet=PetTracker.reading();var lines=new java.util.ArrayList<String>();
                if(pet==null)lines.add("Enable Pet tab widget");else{
                    if(p.hudPetName)lines.add(pet.name());
                    if(p.hudPetLevel)lines.add("Level: "+pet.level()+" / "+pet.maxLevel());
                    if(p.hudPetXp)lines.add(PetTracker.xpText(p.hudPetMode));
                    if(p.hudPetItem)lines.add("Item: "+PetTracker.itemText());
                    if(p.hudPetRate)lines.add("XP/h: "+PetLore.count(PetTracker.rate()));
                    if(p.hudPetEta)lines.add("ETA: "+PetTracker.eta());
                    lines.add(PetTracker.source());
                }
                int available=Math.max(1,H-pad-y0),lineStep=Math.max(1,Math.min(step,available/Math.max(1,lines.size()))),scale=Math.min(p.hudTextScale,Math.max(50,lineStep*100/9));
                for(String line:lines){text(g,f,line,pad,r,y0,ink,p.hudShadow,scale,p.hudAlignment);y0+=lineStep;}
            }else text(g,f,"Sample: --",pad,r,y0,ink,p.hudShadow,p.hudTextScale,p.hudAlignment);
        }finally{pose.popMatrix();}
    }
    private static int metric(GuiGraphicsExtractor g,Font f,ModuleConfig.Preferences p,String s,int l,int r,int y,int step,double fraction,int ink,int max,int accent){
        text(g,f,s,l,r,y,fraction>=1?max:ink,p.hudShadow,p.hudTextScale,p.hudAlignment);y+=step;
        if(p.hudProgress){fill(g,l,y,r,y+2,alpha(accent,.22*(accent>>>24)/255.0));if(fraction>=0)fill(g,l,y,l+(int)Math.round((r-l)*Math.min(1,fraction)),y+2,max);y+=4;}return y;
    }
    static void notice(GuiGraphicsExtractor g,Font f,ModuleConfig.Preferences p,Nexus.Theme t,int mask,double left,double top,double width,double height,double fade){
        if(mask==0||width<=0||height<=0)return;fade*=t.hudGlobalOpacity/100.0;double scale=Math.min(1,Math.min(width/(NW*1.5),height/(NH*1.5)))*p.noticeScale/100.0;
        double x=left+Math.max(0,width-NW*scale)*p.noticeX/100,y=top+Math.max(0,height-NH*scale)*p.noticeY/100;
        var pose=g.pose();pose.pushMatrix();try{pose.translate((float)x,(float)y);pose.scale((float)scale,(float)scale);
            int rim=alpha(Nexus.color(t.noticeAccentColor),fade*.85),ink=alpha(Nexus.color(t.iconColor),fade),good=alpha(Nexus.color(t.enabledModuleColor),fade);
            frame(g,NW,NH,true,p.noticeFrame,ornate(p,t),alpha(Nexus.color(t.hudPanelColor),fade*p.noticeOpacity/100),rim);
            if(p.noticeIcon)NexusScreen.hudMedallion(g,6,5,14,ModuleConfig.Module.AXE.icon,t,Nexus.color(t.noticeAccentColor),fade);
            int ll=p.noticeIcon?22:10;int yy=6;if(p.noticeTitle){text(g,f,"AXE TRACKER - MAXED",ll,NW-10,yy,rim,true,100,1);yy+=11;}
            if(p.noticeItem){text(g,f,"Helix Chopper",ll,NW-10,yy,ink,true,100,1);yy+=10;}
            if((mask&1)!=0){text(g,f,p.noticeValue?"800,000 logs cut!":"Logs maximum reached!",ll,NW-10,yy,good,true,100,1);yy+=11;}
            if((mask&2)!=0)text(g,f,p.noticeValue?"Absorb X reached!":"Absorb maximum reached!",ll,NW-10,yy,good,true,100,1);
        }finally{pose.popMatrix();}
    }
}
