package net.arna.jcraft.common.attack.moves.cmoon;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.enums.MobilityType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;

public final class GravitationalHopMove<A extends IAttacker<? extends A, ?>> extends AbstractMove<GravitationalHopMove<A>, A> {
   private final int weightlessDuration;
   private final int slowFallingDuration;

   public GravitationalHopMove(int cooldown, int weightlessDuration, int slowFallingDuration) {
      super(cooldown, 0, 0, 0.0F);
      this.weightlessDuration = weightlessDuration;
      this.slowFallingDuration = slowFallingDuration;
      this.mobilityType = MobilityType.HIGHJUMP;
   }

   @NotNull
   @Override
   public MoveType<GravitationalHopMove<A>> getMoveType() {
      return GravitationalHopMove.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      if (user.onGround()) {
         if (user.hasEffect((MobEffect)JStatusRegistry.WEIGHTLESS.get())) {
            user.removeEffect((MobEffect)JStatusRegistry.WEIGHTLESS.get());
         }

         user.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.WEIGHTLESS.get(), this.getWeightlessDuration(), 1));
      } else {
         user.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, this.getSlowFallingDuration(), 1));
         user.push(0.0, 1.0, 0.0);
      }

      user.hurtMarked = true;
      return Set.of();
   }

   @NonNull
   protected GravitationalHopMove<A> getThis() {
      return this;
   }

   @NonNull
   public GravitationalHopMove<A> copy() {
      return this.copyExtras(new GravitationalHopMove<>(this.getCooldown(), this.getWeightlessDuration(), this.getSlowFallingDuration()));
   }

   public int getWeightlessDuration() {
      return this.weightlessDuration;
   }

   public int getSlowFallingDuration() {
      return this.slowFallingDuration;
   }

   public static class Type extends AbstractMove.Type<GravitationalHopMove<?>> {
      public static final GravitationalHopMove.Type INSTANCE = new GravitationalHopMove.Type();

      @NotNull
      @Override
      protected App<Mu<GravitationalHopMove<?>>, GravitationalHopMove<?>> buildCodec(Instance<GravitationalHopMove<?>> instance) {
         return instance.group(
               this.extras(),
               this.cooldown(),
               ExtraCodecs.NON_NEGATIVE_INT.fieldOf("weightless_duration").forGetter(GravitationalHopMove::getWeightlessDuration),
               ExtraCodecs.NON_NEGATIVE_INT.fieldOf("slow_falling_duration").forGetter(GravitationalHopMove::getSlowFallingDuration)
            )
            .apply(instance, this.applyExtras(GravitationalHopMove::new));
      }
   }
}
