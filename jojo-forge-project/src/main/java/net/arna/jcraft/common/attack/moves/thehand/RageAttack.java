package net.arna.jcraft.common.attack.moves.thehand;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.BlockableType;
import net.arna.jcraft.api.attack.moves.AbstractMultiHitAttack;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.attack.moves.shared.BarrageAttack;
import net.arna.jcraft.common.entity.damage.JDamageSources;
import net.arna.jcraft.common.entity.stand.TheHandEntity;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

public final class RageAttack extends AbstractMultiHitAttack<RageAttack, TheHandEntity> {
   public static final SimpleEraseAttack<TheHandEntity> RAGE_FINISHER = (SimpleEraseAttack<TheHandEntity>)((SimpleEraseAttack)((SimpleEraseAttack)((SimpleEraseAttack)((SimpleEraseAttack)((SimpleEraseAttack)new SimpleEraseAttack(
                        0, 41, 50, 0.74F, 6.0F, 12, 2.0F, 2.0F, 0.0F
                     )
                     .withSound(JSoundRegistry.D4C_LIGHT))
                  .withImpactSound(JSoundRegistry.IMPACT_12))
               .withImpactSound(JSoundRegistry.TW_KICK_HIT))
            .withExtraHitBox(1.5))
         .withInfo(Component.literal("Rage (Finisher)"), Component.empty()))
      .withLaunch();
   public static final BarrageAttack<TheHandEntity> RAGE_FOLLOWUP = ((BarrageAttack<TheHandEntity>)((BarrageAttack<TheHandEntity>)new BarrageAttack<>(
               0, 9, 50, 0.75F, 1.0F, 13, 1.75F, 0.2F, 0.0F, 2
            )
            .withImpactSound(JSoundRegistry.IMPACT_1))
         .withInfo(Component.literal("Rage (Barrage)"), Component.empty()))
      .withFinisher(29, RAGE_FINISHER);

   public RageAttack(int cooldown, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset, IntSet hitMoments) {
      super(cooldown, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, hitMoments);
      this.withBlockableType(BlockableType.NON_BLOCKABLE);
      this.withHitSpark(JParticleType.INVERTED_HIT_SPARK_3);
   }

   @NonNull
   public Set<LivingEntity> perform(TheHandEntity attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      if (!targets.isEmpty() && this.getBlow(attacker) == 1) {
         attacker.setMove(RAGE_FOLLOWUP, TheHandEntity.State.RAGE_FOLLOWUP);
         return targets;
      } else {
         return targets;
      }
   }

   protected void processTarget(TheHandEntity attacker, LivingEntity target, Vec3 kbVec, DamageSource damageSource) {
      Attacks.damageLogic(
         attacker.getEntityWorld(),
         target,
         kbVec,
         this.getStun(),
         this.getStunType().ordinal(),
         true,
         0.0F,
         this.isLift(),
         this.getBlockStun(),
         damageSource,
         attacker.getUserOrThrow(),
         this.getHitAnimation(),
         true,
         false
      );
      target.removeEffect((MobEffect)JStatusRegistry.DAZED.get());
      StandEntity<?, ?> stand = JUtils.getStand(target);
      if (stand != null) {
         stand.blocking = false;
      }

      JCraft.stun(target, this.getStun(), 0, attacker);
      Attacks.trueDamage(this.getDamage(), JDamageSources.stand(attacker), target);
   }

   @NonNull
   @Override
   public MoveType<RageAttack> getMoveType() {
      return RageAttack.Type.INSTANCE;
   }

   @NonNull
   protected RageAttack getThis() {
      return this;
   }

   @NonNull
   public RageAttack copy() {
      return this.copyExtras(
         new RageAttack(
            this.getCooldown(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.getHitMoments()
         )
      );
   }

   public static class Type extends AbstractMultiHitAttack.Type<RageAttack> {
      public static final RageAttack.Type INSTANCE = new RageAttack.Type();

      @NonNull
      @Override
      protected App<Mu<RageAttack>, RageAttack> buildCodec(Instance<RageAttack> instance) {
         return this.multiHitDefault(instance, RageAttack::new);
      }
   }
}
