package net.arna.jcraft.common.attack.moves.silverchariot;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractBarrageAttack;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class SpinBarrageAttack<A extends IAttacker<? extends A, ?>> extends AbstractBarrageAttack<SpinBarrageAttack<A>, A> {
   public SpinBarrageAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset, int interval
   ) {
      super(cooldown, windup, duration, moveDistance, damage, stun, hitboxSize, knockback, offset, interval);
   }

   @NonNull
   @Override
   public MoveType<SpinBarrageAttack<A>> getMoveType() {
      return SpinBarrageAttack.Type.INSTANCE.cast();
   }

   @Override
   public void onInitiate(A attacker) {
      LivingEntity user = attacker.getUser();
      if (user != null) {
         ItemStack mainHand = user.getMainHandItem();
         ItemStack offHand = user.getOffhandItem();
         if (mainHand.is((Item)JItemRegistry.ANUBIS.get())) {
            attacker.getBaseEntity().setItemInHand(InteractionHand.OFF_HAND, mainHand.copy());
            mainHand.shrink(1);
            return;
         }

         if (offHand.is((Item)JItemRegistry.ANUBIS.get())) {
            attacker.getBaseEntity().setItemInHand(InteractionHand.OFF_HAND, offHand.copy());
            offHand.shrink(1);
            return;
         }
      }

      super.onInitiate(attacker);
   }

   @Override
   public void onCancel(A attacker) {
      this.giveBack(attacker);
   }

   @Override
   public void activeTick(A attacker, int moveStun) {
      if (moveStun == 1) {
         this.giveBack(attacker);
      }

      super.activeTick(attacker, moveStun);
   }

   private void giveBack(A attacker) {
      LivingEntity user = attacker.getUser();
      ItemStack itemStack = attacker.getBaseEntity().getOffhandItem();
      if (user != null && !itemStack.isEmpty()) {
         if (user instanceof ServerPlayer serverPlayer) {
            serverPlayer.addItem(itemStack);
         } else {
            user.setItemInHand(InteractionHand.MAIN_HAND, itemStack.copy());
         }

         itemStack.shrink(1);
      }
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      return super.perform(attacker, user);
   }

   @NonNull
   protected SpinBarrageAttack<A> getThis() {
      return this;
   }

   @NonNull
   public SpinBarrageAttack<A> copy() {
      return this.copyExtras(
         new SpinBarrageAttack<>(
            this.getCooldown(),
            this.getWindup(),
            this.getDuration(),
            this.getMoveDistance(),
            this.getDamage(),
            this.getStun(),
            this.getHitboxSize(),
            this.getKnockback(),
            this.getOffset(),
            this.getInterval()
         )
      );
   }

   public static class Type extends AbstractBarrageAttack.Type<SpinBarrageAttack<?>> {
      public static final SpinBarrageAttack.Type INSTANCE = new SpinBarrageAttack.Type();

      @NonNull
      @Override
      protected App<Mu<SpinBarrageAttack<?>>, SpinBarrageAttack<?>> buildCodec(Instance<SpinBarrageAttack<?>> instance) {
         return this.barrageDefault(instance, SpinBarrageAttack::new);
      }
   }
}
