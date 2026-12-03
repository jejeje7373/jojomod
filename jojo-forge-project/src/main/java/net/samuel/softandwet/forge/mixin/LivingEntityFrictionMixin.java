package net.samuel.softandwet.forge.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.samuel.softandwet.registry.SoftAndWetRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({LivingEntity.class})
public abstract class LivingEntityFrictionMixin {
   @Redirect(
      method = {"travel"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/block/state/BlockState;getFriction(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;)F",
         remap = false
      )
   )
   private float saw$iceFriction(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
      return ((LivingEntity)(Object)this).hasEffect((MobEffect)SoftAndWetRegistries.FRICTIONLESS.get()) ? 1.098901F : state.getFriction(level, pos, entity);
   }
}
