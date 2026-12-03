package net.arna.jcraft.common.attack.moves.thesun;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import it.unimi.dsi.fastutil.ints.IntCollection;
import it.unimi.dsi.fastutil.ints.IntImmutableList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import java.util.ArrayList;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.entity.projectile.MeteorProjectile;
import net.arna.jcraft.common.entity.stand.TheSunEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public class FireMeteorAttack extends AbstractMove<FireMeteorAttack, TheSunEntity> {
   private final int meteors;
   private final float meteorVelocity;
   private final float meteorSpeed;
   private final float meteorDivergence;
   private final double explodeScaleMinimum;
   @NonNull
   private final IntCollection hitMoments;
   private Vec3 targetPosition;

   public FireMeteorAttack(
      int cooldown,
      int duration,
      int meteors,
      float meteorVelocity,
      float meteorSpeed,
      float meteorDivergence,
      double explodeScaleMinimum,
      @NonNull IntCollection hitMoments
   ) {
      super(cooldown, hitMoments.intStream().min().orElse(duration + 1), duration, 0.0F);
      if (hitMoments == null) {
         throw new NullPointerException("hitMoments is marked non-null but is null");
      } else {
         this.meteors = meteors;
         this.meteorVelocity = meteorVelocity;
         this.meteorSpeed = meteorSpeed;
         this.meteorDivergence = meteorDivergence;
         this.explodeScaleMinimum = explodeScaleMinimum;
         this.hitMoments = new IntImmutableList(hitMoments.intStream().sorted().toArray());
         this.ranged = true;
      }
   }

   @NonNull
   @Override
   public MoveType<FireMeteorAttack> getMoveType() {
      return FireMeteorAttack.Type.INSTANCE;
   }

   public boolean shouldPerform(TheSunEntity attacker, int moveStun) {
      return attacker.hasUser() && this.hitMoments.contains(this.getDuration() - attacker.getMoveStun());
   }

   public void onInitiate(TheSunEntity attacker) {
      super.onInitiate(attacker);
      this.targetPosition = attacker.acquireTargetPosition();
   }

   @NonNull
   public Set<LivingEntity> perform(TheSunEntity attacker, LivingEntity user) {
      Vec3 pos = attacker.randomPos();

      for (int i = 0; i < this.meteors; i++) {
         Vec3 velocity = JUtils.getLookVector(pos, this.targetPosition).scale((double)this.meteorVelocity);
         MeteorProjectile meteor = fireMeteor(attacker, user, pos, velocity, this.meteorSpeed, this.meteorDivergence);
         meteor.setNoGravity(true);
         if (this.explodeScaleMinimum <= (double)attacker.getRawScale()) {
            meteor.setExplosive(true);
         }
      }

      return Set.of();
   }

   public static MeteorProjectile fireMeteor(TheSunEntity attacker, @NonNull LivingEntity user, Vec3 pos, Vec3 velocity) {
      if (user == null) {
         throw new NullPointerException("user is marked non-null but is null");
      } else {
         return fireMeteor(attacker, user, pos, velocity, 1.25F, 10.0F);
      }
   }

   public static MeteorProjectile fireMeteor(TheSunEntity attacker, @NonNull LivingEntity user, Vec3 pos, Vec3 velocity, float speed, float divergence) {
      if (user == null) {
         throw new NullPointerException("user is marked non-null but is null");
      } else {
         MeteorProjectile meteor = new MeteorProjectile(attacker.level(), user, attacker);
         meteor.setSkin(attacker.getSkin());
         meteor.setPos(pos);
         meteor.shoot(velocity.x, velocity.y, velocity.z, speed, divergence);
         attacker.level().addFreshEntity(meteor);
         AbstractMove<?, ? super TheSunEntity> move = attacker.getCurrentMove();
         if (move != null && !move.isBarrage()) {
            attacker.playSound((SoundEvent)JSoundRegistry.SUN_METEOR_FIRE.get(), 1.0F, 1.0F);
         }

         return meteor;
      }
   }

   @NonNull
   protected FireMeteorAttack getThis() {
      return this;
   }

   @NonNull
   public FireMeteorAttack copy() {
      return this.copyExtras(
         new FireMeteorAttack(
            this.getCooldown(),
            this.getDuration(),
            this.meteors,
            this.meteorVelocity,
            this.meteorSpeed,
            this.meteorDivergence,
            this.explodeScaleMinimum,
            this.hitMoments
         )
      );
   }

   public int getMeteors() {
      return this.meteors;
   }

   public float getMeteorVelocity() {
      return this.meteorVelocity;
   }

   public float getMeteorSpeed() {
      return this.meteorSpeed;
   }

   public float getMeteorDivergence() {
      return this.meteorDivergence;
   }

   public double getExplodeScaleMinimum() {
      return this.explodeScaleMinimum;
   }

   @NonNull
   public IntCollection getHitMoments() {
      return this.hitMoments;
   }

   public static class Type extends AbstractMove.Type<FireMeteorAttack> {
      public static final FireMeteorAttack.Type INSTANCE = new FireMeteorAttack.Type();

      @NonNull
      @Override
      protected App<Mu<FireMeteorAttack>, FireMeteorAttack> buildCodec(Instance<FireMeteorAttack> instance) {
         return instance.group(
               this.extras(),
               this.cooldown(),
               this.duration(),
               Codec.INT.fieldOf("meteors").forGetter(FireMeteorAttack::getMeteors),
               Codec.FLOAT.fieldOf("meteor_velocity").forGetter(FireMeteorAttack::getMeteorVelocity),
               Codec.FLOAT.fieldOf("meteor_speed").forGetter(FireMeteorAttack::getMeteorSpeed),
               Codec.FLOAT.fieldOf("meteor_divergence").forGetter(FireMeteorAttack::getMeteorDivergence),
               Codec.DOUBLE.fieldOf("explosive_scale_minimum").forGetter(FireMeteorAttack::getExplodeScaleMinimum),
               ExtraCodecs.NON_NEGATIVE_INT.listOf().<it.unimi.dsi.fastutil.ints.IntCollection>xmap(IntOpenHashSet::new, ArrayList::new).fieldOf("hit_moments").forGetter(FireMeteorAttack::getHitMoments)
            )
            .apply(instance, this.applyExtras(FireMeteorAttack::new));
      }
   }
}
