package net.arna.jcraft.common.item;

import java.util.List;
import lombok.NonNull;
import net.arna.jcraft.api.component.living.CommonVampireComponent;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import org.jetbrains.annotations.Nullable;

public class BloodBottleItem extends Item {
   private static final int MAX_USE_TIME = 24;
   public static final float MAX_BLOOD = 16.0F;
   public static final int USAGE_COOLDOWN = 80;

   public BloodBottleItem(Properties settings) {
      super(settings);
   }

   @NonNull
   public InteractionResultHolder<ItemStack> use(@NonNull Level world, @NonNull Player user, @NonNull InteractionHand hand) {
      if (world == null) {
         throw new NullPointerException("world is marked non-null but is null");
      } else if (user == null) {
         throw new NullPointerException("user is marked non-null but is null");
      } else if (hand == null) {
         throw new NullPointerException("hand is marked non-null but is null");
      } else {
         InteractionResultHolder<ItemStack> result = super.use(world, user, hand);
         return result.getResult() == InteractionResult.FAIL ? result : ItemUtils.startUsingInstantly(world, user, hand);
      }
   }

   public ItemStack finishUsingItem(ItemStack stack, Level world, LivingEntity user) {
      Player playerEntity = user instanceof Player ? (Player)user : null;
      CompoundTag nbt = stack.getOrCreateTag();
      float blood = nbt.getFloat("Blood");
      if (blood >= 0.5F) {
         CommonVampireComponent vampireComponent = JComponentPlatformUtils.getVampirism(playerEntity);
         if (vampireComponent.isVampire()) {
            boolean full = blood >= 1.0F;
            if (playerEntity != null) {
               playerEntity.awardStat(Stats.ITEM_USED.get(this));
               if (!playerEntity.getAbilities().instabuild && vampireComponent.getBlood() < 20.0F) {
                  nbt.putFloat("Blood", Math.max(--blood, 0.0F));
               }

               playerEntity.getCooldowns().addCooldown(this, 80);
            }

            if (!world.isClientSide) {
               if (playerEntity instanceof ServerPlayer) {
                  CriteriaTriggers.CONSUME_ITEM.trigger((ServerPlayer)playerEntity, stack);
               }

               vampireComponent.setBlood(vampireComponent.getBlood() + (float)(full ? 2 : 1));
            }

            user.gameEvent(GameEvent.DRINK);
         }
      }

      return stack;
   }

   public ItemStack getDefaultInstance() {
      ItemStack stack = super.getDefaultInstance();
      stack.getOrCreateTag().putFloat("Blood", 0.0F);
      return stack;
   }

   public UseAnim getUseAnimation(ItemStack stack) {
      return (double)stack.getOrCreateTag().getFloat("Blood") >= 0.5 ? UseAnim.DRINK : UseAnim.NONE;
   }

   public void appendHoverText(ItemStack stack, @Nullable Level world, List<Component> tooltip, TooltipFlag context) {
      CompoundTag nbt = stack.getTag();
      if (nbt != null && nbt.contains("Blood")) {
         tooltip.add(
            Component.empty()
               .append(Component.translatable("jcraft.blood_bottle.units"))
               .append(Component.literal(" "))
               .append(nbt.getFloat("Blood") + "/16.0")
         );
      }

      super.appendHoverText(stack, world, tooltip, context);
   }

   public InteractionResult interactLivingEntity(ItemStack stack, Player user, LivingEntity entity, InteractionHand hand) {
      if (!user.getCooldowns().isOnCooldown(this) && JUtils.canAct(user)) {
         float bloodMult = JUtils.getBloodMult(entity);
         if (bloodMult <= 0.0F) {
            return InteractionResult.PASS;
         } else {
            user.getCooldowns().addCooldown(this, 15);
            if (!user.level().isClientSide()) {
               entity.hurt(user.level().damageSources().playerAttack(user), 2.0F);
               CompoundTag nbtCompound = stack.getOrCreateTag();
               float blood = nbtCompound.getFloat("Blood");
               float newBlood = blood + bloodMult;
               if (blood <= 32.0F && newBlood > 16.0F) {
                  newBlood = 16.0F;
               }

               nbtCompound.putFloat("Blood", newBlood);
               user.setItemInHand(hand, stack);
            }

            return InteractionResult.SUCCESS;
         }
      } else {
         return InteractionResult.PASS;
      }
   }

   public int getUseDuration(ItemStack stack) {
      return 24;
   }
}
