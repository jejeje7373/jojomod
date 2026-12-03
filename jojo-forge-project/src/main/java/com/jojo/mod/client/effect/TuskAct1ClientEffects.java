package com.jojo.mod.client.effect;

import com.jojo.mod.client.key.ModKeyMappings;
import com.jojo.mod.client.stand.StandClientState;
import com.jojo.mod.client.stand.TuskClientData;
import com.jojo.mod.client.vampire.VampireClientData;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.entity.TuskStandEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.ViewportEvent.ComputeFov;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class TuskAct1ClientEffects {
   public static final double AIM_FOV_REDUCTION = 20.0;
   private static final float AIM_FOV_STEP = 0.16666667F;
   private static float previousAimFovProgress;
   private static float aimFovProgress;

   private TuskAct1ClientEffects() {
   }

   @SubscribeEvent(
      priority = EventPriority.LOW
   )
   public static void onComputeFov(ComputeFov event) {
      float progress = (float)Mth.lerp(event.getPartialTick(), (double)previousAimFovProgress, (double)aimFovProgress);
      if (!(progress <= 0.0F)) {
         float smoothProgress = progress * progress * (3.0F - 2.0F * progress);
         event.setFOV(Math.max(1.0, event.getFOV() - 20.0 * (double)smoothProgress));
      }
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   public static void onMovementInput(MovementInputUpdateEvent event) {
      Minecraft minecraft = Minecraft.getInstance();
      LocalPlayer player = minecraft.player;
      if (player != null && !player.isPassenger() && isLocalSharedNailAimActive(minecraft)) {
         event.getInput().forwardImpulse *= 0.38F;
         event.getInput().leftImpulse *= 0.38F;
      }
   }

   @SubscribeEvent
   public static void onClientTick(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         Minecraft minecraft = Minecraft.getInstance();
         if (minecraft.player != null && minecraft.level != null) {
            boolean aiming = isLocalSharedNailAimActive(minecraft);
            previousAimFovProgress = aimFovProgress;
            aimFovProgress = Mth.clamp(aimFovProgress + (aiming ? 0.16666667F : -0.16666667F), 0.0F, 1.0F);
            if (aiming) {
               LocalPlayer player = minecraft.player;
               if (!player.isPassenger()) {
                  player.setYBodyRot(player.getYRot());
                  player.yBodyRotO = player.getYRot();
               }
            }
         } else {
            previousAimFovProgress = 0.0F;
            aimFovProgress = 0.0F;
         }
      }
   }

   public static boolean isLocalAct1AimActive(Minecraft minecraft) {
      return hasLocalTuskAimContext(minecraft) && TuskClientData.getCurrentAct() == 1 ? isAimSlotDownAndReady(1) || isAimSlotDownAndReady(2) : false;
   }

   public static boolean isLocalSharedArmAimActive(Minecraft minecraft) {
      if (!hasLocalTuskAimContext(minecraft)) {
         return false;
      } else {
         return switch (TuskClientData.getCurrentAct()) {
            case 1, 2 -> isAimSlotDownAndReady(1) || isAimSlotDownAndReady(2);
            case 3 -> isAimSlotDownAndReady(1);
            case 4 -> isAimSlotDownAndReady(1) || isAimSlotDownAndReady(2);
            default -> false;
         };
      }
   }

   private static boolean isLocalSharedNailAimActive(Minecraft minecraft) {
      return isLocalSharedArmAimActive(minecraft);
   }

   private static boolean hasLocalTuskAimContext(Minecraft minecraft) {
      return minecraft != null
            && minecraft.player != null
            && minecraft.level != null
            && minecraft.screen == null
            && TuskClientData.isOwned()
            && TuskClientData.getTotalNails() > 0
            && VampireClientData.isCombatMode()
            && StandClientState.getLocalStand() instanceof TuskStandEntity stand
            && stand.getActionState() != StandActionState.DESUMMONING
         ? !stand.isVisuallyHidden() || TuskClientData.getCurrentAct() == 4 && ModKeyMappings.POWER_SKILL_2.isDown()
         : false;
   }

   private static boolean isAimSlotDownAndReady(int slot) {
      boolean down = switch (slot) {
         case 1 -> ModKeyMappings.POWER_SKILL_1.isDown();
         case 2 -> ModKeyMappings.POWER_SKILL_2.isDown();
         case 3 -> ModKeyMappings.POWER_SKILL_3.isDown();
         default -> false;
      };
      return down && TuskClientData.getCooldownTicks(slot) <= 0;
   }
}
