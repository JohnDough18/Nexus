package com.skyblockmod.nexus;

import java.util.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

/** Consumer of confirmed personal reward batches. Tests never enter the reward ledger. */
final class Gambling {
    private static final int CAP=8;
    private record Batch(List<RewardParser.Reward> rewards,boolean mango,double rank){Batch(List<RewardParser.Reward> rewards,boolean mango){this(rewards,mango,200);}}
    private static final ArrayDeque<Batch> queue=new ArrayDeque<>();
    private static final ArrayDeque<Batch> priority=new ArrayDeque<>();
    private static final class Active {
        final Batch batch;final ModuleConfig.Preferences prefs; long start;
        final Map<String,ItemStack> icons=new HashMap<>();boolean sounded,secondSound,loggedDraw,loggedReveal;int scans;
        Active(Batch batch,ModuleConfig.Preferences p,long now){this.batch=batch;this.prefs=p.copy();start=now;}
        int in(){return batch.mango?prefs.mangoFade:prefs.giftFadeIn;}
        int opening(){return batch.mango?8:prefs.giftOpening;}
        int hold(){return batch.mango?prefs.mangoHold:prefs.giftHold;}
        int out(){return batch.mango?prefs.mangoFade:prefs.giftFadeOut;}
        GiftTiming.Frame frame(long now){return GiftTiming.frame(now-start,batch.rewards.size(),in(),opening(),hold(),out());}
    }
    private static Active active,test,suspended;
    private static long suspendedAt;
    private static final LinkedHashMap<String,ItemStack> seen=new LinkedHashMap<>(32,.75f,true);
    private static int cacheTicks, orderLogs;
    private static final RewardParser.Reward SAMPLE=new RewardParser.Reward("Tender Wood",6,RewardParser.Kind.ITEM,false);
    private static ClientLevel world;
    private static boolean registered;
    private Gambling(){}
    static void register(){if(!registered){registered=true;ClientTickEvents.END_CLIENT_TICK.register(Gambling::tick);}}
    static void reset(){queue.clear();priority.clear();active=null;test=null;suspended=null;seen.clear();GiftModels.reset();cacheTicks=0;orderLogs=0;}
    static String status(){return "Queued gifts: "+(queue.size()+priority.size())+(active!=null?" | Playing":"");}
    static void syncWorld(Minecraft mc){if(world!=mc.level){world=mc.level;reset();}}
    static boolean enqueue(RewardParser.Gift gift){
        Minecraft mc=Minecraft.getInstance();syncWorld(mc);
        var p=ModuleConfig.get(ModuleConfig.Module.GAMBLING);
        if(!p.enabled){if(orderLogs++<20)org.slf4j.LoggerFactory.getLogger("skyblockmod/nexus").info("Nexus Gift order: module disabled, gift {} skipped",gift.sequence());return false;}
        var normal=new ArrayList<RewardParser.Reward>();var special=new ArrayList<RewardParser.Reward>();
        boolean allItems=true;
        for(var r:gift.rewards()){
            if(r.mangoDye()&&p.mangoEnabled){special.add(r);continue;}
            if(p.giftEnabled&&(r.kind()==RewardParser.Kind.ITEM||(r.kind()==RewardParser.Kind.CURRENCY&&p.giftCurrency)||(r.kind()==RewardParser.Kind.EXPERIENCE&&p.giftXp)))normal.add(r);
            else if(r.kind()==RewardParser.Kind.ITEM)allItems=false;
        }
        if(normal.isEmpty()&&special.isEmpty()&&p.giftEnabled&&p.giftHelixFallback){var fallback=GiftSelection.helixFallback(gift);if(fallback!=null){normal.add(fallback);allItems=false;}}
        normal=new ArrayList<>(GiftRarity.order(normal,gift.tree()));
        if(orderLogs++<80||orderLogs%20==0)org.slf4j.LoggerFactory.getLogger("skyblockmod/nexus").info("Nexus Gift order: {}", "tree="+gift.tree()+" received="+gift.rewards()+" ordered="+normal+" special="+special+(normal.isEmpty()&&special.isEmpty()?" (no enabled rewards)":""));
        if(p.giftRarestOnly&&normal.size()>1){if(normal.subList(1,normal.size()).stream().anyMatch(r->r.kind()==RewardParser.Kind.ITEM))allItems=false;normal.subList(1,normal.size()).clear();}
        if(!normal.isEmpty()||!special.isEmpty())org.slf4j.LoggerFactory.getLogger("skyblockmod/nexus").info("Nexus Gift selected: tree={} ordinary={} jackpot={}",gift.tree(),normal,special);
        boolean fit=queue.size()+priority.size()+(normal.isEmpty()?0:1)+(special.isEmpty()?0:1)<=CAP;
        // Do not discard an already accepted gift to make room. A full queue keeps chat intact.
        if(!fit){org.slf4j.LoggerFactory.getLogger("skyblockmod/nexus").info("Nexus Gift order: queue full, gift {} not animated; chat retained",gift.sequence());return false;}
        if(!special.isEmpty())priority.addLast(new Batch(List.copyOf(special),true));
        if(!normal.isEmpty())queue.addLast(new Batch(List.copyOf(normal),false,GiftRarity.chance(normal.get(0),gift.tree())));
        return allItems&&(!normal.isEmpty()||!special.isEmpty())&&p.giftHideChat&&Nexus.theme().hudGlobalOpacity>0&&!mc.gui.hud.isHidden()&&AxeTracker.screenKind(mc.gui.screen())<3&&DrawGuard.healthy("gift art")&&DrawGuard.healthy("mango art");
    }
    static void test(ModuleConfig.Preferences p,boolean mango){test(p,mango,false);}
    static void test(ModuleConfig.Preferences p,boolean mango,boolean helix){
        DrawGuard.draw("gift icon cache",()->scan(Minecraft.getInstance()));
        var rewards=mango?List.of(new RewardParser.Reward("Mango Dye",1,RewardParser.Kind.ITEM,true)):helix?List.of(new RewardParser.Reward("Desert Whispers",940,RewardParser.Kind.CURRENCY,false)):List.of(sampleReward());
        long now=System.nanoTime();test=new Active(new Batch(rewards,mango),p,now);
        // Sample icon only; never emit a real reward. Vanilla icons are explicitly illustrative.
        DrawGuard.draw("gift icon lookup",()->{ItemStack icon=model(rewards.get(0));if(icon!=null)test.icons.put(rewards.get(0).name(),icon);});
    }
    static boolean testActive(){return test!=null&&!test.frame(System.nanoTime()).ended();}
    static void cancelTest(){test=null;}
    static void renderTest(GuiGraphicsExtractor g){if(testActive())render(g,test);}
    private static void tick(Minecraft mc){
        if(world!=mc.level){world=mc.level;reset();}
        if(mc.player==null||world==null){reset();return;}
        long now=System.nanoTime();
        if(test!=null){if(!(mc.gui.screen() instanceof NexusScreen)||test.frame(now).ended())test=null;else sound(mc,test,now);}
        var p=ModuleConfig.get(ModuleConfig.Module.GAMBLING);if(!p.enabled){queue.clear();priority.clear();active=null;suspended=null;return;}
        if(++cacheTicks>=20){cacheTicks=0;DrawGuard.draw("gift icon cache",()->scan(mc));}
        if(active!=null&&(active.frame(now).ended()||(active.batch.mango?!p.mangoEnabled:!p.giftEnabled)))active=null;
        if(!p.giftEnabled){queue.clear();suspended=null;}if(!p.mangoEnabled)priority.clear();
        if(active!=null&&!active.batch.mango&&!priority.isEmpty()&&suspended==null&&AxeTracker.screenKind(mc.gui.screen())<3&&!mc.gui.hud.isHidden()){
            suspended=active;suspendedAt=now;active=null;
        }
        if(active==null&&AxeTracker.screenKind(mc.gui.screen())<3&&!mc.gui.hud.isHidden()){
            Batch b=priority.pollFirst();if(b==null&&suspended!=null){active=suspended;active.start+=now-suspendedAt;suspended=null;}else{if(b==null)b=pollNormal();if(b!=null){active=new Active(b,p,now);org.slf4j.LoggerFactory.getLogger("skyblockmod/nexus").info("Nexus Gift playing: {}",b.rewards);}}
        }
        if(active!=null){
            // Fast initial refresh, then once per second while the gift is visible.
            if(active.scans<12||active.scans%20==0){active.scans++;Active a=active;DrawGuard.draw("gift icon lookup",()->resolveIcons(mc,a));}
            else active.scans++;
            if(AxeTracker.screenKind(mc.gui.screen())<3&&!mc.gui.hud.isHidden())sound(mc,active,now);
        }
    }
    // Prefer rare waiting batches over common ones; never interrupt an active ordinary gift.
    private static Batch pollNormal(){Batch best=null;for(Batch b:queue)if(best==null||b.rank<best.rank)best=b;if(best!=null)queue.removeFirstOccurrence(best);return best;}
    private static String key(String name){return GiftModels.key(name);}
    /** Copy only visual stacks seen locally; never mutate inventory or request a menu. */
    static void remember(ItemStack item){if(item==null||item.isEmpty())return;String name=key(item.getHoverName().getString());if(name.isBlank()||name.length()>100)return;
        if(item.get(net.minecraft.core.component.DataComponents.ITEM_MODEL)==null)return;
        seen.put(name,item.copy());while(seen.size()>256)seen.remove(seen.keySet().iterator().next());}
    private static void scan(Minecraft mc){if(mc.player==null)return;var inv=mc.player.getInventory();
        for(int i=0;i<Math.min(64,inv.getContainerSize());i++)remember(inv.getItem(i));
        if(mc.gui.screen() instanceof AbstractContainerScreen<?> screen){var slots=screen.getMenu().slots;for(int i=0;i<Math.min(90,slots.size());i++)remember(slots.get(i).getItem());}
    }
    private static ItemStack model(RewardParser.Reward r){ItemStack exact=seen.get(key(r.name()));if(exact!=null){GiftModels.report(r.name(),"observed stack",exact);return exact;}
        ItemStack packed=GiftModels.fromPack(r.name());if(packed!=null){GiftModels.report(r.name(),"resource-pack model",packed);return packed;}
        // Base vanilla model is an explicitly approximate fallback for Mango Dye, not a fabricated Hypixel stack.
        // Lookup by registry ID rather than a mapped Items field, which failed on 26.3.
        ItemStack fallback=r.mangoDye()?vanilla("orange_dye"):key(r.name()).equals("oak log")?vanilla("oak_log"):null;
        GiftModels.report(r.name(),fallback!=null?"vanilla fallback":"no model available",fallback);return fallback;
    }
    private static ItemStack vanilla(String id){var item=BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("minecraft",id));if(item==null)return null;var stack=new ItemStack(item);return stack.isEmpty()?null:stack;}
    private static RewardParser.Reward sampleReward(){return seen.containsKey(key(SAMPLE.name()))||GiftModels.fromPack(SAMPLE.name())!=null?SAMPLE:new RewardParser.Reward("Oak Log",6,RewardParser.Kind.ITEM,false);}
    private static void resolveIcons(Minecraft mc,Active a){scan(mc);for(var r:a.batch.rewards){var icon=model(r);if(icon!=null)a.icons.put(r.name(),icon);}}
    static void editorSample(GuiGraphicsExtractor g,ModuleConfig.Preferences p){var sample=sampleReward();GiftArt.draw(g,p,false,sample,model(sample),new GiftTiming.Frame(1,1,1,0,false),1,0);}
    private static void sound(Minecraft mc,Active a,long now){long elapsed=now-a.start;long hit=(long)(a.in()+a.opening()/2.0)*100_000_000L;
        if(elapsed<hit)return;boolean second=a.sounded;if(second&&(!a.batch.mango||a.secondSound||elapsed<hit+250_000_000L))return;if(second)a.secondSound=true;else a.sounded=true;
        boolean on=a.batch.mango?a.prefs.mangoSound:a.prefs.giftSound;
        float volume=(a.batch.mango?a.prefs.mangoVolume:a.prefs.giftVolume)/100f*Nexus.theme().hudGlobalVolume/100f;
        if(on&&volume>0)DrawGuard.draw("gift sound",()->mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME,a.batch.mango?(second?1.6f:.8f):1.35f,volume)));
    }
    static void drawFor(GuiGraphicsExtractor g,Screen screen){Minecraft mc=Minecraft.getInstance();if(active==null||mc.player==null||mc.level!=world||mc.gui.screen()!=screen||mc.gui.hud.isHidden()||AxeTracker.screenKind(screen)==3)return;render(g,active);}
    private static void render(GuiGraphicsExtractor g,Active a){var f=a.frame(System.nanoTime());if(f.ended()||f.alpha()<=0)return;var r=a.batch.rewards.get(f.index());
        if(!a.loggedDraw&&f.alpha()>.02){a.loggedDraw=true;org.slf4j.LoggerFactory.getLogger("skyblockmod/nexus").info("Nexus Gift render: {}", "first frame "+r.name()+" gui="+g.guiWidth()+"x"+g.guiHeight()+" position="+(a.batch.mango?a.prefs.mangoX:a.prefs.giftX)+","+(a.batch.mango?a.prefs.mangoY:a.prefs.giftY)+" opacity="+(a.batch.mango?a.prefs.mangoOpacity:a.prefs.giftOpacity)+" global="+Nexus.theme().hudGlobalOpacity);}
        if(!a.loggedReveal&&f.reveal()>.5){a.loggedReveal=true;org.slf4j.LoggerFactory.getLogger("skyblockmod/nexus").info("Nexus Gift render: {}", "reveal "+r.name()+" model="+(a.icons.get(r.name())!=null)+" artHealthy="+DrawGuard.healthy(a.batch.mango?"mango art":"gift art")+" modelHealthy="+DrawGuard.healthy("gift item model"));}
        String key=a.batch.mango?"mango art":"gift art";
        if(!DrawGuard.draw(key,()->{g.nextStratum();GiftArt.draw(g,a.prefs,a.batch.mango,r,a.icons.get(r.name()),f,a.batch.rewards.size(),Math.max(0,(System.nanoTime()-a.start)/1e9));}))
            DrawGuard.draw("gift text fallback",()->GiftArt.fallback(g,a.prefs,a.batch.mango,r,f));
    }
}
