package net.arna.jcraft.common.attack.moves.aerosmith;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

public class BulletHeatManager {
   private static final Map<BulletHeatManager.DimBlockPos, Integer> HEATED_BLOCKS = new HashMap<>();
   private static int tickCounter = 0;

   public static void heatBlock(Level level, BlockPos pos, int durationTicks) {
      if (!level.isClientSide()) {
         HEATED_BLOCKS.put(new BulletHeatManager.DimBlockPos(level, pos), durationTicks);
      }
   }

   public static boolean isHeated(Level level, BlockPos pos) {
      Integer remaining = HEATED_BLOCKS.get(new BulletHeatManager.DimBlockPos(level, pos));
      return remaining != null && remaining > 0;
   }

   public static void tick(ServerLevel level) {
      tickCounter++;
      HEATED_BLOCKS.entrySet()
         .removeIf(
            entry -> {
               int ticksRemaining = entry.getValue() - 1;
               if (ticksRemaining <= 0) {
                  return true;
               } else {
                  entry.setValue(ticksRemaining);
                  if (entry.getKey().level() != level) {
                     return false;
                  } else {
                     BlockPos heatedBlock = entry.getKey().pos();
                     if (tickCounter % 5 == 0) {
                        double smokeX = (double)heatedBlock.getX() + 0.5 + (level.random.nextDouble() - 0.5) * 0.8;
                        double smokeY = (double)heatedBlock.getY() + 1.0;
                        double smokeZ = (double)heatedBlock.getZ() + 0.5 + (level.random.nextDouble() - 0.5) * 0.8;
                        level.sendParticles(ParticleTypes.SMOKE, smokeX, smokeY, smokeZ, 1, 0.0, 0.05, 0.0, 0.02);
                     }

                     if (tickCounter % 20 == 0) {
                        level.getEntitiesOfClass(
                              LivingEntity.class,
                              new AABB(heatedBlock.above()).inflate(0.2, 0.1, 0.2),
                              entity -> entity.isAlive() && !entity.isSpectator() && !entity.fireImmune() && entity.onGround()
                           )
                           .forEach(entity -> entity.hurt(level.damageSources().hotFloor(), 1.0F));
                     }

                     return false;
                  }
               }
            }
         );
   }

   private static record DimBlockPos(Level level, BlockPos pos) {
   }
}
