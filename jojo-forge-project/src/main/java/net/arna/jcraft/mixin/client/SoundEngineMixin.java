package net.arna.jcraft.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({SoundEngine.class})
public class SoundEngineMixin {
   @ModifyExpressionValue(
      method = {"play", "tickNonPaused"},
      at = {@At(
         value = "NEW",
         target = "(DDD)Lnet/minecraft/world/phys/Vec3;"
      )}
   )
   private Vec3 overrideSoundPositionOnPlay(Vec3 ogSoundPos) {
      Minecraft client = Minecraft.getInstance();
      Entity cam = client.getCameraEntity();
      StandEntity<?, ?> camStand = cam instanceof LivingEntity le ? JUtils.getStand(le) : null;
      if (camStand != null && camStand.isRemote() && !camStand.getType().is(JTagRegistry.CANT_HEAR)) {
         double camDist = cam.position().distanceToSqr(ogSoundPos);
         double standDist = camStand.position().distanceToSqr(ogSoundPos);
         if (camDist <= standDist) {
            return ogSoundPos;
         } else {
            Vec3 delta = ogSoundPos.subtract(camStand.position());
            return cam.position().add(delta);
         }
      } else {
         return ogSoundPos;
      }
   }
}
