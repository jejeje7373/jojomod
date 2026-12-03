package net.arna.jcraft.common.item;

import java.util.List;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class StandDiscItem extends Item {
   private static final TextColor[] SKIN_LEVEL_COLORS = new TextColor[]{
      TextColor.fromLegacyFormat(ChatFormatting.GRAY),
      TextColor.fromLegacyFormat(ChatFormatting.RED),
      TextColor.fromLegacyFormat(ChatFormatting.BLUE),
      TextColor.fromLegacyFormat(ChatFormatting.LIGHT_PURPLE)
   };
   private static final Component DEFAULT_SKIN = Component.literal("Default");

   public StandDiscItem(Properties settings) {
      super(settings);
   }

   @NotNull
   public UseAnim getUseAnimation(@NotNull ItemStack stack) {
      return UseAnim.EAT;
   }

   @NonNull
   public InteractionResultHolder<ItemStack> use(Level world, Player user, @NonNull InteractionHand hand) {
      if (hand == null) {
         throw new NullPointerException("hand is marked non-null but is null");
      } else {
         ItemStack itemStack = user.getItemInHand(hand);
         if (world.isClientSide) {
            return InteractionResultHolder.pass(itemStack);
         } else if (JCraft.wasRecentlyAttacked(user.getCombatTracker())) {
            user.displayClientMessage(Component.translatable("jcraft.disc.combat"), true);
            return InteractionResultHolder.fail(itemStack);
         } else {
            int itemSkin = 0;
            CompoundTag data = itemStack.getOrCreateTag();
            boolean oneUse = data.getByte("OneUse") != 0;
            StandType itemStand = StandTypeUtil.readFromNBT(data, "StandID");
            if (data.contains("Skin", 3)) {
               itemSkin = data.getInt("Skin");
            }

            if (itemStand != null && JCraft.getExclusiveStandsData().isStandUsed(itemStand)) {
               user.displayClientMessage(Component.translatable("jcraft.disc.stand_in_use"), true);
               return InteractionResultHolder.fail(itemStack);
            } else {
               CommonStandComponent standData = JComponentPlatformUtils.getStandComponent(user);
               StandType userStand = standData.getType();
               int userSkin = standData.getSkin();
               if (oneUse && !StandTypeUtil.isNone(userStand)) {
                  user.displayClientMessage(Component.translatable("jcraft.disc.fragile_has_stand").withStyle(ChatFormatting.RED), true);
                  return InteractionResultHolder.fail(itemStack);
               } else if (itemStand != userStand || itemStand != null && itemSkin != userSkin) {
                  standData.setTypeAndSkin(itemStand, itemSkin, false);
                  if (userStand == null) {
                     data.remove("StandID");
                     data.remove("Skin");
                  } else {
                     data.putString("StandID", userStand.getId().toString());
                     data.putInt("Skin", userSkin);
                  }

                  StandEntity<?, ?> stand = standData.getStand();
                  if (stand != null) {
                     stand.desummon();
                     if (!stand.isRemoved()) {
                        stand.discard();
                     }

                     standData.setStand(null);
                  }

                  JCraft.summon(world, user);
                  user.getCooldowns().addCooldown(this, 20);
                  if (oneUse) {
                     itemStack.shrink(1);
                  }

                  return InteractionResultHolder.success(itemStack);
               } else {
                  if (itemStand != null) {
                     user.displayClientMessage(Component.translatable("jcraft.disc.same_stand"), true);
                  }

                  return InteractionResultHolder.fail(itemStack);
               }
            }
         }
      }
   }

   public void appendHoverText(@NotNull ItemStack stack, @Nullable Level world, @NotNull List<Component> tooltip, @NotNull TooltipFlag context) {
      StandType type = getStandType(stack);
      if (type == null) {
         tooltip.add(Component.literal("Empty").withStyle(s -> s.applyFormat(ChatFormatting.GRAY)));
      } else {
         StandData data = type.getData();
         tooltip.add(data.getInfo().getName().copy().withStyle(s -> s.withColor(data.isEvolution() ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GRAY)));
         int skin = getSkin(stack);
         tooltip.add(
            (skin != 0 && skin < data.getInfo().getSkinCount() ? data.getInfo().getSkinNames().get(skin - 1) : DEFAULT_SKIN)
               .copy()
               .withStyle(s -> s.withColor(SKIN_LEVEL_COLORS[skin]))
         );
      }
   }

   public static ItemStack createDiscStack(StandType type, int skin, boolean oneUse) {
      if (skin >= 0 && skin < type.getData().getInfo().getSkinCount()) {
         ItemStack stack = new ItemStack((ItemLike)JItemRegistry.STAND_DISC.get());
         CompoundTag nbt = stack.getOrCreateTag();
         nbt.putString("StandID", type.getId().toString());
         nbt.putInt("Skin", skin);
         if (oneUse) {
            nbt.putByte("OneUse", (byte)1);
         }

         return stack;
      } else {
         throw new IndexOutOfBoundsException("Skin out of bounds");
      }
   }

   public static ItemStack createDiscStack(StandType type, int skin) {
      return createDiscStack(type, skin, false);
   }

   public static boolean isEmptyDisc(ItemStack stack) {
      return stack.getTag() == null || !stack.getTag().contains("StandID", 3);
   }

   public static StandType getStandType(ItemStack stack) {
      if (!stack.is((Item)JItemRegistry.STAND_DISC.get())) {
         return null;
      } else {
         CompoundTag nbt = stack.getTag();
         return nbt != null && nbt.contains("StandID") ? StandTypeUtil.readFromNBT(nbt, "StandID") : null;
      }
   }

   public static void setSkin(ItemStack stack, int skin) {
      if (stack.is((Item)JItemRegistry.STAND_DISC.get())) {
         CompoundTag nbt = stack.getOrCreateTag();
         nbt.putInt("Skin", skin);
      }
   }

   public static int getSkin(ItemStack stack) {
      if (!stack.is((Item)JItemRegistry.STAND_DISC.get())) {
         return 0;
      } else {
         CompoundTag nbt = stack.getTag();
         return nbt != null && nbt.contains("Skin", 3) ? nbt.getInt("Skin") : 0;
      }
   }
}
