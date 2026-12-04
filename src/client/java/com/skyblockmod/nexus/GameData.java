package com.skyblockmod.nexus;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Read-only client data. World reads belong on the client thread, never the renderer. */
public final class GameData {
    public record HeldItem(String name, int count) {}
    public record Snapshot(long session, long capturedNanos, double x, double y, double z,
                           float yaw, float pitch, HeldItem mainHand, HeldItem offHand) {}
    private static volatile Snapshot latest;
    private static ClientLevel lastLevel;
    private static long session;
    private static int ticks;
    private static boolean registered;
    private GameData() {}
    static void register(){
        if(registered)return;
        registered=true;
        ClientTickEvents.END_CLIENT_TICK.register(GameData::tick);
    }
    public static Snapshot latest(){return latest;}
    private static HeldItem hand(ItemStack stack){
        return stack.isEmpty()?new HeldItem("Empty",0):new HeldItem(stack.getHoverName().getString(),stack.getCount());
    }
    static void tick(Minecraft client){
        if(client.level!=lastLevel){lastLevel=client.level;session++;latest=null;ticks=0;}
        if(client.level==null||client.player==null){latest=null;ticks=0;return;}
        // Capture at 5 Hz (four ticks at normal client tick rate), not at frame rate.
        if(latest!=null&&++ticks<4)return;
        ticks=0;
        var player=client.player;
        latest=new Snapshot(session,System.nanoTime(),player.getX(),player.getY(),player.getZ(),player.getYRot(),player.getXRot(),
                hand(player.getItemInHand(InteractionHand.MAIN_HAND)),hand(player.getItemInHand(InteractionHand.OFF_HAND)));
    }
    /** Optional single-position lookup for future modules. Never requests chunks or searches the world. Call on client thread. */
    public static BlockState loadedBlock(Minecraft client, BlockPos pos){
        if(client.level==null||client.player==null||!client.level.isLoaded(pos))return null;
        return client.level.getBlockState(pos);
    }
}
