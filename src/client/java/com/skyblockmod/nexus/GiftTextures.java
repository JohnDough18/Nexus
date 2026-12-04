package com.skyblockmod.nexus;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.DataInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.slf4j.LoggerFactory;

/** Alpha-aware pixel-run drawing of unambiguous, static flat textures from the loaded pack.
 * Complex, tinted, multilayer and animated models continue through vanilla item rendering. */
final class GiftTextures {
    record Texture(Identifier id,int width,int height,GiftPixels.Image pixels){}
    private static final LinkedHashMap<Identifier,Optional<Texture>> cache=new LinkedHashMap<>(32,.75f,true);
    private static Object manager;
    private static long expires;
    static void reset(){cache.clear();manager=null;expires=0;}
    static Texture resolve(ItemStack stack){
        if(stack==null||stack.isEmpty())return null;
        Identifier id=stack.get(DataComponents.ITEM_MODEL);
        if(id==null||!id.getNamespace().equals("hypixel_skyblock"))return null;
        var rm=Minecraft.getInstance().getResourceManager();long now=System.nanoTime();
        if(manager!=rm||now>=expires){cache.clear();manager=rm;expires=now+10_000_000_000L;}
        var existing=cache.get(id);if(existing!=null)return existing.orElse(null);
        Texture result=null;
        try{result=load(id);}catch(java.io.IOException|RuntimeException ignored){/* fall back to the item model */}
        cache.put(id,Optional.ofNullable(result));while(cache.size()>128)cache.remove(cache.keySet().iterator().next());
        LoggerFactory.getLogger("skyblockmod/nexus").info("Nexus Gift texture: {} -> {}",id,result==null?"vanilla model path":result.id());
        return result;
    }
    private static Identifier path(String id,String prefix,String suffix){
        if(id==null||id.isBlank()||id.contains(".."))return null;
        int split=id.indexOf(':');String ns=split<0?"minecraft":id.substring(0,split),p=split<0?id:id.substring(split+1);
        if(!ns.matches("[a-z0-9_.-]+")||!p.matches("[a-z0-9_./-]+")||p.startsWith("/"))return null;
        return Identifier.fromNamespaceAndPath(ns,prefix+p+suffix);
    }
    private static JsonObject json(Identifier id)throws java.io.IOException{
        if(id==null)return null;var res=Minecraft.getInstance().getResourceManager().getResource(id);if(res.isEmpty())return null;
        try(var reader=new InputStreamReader(res.get().open(),StandardCharsets.UTF_8)){var value=JsonParser.parseReader(reader);return value.isJsonObject()?value.getAsJsonObject():null;}
    }
    static String string(JsonObject obj,String key){if(obj==null)return null;var v=obj.get(key);return v!=null&&v.isJsonPrimitive()&&v.getAsJsonPrimitive().isString()?v.getAsString():null;}
    static String modelPath(JsonObject definition){
        if(definition==null||!definition.has("model")||!definition.get("model").isJsonObject())return null;
        var m=definition.getAsJsonObject("model");String type=string(m,"type");
        if(!"minecraft:model".equals(type)&&!"model".equals(type))return null;
        if(m.has("tints")&&(!m.get("tints").isJsonArray()||m.getAsJsonArray("tints").size()!=0))return null;
        return string(m,"model");
    }
    static String layer(JsonObject model){
        if(model==null||model.has("elements")||model.has("display")||!model.has("textures")||!model.get("textures").isJsonObject())return null;
        String parent=string(model,"parent");if(!"item/generated".equals(parent)&&!"minecraft:item/generated".equals(parent))return null;
        var textures=model.getAsJsonObject("textures");
        for(String name:textures.keySet())if(!name.equals("layer0")&&!name.equals("particle"))return null;
        return string(textures,"layer0");
    }
    private static Texture load(Identifier id)throws java.io.IOException{
        var definition=json(Identifier.fromNamespaceAndPath(id.getNamespace(),"items/"+id.getPath()+".json"));
        String model=modelPath(definition);var modelJson=json(path(model,"models/",".json"));String layer=layer(modelJson);
        Identifier png=path(layer,"textures/",".png");if(png==null)return null;
        var rm=Minecraft.getInstance().getResourceManager();var resource=rm.getResource(png);if(resource.isEmpty()||rm.getResource(Identifier.fromNamespaceAndPath(png.getNamespace(),png.getPath()+".mcmeta")).isPresent())return null;
        try(var stream=new DataInputStream(resource.get().open())){
            if(stream.readLong()!=0x89504E470D0A1A0AL||stream.readInt()!=13||stream.readInt()!=0x49484452)return null;
            int w=stream.readInt(),h=stream.readInt();if(w<1||h<1||w>1024||h>1024)return null;
            GiftPixels.Image pixels=null;
            // Reopen from byte zero; validate dimensions before decoding, and cache only bounded runs.
            try(var data=resource.get().open()){
                var image=javax.imageio.ImageIO.read(data);
                if(image!=null&&image.getWidth()==w&&image.getHeight()==h)pixels=GiftPixels.from(image);
            }catch(java.io.IOException|RuntimeException ignored){/* retain direct blit fallback */}
            if(pixels!=null&&pixels.visiblePixels()==0){
                LoggerFactory.getLogger("skyblockmod/nexus").info("Nexus Gift pixels: {} contains no visible sampled pixels; using item model",png);
                return null;
            }
            LoggerFactory.getLogger("skyblockmod/nexus").info("Nexus Gift pixels: {} PNG {}x{} -> {}",png,w,h,pixels==null?"decode unavailable; direct blit fallback":pixels.visiblePixels()+" visible pixels, "+pixels.runs().size()+" runs at "+pixels.width()+"x"+pixels.height());
            return new Texture(png,w,h,pixels);
        }
    }
    static boolean draw(GuiGraphicsExtractor g,Texture texture,int cx,int cy,int size,double alpha){
        if(texture==null||size<1||alpha<=.02)return false;
        double factor=size/(double)Math.max(texture.width,texture.height);
        int w=Math.max(1,(int)Math.round(texture.width*factor)),h=Math.max(1,(int)Math.round(texture.height*factor));
        // Draw at the same local coordinates as the present, without deferred item or texture rendering.
        var image=texture.pixels();
        if(image!=null&&!image.runs().isEmpty()&&DrawGuard.draw("gift pixel icon",()->{
            g.nextStratum();var pose=g.pose();pose.pushMatrix();
            try{
                pose.translate(cx-w/2f,cy-h/2f);pose.scale(w/(float)image.width(),h/(float)image.height());
                for(var run:image.runs()){
                    int color=GiftPixels.fade(run.argb(),alpha);
                    if((color>>>24)!=0)g.fill(run.x0(),run.y(),run.x1(),run.y()+1,color);
                }
            }finally{pose.popMatrix();}
        }))return true;
        return DrawGuard.draw("gift direct texture",()->{
            g.nextStratum();g.blit(RenderPipelines.GUI_TEXTURED,texture.id,cx-w/2,cy-h/2,0,0,w,h,texture.width,texture.height,texture.width,texture.height,HudArt.alpha(0xffffff,alpha));
        });
    }
}
