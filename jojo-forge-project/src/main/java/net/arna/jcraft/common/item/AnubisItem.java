package net.arna.jcraft.common.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.google.common.collect.ImmutableMultimap.Builder;
import java.util.List;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public class AnubisItem extends Item {
   private final Multimap<Attribute, AttributeModifier> attributeModifiers;

   public AnubisItem(Properties settings) {
      super(settings);
      Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
      builder.put(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_UUID, "Weapon modifier", 6.0, Operation.ADDITION));
      builder.put(Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_UUID, "Weapon modifier", -2.4, Operation.ADDITION));
      this.attributeModifiers = builder.build();
   }

   public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
      return slot == EquipmentSlot.MAINHAND ? this.attributeModifiers : super.getDefaultAttributeModifiers(slot);
   }

   public boolean canAttackBlock(BlockState state, Level world, BlockPos pos, Player miner) {
      return !miner.isCreative();
   }

   public void appendHoverText(ItemStack stack, @Nullable Level world, List<Component> tooltip, TooltipFlag context) {
      tooltip.add(Component.translatable("jcraft.anubis.namedesc"));
      tooltip.add(Component.translatable("jcraft.anubis.bloodthirstdesc"));
      tooltip.add(Component.translatable("jcraft.anubis.removaldesc"));
      tooltip.add(Component.translatable("jcraft.anubis.desc"));
      super.appendHoverText(stack, world, tooltip, context);
   }

   public UseAnim getUseAnimation(ItemStack stack) {
      return UseAnim.NONE;
   }

   public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
      ItemStack item = user.getItemInHand(hand);
      StandEntity<?, ?> stand = JUtils.getStand(user);
      if (!user.isShiftKeyDown() && !world.isClientSide && (stand == null || !stand.blocking)) {
         JUtils.serverPlaySound((SoundEvent)JSoundRegistry.ANUBIS_SHEATHE.get(), (ServerLevel)world, user.position());
         user.setItemInHand(hand, new ItemStack((ItemLike)JItemRegistry.ANUBIS_SHEATHED.get()));
         return InteractionResultHolder.success(item);
      } else {
         return InteractionResultHolder.fail(item);
      }
   }

   public static void handleAnubisEffects(int timeSinceAttack, Player player) {
      if (timeSinceAttack > -6000) {
         player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 20, 0, true, false));
      } else if (timeSinceAttack < -12000) {
         player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 20, 0, true, false));
         if (timeSinceAttack < -18000) {
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 20, 0, true, false));
            if (timeSinceAttack < -24000) {
               player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 20, 0, true, false));
               if (timeSinceAttack < -30000) {
                  player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 0, true, false));
               }
            }
         }
      }
   }

   public void inventoryTick(ItemStack stack, Level world, Entity entity, int slot, boolean selected) {
      super.inventoryTick(stack, world, entity, slot, selected);
      if (!world.isClientSide) {
         if (entity instanceof Player player) {
            handleAnubisEffects(player.getLastHurtMobTimestamp() - player.tickCount, player);
         }
      }
   }
}
