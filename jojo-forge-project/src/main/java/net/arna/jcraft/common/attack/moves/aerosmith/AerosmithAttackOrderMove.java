package net.arna.jcraft.common.attack.moves.aerosmith;

import com.mojang.datafixers.Products.P3;
import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import it.unimi.dsi.fastutil.objects.Object2IntMap.Entry;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.client.particle.LockOnParticle;
import net.arna.jcraft.common.attack.core.data.BaseMoveExtras;
import net.arna.jcraft.common.entity.stand.AerosmithEntity;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class AerosmithAttackOrderMove extends AbstractMove<AerosmithAttackOrderMove, AerosmithEntity> {
   private float range;
   @Nullable
   private LivingEntity currentTarget = null;
   private int lockedHitCount = 0;
   private Vec3 lastFlyTarget = Vec3.ZERO;
   private AerosmithEntity.FlyState lastFlyState = AerosmithEntity.FlyState.RETURN;

   public AerosmithAttackOrderMove(int cooldown, float range) {
      super(cooldown, 0, 0, 0.0F);
      this.withRange(range);
   }

   public AerosmithAttackOrderMove withRange(float range) {
      this.range = range;
      return this.getThis();
   }

   public void clearCurrentTarget() {
      this.currentTarget = null;
      this.lockedHitCount = 0;
   }

   public void onHitTarget(AerosmithEntity attacker, LivingEntity target) {
      if (this.currentTarget != null && target == this.currentTarget) {
         if (++this.lockedHitCount >= 3) {
            this.lockedHitCount = 0;
            this.currentTarget = null;
            attacker.triggerForcedReturn();
         }
      }
   }

   public boolean conditionsMet(AerosmithEntity attacker) {
      return super.conditionsMet(attacker) && !this.getTargets(attacker).isEmpty();
   }

   public void onInitiate(AerosmithEntity attacker) {
      LivingEntity user = attacker.getUser();
      if (user != null) {
         Vec3 pos = user.position();
         Set<LivingEntity> targets = this.getTargets(attacker);
         if (targets.isEmpty()) {
            this.currentTarget = null;
         } else {
            LivingEntity closest = null;
            double minDistanceSq = 1.7976931348623157E308;

            for (LivingEntity entity : targets) {
               double distanceSq = entity.position().distanceToSqr(pos);
               if (distanceSq < minDistanceSq) {
                  minDistanceSq = distanceSq;
                  closest = entity;
               }
            }

            if (attacker.isRemote()) {
               this.lastFlyTarget = attacker.getFlyTarget();
               this.lastFlyState = attacker.getFlyState();
            } else {
               this.lastFlyTarget = pos;
               this.lastFlyState = AerosmithEntity.FlyState.RETURN;
            }

            this.currentTarget = JUtils.getUserIfStand(closest);
            if (this.currentTarget != null && user instanceof ServerPlayer serverPlayer) {
               Vec3 targetPosition = this.currentTarget.position();
               serverPlayer.connection
                  .send(
                     new ClientboundLevelParticlesPacket(
                        new LockOnParticle.Options(this.currentTarget.getId()),
                        true,
                        targetPosition.x,
                        targetPosition.y,
                        targetPosition.z,
                        0.0F,
                        0.0F,
                        0.0F,
                        0.0F,
                        1
                     )
                  );
            }
         }
      }
   }

   private Set<LivingEntity> getTargets(AerosmithEntity attacker) {
      LivingEntity user = attacker.getUserOrThrow();
      Vec3 pos = user.position();
      Vec3 rotVec = user.getLookAngle();
      BreathXrayMove<AerosmithEntity> xrayMove = attacker.getBreathXrayMove();
      if (xrayMove == null) {
         return Collections.emptySet();
      } else {
         ObjectSet<Entry<LivingEntity>> detected = xrayMove.getDetected().object2IntEntrySet();
         Set<LivingEntity> targets = new HashSet<>();
         ObjectIterator var8 = detected.iterator();

         while (var8.hasNext()) {
            Entry<LivingEntity> targetEntry = (Entry<LivingEntity>)var8.next();
            LivingEntity target = (LivingEntity)targetEntry.getKey();
            Vec3 lookVec = target.position().subtract(pos).normalize();
            if (!(JUtils.angleBetween(lookVec, rotVec) < 0.95)) {
               targets.add(target);
            }
         }

         return targets;
      }
   }

   public void tick(AerosmithEntity attacker) {
      LivingEntity user = attacker.getUser();
      BombDropAttack bombAttack = attacker.getBombDropAttack();
      if (this.currentTarget != null) {
         if (this.currentTarget.isAlive() && !this.currentTarget.isSpectator()) {
            if (!attacker.isRemote()) {
               attacker.setRemote(true);
            }

            CommonCooldownsComponent cds = JComponentPlatformUtils.getCooldowns(user);
            if ((double)cds.getCooldown(CooldownType.STAND_HEAVY) <= 0.0 && this.currentTarget.onGround()) {
               Vec3 targetPos = this.currentTarget.position();
               attacker.setFlyState(AerosmithEntity.FlyState.FLYBY);
               Vec3 bombTarget = targetPos.add(JUtils.getLocalUp(user).scale(6.7));
               attacker.setFlyTarget(bombTarget);
               bombAttack.setDropLocation(bombTarget);
               cds.setCooldown(CooldownType.STAND_HEAVY, bombAttack.getCooldown());
            } else {
               AerosmithChargeAttack chargeAttack = attacker.getChargeAttack();
               if (bombAttack.getDropLocation() == null) {
                  if (attacker.getMoveStun() > 0) {
                     return;
                  }

                  boolean tryCharge = attacker.getRandom().nextBoolean();
                  Vec3 targetPos = this.currentTarget.position();
                  Vec3 lookVec = targetPos.subtract(attacker.position()).normalize();
                  if (tryCharge
                     && (double)cds.getCooldown(CooldownType.STAND_BARRAGE) <= 0.0
                     && attacker.distanceToSqr(this.currentTarget) < 49.0
                     && JUtils.angleBetween(lookVec, attacker.getLookAngle()) > 0.9) {
                     attacker.initMove(MoveClass.BARRAGE);
                     chargeAttack.chargeAt(attacker, this.currentTarget.position());
                     return;
                  }

                  if (attacker.getOverheat() < 7.5F && !attacker.isInWall()) {
                     attacker.setFlyState(AerosmithEntity.FlyState.FLYBY);
                     targetPos = targetPos.add(JUtils.getEyePos(this.currentTarget));
                     attacker.setFlyTarget(targetPos);
                  } else {
                     targetPos = targetPos.add(JUtils.getLocalUp(user).scale(16.0));
                     attacker.patrol(targetPos, 48.0F);
                  }

                  if (JUtils.angleBetween(lookVec, attacker.getLookAngle()) > 0.93 && attacker.tickCount % 2 == 0) {
                     attacker.getShootAttack().perform(attacker, user);
                  }
               } else {
                  Vec3 bombTarget = this.currentTarget.position().add(JUtils.getLocalUp(user).scale(6.7));
                  bombAttack.setDropLocation(bombTarget);
                  attacker.setFlyTarget(bombTarget);
               }
            }

            if (attacker.tickCount % 6 == 0 && user instanceof ServerPlayer serverPlayer) {
               Vec3 targetPosx = this.currentTarget.position();
               LockOnParticle.Options options = new LockOnParticle.Options(this.currentTarget.getId());
               serverPlayer.connection
                  .send(
                     new ClientboundLevelParticlesPacket(
                        options, true, targetPosx.x, targetPosx.y, targetPosx.z, 0.0F, 0.0F, 0.0F, 0.0F, 1
                     )
                  );
            }
         } else {
            this.currentTarget = null;
            attacker.setFlyTarget(this.lastFlyTarget);
            attacker.setFlyState(this.lastFlyState);
         }
      }
   }

   @NonNull
   public Set<LivingEntity> perform(AerosmithEntity attacker, LivingEntity user) {
      return Set.of();
   }

   @NonNull
   @Override
   public MoveType<AerosmithAttackOrderMove> getMoveType() {
      return AerosmithAttackOrderMove.Type.INSTANCE.cast();
   }

   @NonNull
   protected AerosmithAttackOrderMove getThis() {
      return this;
   }

   @NonNull
   public AerosmithAttackOrderMove copy() {
      return this.copyExtras(new AerosmithAttackOrderMove(this.getCooldown(), this.getRange()));
   }

   public float getRange() {
      return this.range;
   }

   @Nullable
   public LivingEntity getCurrentTarget() {
      return this.currentTarget;
   }

   public void setCurrentTarget(@Nullable LivingEntity currentTarget) {
      this.currentTarget = currentTarget;
   }

   public static class Type extends AbstractMove.Type<AerosmithAttackOrderMove> {
      public static final AerosmithAttackOrderMove.Type INSTANCE = new AerosmithAttackOrderMove.Type();

      protected RecordCodecBuilder<AerosmithAttackOrderMove, Float> range() {
         return Codec.FLOAT.fieldOf("range").forGetter(AerosmithAttackOrderMove::getRange);
      }

      protected P3<Mu<AerosmithAttackOrderMove>, BaseMoveExtras, Integer, Float> bombDefault(Instance<AerosmithAttackOrderMove> instance) {
         return instance.group(this.extras(), this.cooldown(), this.range());
      }

      @NonNull
      @Override
      protected App<Mu<AerosmithAttackOrderMove>, AerosmithAttackOrderMove> buildCodec(Instance<AerosmithAttackOrderMove> instance) {
         return this.bombDefault(instance).apply(instance, this.applyExtras(AerosmithAttackOrderMove::new));
      }
   }
}
