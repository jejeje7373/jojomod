package com.blockclover.appearance;

import com.blockclover.BlockClover;
import com.blockclover.stats.CloverStats;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;

public final class RaceLooks {
   public static final Identifier SCALE_MODIFIER = BlockClover.id("race_scale");

   private RaceLooks() {
   }

   public static void applyScale(ServerPlayer player) {
      AttributeInstance scale = player.getAttribute(Attributes.SCALE);
      if (scale != null) {
         double s = RaceLookRules.scale(RaceLookRules.get(), CloverStats.stats(player).race());
         if (s == 1.0) {
            scale.removeModifier(SCALE_MODIFIER);
         } else {
            AttributeModifier current = scale.getModifier(SCALE_MODIFIER);
            if (current == null || current.amount() != s - 1.0) {
               scale.addOrUpdateTransientModifier(new AttributeModifier(SCALE_MODIFIER, s - 1.0, Operation.ADD_MULTIPLIED_TOTAL));
            }
         }
      }
   }
}
