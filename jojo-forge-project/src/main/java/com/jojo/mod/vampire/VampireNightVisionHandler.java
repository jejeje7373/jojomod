package com.jojo.mod.vampire;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

public final class VampireNightVisionHandler {
   private static final int NIGHT_VISION_DURATION_TICKS = 260;
   private static final int REFRESH_BELOW_TICKS = 220;
   private static final int AMPLIFIER = 0;

   private VampireNightVisionHandler() {
   }

   public static void tickNightVision(ServerPlayer player) {
      if (player != null && !player.level().isClientSide()) {
         if (!VampireData.isVampire(player)) {
            removeOnlyOurHiddenNightVision(player);
         } else {
            MobEffectInstance current = player.getEffect(MobEffects.NIGHT_VISION);
            if (current == null || isOurHiddenNightVision(current)) {
               if (current == null || current.getDuration() <= 220) {
                  player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, true, false, false));
               }
            }
         }
      }
   }

   private static void removeOnlyOurHiddenNightVision(ServerPlayer player) {
      MobEffectInstance current = player.getEffect(MobEffects.NIGHT_VISION);
      if (current != null && isOurHiddenNightVision(current)) {
         player.removeEffect(MobEffects.NIGHT_VISION);
      }
   }

   private static boolean isOurHiddenNightVision(MobEffectInstance effect) {
      return effect.getAmplifier() == 0 && effect.getDuration() <= 260 && effect.isAmbient() && !effect.isVisible() && !effect.showIcon();
   }
}
