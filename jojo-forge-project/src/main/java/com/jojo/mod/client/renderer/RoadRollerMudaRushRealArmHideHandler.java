package com.jojo.mod.client.renderer;

import com.jojo.mod.client.renderer.layer.RoadRollerMudaRushPlayerArmLayer;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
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
public final class RoadRollerMudaRushRealArmHideHandler {
   private static final Map<Integer, RoadRollerMudaRushRealArmHideHandler.SavedVisibility> SAVED = new HashMap<>();

   private RoadRollerMudaRushRealArmHideHandler() {
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onRenderPlayerPre(Pre event) {
      if (event.getEntity() instanceof AbstractClientPlayer player) {
         PlayerModel var5 = (PlayerModel)event.getRenderer().getModel();
         RoadRollerMudaRushRealArmHideHandler.SavedVisibility stale = SAVED.remove(player.getId());
         if (stale != null) {
            stale.restore(var5);
         }

         float age = RoadRollerMudaRushPlayerArmLayer.getRoadRollerSequenceAge(player, event.getPartialTick());
         if (RoadRollerMudaRushPlayerArmLayer.isMudaRushAge(age)) {
            SAVED.put(player.getId(), RoadRollerMudaRushRealArmHideHandler.SavedVisibility.capture(var5));
            var5.rightArm.visible = false;
            var5.leftArm.visible = false;
            var5.rightSleeve.visible = false;
            var5.leftSleeve.visible = false;
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderPlayerPost(Post event) {
      if (event.getEntity() instanceof AbstractClientPlayer player) {
         RoadRollerMudaRushRealArmHideHandler.SavedVisibility saved = SAVED.remove(player.getId());
         if (saved != null) {
            PlayerModel<AbstractClientPlayer> model = (PlayerModel<AbstractClientPlayer>)event.getRenderer().getModel();
            saved.restore(model);
         }
      }
   }

   private static record SavedVisibility(boolean rightArm, boolean leftArm, boolean rightSleeve, boolean leftSleeve) {
      private static RoadRollerMudaRushRealArmHideHandler.SavedVisibility capture(PlayerModel<AbstractClientPlayer> model) {
         return new RoadRollerMudaRushRealArmHideHandler.SavedVisibility(
            model.rightArm.visible, model.leftArm.visible, model.rightSleeve.visible, model.leftSleeve.visible
         );
      }

      private void restore(PlayerModel<AbstractClientPlayer> model) {
         model.rightArm.visible = this.rightArm;
         model.leftArm.visible = this.leftArm;
         model.rightSleeve.visible = this.rightSleeve;
         model.leftSleeve.visible = this.leftSleeve;
      }
   }
}
