package net.arna.jcraft.common.attack.moves.dirtydeedsdonedirtcheap;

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
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

public final class FlagMove<A extends IAttacker<? extends A, ?>> extends AbstractMove<FlagMove<A>, A> {
   public FlagMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
      this.mobilityType = MobilityType.HIGHJUMP;
   }

   @NonNull
   @Override
   public MoveType<FlagMove<A>> getMoveType() {
      return FlagMove.Type.INSTANCE.cast();
   }

   @Override
   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      attacker.getUserOrThrow().addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.KNOCKDOWN.get(), this.getDuration(), 0, true, false));
      attacker.getUserOrThrow().addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, this.getDuration(), 0, true, false));
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      int duration = this.getWindupPoint();
      user.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, duration, 0, true, false));
      user.addEffect(new MobEffectInstance(MobEffects.LEVITATION, duration, 2, true, false));
      return Set.of();
   }

   @NonNull
   protected FlagMove<A> getThis() {
      return this;
   }

   @NonNull
   public FlagMove<A> copy() {
      return this.copyExtras(new FlagMove<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<FlagMove<?>> {
      public static final FlagMove.Type INSTANCE = new FlagMove.Type();

      @NonNull
      @Override
      protected App<Mu<FlagMove<?>>, FlagMove<?>> buildCodec(Instance<FlagMove<?>> instance) {
         return this.baseDefault(instance, FlagMove::new);
      }
   }
}
