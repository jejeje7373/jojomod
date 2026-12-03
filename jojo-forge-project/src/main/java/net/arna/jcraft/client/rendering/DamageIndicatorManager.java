package net.arna.jcraft.client.rendering;

import java.util.Map;
import java.util.WeakHashMap;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.common.entity.TrainingDummyEntity;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

public final class DamageIndicatorManager {
   private static final Map<TrainingDummyEntity, Integer> dummyPositionCounter = new WeakHashMap<>();

   public static void spawnDamageNumber(Entity entity, float damageAmount) {
      if (entity.level().isClientSide) {
         Level level = entity.level();
         int animationPos = 0;
         if (entity instanceof TrainingDummyEntity dummy) {
            animationPos = getNextNumberPos(dummy);
         }

         double x = entity.getX();
         double y = entity.getY() + (double)entity.getBbHeight() * 0.4;
         double z = entity.getZ();
         level.addParticle((ParticleOptions)JParticleTypeRegistry.DAMAGE_NUMBER.get(), x, y, z, (double)damageAmount, 0.0, (double)animationPos);
      }
   }

   private static int getNextNumberPos(TrainingDummyEntity dummy) {
      Integer current = dummyPositionCounter.get(dummy);
      if (current == null) {
         current = 0;
      }

      current = (current + 1) % 5;
      dummyPositionCounter.put(dummy, current);
      return current;
   }

   private DamageIndicatorManager() {
      throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
   }
}
