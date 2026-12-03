package net.arna.jcraft.common.attack.moves.ranger;

import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonGunslingerComponent;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.spec.RangerSpec;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class RangerHolsterMove extends AbstractMove<RangerHolsterMove, RangerSpec> {
   public RangerHolsterMove(int cooldown, int windup, int duration, float moveDistance) {
      super(cooldown, windup, duration, moveDistance);
   }

   private static boolean canHolster(ItemStack stack) {
      return !stack.isEmpty() && stack.getMaxStackSize() == 1;
   }

   public boolean conditionsMet(RangerSpec attacker) {
      LivingEntity user = attacker.getUser();
      return super.conditionsMet(attacker) && (JComponentPlatformUtils.getGunslinger(user).hasHolsteredItem() || canHolster(user.getMainHandItem()));
   }

   @NonNull
   public Set<LivingEntity> perform(RangerSpec attacker, LivingEntity user) {
      CommonGunslingerComponent gunslinger = JComponentPlatformUtils.getGunslinger(user);
      ItemStack holstered = gunslinger.getHolsteredItem();
      ItemStack held = user.getMainHandItem();
      if (holstered.isEmpty()) {
         gunslinger.setHolsteredItem(held.copy());
         user.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         attacker.playAttackerSound((SoundEvent)JSoundRegistry.RANGER_REHOLSTER.get(), 1.0F, 1.0F, false, true);
      } else if (canHolster(held)) {
         gunslinger.setHolsteredItem(held.copy());
         user.setItemInHand(InteractionHand.MAIN_HAND, holstered);
         attacker.playAttackerSound((SoundEvent)JSoundRegistry.RANGER_UNHOLSTER.get(), 1.0F, 1.0F, false, true);
      } else {
         if (!held.isEmpty()) {
            if (user.getOffhandItem().isEmpty()) {
               user.setItemInHand(InteractionHand.OFF_HAND, held);
            } else if (user instanceof Player player) {
               player.drop(held, false);
            } else {
               user.spawnAtLocation(held);
            }
         }

         gunslinger.setHolsteredItem(ItemStack.EMPTY);
         user.setItemInHand(InteractionHand.MAIN_HAND, holstered);
         attacker.playAttackerSound((SoundEvent)JSoundRegistry.RANGER_UNHOLSTER.get(), 1.0F, 1.0F, false, true);
      }

      return Set.of();
   }

   @NonNull
   @Override
   public MoveType<RangerHolsterMove> getMoveType() {
      return RangerHolsterMove.Type.INSTANCE;
   }

   @NonNull
   protected RangerHolsterMove getThis() {
      return this;
   }

   @NonNull
   public RangerHolsterMove copy() {
      return this.copyExtras(new RangerHolsterMove(this.getCooldown(), this.getWindup(), this.getDuration(), this.getMoveDistance()));
   }

   public static class Type extends AbstractMove.Type<RangerHolsterMove> {
      public static final RangerHolsterMove.Type INSTANCE = new RangerHolsterMove.Type();

      @NonNull
      @Override
      protected App<Mu<RangerHolsterMove>, RangerHolsterMove> buildCodec(Instance<RangerHolsterMove> instance) {
         return this.baseDefault(instance, RangerHolsterMove::new);
      }
   }
}
