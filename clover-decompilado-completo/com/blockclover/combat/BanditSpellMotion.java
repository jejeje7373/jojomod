package com.blockclover.combat;

import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.motion.BanditStepMotion;
import com.blockclover.network.CastStartPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

public final class BanditSpellMotion {
   private BanditSpellMotion() {
   }

   public static boolean isStep(String move) {
      return move.equals("bandit_lightning_step") || move.equals("bandit_wind_step");
   }

   public static boolean safe(LivingEntity caster, String move, Vec3 aim) {
      Vec3 retreat = caster.position().subtract(aim).multiply(1.0, 0.0, 1.0).normalize();
      int distance = move.equals("bandit_lightning_step") ? 6 : 5;
      if (retreat.lengthSqr() < 0.99) {
         return false;
      } else {
         for (int i = 1; i <= 2 * distance; i++) {
            Vec3 offset = retreat.scale(i * 0.5);
            Vec3 foot = caster.position().add(offset);
            BlockPos floor = BlockPos.containing(foot.add(0.0, -0.05, 0.0));
            if (!caster.level().isLoaded(floor)
               || !caster.level().getWorldBorder().isWithinBounds(floor)
               || caster.level().getBlockState(floor).getCollisionShape(caster.level(), floor).isEmpty()
               || !caster.level().noCollision(caster, caster.getBoundingBox().move(offset))) {
               return false;
            }
         }

         return true;
      }
   }

   public static void step(LivingEntity caster, CastStartPayload cast, CloverGrimoires.Move move, int age) {
      boolean lightning = move.id().equals("bandit_lightning_step");
      int distance = lightning ? 6 : 5;
      double u = Math.clamp((double)(age - move.launchTick()) / (move.impactTick() - move.launchTick()), 0.0, 1.0);
      Vec3 retreat = cast.origin().subtract(cast.aim()).multiply(1.0, 0.0, 1.0).normalize();
      Vec3 at = cast.origin()
         .add(retreat.scale(distance * BanditStepMotion.progress(age, lightning)))
         .add(0.0, lightning ? 0.0 : 0.3 * Math.sin(Math.PI * u), 0.0);
      Vec3 delta = at.subtract(caster.position());
      if (!(delta.lengthSqr() > 6.25)) {
         caster.setDeltaMovement(Vec3.ZERO);
         caster.move(MoverType.SELF, delta);
         caster.hurtMarked = true;
      }
   }
}
