package com.blockclover.mixin;

import com.blockclover.client.world.CloverDungeonActorLight;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({EntityRenderer.class})
abstract class DungeonActorLightMixin {
   @ModifyReturnValue(
      method = {"getPackedLightCoords"},
      at = {@At("RETURN")}
   )
   private int blockclover$dungeonLight(int original, Entity entity, float partialTick) {
      return CloverDungeonActorLight.forEntity(entity, partialTick, original);
   }
}
