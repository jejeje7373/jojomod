package net.arna.jcraft.common.attack.moves.thefool;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import it.unimi.dsi.fastutil.ints.IntCollection;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMultiHitAttack;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

public final class TFComboAttack<A extends IAttacker<? extends A, ?>> extends AbstractMultiHitAttack<TFComboAttack<A>, A> {
   public TFComboAttack(
      int cooldown,
      int duration,
      float moveDistance,
      float damage,
      int stun,
      float hitboxSize,
      float knockback,
      float offset,
      @NonNull IntCollection hitMoments
   ) {
      super(cooldown, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, hitMoments);
      if (hitMoments == null) {
         throw new NullPointerException("hitMoments is marked non-null but is null");
      }
   }

   @NonNull
   @Override
   public MoveType<TFComboAttack<A>> getMoveType() {
      return TFComboAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      if (this.getBlow(attacker) == 2) {
         for (LivingEntity ent : targets) {
            ent.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.KNOCKDOWN.get(), 20, 0, true, false));
         }
      }

      return targets;
   }

   @NonNull
   protected TFComboAttack<A> getThis() {
      return this;
   }

   @NonNull
   public TFComboAttack<A> copy() {
      return this.copyExtras(
         new TFComboAttack<>(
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

   public static class Type extends AbstractMultiHitAttack.Type<TFComboAttack<?>> {
      public static final TFComboAttack.Type INSTANCE = new TFComboAttack.Type();

      @NonNull
      @Override
      protected App<Mu<TFComboAttack<?>>, TFComboAttack<?>> buildCodec(Instance<TFComboAttack<?>> instance) {
         return this.multiHitDefault(instance, TFComboAttack::new);
      }
   }
}
