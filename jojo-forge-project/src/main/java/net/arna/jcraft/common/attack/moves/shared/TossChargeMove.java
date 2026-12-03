package net.arna.jcraft.common.attack.moves.shared;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractHoldableMove;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class TossChargeMove<A extends IAttacker<A, ?>> extends AbstractHoldableMove<TossChargeMove<A>, A> {
   public TossChargeMove(int cooldown, int windup, int duration, float moveDistance, int minimumCharge) {
      super(cooldown, windup, duration, moveDistance, minimumCharge);
   }

   @NonNull
   @Override
   public MoveType<TossChargeMove<A>> getMoveType() {
      return TossChargeMove.Type.INSTANCE.cast();
   }

   @Override
   public void onInitiate(A attacker) {
      super.onInitiate(attacker);
      if (attacker instanceof StandEntity<?, ?> stand && !stand.level().isClientSide()) {
         LivingEntity user = stand.getUser();
         if (user == null) {
            return;
         }

         ItemStack projectileSource = user.getItemInHand(InteractionHand.MAIN_HAND);
         if (projectileSource.isEmpty() || projectileSource.is(JTagRegistry.UNTHROWABLE)) {
            projectileSource = user.getItemInHand(InteractionHand.OFF_HAND);
         }

         if (!projectileSource.isEmpty() && !projectileSource.is(JTagRegistry.UNTHROWABLE)) {
            ItemStack oldProjectile = stand.getItemInHand(InteractionHand.MAIN_HAND);
            if (!oldProjectile.isEmpty()) {
               return;
            }

            stand.setItemInHand(InteractionHand.MAIN_HAND, projectileSource.copyWithCount(1));
            if (!(user instanceof Player player) || !player.isCreative()) {
               projectileSource.shrink(1);
            }

            return;
         }

         return;
      }
   }

   @Override
   public boolean conditionsMet(A attacker) {
      ItemStack holdItem = attacker.getBaseEntity().getItemInHand(InteractionHand.MAIN_HAND);
      return super.conditionsMet(attacker) && (JUtils.isHoldingSomethingThrowable(attacker.getUser()) || !holdItem.isEmpty());
   }

   @Override
   public void onCancel(A attacker) {
      LivingEntity baseEntity = attacker.getBaseEntity();
      Containers.dropItemStack(
         baseEntity.level(), baseEntity.getX(), baseEntity.getY(), baseEntity.getZ(), baseEntity.getItemInHand(InteractionHand.MAIN_HAND)
      );
   }

   @NonNull
   protected TossChargeMove<A> getThis() {
      return this;
   }

   @NonNull
   public TossChargeMove<A> copy() {
      return this.copyExtras(new TossChargeMove<>(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance(), this.getMinimumCharge()));
   }

   public static class Type extends AbstractHoldableMove.Type<TossChargeMove<?>> {
      public static final TossChargeMove.Type INSTANCE = new TossChargeMove.Type();

      @NonNull
      @Override
      protected App<Mu<TossChargeMove<?>>, TossChargeMove<?>> buildCodec(Instance<TossChargeMove<?>> instance) {
         return instance.group(this.cooldown(), this.windup(), this.duration(), this.moveDistance(), this.minimumCharge()).apply(instance, TossChargeMove::new);
      }
   }
}
