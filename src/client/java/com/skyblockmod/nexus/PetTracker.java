package com.skyblockmod.nexus;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Comparator;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.level.GameType;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.component.DataComponents;

/** Passive tab widget + optional menu snapshots. Never sends commands or clicks. */
final class PetTracker {
    private static PetLore.Reading reading, menuReading;
    private static ClientLevel level;
    private static int ticks;
    private static long captured, xpCaptured, lastTab;
    private static String source="Waiting for Pet tab widget";
    private static double reported=-1;
    private static boolean itemCached, estimatedTotal;
    private static long menuCaptured;
    private static String rateKey="";
    private static double rate=-1;
    private static boolean registered;
    private record Sample(long time,double xp){}
    private static final ArrayDeque<Sample> samples=new ArrayDeque<>();
    static void register(){if(!registered){registered=true;ClientTickEvents.END_CLIENT_TICK.register(PetTracker::tick);ClientReceiveMessageEvents.GAME.register((message,overlay)->{if(!overlay&&ModuleConfig.enabled(ModuleConfig.Module.DRAGON))onGameMessage(message.getString());});}}
    static PetLore.Reading reading(){return reading;}
    static String status(){return reading==null?source:source+" | "+Math.max(0,(System.nanoTime()-captured)/1_000_000_000L)+"s ago";}
    static String source(){return source;}
    static String summary(){return reading==null?"No active pet confirmed":reading.name()+" | Lv "+reading.level();}
    static double rate(){return System.nanoTime()-xpCaptured>60_000_000_000L?-1:rate;}
    static double reportedXp(){return reported;}
    static String xpText(int mode){
        var r=reading;if(r==null)return "XP: --";
        if(r.level()>=r.maxLevel())return "XP: MAXED";
        if(mode==1&&r.xp()>=0&&r.maxXp()>0)return "Total XP: "+(estimatedTotal?"~":"")+PetLore.compact(r.xp())+"/"+PetLore.compact(r.maxXp());
        if(r.nextXp()>=0&&r.nextMax()>0)return (mode==1?"Next XP*: ":"Next XP: ")+PetLore.compact(r.nextXp())+"/"+PetLore.compact(r.nextMax());
        if(r.xp()>=0)return "Total XP: "+PetLore.count(r.xp());
        return "Reported XP: "+PetLore.count(reported);
    }
    static String itemText(){return reading==null?"Unknown":reading.item()+(itemCached?" (cached)":"");}
    static String eta(){return reading==null?"Unknown":reading.level()>=reading.maxLevel()?"Maxed":(estimatedTotal&&rate()>0?"~":"")+PetLore.eta(reading.xp(),reading.maxXp(),rate());}
    static void clear(){reading=null;menuReading=null;menuCaptured=0;itemCached=false;estimatedTotal=false;samples.clear();rate=-1;captured=xpCaptured=lastTab=0;reported=-1;rateKey="";source="Waiting for Pet tab widget";}
    private static void onGameMessage(String raw){
        var mc=Minecraft.getInstance();if(mc.level==null||mc.level!=level||mc.player==null)return;
        String s=AxeLore.clean(raw);
        // Invalidate on explicit server summon/despawn signals. The tab widget will confirm the new pet.
        if(s.matches("(?i)^You (?:summoned|despawned) your .+!?$")||s.matches("(?i)^Autopet (?:equipped|summoned) .+$")){clear();source="Waiting for new active pet";}
    }
    static void tick(Minecraft mc){
        if(level!=mc.level){level=mc.level;clear();}
        if(mc.player==null||level==null||!ModuleConfig.enabled(ModuleConfig.Module.DRAGON)){clear();return;}
        if(++ticks<10)return;ticks=0;
        if(mc.gui.screen() instanceof AbstractContainerScreen<?> screen){
        String title=screen.getTitle().getString().strip();if(title.matches("(?i)^(?:\\(\\d+/\\d+\\)\\s*)?Pets(?:\\s*\\(\\d+/\\d+\\))?$")){
        DrawGuard.draw("pet menu read",()->{
            PetLore.Reading found=null;
            var slots=screen.getMenu().slots;for(int i=0;i<Math.max(0,slots.size()-36);i++){var stack=slots.get(i).getItem();if(stack.isEmpty())continue;var lore=stack.get(DataComponents.LORE);if(lore==null)continue;
                var lines=new ArrayList<String>();for(var line:lore.lines())lines.add(line.getString());String json="";var custom=stack.get(DataComponents.CUSTOM_DATA);
                if(custom!=null){var tag=custom.copyTag();json=tag.getStringOr("petInfo","");if(json.isBlank())json=tag.getCompoundOrEmpty("ExtraAttributes").getStringOr("petInfo","");}
                var r=PetLore.parse(stack.getHoverName().getString(),lines,json);if(r==null||!r.active())continue;if(found!=null)return;found=r;
            }
            if(found!=null){menuReading=found;menuCaptured=System.nanoTime();}
        });
        }}
        DrawGuard.draw("pet tab read",()->readTab(mc));
    }
    private static void readTab(Minecraft mc){
        var connection=mc.getConnection();if(connection==null)return;
        var rows=new ArrayList<String>();
        var players=connection.getListedOnlinePlayers().stream().sorted(Comparator.<PlayerInfo>comparingInt(p->-p.getTabListOrder())
                .thenComparingInt(p->p.getGameMode()==GameType.SPECTATOR?1:0)
                .thenComparing(p->p.getTeam()==null?"":p.getTeam().getName())
                .thenComparing(p->p.getProfile().name(),String.CASE_INSENSITIVE_ORDER)).limit(80).toList();
        for(var p:players){var name=p.getTabListDisplayName();rows.add(name==null?"":name.getString());}
        var d=PetTab.parse(rows);long now=System.nanoTime();
        if(d==null){if(lastTab!=0&&now-lastTab>10_000_000_000L){clear();source="Pet widget not available";}if(menuReading!=null&&now-menuCaptured<1_000_000_000L){reported=-1;itemCached=false;estimatedTotal=false;observe(menuReading,menuCaptured,"Pets menu snapshot");}return;}
        lastTab=now;
        if(d.none()){clear();source="No active pet";lastTab=now;return;}
        var old=reading;boolean same=old!=null&&old.name().equalsIgnoreCase(d.name())&&d.level()>=old.level();
        if(!same&&old!=null&&menuReading!=null&&!menuReading.name().equalsIgnoreCase(d.name())){menuReading=null;menuCaptured=0;}
        boolean menuMatches=menuReading!=null&&menuReading.name().equalsIgnoreCase(d.name())&&menuReading.level()<=d.level();
        // A tab-only identity is scoped to the uninterrupted active-pet observation.
        String id=same?old.identity():"tab:"+d.name().toLowerCase(java.util.Locale.ROOT);
        if(id.isBlank())id="tab:"+d.name().toLowerCase(java.util.Locale.ROOT);
        var basic=PetLore.parse("[Lvl "+d.level()+"] "+d.name(),java.util.List.of(),"");if(basic==null)return;
        String item=!d.item().isBlank()?d.item():menuMatches?menuReading.item():same?old.item():"Unknown";
        itemCached=d.item().isBlank()&&!item.equals("Unknown")&&(menuMatches||same);
        double max=d.cap()>0?d.cap():menuMatches?menuReading.maxXp():same&&!estimatedTotal?old.maxXp():-1;
        double total=d.total(),next=d.next(),nextCap=d.nextCap();
        reported=d.reported();
        // Retain menu metadata only as a labeled snapshot. Do not carry old XP forward as live XP.
        if(total<0&&next<0&&reported<0&&menuMatches&&now-menuCaptured<60_000_000_000L&&menuReading.level()==d.level()){
            estimatedTotal=false;if(!source.equals("Pets menu snapshot")||menuCaptured>captured)observe(menuReading,menuCaptured,"Pets menu snapshot");return;
        }
        estimatedTotal=false;
        // The denominator is rounded in the widget. Only use a unique matching standard curve.
        if(total<0&&next>=0&&nextCap>0){
            var estimate=PetCurve.infer(d.name(),d.level(),basic.maxLevel(),next,nextCap,d.tolerance());
            if(estimate!=null&&(max<=0||Math.abs(max-estimate.cap())<1)){
                total=estimate.total();max=estimate.cap();nextCap=estimate.nextCap();estimatedTotal=true;
            }
        }
        if(total<0&&d.level()>=basic.maxLevel()&&same&&old.maxXp()>0){total=old.maxXp();max=total;estimatedTotal=true;}
        observe(new PetLore.Reading(d.name(),d.level(),basic.maxLevel(),item,id,total,max,next,nextCap,true),now,"Live Pet widget");
    }
    private static void observe(PetLore.Reading r,long now,String from){
        boolean total=r.xp()>=0;double value=total?r.xp():r.nextXp();
        String key=r.identity()+"|"+(total?"total:"+r.maxXp():"level:"+r.level());
        if(!rateKey.equals(key)||(!samples.isEmpty()&&value<samples.peekLast().xp())){samples.clear();rate=-1;}
        rateKey=key;reading=r;captured=now;source=from;
        if(value<0||r.identity().isBlank()){samples.clear();rate=-1;return;}
        xpCaptured=now;
        if(samples.isEmpty()||now-samples.peekLast().time()>=10_000_000_000L)samples.addLast(new Sample(now,value));
        while(samples.size()>1&&now-samples.peekFirst().time()>300_000_000_000L)samples.removeFirst();
        var first=samples.peekFirst();long elapsed=now-first.time();rate=elapsed>=15_000_000_000L?Math.max(0,(value-first.xp())*3.6e12/elapsed):-1;
    }
    static void drawFor(GuiGraphicsExtractor g,Screen screen){
        Minecraft mc=Minecraft.getInstance();if(mc.gui.screen()!=screen||mc.player==null||mc.level==null||mc.level!=level||mc.gui.hud.isHidden())return;
        var p=ModuleConfig.get(ModuleConfig.Module.DRAGON);if(!p.enabled||!p.hudEnabled||!AxeTracker.overlayAllowed(AxeTracker.screenKind(screen),p))return;
        int w=g.guiWidth(),h=g.guiHeight();if(w<12||h<12)return;double base=NexusScreen.hudBase(w-12,h-12),x=6+p.hudX*Math.max(0,w-12-HudArt.W*base*p.hudScale/100),y=6+p.hudY*Math.max(0,h-12-HudArt.H*base*p.heightScale()/100);
        if(!DrawGuard.draw("pet fantasy HUD",()->HudArt.overlay(g,mc.font,ModuleConfig.Module.DRAGON,p,Nexus.theme(),null,x,y,base)))DrawGuard.draw("pet plain HUD",()->g.text(mc.font,summary(),(int)x,(int)y,0xffe1e5ce,true));
    }
}
