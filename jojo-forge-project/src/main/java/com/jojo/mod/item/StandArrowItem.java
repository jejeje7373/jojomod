package com.jojo.mod.item;

import com.jojo.mod.client.renderer.StandArrowRenderer;
import com.jojo.mod.client.sequence.StandArrowUseSequence;
import com.jojo.mod.client.sequence.StoneMaskUseSequence;
import com.jojo.mod.client.stand.StandClientState;
import com.jojo.mod.sequence.StandArrowServerSequence;
import java.util.List;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.SingletonGeoAnimatable;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager.ControllerRegistrar;
import software.bernie.geckolib.util.GeckoLibUtil;

public final class StandArrowItem extends Item implements GeoItem {
   private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

   public StandArrowItem(Properties properties) {
      super(properties);
      SingletonGeoAnimatable.registerSyncedAnimatable(this);
   }

   public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
      ItemStack stack = player.getItemInHand(hand);
      if (hand != InteractionHand.MAIN_HAND) {
         return InteractionResultHolder.fail(stack);
      } else if (player.getCooldowns().isOnCooldown(this)) {
         return InteractionResultHolder.fail(stack);
      } else {
         if (level.isClientSide()) {
            if (StandClientState.isLocalStandOwned()) {
               player.displayClientMessage(Component.literal("You already have a Stand"), true);
               return InteractionResultHolder.fail(stack);
            }

            if (StoneMaskUseSequence.isActive() || StandArrowUseSequence.isActive()) {
               return InteractionResultHolder.fail(stack);
            }

            if (!StandArrowUseSequence.start(player)) {
               return InteractionResultHolder.fail(stack);
            }
         } else if (player instanceof ServerPlayer serverPlayer && !StandArrowServerSequence.start(serverPlayer)) {
            return InteractionResultHolder.fail(stack);
         }

         player.getCooldowns().addCooldown(this, 220);
         return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
      }
   }

   public void registerControllers(ControllerRegistrar controllers) {
   }

   public AnimatableInstanceCache getAnimatableInstanceCache() {
      return this.cache;
   }

   public void initializeClient(Consumer<IClientItemExtensions> consumer) {
      consumer.accept(new IClientItemExtensions() {
         private StandArrowRenderer renderer;

         public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if (this.renderer == null) {
               this.renderer = new StandArrowRenderer();
            }

            return this.renderer;
         }
      });
   }

   public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
      tooltip.add(Component.translatable("item.jojo.stand_arrow.desc"));
      super.appendHoverText(stack, level, tooltip, flag);
   }
}
