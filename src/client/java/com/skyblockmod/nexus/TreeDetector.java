package com.skyblockmod.nexus;

import java.util.ArrayList;
import java.util.Comparator;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Bounded rolling search, restricted to private integrated worlds. */
final class TreeDetector {
    static final int MAX_READS=256, MAX_VISITS=512;
    record Target(int x,int y,int z) {}
    private static ClientLevel level;
    private static Target target;
    private static Target[] offsets = new Target[0];
    private static int index, range, ox,oy,oz,reads,offsetRange,activeMask,targetType;
    private static boolean scanning,registered;
    private static String status="Disabled";
    private TreeDetector(){}
    static void register(){
        if(registered)return;registered=true;
        ClientTickEvents.END_CLIENT_TICK.register(TreeDetector::tick);
        // This hook runs before LevelExtractor drains its per-frame gizmos.
        LevelExtractionEvents.AFTER_BLOCK_OUTLINE_EXTRACTION.register((context,hit)->DrawGuard.draw("tree world line",()->render(context)));
    }
    static boolean privateWorld(Minecraft mc){return mc.level!=null&&mc.player!=null&&mc.hasSingleplayerServer()&&mc.getSingleplayerServer()!=null&&!mc.getSingleplayerServer().isPublished();}
    static String status(){return status;}
    static Target target(){return target;}
    static int lastReads(){return reads;}
    private static void clear(){target=null;targetType=0;activeMask=0;scanning=false;level=null;}
    private static int offsetDistance(Target t){return t.x*t.x+t.y*t.y+t.z*t.z;}
    private static void start(double x,double y,double z,int r){
        range=r;ox=(int)Math.floor(x);oy=(int)Math.floor(y);oz=(int)Math.floor(z);
        if(offsetRange!=r){
            // Include the fractional player position and a small movement margin.
            int extent=r+2;var list=new ArrayList<Target>();
            for(int a=-extent;a<=extent;a++)for(int b=-extent;b<=extent;b++)for(int c=-extent;c<=extent;c++)
                if(a*a+b*b+c*c<=extent*extent)list.add(new Target(a,b,c));
            list.sort(Comparator.comparingInt(TreeDetector::offsetDistance));
            offsets=list.toArray(Target[]::new);offsetRange=r;
        }
        index=0;scanning=true;
    }
    private static double distance(Target t,double x,double y,double z){double dx=t.x+.5-x,dy=t.y+.5-y,dz=t.z+.5-z;return dx*dx+dy*dy+dz*dz;}
    private static BlockState read(Minecraft mc,int x,int y,int z){reads++;return GameData.loadedBlock(mc,new BlockPos(x,y,z));}
    private static int markerType(BlockState s){
        if(s==null)return 0;
        if(s.is(Blocks.WEEPING_VINES)||s.is(Blocks.WEEPING_VINES_PLANT))return 1;
        if(s.is(Blocks.AZALEA_LEAVES))return 2;
        if(s.is(Blocks.BIG_DRIPLEAF_STEM))return 4;
        return 0;
    }
    private static String treeName(int type){return switch(type){case 1->"Helix";case 2->"Fig";case 4->"Mangrove";default->"Unknown";};}
    static void tick(Minecraft mc){
        reads=0;
        if(!ModuleConfig.enabled(ModuleConfig.Module.TREE)){clear();status="Disabled";return;}
        if(!privateWorld(mc)){clear();status="Blocked outside private single-player";return;}
        int r=ModuleConfig.treeRange(),mask=ModuleConfig.treeMask();
        if(mask==0){clear();status="No tree types enabled";return;}
        if(level!=mc.level){clear();level=mc.level;}
        if(activeMask!=mask){activeMask=mask;scanning=false;}
        double x=mc.player.getX(),y=mc.player.getY(),z=mc.player.getZ();
        // A valid target survives movement, new sweeps and range changes.
        if(target!=null){
            int type=distance(target,x,y,z)>r*r?0:markerType(read(mc,target.x,target.y,target.z));
            if((type&mask)==0){target=null;targetType=0;}else targetType=type;
        }
        double movedX=x-(ox+.5),movedY=y-(oy+.5),movedZ=z-(oz+.5);
        // Finish ordinary walking sweeps rather than resetting on every small movement.
        // Recenter promptly on a large displacement or a changed range.
        if(!scanning||range!=r||movedX*movedX+movedY*movedY+movedZ*movedZ>r*r)start(x,y,z,r);
        double nearest=target==null?r*r:distance(target,x,y,z);
        int visits=0;
        while(index<offsets.length&&visits++<MAX_VISITS&&reads<MAX_READS){
            Target offset=offsets[index++];int tx=ox+offset.x,ty=oy+offset.y,tz=oz+offset.z;
            double dx=tx+.5-x,dy=ty+.5-y,dz=tz+.5-z,d=dx*dx+dy*dy+dz*dz;
            // Evaluate distance relative to the current player, never the old sweep origin.
            if(d>nearest)continue;
            int type=markerType(read(mc,tx,ty,tz));if((type&mask)==0)continue;
            // Publish immediately. Do not wait for the whole search to finish.
            target=new Target(tx,ty,tz);targetType=type;nearest=d;
        }
        if(index>=offsets.length)scanning=false;
        status=target!=null?treeName(targetType)+" marker found":scanning?"Searching enabled tree types...":"No enabled tree markers in range";
    }
    /** A single depth-tested world-space segment, with an interpolated player origin. */
    private static void render(LevelExtractionContext context){
        Minecraft mc=Minecraft.getInstance();Target t=target;
        if(!ModuleConfig.enabled(ModuleConfig.Module.TREE)||!privateWorld(mc)||mc.gui.screen()!=null||level!=mc.level||context.level()!=level||t==null||(targetType&ModuleConfig.treeMask())==0)return;
        if(distance(t,mc.player.getX(),mc.player.getY(),mc.player.getZ())>Math.pow(ModuleConfig.treeRange(),2))return;
        var camera=context.camera();if(!camera.isInitialized())return;
        // Anchor to the player's interpolated feet, not the camera direction.
        // Turning the camera now changes only the perspective of the world line.
        Vec3 pos=mc.player.getPosition(camera.getCameraEntityPartialTicks(context.deltaTracker()));
        var theme=Nexus.theme();
        Vec3 start=new Vec3(pos.x,pos.y+theme.treeLineStartHeight,pos.z);
        Vec3 end=new Vec3(t.x+.5,t.y+.5,t.z+.5);
        try(var collection=mc.levelExtractor.collectPerFrameMainThreadGizmos()){
            Gizmos.line(start,end,Nexus.color(theme.treeLineColor),(float)theme.treeLineWidth);
        }
    }
}
