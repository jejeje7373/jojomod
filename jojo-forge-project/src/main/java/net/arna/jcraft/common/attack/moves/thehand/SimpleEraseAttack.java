package net.arna.jcraft.common.attack.moves.thehand;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.stand.StandEntity;

public class SimpleEraseAttack<A extends StandEntity<? extends A, ?>> extends AbstractEraseAttack<SimpleEraseAttack<A>, A> {
   public SimpleEraseAttack(int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset);
   }

   @NonNull
   @Override
   public MoveType<SimpleEraseAttack<A>> getMoveType() {
      return SimpleEraseAttack.Type.INSTANCE.cast();
   }

   @NonNull
   protected SimpleEraseAttack<A> getThis() {
      return this;
   }

   @NonNull
   public SimpleEraseAttack<A> copy() {
      return this.copyExtras(
         new SimpleEraseAttack<>(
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

   public static class Type extends AbstractSimpleAttack.Type<SimpleEraseAttack<?>> {
      public static final SimpleEraseAttack.Type INSTANCE = new SimpleEraseAttack.Type();

      @NonNull
      @Override
      protected App<Mu<SimpleEraseAttack<?>>, SimpleEraseAttack<?>> buildCodec(Instance<SimpleEraseAttack<?>> instance) {
         return this.attackDefault(instance, SimpleEraseAttack::new);
      }
   }
}
