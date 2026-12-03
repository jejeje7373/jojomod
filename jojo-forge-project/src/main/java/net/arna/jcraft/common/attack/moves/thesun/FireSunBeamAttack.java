package net.arna.jcraft.common.attack.moves.thesun;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.entity.projectile.SunBeamProjectile;
import net.arna.jcraft.common.entity.stand.TheSunEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector2f;

public class FireSunBeamAttack extends AbstractMove<FireSunBeamAttack, TheSunEntity> {
   private final int beams;
   private final float divergence;
   private Vec3 targetPosition;

   public FireSunBeamAttack(int cooldown, int windup, int duration, int beams, float divergence) {
      super(cooldown, windup, duration, 0.0F);
      this.beams = beams;
      this.divergence = divergence;
      this.ranged = true;
   }

   @NonNull
   @Override
   public MoveType<FireSunBeamAttack> getMoveType() {
      return FireSunBeamAttack.Type.INSTANCE;
   }

   public void onInitiate(TheSunEntity attacker) {
      super.onInitiate(attacker);
      this.targetPosition = attacker.acquireTargetPosition();
   }

   public boolean shouldPerform(TheSunEntity attacker, int moveStun) {
      return attacker.hasUser()
         && moveStun <= this.getWindupPoint()
         && (this.getWindupPoint() - moveStun) / 4 < this.beams
         && (this.getWindupPoint() - moveStun) % 4 == 0;
   }

   @NonNull
   public Set<LivingEntity> perform(TheSunEntity attacker, LivingEntity user) {
      Vec3 pos = attacker.randomPos();
      SunBeamProjectile sunBeam = new SunBeamProjectile(attacker.level(), user, attacker);
      sunBeam.setSkin(attacker.getSkin());
      sunBeam.setPos(pos);
      Vector2f pitchYaw = JUtils.getLookPY(pos, this.targetPosition);
      float pitch = pitchYaw.x;
      float yaw = pitchYaw.y;
      Vec3 lookVec = new Vec3(
         (double)(-Mth.sin(yaw * 0.017453292F) * Mth.cos(pitch * 0.017453292F)),
         (double)(-Mth.sin(pitch * 0.017453292F)),
         (double)(Mth.cos(yaw * 0.017453292F) * Mth.cos(pitch * 0.017453292F))
      );
      sunBeam.setXRot(pitch + (attacker.getRandom().nextFloat() - 0.5F) * this.divergence);
      sunBeam.setYRot(yaw + (attacker.getRandom().nextFloat() - 0.5F) * this.divergence);
      sunBeam.shoot(lookVec.x, lookVec.y, lookVec.z, 0.01F, this.divergence);
      attacker.level().addFreshEntity(sunBeam);
      attacker.playSound((SoundEvent)JSoundRegistry.SUN_BEAM_RAY.get(), 1.0F, 1.0F);
      return Set.of();
   }

   @NonNull
   protected FireSunBeamAttack getThis() {
      return this;
   }

   @NonNull
   public FireSunBeamAttack copy() {
      return this.copyExtras(new FireSunBeamAttack(this.getCooldown(), this.getWindup(), this.getDuration(), this.beams, this.divergence));
   }

   public int getBeams() {
      return this.beams;
   }

   public float getDivergence() {
      return this.divergence;
   }

   public static class Type extends AbstractMove.Type<FireSunBeamAttack> {
      public static final FireSunBeamAttack.Type INSTANCE = new FireSunBeamAttack.Type();

      @NonNull
      @Override
      protected App<Mu<FireSunBeamAttack>, FireSunBeamAttack> buildCodec(Instance<FireSunBeamAttack> instance) {
         return instance.group(
               this.extras(),
               this.cooldown(),
               this.windup(),
               this.duration(),
               Codec.INT.fieldOf("beams").forGetter(FireSunBeamAttack::getBeams),
               Codec.FLOAT.fieldOf("divergence").forGetter(FireSunBeamAttack::getDivergence)
            )
            .apply(instance, this.applyExtras(FireSunBeamAttack::new));
      }
   }
}
