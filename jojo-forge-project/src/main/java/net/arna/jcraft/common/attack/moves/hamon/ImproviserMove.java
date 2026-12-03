package net.arna.jcraft.common.attack.moves.hamon;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.MoveSelectionResult;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.attack.moves.AbstractBarrageAttack;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.spec.HamonSpec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

public class ImproviserMove extends AbstractBarrageAttack<ImproviserMove, HamonSpec> {
   public static final float PROJECTILE_IMPROVISER_CHARGE = 10.0F;
   private final float chargePerTick;

   public ImproviserMove(int duration, float chargePerTick, int interval) {
      super(0, 0, duration, 0.0F, 0.0F, 0, 0.0F, 0.0F, 0.0F, interval);
      this.chargePerTick = chargePerTick;
      this.withHoldable();
      this.withoutSlowness();
   }

   public void onUserMoveInput(HamonSpec attacker, MoveInputType type, boolean pressed, boolean moveInitiated) {
      super.onUserMoveInput(attacker, type, pressed, moveInitiated);
      if (type.getMoveClass() == this.getMoveClass() && !pressed) {
         attacker.cancelMove();
         attacker.updateClientHamonBar();
      }
   }

   @NonNull
   public Set<LivingEntity> perform(HamonSpec attacker, LivingEntity user) {
      if (attacker.hasUser() && attacker.getCharge() >= this.chargePerTick) {
         LivingEntity living = attacker.getUserOrThrow();
         if (!(living instanceof ServerPlayer player) || !player.isCreative()) {
            attacker.drainCharge(this.chargePerTick);
         }

         living.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.WATER_WALKING.get(), 1, 0, false, false, true));
         living.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 1, 0, false, false, true));
      }

      return Set.of();
   }

   public MoveSelectionResult specificMoveSelectionCriterion(
      HamonSpec attacker,
      LivingEntity mob,
      LivingEntity target,
      int stunTicks,
      int enemyMoveStun,
      double distance,
      StandEntity<?, ?> enemyStand,
      AbstractMove<?, ?> enemyAttack
   ) {
      return MoveSelectionResult.STOP;
   }

   @NonNull
   protected ImproviserMove getThis() {
      return this;
   }

   @NonNull
   public ImproviserMove copy() {
      return this.copyExtras(new ImproviserMove(this.getDuration(), this.getChargePerTick(), this.getInterval()));
   }

   @NonNull
   @Override
   public MoveType<ImproviserMove> getMoveType() {
      return ImproviserMove.Type.INSTANCE.cast();
   }

   public float getChargePerTick() {
      return this.chargePerTick;
   }

   public static class Type extends AbstractBarrageAttack.Type<ImproviserMove> {
      public static final ImproviserMove.Type INSTANCE = new ImproviserMove.Type();

      protected RecordCodecBuilder<ImproviserMove, Float> chargePerTick() {
         return Codec.FLOAT.fieldOf("chargePerTick").forGetter(ImproviserMove::getChargePerTick);
      }

      @NonNull
      @Override
      protected App<Mu<ImproviserMove>, ImproviserMove> buildCodec(Instance<ImproviserMove> instance) {
         return instance.group(this.extras(), this.attackExtras(), this.duration(), this.chargePerTick(), this.interval())
            .apply(instance, this.applyAttackExtras(ImproviserMove::new));
      }
   }
}
