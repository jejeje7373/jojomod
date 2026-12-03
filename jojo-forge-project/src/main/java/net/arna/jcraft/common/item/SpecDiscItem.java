package net.arna.jcraft.common.item;

import java.util.List;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.player.CommonSpecComponent;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.spec.SpecData;
import net.arna.jcraft.api.spec.SpecType;
import net.arna.jcraft.api.spec.SpecTypeUtil;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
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

public class SpecDiscItem extends Item {
   private static final String SPEC_ID = "SpecID";

   public SpecDiscItem(Properties settings) {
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
            CompoundTag data = itemStack.getOrCreateTag();
            SpecType itemSpec = SpecTypeUtil.readFromNBT(data, "SpecID");
            CommonSpecComponent specData = JComponentPlatformUtils.getSpecData(user);
            SpecType userSpec = specData.getType();
            if (itemSpec == userSpec && itemSpec != null) {
               user.displayClientMessage(Component.translatable("jcraft.disc.same_spec"), true);
               return InteractionResultHolder.fail(itemStack);
            } else {
               specData.setType(itemSpec);
               if (userSpec == null) {
                  data.remove("SpecID");
               } else {
                  data.putString("SpecID", userSpec.getId().toString());
               }

               user.getCooldowns().addCooldown(this, 20);
               return InteractionResultHolder.success(itemStack);
            }
         }
      }
   }

   public void appendHoverText(@NotNull ItemStack stack, @Nullable Level world, @NotNull List<Component> tooltip, @NotNull TooltipFlag context) {
      SpecType type = getSpecType(stack);
      if (type == null) {
         tooltip.add(Component.literal("Empty").withStyle(s -> s.applyFormat(ChatFormatting.GRAY)));
      } else {
         SpecData data = type.getData();
         tooltip.add(data.getName().copy().withStyle(s -> s.withColor(ChatFormatting.GRAY)));
      }
   }

   public static ItemStack createDiscStack(SpecType type) {
      ItemStack stack = new ItemStack((ItemLike)JItemRegistry.SPEC_DISC.get());
      CompoundTag nbt = stack.getOrCreateTag();
      nbt.putString("SpecID", type.getId().toString());
      return stack;
   }

   public static boolean isEmptyDisc(ItemStack stack) {
      return stack.getTag() == null || !stack.getTag().contains("SpecID", 3);
   }

   public static SpecType getSpecType(ItemStack stack) {
      if (!stack.is((Item)JItemRegistry.SPEC_DISC.get())) {
         return null;
      } else {
         CompoundTag nbt = stack.getTag();
         return nbt != null && nbt.contains("SpecID") ? SpecTypeUtil.readFromNBT(nbt, "SpecID") : null;
      }
   }
}
