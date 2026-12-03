package net.arna.jcraft.common.attack.moves.hamon;

import com.mojang.datafixers.Products.P12;
import com.mojang.datafixers.kinds.App;
import com.mojang.datafixers.util.Function10;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.attack.core.data.AttackMoveExtras;
import net.arna.jcraft.common.attack.core.data.BaseMoveExtras;
import net.arna.jcraft.common.entity.projectile.HamonWaveEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.spec.HamonSpec;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

public final class RippleAttack extends AbstractSimpleAttack<RippleAttack, HamonSpec> {
   public static final float CHARGE_COST = 15.0F;
   private boolean dive;
   private boolean diving = false;

   public RippleAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset, boolean doDive
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
      this.ranged = true;
      this.hitSpark = JParticleType.HIT_SPARK_2;
      this.dive = doDive;
   }

   public RippleAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      this(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, true);
   }

   public RippleAttack withNoDive() {
      this.dive = false;
      return this;
   }

   public void onInitiate(HamonSpec attacker) {
      super.onInitiate(attacker);
      attacker.drainCharge(15.0F);
      attacker.setUseHamonNext(false);
      this.diving = this.dive;
   }

   @NonNull
   public Set<LivingEntity> perform(HamonSpec attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      if (user.onGround()) {
         Level level = user.level();
         HamonWaveEntity wave = new HamonWaveEntity(level);
         wave.copyPosition(user);
         wave.setMaster(user);
         level.addFreshEntity(wave);
         GravityChangerAPI.setDefaultGravityDirection(wave, GravityChangerAPI.getGravityDirection(user));
         JUtils.serverPlaySound((SoundEvent)JSoundRegistry.IMPACT_2.get(), (ServerLevel)user.level(), user.position());
      }

      if (JUtils.getSpec(user) instanceof HamonSpec hamonSpec) {
         for (LivingEntity target : targets) {
            hamonSpec.processTarget(target);
         }
      }

      return targets;
   }

   public void tick(HamonSpec attacker) {
      super.tick(attacker);
      if (attacker.getCurrentMove() instanceof RippleAttack rippleAttack && rippleAttack.diving) {
         if (attacker.user.onGround()) {
            rippleAttack.diving = false;
            return;
         }

         attacker.user.push(0.0, -0.3, 0.0);
         JUtils.syncVelocityUpdate(attacker.user);
      }
   }

   @NotNull
   @Override
   public MoveType<RippleAttack> getMoveType() {
      return RippleAttack.Type.INSTANCE;
   }

   @NonNull
   protected RippleAttack getThis() {
      return this;
   }

   @NonNull
   public RippleAttack copy() {
      return this.copyExtras(
         new RippleAttack(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset()
         )
      );
   }

   public boolean isDive() {
      return this.dive;
   }

   public static class Type extends AbstractSimpleAttack.Type<RippleAttack> {
      public static final RippleAttack.Type INSTANCE = new RippleAttack.Type();

      protected RecordCodecBuilder<RippleAttack, Boolean> dive() {
         return Codec.BOOL.fieldOf("dive").forGetter(RippleAttack::isDive);
      }

      protected P12<Mu<RippleAttack>, BaseMoveExtras, AttackMoveExtras, Integer, Integer, Integer, Float, Float, Integer, Float, Float, Float, Boolean> rippleDefault(
         Instance<RippleAttack> instance
      ) {
         return instance.group(
            this.extras(),
            this.attackExtras(),
            this.cooldown(),
            this.windup(),
            this.duration(),
            this.moveDistance(),
            this.damage(),
            this.stun(),
            this.hitboxSize(),
            this.knockback(),
            this.offset(),
            this.dive()
         );
      }

      protected App<Mu<RippleAttack>, RippleAttack> rippleDefault(
         Instance<RippleAttack> instance, Function10<Integer, Integer, Integer, Float, Float, Integer, Float, Float, Float, Boolean, RippleAttack> function
      ) {
         return this.rippleDefault(instance).apply(instance, this.applyAttackExtras(function));
      }

      @NotNull
      @Override
      protected App<Mu<RippleAttack>, RippleAttack> buildCodec(Instance<RippleAttack> instance) {
         return this.rippleDefault(instance, RippleAttack::new);
      }
   }
}
