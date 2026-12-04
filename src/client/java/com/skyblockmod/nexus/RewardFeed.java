package com.skyblockmod.nexus;

import java.util.*;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import org.slf4j.LoggerFactory;

/** Shared passive feed: one canonical gift batch, bounded diagnostics, no outgoing actions. */
final class RewardFeed {
    private static final org.slf4j.Logger LOG=LoggerFactory.getLogger("skyblockmod/nexus");
    private static final RewardParser parser=new RewardParser();
    private static final ArrayDeque<RewardParser.Gift> recent=new ArrayDeque<>();
    private static ClientLevel world;
    private static int diagnostics, summaries;
    private static boolean registered, warned;
    private RewardFeed(){}
    static void register(){
        if(registered)return;registered=true;
        // ALLOW_GAME sees the original server component before chat compactors modify it.
        // Keep original chat during deferred reward assembly; no incomplete gift is hidden.
        ClientReceiveMessageEvents.ALLOW_GAME.register((message,overlay)->{
            if(!overlay)try{return !receive(message);}catch(RuntimeException|LinkageError ex){if(!warned){warned=true;LOG.warn("Nexus reward parser error; original chat retained",ex);}}
            return true;
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc->{syncWorld(mc);if(world!=null&&mc.player!=null)try{publish(parser.poll(System.nanoTime()));}catch(RuntimeException|LinkageError ex){if(!warned){warned=true;LOG.warn("Nexus reward flush failed",ex);}}});
    }
    private static void syncWorld(Minecraft mc){
        if(world!=mc.level){world=mc.level;parser.reset();recent.clear();Gambling.reset();diagnostics=0;summaries=0;warned=false;}
    }
    static List<RewardParser.Gift> recent(){return List.copyOf(recent);}
    private static boolean receive(Component message){
        Minecraft mc=Minecraft.getInstance();syncWorld(mc);
        if(mc.player==null||world==null||mc.getCurrentServer()==null||!RewardParser.server(mc.getCurrentServer().ip))return false;
        String text=message.getString();if(text.length()>8192)return false;
        Gambling.syncWorld(mc);
        var hovers=new LinkedHashSet<String>();
        if(RewardParser.containsSummary(text)){
            collectHovers(message,hovers,0,new int[]{0},false);
            // Log only personal reward summary candidates, never unrelated chat.
            int n=++summaries;
            if(n<=200||n%20==0){
                LOG.info("Nexus Gift raw: {} | hover={}", bounded(text), bounded(String.join(" | ",hovers)));
            }
        }
        var result=parser.accept(text,new ArrayList<>(hovers),System.nanoTime());
        publish(result);
        return false; // deferred batches cannot safely suppress the original chat line
    }
    private static void publish(RewardParser.Result result){
        for(var gift:result.gifts()){
            if(recent.size()>=128)recent.removeFirst();recent.addLast(gift);
            log("gift #"+gift.sequence()+": "+gift.rewards());
            Gambling.enqueue(gift);
        }
        for(String diagnostic:result.diagnostics())log(diagnostic);
    }
    private static String bounded(String text){String line=text.replaceAll("\\R", " | ");return line.length()>2400?line.substring(0,2400):line;}
    private static void log(String text){if(diagnostics++<1000||text.startsWith("unparsed hover row")||text.startsWith("unmatched summary")||text.startsWith("gift bonus")||text.startsWith("gift unrecognized candidate")){LOG.info("Nexus Reward: {}",bounded(text));}}
    private static void collectModels(Component node,int depth,int[] visited){
        if(depth>12||visited[0]++>=128)return;
        if(node.getStyle().getHoverEvent() instanceof HoverEvent.ShowItem hover)DrawGuard.draw("gift hover model",()->Gambling.remember(hover.item().create()));
        for(Component child:node.getSiblings())collectModels(child,depth+1,visited);
    }
    private static void collectHovers(Component node,Set<String> values,int depth,int[] visited,boolean parentSummary){
        if(depth>12||visited[0]++>=256||values.size()>=16)return;
        // Summary may be split among sibling components, e.g. count and '(hover)'.
        boolean summaryContext=parentSummary||RewardParser.containsSummary(node.getString());
        if(summaryContext&&node.getStyle().getHoverEvent() instanceof HoverEvent.ShowText hover){String value=hover.value().getString();if(value.length()<=8192)values.add(value);collectModels(hover.value(),depth+1,new int[]{0});}
        if(summaryContext&&node.getStyle().getHoverEvent() instanceof HoverEvent.ShowItem hover)DrawGuard.draw("gift hover model",()->Gambling.remember(hover.item().create()));
        for(Component child:node.getSiblings())collectHovers(child,values,depth+1,visited,summaryContext);
    }
}
