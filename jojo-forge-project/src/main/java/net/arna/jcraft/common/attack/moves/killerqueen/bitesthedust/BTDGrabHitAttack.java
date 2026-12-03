package net.arna.jcraft.common.attack.moves.killerqueen.bitesthedust;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import it.unimi.dsi.fastutil.ints.IntCollection;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMultiHitAttack;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.attack.moves.killerqueen.KQDetonateAttack;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;

public final class BTDGrabHitAttack<A extends StandEntity<? extends A, ?>> extends AbstractMultiHitAttack<BTDGrabHitAttack<A>, A> {
   public BTDGrabHitAttack(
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

   @NotNull
   @Override
   public MoveType<BTDGrabHitAttack<A>> getMoveType() {
      return BTDGrabHitAttack.Type.INSTANCE.cast();
   }

   @NonNull
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      switch (this.getBlow(attacker)) {
         case 0:
            for (LivingEntity ent : targets) {
               ent.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.KNOCKDOWN.get(), 40, 0, true, false, true));
            }
            break;
         case 2:
            KQDetonateAttack.explode(attacker, user, attacker.position().subtract(0.0, 0.5, 0.0));
      }

      return targets;
   }

   @NonNull
   protected BTDGrabHitAttack<A> getThis() {
      return this;
   }

   @NonNull
   public BTDGrabHitAttack<A> copy() {
      return this.copyExtras(
         new BTDGrabHitAttack<>(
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

   public static class Type extends AbstractMultiHitAttack.Type<BTDGrabHitAttack<?>> {
      public static final BTDGrabHitAttack.Type INSTANCE = new BTDGrabHitAttack.Type();

      @NonNull
      @Override
      protected App<Mu<BTDGrabHitAttack<?>>, BTDGrabHitAttack<?>> buildCodec(Instance<BTDGrabHitAttack<?>> instance) {
         return this.multiHitDefault(instance, BTDGrabHitAttack::new);
      }
   }
}
