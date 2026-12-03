package net.arna.jcraft.common.attack.moves.cream;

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
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;

public final class CreamComboAttack<A extends IAttacker<? extends A, ?>> extends AbstractMultiHitAttack<CreamComboAttack<A>, A> {
   public CreamComboAttack(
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
   public MoveType<CreamComboAttack<A>> getMoveType() {
      return CreamComboAttack.Type.INSTANCE.cast();
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Set<LivingEntity> targets = super.perform(attacker, user);
      if (this.getBlow(attacker) == 2) {
         Vec3 rV = getRotVec(attacker);

         for (LivingEntity target : targets) {
            target.knockback(1.0, rV.x, rV.z);
            target.hurtMarked = true;
         }
      }

      return targets;
   }

   @NonNull
   protected CreamComboAttack<A> getThis() {
      return this;
   }

   @NonNull
   public CreamComboAttack<A> copy() {
      return this.copyExtras(
         new CreamComboAttack<>(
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

   public static class Type extends AbstractMultiHitAttack.Type<CreamComboAttack<?>> {
      public static final CreamComboAttack.Type INSTANCE = new CreamComboAttack.Type();

      @NotNull
      @Override
      protected App<Mu<CreamComboAttack<?>>, CreamComboAttack<?>> buildCodec(Instance<CreamComboAttack<?>> instance) {
         return this.multiHitDefault(instance, CreamComboAttack::new);
      }
   }
}
