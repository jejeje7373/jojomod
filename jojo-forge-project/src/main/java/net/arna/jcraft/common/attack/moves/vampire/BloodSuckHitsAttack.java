package net.arna.jcraft.common.attack.moves.vampire;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import it.unimi.dsi.fastutil.ints.IntCollection;
import java.lang.ref.WeakReference;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMultiHitAttack;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.spec.VampireSpec;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;

public class BloodSuckHitsAttack extends AbstractMultiHitAttack<BloodSuckHitsAttack, VampireSpec> {
   private WeakReference<LivingEntity> target;
   private final float bloodGainMult;

   public BloodSuckHitsAttack(
      int cooldown,
      int duration,
      float moveDistance,
      float damage,
      int stun,
      float hitboxSize,
      float knockback,
      float offset,
      @NonNull IntCollection hitMoments,
      float bloodGainMult
   ) {
      super(cooldown, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, hitMoments);
      if (hitMoments == null) {
         throw new NullPointerException("hitMoments is marked non-null but is null");
      } else {
         this.bloodGainMult = bloodGainMult;
      }
   }

   @NonNull
   @Override
   public MoveType<BloodSuckHitsAttack> getMoveType() {
      return BloodSuckHitsAttack.Type.INSTANCE;
   }

   @NonNull
   public Set<LivingEntity> perform(VampireSpec attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      LivingEntity target = this.target.get();
      if (target == null) {
         return targets;
      } else {
         float bloodMult = JUtils.getBloodMult(target);
         if (bloodMult <= 0.0F) {
            return targets;
         } else {
            user.heal(this.bloodGainMult);
            attacker.getVampireComponent().setBlood(attacker.getVampireComponent().getBlood() + bloodMult * this.bloodGainMult);
            JUtils.serverPlaySound((SoundEvent)JSoundRegistry.VAMPIRE_SUCK.get(), (ServerLevel)user.level(), user.position(), 32.0);
            return targets;
         }
      }
   }

   @NonNull
   protected BloodSuckHitsAttack getThis() {
      return this;
   }

   @NonNull
   public BloodSuckHitsAttack copy() {
      return this.copyExtras(
         new BloodSuckHitsAttack(
            this.getCooldown(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.getHitMoments(),
            this.getBloodGainMult()
         )
      );
   }

   public void setTarget(WeakReference<LivingEntity> target) {
      this.target = target;
   }

   public float getBloodGainMult() {
      return this.bloodGainMult;
   }

   public static class Type extends AbstractMultiHitAttack.Type<BloodSuckHitsAttack> {
      public static final BloodSuckHitsAttack.Type INSTANCE = new BloodSuckHitsAttack.Type();

      @NonNull
      @Override
      protected App<Mu<BloodSuckHitsAttack>, BloodSuckHitsAttack> buildCodec(Instance<BloodSuckHitsAttack> instance) {
         return instance.group(
               this.extras(),
               this.attackExtras(),
               this.cooldown(),
               this.duration(),
               this.moveDistance(),
               this.damage(),
               this.stun(),
               this.hitboxSize(),
               this.knockback(),
               this.offset(),
               this.hitMoments(),
               Codec.FLOAT.fieldOf("blood_gain_mult").forGetter(BloodSuckHitsAttack::getBloodGainMult)
            )
            .apply(instance, this.applyAttackExtras(BloodSuckHitsAttack::new));
      }
   }
}
