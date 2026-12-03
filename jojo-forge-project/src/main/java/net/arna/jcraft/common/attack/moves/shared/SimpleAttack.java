package net.arna.jcraft.common.attack.moves.shared;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import org.jetbrains.annotations.NotNull;

public final class SimpleAttack<A extends IAttacker<? extends A, ?>> extends AbstractSimpleAttack<SimpleAttack<A>, A> {
   public SimpleAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   public static <A extends IAttacker<? extends A, ?>> SimpleAttack<A> lightAttack(
      int windup, int duration, float moveDistance, float damage, int stun, float knockback, float offset
   ) {
      return new SimpleAttack<A>(duration + stun, windup, duration, moveDistance, damage, stun, 1.5F, knockback, offset).noLoopPrevention();
   }

   @NotNull
   @Override
   public MoveType<SimpleAttack<A>> getMoveType() {
      return SimpleAttack.Type.INSTANCE.cast();
   }

   @NonNull
   protected SimpleAttack<A> getThis() {
      return this;
   }

   @NonNull
   public SimpleAttack<A> copy() {
      return this.copyExtras(
         new SimpleAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<SimpleAttack<?>> {
      public static final SimpleAttack.Type INSTANCE = new SimpleAttack.Type();

      @NotNull
      @Override
      protected App<Mu<SimpleAttack<?>>, SimpleAttack<?>> buildCodec(Instance<SimpleAttack<?>> instance) {
         return this.attackDefault(instance, SimpleAttack::new);
      }
   }
}
