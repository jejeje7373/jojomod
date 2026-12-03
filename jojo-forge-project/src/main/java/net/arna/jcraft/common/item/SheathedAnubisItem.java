package net.arna.jcraft.common.item;

import dev.architectury.registry.registries.RegistrySupplier;
import java.util.List;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.spec.SpecType;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class SheathedAnubisItem extends SpecObtainmentItem {
   public SheathedAnubisItem(Properties settings, RegistrySupplier<SpecType> spec) {
      super(settings, spec);
   }

   @NotNull
   public UseAnim getUseAnimation(@NotNull ItemStack stack) {
      return UseAnim.BLOCK;
   }

   public int getUseDuration(@NotNull ItemStack stack) {
      return 72000;
   }

   public void appendHoverText(@NotNull ItemStack stack, @Nullable Level world, List<Component> tooltip, @NotNull TooltipFlag context) {
      tooltip.add(Component.translatable("jcraft.anubis.namedesc"));
      tooltip.add(Component.translatable("jcraft.anubis.bloodthirstdesc"));
      tooltip.add(Component.translatable("jcraft.anubis.removaldesc"));
      tooltip.add(Component.translatable("jcraft.sheathedanubis.blockdesc"));
      tooltip.add(Component.translatable("jcraft.sheathedanubis.desc"));
      super.appendHoverText(stack, world, tooltip, context);
   }

   @NotNull
   public InteractionResultHolder<ItemStack> use(@NotNull Level world, Player user, @NotNull InteractionHand hand) {
      ItemStack itemStack = user.getItemInHand(hand);
      if (user.isShiftKeyDown()) {
         user.startUsingItem(hand);
      } else {
         if (world.isClientSide) {
            return InteractionResultHolder.fail(itemStack);
         }

         StandEntity<?, ?> stand = JUtils.getStand(user);
         if (stand != null && stand.blocking) {
            return InteractionResultHolder.fail(itemStack);
         }

         ServerLevel serverWorld = (ServerLevel)world;
         boolean specChanged = this.tryGetSpec(user);
         if (specChanged) {
            JUtils.serverPlaySound((SoundEvent)JSoundRegistry.ANUBIS_UNSHEATHE.get(), serverWorld, user.position());
            JUtils.serverPlaySound((SoundEvent)JSoundRegistry.ANUBIS_SPECCHANGE.get(), serverWorld, user.position());
            user.setItemInHand(hand, new ItemStack((ItemLike)JItemRegistry.ANUBIS.get()));
         } else if (!this.warned) {
            JUtils.serverPlaySound((SoundEvent)JSoundRegistry.ANUBIS_UNSHEATHE.get(), serverWorld, user.position());
            user.setItemInHand(hand, new ItemStack((ItemLike)JItemRegistry.ANUBIS.get()));
         }
      }

      return InteractionResultHolder.consume(itemStack);
   }

   public void inventoryTick(@NotNull ItemStack stack, @NotNull Level world, @NotNull Entity entity, int slot, boolean selected) {
      super.inventoryTick(stack, world, entity, slot, selected);
      if (!world.isClientSide) {
         if (entity instanceof Player player) {
            AnubisItem.handleAnubisEffects(player.getLastHurtMobTimestamp() - player.tickCount, player);
         }
      }
   }
}
