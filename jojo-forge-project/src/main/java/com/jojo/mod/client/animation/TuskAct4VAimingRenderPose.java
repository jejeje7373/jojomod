package com.jojo.mod.client.animation;

import com.jojo.mod.client.stand.TuskAct4VTimeStopClientData;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderPlayerEvent.Post;
import net.minecraftforge.client.event.RenderPlayerEvent.Pre;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class TuskAct4VAimingRenderPose {
   private static final Map<Integer, TuskAct4VAimingRenderPose.SavedPose> SAVED = new HashMap<>();

   private TuskAct4VAimingRenderPose() {
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRenderPlayerPre(Pre event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer localPlayer = minecraft.player;
      Player renderedPlayer = event.getEntity();
      if (localPlayer != null
         && renderedPlayer == localPlayer
         && TuskAct4VTimeStopClientData.isLocalOwner()
         && !(TuskAct4VTimeStopClientData.getActiveAge(event.getPartialTick()) < (float)Math.max(1, TuskCombatHandler.ACT4_V_INTRO_TICKS))) {
         TuskAct4VAimingRenderPose.SavedPose stale = SAVED.remove(renderedPlayer.getId());
         if (stale != null) {
            stale.restore(renderedPlayer);
         }

         SAVED.put(renderedPlayer.getId(), TuskAct4VAimingRenderPose.SavedPose.capture(renderedPlayer));
         applyFramePose(renderedPlayer, localPlayer.getYRot(), localPlayer.getXRot());
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderPlayerPost(Post event) {
      Player player = event.getEntity();
      TuskAct4VAimingRenderPose.SavedPose saved = SAVED.remove(player.getId());
      if (saved != null) {
         saved.restore(player);
      }
   }

   private static void applyFramePose(Player player, float yaw, float pitch) {
      player.setYRot(yaw);
      player.yRotO = yaw;
      player.setXRot(pitch);
      player.xRotO = pitch;
      player.setYBodyRot(yaw);
      player.yBodyRotO = yaw;
      player.setYHeadRot(yaw);
      player.yHeadRotO = yaw;
   }

   private static record SavedPose(float yRot, float yRotO, float xRot, float xRotO, float yBodyRot, float yBodyRotO, float yHeadRot, float yHeadRotO) {
      private static TuskAct4VAimingRenderPose.SavedPose capture(Player player) {
         return new TuskAct4VAimingRenderPose.SavedPose(
            player.getYRot(), player.yRotO, player.getXRot(), player.xRotO, player.yBodyRot, player.yBodyRotO, player.yHeadRot, player.yHeadRotO
         );
      }

      private void restore(Player player) {
         player.setYRot(this.yRot);
         player.yRotO = this.yRotO;
         player.setXRot(this.xRot);
         player.xRotO = this.xRotO;
         player.setYBodyRot(this.yBodyRot);
         player.yBodyRotO = this.yBodyRotO;
         player.setYHeadRot(this.yHeadRot);
         player.yHeadRotO = this.yHeadRotO;
      }
   }
}
