package net.arna.jcraft.common.attack.moves.shared;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractUppercutAttack;

public final class SimpleUppercutAttack<A extends IAttacker<? extends A, ?>> extends AbstractUppercutAttack<SimpleUppercutAttack<A>, A> {
   public SimpleUppercutAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset, float strength
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, strength);
   }

   @NonNull
   @Override
   public MoveType<SimpleUppercutAttack<A>> getMoveType() {
      return SimpleUppercutAttack.Type.INSTANCE.cast();
   }

   @NonNull
   protected SimpleUppercutAttack<A> getThis() {
      return this;
   }

   @NonNull
   public SimpleUppercutAttack<A> copy() {
      return this.copyExtras(
         new SimpleUppercutAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.getStrength()
         )
      );
   }

   public static class Type extends AbstractUppercutAttack.Type<SimpleUppercutAttack<?>> {
      public static final SimpleUppercutAttack.Type INSTANCE = new SimpleUppercutAttack.Type();

      @NonNull
      @Override
      protected App<Mu<SimpleUppercutAttack<?>>, SimpleUppercutAttack<?>> buildCodec(Instance<SimpleUppercutAttack<?>> instance) {
         return this.uppercutDefault(instance, SimpleUppercutAttack::new);
      }
   }
}
