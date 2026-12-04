package com.skyblockmod.nexus;

import java.util.ArrayList;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** Read-only main-hand tracker. No packets, world scans, or actions. */
final class AxeTracker {
    private static final NoticeTiming alerts=new NoticeTiming();
    private static long noticeDuration=5_000_000_000L;
    private static final AnimationTest preview=new AnimationTest();
    private static ModuleConfig.Preferences previewPrefs;
    private static String heldIdentity;
    private static ClientLevel level;
    private static int ticks;
    private static boolean registered;
    // A screen can be reinitialized on resize. Register once per actual event instance.
    private static final java.util.Set<Object> screenHooks=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private static AxeLore.Reading reading;
    private static long absorbCount=-1;
    private static String lastCounterKeys="<unread>";
    static long absorbCount(){return absorbCount;}
    static String absorbProgressText(int mode){return AbsorbProgress.display(reading==null?-1:reading.absorb(),absorbCount,mode);}
    static String absorbText(int mode){return AbsorbProgress.tierText(reading==null?-1:reading.absorb(),mode,true);}
    private static String status="Hold a Helix Chopper";
    private static long logsUntil,absorbUntil;
    private static String logsLabel="Logs: unavailable",absorbLabel="Absorb: unavailable";
    private AxeTracker(){}
    static void register(){if(registered)return;registered=true;
        ClientTickEvents.END_CLIENT_TICK.register(AxeTracker::tick);
        HudElementRegistry.attachElementAfter(VanillaHudElements.TITLE_AND_SUBTITLE,Identifier.fromNamespaceAndPath("skyblockmod","axe_tracker"),(g,delta)->{DrawGuard.draw("axe overlay callback",()->drawFor(g,null));DrawGuard.draw("pet overlay callback",()->PetTracker.drawFor(g,null));DrawGuard.draw("gift overlay callback",()->Gambling.drawFor(g,null));});
        // Render once after supported screens, rather than behind their backgrounds.
        ScreenEvents.BEFORE_INIT.register((client,screen,w,h)->{
            int kind=screenKind(screen);
            if(kind==1||kind==2){var event=ScreenEvents.afterExtract(screen);
                if(screenHooks.add(event))event.register((current,g,x,y,delta)->{DrawGuard.draw("axe overlay callback",()->drawFor(g,current));DrawGuard.draw("pet overlay callback",()->PetTracker.drawFor(g,current));DrawGuard.draw("gift overlay callback",()->Gambling.drawFor(g,current));});
            }
        });
    }
    // 0 gameplay, 1 chat, 2 inventories (including server container menus), 3 other screens.
    static int screenKind(Screen screen){return screen==null?0:screen instanceof ChatScreen?1:screen instanceof AbstractContainerScreen?2:3;}
    static boolean overlayAllowed(int kind,ModuleConfig.Preferences p){return kind==0||(kind==1&&p.hudInChat)||(kind==2&&p.hudInInventory);}
    static AxeLore.Reading currentReading(){return reading;}
    static String status(){return status;}
    static String logsText(){return logsLabel;}
    static String absorbText(){return absorbLabel;}
    private static void clear(String s){reading=null;absorbCount=-1;heldIdentity=null;alerts.cancel();status=s;logsUntil=absorbUntil=0;logsLabel="Logs: unavailable";absorbLabel="Absorb: unavailable";ticks=0;}
    private static String identity(ItemStack stack,String name){
        var data=stack.get(DataComponents.CUSTOM_DATA);
        if(data!=null){var tag=data.copyTag();String uuid=tag.getStringOr("uuid","");if(uuid.isBlank())uuid=tag.getCompoundOrEmpty("ExtraAttributes").getStringOr("uuid","");if(!uuid.isBlank())return "uuid:"+uuid;}
        return "name:"+AxeLore.clean(name);
    }
    static void tick(Minecraft mc){
        tickTest(mc);
        if(level!=mc.level){level=mc.level;alerts.clear();clear("Hold a Helix Chopper");}
        if(mc.player==null||level==null){clear("Not in a world");return;}
        var p=ModuleConfig.get(ModuleConfig.Module.AXE);
        if(!p.enabled){clear("Disabled");return;}
        if(!p.trackAxeLogs&&!p.trackAxeAbsorb){clear("Both trackers disabled");return;}
        if(!p.trackAxeLogs)logsUntil=0;if(!p.trackAxeAbsorb)absorbUntil=0;
        var stack=mc.player.getItemInHand(InteractionHand.MAIN_HAND);
        if(stack.isEmpty()){clear("Hold a Helix Chopper");return;}
        String name=stack.getHoverName().getString();
        if(!AxeLore.supported(name)){clear("Hold a Helix Chopper");return;}
        if(!p.noticeEnabled){alerts.cancel();logsUntil=absorbUntil=0;}
        if(screenKind(mc.gui.screen())==3||mc.gui.hud.isHidden()){alerts.cancel();logsUntil=absorbUntil=0;}
        // Poll lore at 5 Hz; never parse it during rendering.
        if(++ticks<4)return;ticks=0;
        String id=identity(stack,name);
        if(!id.equals(heldIdentity)){heldIdentity=id;alerts.cancel();reading=null;logsUntil=absorbUntil=0;}
        var lore=stack.get(DataComponents.LORE);
        if(lore==null){clear("No item lore available");return;}
        var lines=new ArrayList<String>();for(var line:lore.lines())lines.add(line.getString());
        reading=AxeLore.parse(lines);absorbCount=-1;DrawGuard.draw("absorb counter read",()->absorbCount=readAbsorb(stack,lines,reading.absorb()));logsLabel=AxeLore.logsText(reading.logs());absorbLabel=AxeLore.absorbText(reading.absorb());
        status=reading.logs()<0&&reading.absorb()<0?"No matching lore fields":"Reading held Helix Chopper lore";
        if(!p.noticeEnabled||screenKind(mc.gui.screen())==3||mc.gui.hud.isHidden())return;
        long now=System.nanoTime();int mask=alerts.update(id,reading,p.trackAxeLogs,p.trackAxeAbsorb,now,p.noticeDelay*1_000_000_000L);
        if(mask!=0){noticeDuration=p.noticeDuration*1_000_000_000L;if((mask&1)!=0)logsUntil=now+noticeDuration;if((mask&2)!=0)absorbUntil=now+noticeDuration;sound(mc,p);}
    }
    // Live client diagnostics confirmed absorb_logs_chopped as the actual counter.
    // Prefer it over inferred lore or older candidate keys.
    private static long readAbsorb(ItemStack stack,ArrayList<String> lines,int tier){
        if(tier<1)return -1;
        var custom=stack.get(DataComponents.CUSTOM_DATA);
        if(custom==null)return AbsorbProgress.lore(lines,tier);
        var root=custom.copyTag();var extra=root.getCompoundOrEmpty("ExtraAttributes");
        // The confirmed counter is authoritative even if lore and metadata update on different ticks.
        long exact=root.getLongOr("absorb_logs_chopped",-1);
        if(exact<0)exact=extra.getLongOr("absorb_logs_chopped",-1);
        if(exact>=0)return exact;
        long fromLore=AbsorbProgress.lore(lines,tier);if(fromLore>=0)return fromLore;
        long found=-1;var details=new java.util.TreeSet<String>();
        for(var tag:java.util.List.of(root,extra)){
            for(String key:tag.keySet()){
                String lower=key.toLowerCase(java.util.Locale.ROOT);
                if(lower.contains("absorb")||lower.contains("log")||lower.contains("wood")){
                    long v=tag.getLongOr(key,-1);details.add(key+(v>=0?"="+v:""));
                }
            }
            for(String key:new String[]{"absorb_logs","absorb_logs_cut","absorb_logs_broken","absorb_count","absorb_counter","absorb_progress","absorb"}){
                long v=tag.getLongOr(key,-1);
                if(key.equals("absorb")&&v<=10)continue;
                if(AbsorbProgress.consistent(v,tier)){if(found>=0&&found!=v)return -1;found=v;}
            }
        }
        // Print key names once per schema, not item identity or full item NBT.
        String keys=String.join(", ",details.stream().map(k->k.split("=",2)[0]).toList());
        if(found<0&&!keys.equals(lastCounterKeys)){lastCounterKeys=keys;org.slf4j.LoggerFactory.getLogger("skyblockmod/nexus").info("Nexus Absorb candidate fields: "+(details.isEmpty()?"none":String.join(", ",details)));}
        return found;
    }
    private static void sound(Minecraft mc,ModuleConfig.Preferences p){float volume=p.noticeVolume/100f*Nexus.theme().hudGlobalVolume/100f;if(p.noticeSound&&volume>0)DrawGuard.draw("notification sound",()->mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME,1.15f,volume)));}
    static void test(ModuleConfig.Preferences p){previewPrefs=p.copy();preview.begin(System.nanoTime(),p.noticeDelay*1_000_000_000L,p.noticeDuration*1_000_000_000L);}
    static void cancelTest(){preview.cancel();previewPrefs=null;}
    static boolean testActive(){return preview.active(System.nanoTime());}
    static long testDelayRemaining(){return preview.remaining(System.nanoTime());}
    private static void tickTest(Minecraft mc){if(!(mc.gui.screen() instanceof NexusScreen)||mc.level==null||mc.player==null){cancelTest();return;}if(preview.tick(System.nanoTime())&&previewPrefs!=null)sound(mc,previewPrefs);}
    static void renderTest(GuiGraphicsExtractor g){double fade=preview.fade(System.nanoTime());if(previewPrefs!=null&&fade>0&&g.guiWidth()>12&&g.guiHeight()>12)drawNotice(g,previewPrefs,3,4,4,g.guiWidth()-8,g.guiHeight()-8,fade);}
    private static void drawFor(GuiGraphicsExtractor g,Screen screen){
        Minecraft mc=Minecraft.getInstance();
        // The world HUD and screen HUD never both draw on the same frame.
        if(mc.gui.screen()!=screen||mc.player==null||mc.level==null||mc.level!=level||mc.gui.hud.isHidden())return;
        int kind=screenKind(screen);if(kind==3)return;
        DrawGuard.draw("axe HUD dispatch",()->render(g,kind));
    }
    private static void render(GuiGraphicsExtractor g,int kind){
        Minecraft mc=Minecraft.getInstance();var p=ModuleConfig.get(ModuleConfig.Module.AXE);
        if(!p.enabled||(!p.trackAxeLogs&&!p.trackAxeAbsorb)||reading==null)return;
        int width=g.guiWidth(),height=g.guiHeight();if(width<12||height<12)return;var theme=Nexus.theme();
        if(p.hudEnabled&&overlayAllowed(kind,p)){
            double base=NexusScreen.hudBase(width-12,height-12),sx=base*p.hudScale/100,sy=base*p.heightScale()/100;
            double x=6+p.hudX*Math.max(0,width-12-HudArt.W*sx),y=6+p.hudY*Math.max(0,height-12-HudArt.H*sy);
            if(!DrawGuard.draw("axe fantasy HUD",()->HudArt.overlay(g,mc.font,ModuleConfig.Module.AXE,p,theme,reading,x,y,base)))
                DrawGuard.draw("axe plain HUD",()->plainOverlay(g,p,theme,(int)x,(int)y));
        }
        if(!p.noticeEnabled)return;long now=System.nanoTime();int mask=(p.trackAxeLogs&&now<logsUntil?1:0)|(p.trackAxeAbsorb&&now<absorbUntil?2:0);
        if(mask!=0)drawNotice(g,p,mask,4,4,width-8,height-8,NoticeTiming.fade(Math.max(logsUntil,absorbUntil)-now,noticeDuration));
    }
    private static void plainOverlay(GuiGraphicsExtractor g,ModuleConfig.Preferences p,Nexus.Theme theme,int x,int y){
        var font=Minecraft.getInstance().font;int color=HudArt.alpha(0xffe1e5ce,p.hudOpacity/100.0*theme.hudGlobalOpacity/100);if((color>>>24)<5)return;
        if(p.hudTitle){g.text(font,"Axe Tracker",x,y,color,p.hudShadow);y+=11;}
        if(p.trackAxeLogs&&p.hudShowLogs){g.text(font,logsLabel,x,y,color,p.hudShadow);y+=11;}
        if(p.trackAxeAbsorb&&p.hudShowAbsorb){g.text(font,absorbText(p.hudAbsorbMode),x,y,color,p.hudShadow);y+=11;if(p.hudAbsorbCount)g.text(font,absorbProgressText(p.hudAbsorbMode),x,y,color,p.hudShadow);}
    }
    private static void drawNotice(GuiGraphicsExtractor g,ModuleConfig.Preferences p,int mask,int l,int t,int w,int h,double fade){
        if(!DrawGuard.draw("axe fantasy notice",()->HudArt.notice(g,Minecraft.getInstance().font,p,Nexus.theme(),mask,l,t,w,h,fade)))
            DrawGuard.draw("axe plain notice",()->{
                var font=Minecraft.getInstance().font;int color=HudArt.alpha(0xffe1e5ce,fade*Nexus.theme().hudGlobalOpacity/100.0);if((color>>>24)<5)return;
                int y=t+(int)(Math.max(0,h-24)*p.noticeY/100.0);
                if((mask&1)!=0){String s="800,000 logs cut!";g.text(font,s,l+(int)(Math.max(0,w-font.width(s))*p.noticeX/100.0),y,color,true);y+=11;}
                if((mask&2)!=0){String s="Absorb X reached!";g.text(font,s,l+(int)(Math.max(0,w-font.width(s))*p.noticeX/100.0),y,color,true);}
            });
    }
}
