package net.arna.jcraft.common.attack.moves.starplatinum;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.entity.stand.StarPlatinumEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class InhaleAttack extends AbstractMove<InhaleAttack, StarPlatinumEntity> {
   private final RandomSource random = RandomSource.create();
   private final int inhaleDuration;

   public InhaleAttack(int cooldown, int windup, int duration, float moveDistance, int inhaleDuration) {
      super(cooldown, windup, duration, moveDistance);
      this.inhaleDuration = inhaleDuration;
   }

   @NonNull
   @Override
   public MoveType<InhaleAttack> getMoveType() {
      return InhaleAttack.Type.INSTANCE;
   }

   public void tick(StarPlatinumEntity attacker) {
      this.tickInhale(attacker);
   }

   @NonNull
   public Set<LivingEntity> perform(StarPlatinumEntity attacker, LivingEntity user) {
      attacker.setInhaleTime(this.inhaleDuration);
      return Set.of();
   }

   public void tickInhale(StarPlatinumEntity attacker) {
      int inhaleTime = attacker.getInhaleTime();
      if (inhaleTime > 0 && attacker.hasUser()) {
         Vec3 rotVec = attacker.getUserOrThrow().getLookAngle();
         Vec3 eyePos = attacker.isFree()
            ? new Vec3(attacker.getFreePos())
               .add(RotationUtil.vecPlayerToWorld(new Vec3(0.0, (double)attacker.getBbHeight(), 0.0), GravityChangerAPI.getGravityDirection(attacker)))
            : attacker.getEyePosition();
         Vec3 fPos = eyePos.add(rotVec.scale(1.75));
         Vec3 ffPos = eyePos.add(rotVec.scale(3.25));
         if (!Double.isNaN(fPos.x) && !Double.isNaN(fPos.y) && !Double.isNaN(fPos.z)) {
            if (attacker.level().isClientSide) {
               if (inhaleTime % 20 == 0) {
                  attacker.playSound((SoundEvent)JSoundRegistry.INHALE_LOOP.get());
               }

               Vec3 addVel = rotVec.add(this.random.nextDouble() * 2.0 - 1.0, this.random.nextDouble() * 2.0 - 1.0, this.random.nextDouble() * 2.0 - 1.0);
               Vec3 particlePos = fPos.add(addVel);
               attacker.level()
                  .addParticle(
                     ParticleTypes.POOF,
                     particlePos.x,
                     particlePos.y,
                     particlePos.z,
                     -addVel.x / 10.0,
                     -addVel.y / 10.0,
                     -addVel.z / 10.0
                  );
               addVel = rotVec.add(this.random.nextDouble() * 1.5 - 0.75, this.random.nextDouble() * 1.5 - 0.75, this.random.nextDouble() * 1.5 - 0.75);
               particlePos = ffPos.add(addVel);
               attacker.level()
                  .addParticle(
                     ParticleTypes.POOF,
                     particlePos.x,
                     particlePos.y,
                     particlePos.z,
                     -addVel.x / 10.0,
                     -addVel.y / 10.0,
                     -addVel.z / 10.0
                  );
            } else {
               attacker.setInhaleTime(--inhaleTime);
               if (inhaleTime > 0) {
                  attacker.setRotationOffset(90.0F);
               } else {
                  attacker.setRotationOffset(225.0F);
               }

               if (attacker.tickCount % 2 != 0) {
                  return;
               }

               AABB fBox = AbstractSimpleAttack.createBox(fPos, 2.0);
               AABB ffBox = AbstractSimpleAttack.createBox(ffPos, 2.0);
               JUtils.displayHitbox(attacker.level(), fBox);
               JUtils.displayHitbox(attacker.level(), ffBox);

               for (Entity entity : AbstractSimpleAttack.findHits(attacker, Set.of(fBox, ffBox), null, Entity.class)) {
                  double distance = entity.position().distanceToSqr(eyePos);
                  if (distance > 2.0) {
                     distance -= distance * 0.1;
                  }

                  if (!entity.onGround()) {
                     distance /= 2.0;
                  }

                  if (distance < 0.0) {
                     distance = 0.0;
                  }

                  JUtils.setVelocity(entity, entity.getDeltaMovement().subtract(rotVec.x, rotVec.y, rotVec.z).scale(0.1 * distance));
               }
            }
         }
      }
   }

   @NonNull
   protected InhaleAttack getThis() {
      return this;
   }

   @NonNull
   public InhaleAttack copy() {
      return this.copyExtras(new InhaleAttack(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.getInhaleDuration()));
   }

   public RandomSource getRandom() {
      return this.random;
   }

   public int getInhaleDuration() {
      return this.inhaleDuration;
   }

   public static class Type extends AbstractMove.Type<InhaleAttack> {
      public static final InhaleAttack.Type INSTANCE = new InhaleAttack.Type();

      @NonNull
      @Override
      protected App<Mu<InhaleAttack>, InhaleAttack> buildCodec(Instance<InhaleAttack> instance) {
         return this.baseDefault(instance)
            .and(Codec.INT.fieldOf("inhale_duration").forGetter(InhaleAttack::getInhaleDuration))
            .apply(instance, this.applyExtras(InhaleAttack::new));
      }
   }
}
