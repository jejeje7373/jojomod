package net.arna.jcraft.common.attack.moves.vampire;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;

public class NightVisionMove<A extends IAttacker<? extends A, ?>> extends AbstractMove<NightVisionMove<A>, A> {
   private boolean active = false;

   public NightVisionMove(int cooldown) {
      super(cooldown, 0, 0, 0.0F);
   }

   @NonNull
   @Override
   public MoveType<NightVisionMove<A>> getMoveType() {
      return NightVisionMove.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      this.active = !this.active;
      if (!this.active) {
         user.removeEffect(MobEffects.NIGHT_VISION);
      }

      return Set.of();
   }

   @Override
   public void tick(A attacker) {
      LivingEntity user = attacker.getUser();
      if (user != null && this.active) {
         user.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 410, 0, true, false));
      }
   }

   @NonNull
   protected NightVisionMove<A> getThis() {
      return this;
   }

   @NonNull
   public NightVisionMove<A> copy() {
      return this.copyExtras(new NightVisionMove<>(this.getCooldown()));
   }

   public static class Type extends AbstractMove.Type<NightVisionMove<?>> {
      public static final NightVisionMove.Type INSTANCE = new NightVisionMove.Type();

      @NonNull
      @Override
      protected App<Mu<NightVisionMove<?>>, NightVisionMove<?>> buildCodec(Instance<NightVisionMove<?>> instance) {
         return instance.group(this.extras(), this.cooldown()).apply(instance, this.applyExtras(NightVisionMove::new));
      }
   }
}
