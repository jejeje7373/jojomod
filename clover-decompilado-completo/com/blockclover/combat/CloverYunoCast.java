package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverYunoKit;
import com.blockclover.magic.YunoSkillRules;
import com.blockclover.network.CastStartPayload;
import com.blockclover.skill.CloverSkills;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CloverYunoCast {
   private static final Identifier SPEED = BlockClover.id("yuno_cast_speed");
   private final LivingEntity caster;
   private final CastStartPayload opening;
   private final YunoSkillRules.Resolved resolved;
   @Nullable
   public final YunoBarrage barrage;
   @Nullable
   public final YunoCrescents crescents;
   private double speed = 1.0;
   @Nullable
   private Vec3 planted;
   private boolean hawkLanded;

   public CloverYunoCast(LivingEntity caster, CastStartPayload opening, int launch) {
      this.caster = caster;
      this.opening = opening;
      this.resolved = CloverYunoCombat.resolvedForCast(caster, opening.startTick());
      CloverYunoCombat.onCastStart(caster, opening.moveId(), opening.startTick(), this.resolved);
      this.barrage = "yuno_wind_blades_shower".equals(opening.moveId()) ? new YunoBarrage(caster, opening, launch) : null;
      this.crescents = "yuno_crescent_kamaitachi".equals(opening.moveId()) ? new YunoCrescents(caster, opening, launch, this.resolved) : null;
      this.move(0);
   }

   public void move(int age) {
      boolean present = !(this.caster instanceof ServerPlayer player && !"yuno".equals(CloverSkills.equippedBookId(player)));
      boolean canUseCastWalk = present && !this.resolved.isEmpty() && !Binds.isBound(this.caster) && !HitStun.isStunned(this.caster);
      double factor = canUseCastWalk ? CloverYunoKit.speed(this.opening.moveId(), (double)age, this.resolved) : CloverYunoKit.speed(this.opening.moveId(), age);
      if (factor != this.speed) {
         AttributeInstance attribute = this.caster.getAttribute(Attributes.MOVEMENT_SPEED);
         if (attribute != null) {
            if (factor == 1.0) {
               attribute.removeModifier(SPEED);
            } else {
               attribute.addOrUpdateTransientModifier(new AttributeModifier(SPEED, factor - 1.0, Operation.ADD_MULTIPLIED_TOTAL));
            }
         }

         this.speed = factor;
      }

      if ("yuno_swift_white_hawk".equals(this.opening.moveId()) && !this.hawkLanded && age >= 56) {
         this.hawkLanded = true;
         if (this.planted != null && this.caster.getY() > this.planted.y && this.caster.getY() - this.planted.y <= 0.15) {
            double oldY = this.caster.getY();
            this.caster.move(MoverType.SELF, new Vec3(0.0, this.planted.y - oldY, 0.0));
            if (this.caster instanceof ServerPlayer playerx && Math.abs(this.caster.getY() - oldY) > 0.002) {
               playerx.connection.teleport(new PositionMoveRotation(this.caster.position(), Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.X_ROT, Relative.Y_ROT));
            }
         }
      }

      boolean hawk = "yuno_swift_white_hawk".equals(this.opening.moveId());
      if (factor >= 1.0 && hawk && this.planted != null && age < 56) {
         double dy = this.planted.y + CloverYunoKit.hawkLift(age) - this.caster.getY();
         if (dy < 0.0) {
            this.caster.move(MoverType.SELF, new Vec3(0.0, dy, 0.0));
            if (this.caster instanceof ServerPlayer playerx) {
               playerx.connection
                  .teleport(
                     new PositionMoveRotation(new Vec3(0.0, this.caster.getY(), 0.0), Vec3.ZERO, 0.0F, 0.0F),
                     Set.of(Relative.X, Relative.Z, Relative.X_ROT, Relative.Y_ROT)
                  );
            }

            this.caster.resetFallDistance();
         }
      } else if (factor >= 1.0) {
         this.planted = null;
         if (canUseCastWalk && CloverYunoKit.sprintLocked(this.opening.moveId(), age, this.resolved)) {
            this.caster.setSprinting(false);
         }
      } else {
         this.caster.setSprinting(false);
         this.caster.setJumping(false);
         if (!(factor > 0.0)) {
            if (this.planted == null) {
               this.planted = this.caster.position();
            }

            CloverMagnaCombat.hold(this.caster, this.planted, 0.0, !"yuno_swift_white_hawk".equals(this.opening.moveId()));
            if ("yuno_swift_white_hawk".equals(this.opening.moveId())) {
               double dy = this.planted.y + CloverYunoKit.hawkLift(age) - this.caster.getY();
               double oldY = this.caster.getY();
               this.caster.move(MoverType.SELF, new Vec3(0.0, dy, 0.0));
               if (this.caster instanceof ServerPlayer playerx && Math.abs(this.caster.getY() - oldY) > 0.002) {
                  playerx.connection.teleport(new PositionMoveRotation(this.caster.position(), Vec3.ZERO, 0.0F, 0.0F), Set.of(Relative.X_ROT, Relative.Y_ROT));
               }

               this.caster.setDeltaMovement(Vec3.ZERO);
               this.caster.resetFallDistance();
            }
         }
      }
   }

   public int launchTick(int authored) {
      return "yuno_towering_tornado".equals(this.opening.moveId())
         ? authored - YunoSkillRules.tornadoEruptEarlier(this.resolved, !CloverYunoCombat.suspended(this.caster))
         : authored;
   }

   public boolean locksJump(long age) {
      return !CloverYunoCombat.suspended(this.caster) && !this.resolved.isEmpty()
         ? CloverYunoKit.jumpLocked(this.opening.moveId(), age, this.resolved)
         : CloverYunoKit.speed(this.opening.moveId(), age) < 1.0;
   }

   public void close() {
      AttributeInstance attribute = this.caster.getAttribute(Attributes.MOVEMENT_SPEED);
      if (attribute != null) {
         attribute.removeModifier(SPEED);
      }

      CloverYunoCombat.onCastClose(this.caster, this.opening.startTick());
   }

   public static boolean rejectPredictedJump(ServerPlayer player, Vec3 target) {
      if (CloverCastService.locksWindJump(player)
         && !(player.getDeltaMovement().y > 1.0E-5)
         && !player.getAbilities().flying
         && !player.isInWater()
         && !player.isInLava()
         && !player.onClimbable()
         && !player.hasEffect(MobEffects.LEVITATION)) {
         Vec3 delta = target.subtract(player.position());
         if (delta.y <= 0.0) {
            return false;
         } else {
            if (delta.y <= player.maxUpStep() + 0.001) {
               AABB box = player.getBoundingBox().move(delta);
               AABB sole = new AABB(box.minX + 0.001, box.minY - 0.015, box.minZ + 0.001, box.maxX - 0.001, box.minY + 0.001, box.maxZ - 0.001);
               if (player.level().getBlockCollisions(player, sole).iterator().hasNext()) {
                  return false;
               }
            }

            return true;
         }
      } else {
         return false;
      }
   }
}
