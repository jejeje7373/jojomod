package com.jojo.mod.item;

import com.jojo.mod.client.renderer.StoneMaskRenderer;
import com.jojo.mod.client.sequence.StoneMaskUseSequence;
import com.jojo.mod.client.vampire.VampireClientData;
import com.jojo.mod.registry.ModSounds;
import com.jojo.mod.sequence.StoneMaskServerSequence;
import com.jojo.mod.vampire.VampireData;
import java.util.function.Consumer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.SingletonGeoAnimatable;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.animation.AnimatableManager.ControllerRegistrar;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

public class StoneMaskItem extends Item implements GeoItem {
   private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("stone_mask.idle");
   private static final RawAnimation SPIKES_OUT = RawAnimation.begin().thenPlay("stone_mask.spikes_out").thenLoop("stone_mask.spikes_hold");
   private static final RawAnimation RESET_IDLE = RawAnimation.begin().thenLoop("stone_mask.idle");
   private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

   public StoneMaskItem(Properties properties) {
      super(properties);
      SingletonGeoAnimatable.registerSyncedAnimatable(this);
   }

   public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
      ItemStack stack = player.getItemInHand(hand);
      if (hand != InteractionHand.MAIN_HAND) {
         return InteractionResultHolder.fail(stack);
      } else if (level.isClientSide()) {
         if (VampireClientData.isVampire()) {
            player.displayClientMessage(Component.translatable("message.jojo.vampire_already_vampire"), true);
            return InteractionResultHolder.fail(stack);
         } else if (StoneMaskUseSequence.isActive()) {
            return InteractionResultHolder.fail(stack);
         } else {
            StoneMaskUseSequence.start(player);
            return InteractionResultHolder.sidedSuccess(stack, true);
         }
      } else if (VampireData.isVampire(player)) {
         player.displayClientMessage(Component.translatable("message.jojo.vampire_already_vampire"), true);
         return InteractionResultHolder.fail(stack);
      } else {
         if (player instanceof ServerPlayer serverPlayer) {
            boolean started = StoneMaskServerSequence.start(serverPlayer);
            if (!started) {
               return InteractionResultHolder.fail(stack);
            }

            level.playSound(
               null, player.getX(), player.getY(), player.getZ(), (SoundEvent)ModSounds.STONE_MASK_USE.get(), SoundSource.PLAYERS, 1.0F, 1.0F
            );
         }

         return InteractionResultHolder.sidedSuccess(stack, false);
      }
   }

   public void registerControllers(ControllerRegistrar controllers) {
      controllers.add(new AnimationController[]{new AnimationController(this, "stone_mask_controller", 0, state -> {
         state.setAnimation(IDLE);
         return PlayState.CONTINUE;
      }).triggerableAnim("spikes_out", SPIKES_OUT).triggerableAnim("reset_idle", RESET_IDLE)});
   }

   public AnimatableInstanceCache getAnimatableInstanceCache() {
      return this.cache;
   }

   public void initializeClient(Consumer<IClientItemExtensions> consumer) {
      consumer.accept(new IClientItemExtensions() {
         private StoneMaskRenderer renderer;

         public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if (this.renderer == null) {
               this.renderer = new StoneMaskRenderer();
            }

            return this.renderer;
         }
      });
   }
}
