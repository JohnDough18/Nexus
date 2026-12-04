package com.skyblockmod.nexus;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.slf4j.LoggerFactory;

/** Client-thread circuit breakers for optional drawings. Do not catch fatal VM errors. */
final class DrawGuard {
    private static final java.util.Set<String> failed=ConcurrentHashMap.newKeySet();
    private record ResourceCheck(long until,boolean present){}
    private static final java.util.Map<Identifier,ResourceCheck> resources=new ConcurrentHashMap<>();
    private DrawGuard(){}
    static boolean draw(String part,Runnable work){
        if(failed.contains(part))return false;
        try{work.run();return true;}
        catch(RuntimeException | LinkageError e){
            if(failed.add(part))LoggerFactory.getLogger("skyblockmod/nexus").warn("Nexus drawing disabled until retry: "+part,e);
            return false;
        }
    }
    static boolean available(String part,Identifier id,int width,int height){
        if(failed.contains(part))return false;
        long now=System.nanoTime();ResourceCheck old=resources.get(id);
        if(old!=null&&now<old.until())return old.present();
        return draw(part,()->{
            var resource=Minecraft.getInstance().getResourceManager().getResource(id).orElseThrow(()->new IllegalStateException("Missing texture: "+id));
            // Check the PNG header, not the whole image. An older or incompatible
            // resource-pack override must not produce invalid atlas coordinates.
            try(var input=new DataInputStream(resource.open())){
                if(input.readLong()!=0x89504E470D0A1A0AL||input.readInt()!=13||input.readInt()!=0x49484452||input.readInt()!=width||input.readInt()!=height)
                    throw new IllegalStateException("Unexpected texture format or dimensions: "+id);
            }catch(IOException e){throw new IllegalStateException("Cannot read texture: "+id,e);}
            resources.put(id,new ResourceCheck(now+5_000_000_000L,true));
        });
    }
    static boolean healthy(String part){return !failed.contains(part);}
    static void retry(){failed.clear();resources.clear();}
}
