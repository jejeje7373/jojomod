package net.arna.jcraft.common.attack.moves.shared;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import it.unimi.dsi.fastutil.ints.IntCollection;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMultiHitAttack;

public final class SimpleMultiHitAttack<A extends IAttacker<? extends A, ?>> extends AbstractMultiHitAttack<SimpleMultiHitAttack<A>, A> {
   public SimpleMultiHitAttack(
      int cooldown, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset, IntCollection hitMoments
   ) {
      super(cooldown, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, hitMoments);
   }

   public static <A extends IAttacker<? extends A, ?>> SimpleMultiHitAttack<A> lightAttack(
      int duration, float moveDistance, float damage, int stun, float offset, IntCollection hitMoments
   ) {
      return new SimpleMultiHitAttack<>(30, duration, moveDistance, damage, stun, 1.5F, 0.75F, offset, hitMoments);
   }

   @NonNull
   @Override
   public MoveType<SimpleMultiHitAttack<A>> getMoveType() {
      return SimpleMultiHitAttack.Type.INSTANCE.cast();
   }

   @NonNull
   protected SimpleMultiHitAttack<A> getThis() {
      return this;
   }

   @NonNull
   public SimpleMultiHitAttack<A> copy() {
      return this.copyExtras(
         new SimpleMultiHitAttack<>(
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

   public static class Type extends AbstractMultiHitAttack.Type<SimpleMultiHitAttack<?>> {
      public static final SimpleMultiHitAttack.Type INSTANCE = new SimpleMultiHitAttack.Type();

      @NonNull
      @Override
      protected App<Mu<SimpleMultiHitAttack<?>>, SimpleMultiHitAttack<?>> buildCodec(Instance<SimpleMultiHitAttack<?>> instance) {
         return this.multiHitDefault(instance, SimpleMultiHitAttack::new);
      }
   }
}
