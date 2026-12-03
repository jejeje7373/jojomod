package net.arna.jcraft.common.attack.moves.shared;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractHitscanAttack;

public class SimpleHitscanAttack<A extends IAttacker<? extends A, ?>> extends AbstractHitscanAttack<SimpleHitscanAttack<A>, A> {
   public SimpleHitscanAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float knockback, float range, float spread) {
      super(cooldown, windup, duration, moveDistance, damage, stun, knockback, range, spread);
   }

   @NonNull
   @Override
   public MoveType<SimpleHitscanAttack<A>> getMoveType() {
      return SimpleHitscanAttack.Type.INSTANCE.cast();
   }

   @NonNull
   protected SimpleHitscanAttack<A> getThis() {
      return this;
   }

   @NonNull
   public SimpleHitscanAttack<A> copy() {
      return this.copyExtras(
         new SimpleHitscanAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getKnockback(),
            this.getRange(),
            this.getSpread()
         )
      );
   }

   public static class Type extends AbstractHitscanAttack.Type<SimpleHitscanAttack<?>> {
      public static final SimpleHitscanAttack.Type INSTANCE = new SimpleHitscanAttack.Type();

      @NonNull
      @Override
      protected App<Mu<SimpleHitscanAttack<?>>, SimpleHitscanAttack<?>> buildCodec(Instance<SimpleHitscanAttack<?>> instance) {
         return this.hitscanDefault(instance, SimpleHitscanAttack::new);
      }
   }
}
