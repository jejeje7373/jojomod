package net.arna.jcraft.mixin;

import net.arna.jcraft.mixin_logic.EntityAddon;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BaseSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({BaseSpawner.class})
public class BaseSpawnerMixin {
   @Inject(
      method = {"lambda$serverTick$0(DDDLnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/entity/Entity;"},
      at = {@At("HEAD")}
   )
   private static void setMobFromSpawner(double d, double e, double f, Entity entity, CallbackInfoReturnable<Entity> cir) {
      ((EntityAddon)entity).jcraft$setFromSpawner();
   }
}
