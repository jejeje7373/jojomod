package net.arna.jcraft.common.attack.moves.silverchariot;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import it.unimi.dsi.fastutil.ints.IntCollection;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMultiHitAttack;
import net.minecraft.world.entity.LivingEntity;

public final class GodOfDeathHitAttack<A extends IAttacker<? extends A, ?>> extends AbstractMultiHitAttack<GodOfDeathHitAttack<A>, A> {
   public GodOfDeathHitAttack(
      int cooldown, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset, IntCollection hitMoments
   ) {
      super(cooldown, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, hitMoments);
   }

   @NonNull
   @Override
   public MoveType<GodOfDeathHitAttack<A>> getMoveType() {
      return GodOfDeathHitAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      if (this.getBlow(attacker) == 1) {
         attacker.setCurrentMove(this.getFollowup());
      }

      return targets;
   }

   @NonNull
   protected GodOfDeathHitAttack<A> getThis() {
      return this;
   }

   @NonNull
   public GodOfDeathHitAttack<A> copy() {
      return this.copyExtras(
         new GodOfDeathHitAttack<>(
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

   public static class Type extends AbstractMultiHitAttack.Type<GodOfDeathHitAttack<?>> {
      public static final GodOfDeathHitAttack.Type INSTANCE = new GodOfDeathHitAttack.Type();

      @NonNull
      @Override
      protected App<Mu<GodOfDeathHitAttack<?>>, GodOfDeathHitAttack<?>> buildCodec(Instance<GodOfDeathHitAttack<?>> instance) {
         return this.multiHitDefault(instance, GodOfDeathHitAttack::new);
      }
   }
}
