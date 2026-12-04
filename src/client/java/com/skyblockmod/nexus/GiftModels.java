package com.skyblockmod.nexus;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.slf4j.LoggerFactory;

/** Local visual-only item models. No inventory mutation, network calls or guessed fuzzy matches. */
final class GiftModels {
    private static final String NS="hypixel_skyblock";
    private static final Map<String,Identifier> unique=new HashMap<>();
    private static final Set<String> ambiguous=new HashSet<>();
    private static final Map<String,String> reported=new LinkedHashMap<>();
    private static Object resourceManager;
    private static long refreshed;
    private static final Map<String,String> known=Map.of(
        "tender wood","item/island_relevant/foraging_2/tender_wood",
        "enchanted tender wood","item/island_relevant/foraging_2/tender_wood",
        "vinesap","item/island_relevant/foraging_2/vinesap",
        "enchanted vinesap","item/island_relevant/foraging_2/vinesap",
        "tree the fish","item/island_relevant/foraging_2/fish_family/tree_the_fish",
        "signal enhancer","item/island_relevant/foraging_2/signal_enhancer",
        "deep root","item/island_relevant/foraging_2/resources/deep_root"
    );
    static String key(String name){return RewardParser.clean(name).toLowerCase(Locale.ROOT).replace('_',' ').replaceAll("\\s+"," ").strip();}
    static void reset(){GiftTextures.reset();unique.clear();ambiguous.clear();reported.clear();resourceManager=null;refreshed=0;}
    private static void refresh(){
        var rm=Minecraft.getInstance().getResourceManager();long now=System.nanoTime();
        if(resourceManager==rm&&now-refreshed<10_000_000_000L)return;
        resourceManager=rm;refreshed=now;unique.clear();ambiguous.clear();
        for(var id:rm.listResources("items",r->NS.equals(r.getNamespace())&&r.getPath().endsWith(".json")).keySet()){
            String path=id.getPath();if(!path.startsWith("items/")||path.length()<=11)continue;
            String model=path.substring(6,path.length()-5);String name=key(model.substring(model.lastIndexOf('/')+1));
            if(name.isBlank()||ambiguous.contains(name))continue;
            Identifier value=Identifier.fromNamespaceAndPath(NS,model), previous=unique.putIfAbsent(name,value);
            if(previous!=null&&!previous.equals(value)){unique.remove(name);ambiguous.add(name);}
        }
    }
    static ItemStack fromPack(String name){
        final String k=key(name);if(k.isBlank())return null;
        ItemStack[] result={null};
        DrawGuard.draw("gift resource pack lookup",()->{
            refresh();var rm=Minecraft.getInstance().getResourceManager();
            String path=known.get(k);Identifier model=null;
            if(path!=null&&rm.getResource(Identifier.fromNamespaceAndPath(NS,"items/"+path+".json")).isPresent())model=Identifier.fromNamespaceAndPath(NS,path);
            if(model==null)model=unique.get(k);
            if(model==null)return;
            var paper=BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("minecraft","paper"));if(paper==null)return;
            var stack=new ItemStack(paper);if(stack.isEmpty())return;
            stack.set(DataComponents.ITEM_MODEL,model);
            if(k.startsWith("enchanted "))stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);
            result[0]=stack;
        });return result[0];
    }
    static void report(String name,String source,ItemStack stack){
        String k=key(name), detail=source+(stack==null?"":" ("+stack.get(DataComponents.ITEM_MODEL)+")");
        if(detail.equals(reported.get(k)))return;
        reported.put(k,detail);while(reported.size()>128)reported.remove(reported.keySet().iterator().next());
        LoggerFactory.getLogger("skyblockmod/nexus").info("Nexus Gift icon: {} -> {}",name,detail);
    }
}
