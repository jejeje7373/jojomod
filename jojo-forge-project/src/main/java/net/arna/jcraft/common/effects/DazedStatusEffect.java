package net.arna.jcraft.common.effects;

import java.util.Objects;
import java.util.UUID;
import net.arna.jcraft.common.tickable.JEnemies;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public class DazedStatusEffect extends MobEffect {
   private static final UUID slowUUID = UUID.fromString("778B48FC-485B-5BA7-58C7-E0D755CE354D");

   public DazedStatusEffect() {
      super(MobEffectCategory.NEUTRAL, 4473924);
      this.addAttributeModifier(Attributes.ATTACK_DAMAGE, "FE04CA6A-A3D1-E22B-CB00-EDA6A853F90E", -1.0, Operation.MULTIPLY_BASE)
         .addAttributeModifier(Attributes.ATTACK_SPEED, "CB402E34-0AAC-383B-B26B-B253430DEEEA", -1.0, Operation.MULTIPLY_TOTAL)
         .addAttributeModifier(Attributes.MOVEMENT_SPEED, "778B48FC-485B-5BA7-58C7-E0D755CE354D", 0.0, Operation.MULTIPLY_TOTAL)
         .addAttributeModifier(Attributes.FLYING_SPEED, "516B532C-D1D9-C3A0-8970-A2C0A38CC452", 0.0, Operation.MULTIPLY_TOTAL);
   }

   public boolean isDurationEffectTick(int duration, int amplifier) {
      return true;
   }

   public static boolean canBeComboBroken(int amplifier) {
      return switch (amplifier) {
         case 1, 3, 4 -> true;
         default -> false;
      };
   }

   public void applyEffectTick(LivingEntity entity, int amplifier) {
      Vec3 eVel = entity.getDeltaMovement();
      double yVel = eVel.y;
      double horizontalMult = 0.4;
      if (amplifier < 2) {
         yVel = Mth.clamp(yVel, -0.5, 0.5);
         horizontalMult = 0.8;
      } else if (amplifier == 3) {
         horizontalMult = 1.0;
      }

      entity.setDeltaMovement(eVel.x * horizontalMult, yVel, eVel.z * horizontalMult);
      if (entity instanceof Player player && !player.isCreative() && !player.isSpectator()) {
         player.getAbilities().flying = false;
      }

      if (amplifier != 2) {
         if (entity instanceof Mob mob) {
            if (JEnemies.contains(mob)) {
               return;
            }

            mob.setTarget(null);
            mob.setAggressive(false);
         }
      }
   }

   public double getAttributeModifierValue(int amplifier, AttributeModifier modifier) {
      if (Objects.equals(modifier.getId(), slowUUID)) {
         return switch (amplifier) {
            case 0, 1, 3 -> -1.0;
            default -> 0.0;
            case 4 -> -0.25;
         };
      } else {
         return super.getAttributeModifierValue(amplifier, modifier);
      }
   }
}
