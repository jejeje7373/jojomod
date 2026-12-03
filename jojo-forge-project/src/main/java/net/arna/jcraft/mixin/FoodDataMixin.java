package net.arna.jcraft.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin({FoodData.class})
public class FoodDataMixin {
   @Unique
   private final Map<UUID, Integer> jcraft$healCounter = new HashMap<>();

   @WrapOperation(
      method = {"tick(Lnet/minecraft/world/entity/player/Player;)V"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/player/Player;heal(F)V"
      )}
   )
   private void jcraft$increaseHealCounter(Player instance, float v, Operation<Void> original) {
      original.call(new Object[]{instance, v});
      this.jcraft$healCounter.put(instance.getUUID(), 1 + this.jcraft$healCounter.getOrDefault(instance.getUUID(), 0));
   }

   @ModifyConstant(
      method = {"tick(Lnet/minecraft/world/entity/player/Player;)V"},
      constant = {@Constant(
         intValue = 10,
         ordinal = 0
      )}
   )
   public int jcraft$reduceFastFoodRegen(int constant, @Local(argsOnly = true) Player player) {
      return this.jcraft$reduceFoodRegen(constant, player);
   }

   @ModifyConstant(
      method = {"tick(Lnet/minecraft/world/entity/player/Player;)V"},
      constant = {@Constant(
         intValue = 80,
         ordinal = 0
      )}
   )
   public int jcraft$reduceSlowFoodRegen(int constant, @Local(argsOnly = true) Player player) {
      return this.jcraft$reduceFoodRegen(constant, player);
   }

   @Unique
   private int jcraft$reduceFoodRegen(int constant, Player player) {
      MobEffectInstance exhaustion = player.getEffect((MobEffect)JStatusRegistry.EXHAUSTION.get());
      if (exhaustion != null) {
         int heals = this.jcraft$healCounter.getOrDefault(player.getUUID(), 0);
         if (heals % 4 > exhaustion.getAmplifier()) {
            return constant;
         } else if (exhaustion.getAmplifier() == 0) {
            return constant * 2;
         } else if (exhaustion.getAmplifier() == 1) {
            return constant * 3;
         } else {
            return exhaustion.getAmplifier() == 2 ? constant * 4 : 2147483647;
         }
      } else {
         return constant;
      }
   }
}
