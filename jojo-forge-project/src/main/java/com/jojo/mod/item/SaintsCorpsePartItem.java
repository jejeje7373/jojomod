package com.jojo.mod.item;

import com.jojo.mod.mob.StandMobSupport;
import com.jojo.mod.network.ModNetwork;
import com.jojo.mod.spin.SaintsCorpseEvents;
import com.jojo.mod.spin.SpinData;
import com.jojo.mod.stand.StandManager;
import com.jojo.mod.stand.StandType;
import com.jojo.mod.stand.tusk.TuskManager;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public final class SaintsCorpsePartItem extends Item {
   public enum Part {
      RIGHT_ARM("right_arm", true),
      LEFT_ARM("left_arm", false),
      HEART("heart", false),
      EYES("eyes", false),
      SPINE("spine", false),
      RIB_CAGE("rib_cage", false);

      private final String id;
      private final boolean awakensTuskWithSpin;

      Part(String id, boolean awakensTuskWithSpin) {
         this.id = id;
         this.awakensTuskWithSpin = awakensTuskWithSpin;
      }

      public String id() {
         return this.id;
      }

      public boolean awakensTuskWithSpin() {
         return this.awakensTuskWithSpin;
      }
   }

   private final SaintsCorpsePartItem.Part part;

   public SaintsCorpsePartItem(SaintsCorpsePartItem.Part part, Properties properties) {
      super(properties);
      this.part = part;
   }

   public SaintsCorpsePartItem.Part getPart() {
      return this.part;
   }

   @Override
   public boolean isFoil(ItemStack stack) {
      return this.part == SaintsCorpsePartItem.Part.RIGHT_ARM || super.isFoil(stack);
   }

   @Override
   public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
      ItemStack stack = player.getItemInHand(hand);
      if (this.part == SaintsCorpsePartItem.Part.RIGHT_ARM) {
         if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            if (!SpinData.isSpinUser(serverPlayer)) {
               serverPlayer.displayClientMessage(
                  Component.translatable("message.jojo.corpse.right_arm_requires_spin").withStyle(ChatFormatting.RED),
                  true
               );
               return InteractionResultHolder.fail(stack);
            }

            if (StandManager.getStandType(serverPlayer).orElse(null) == StandType.TUSK) {
               serverPlayer.displayClientMessage(
                  Component.translatable("message.jojo.corpse.tusk_already_awakened").withStyle(ChatFormatting.GOLD),
                  true
               );
               return InteractionResultHolder.pass(stack);
            }

            SaintsCorpseEvents.clearNonTuskStandsForRightArm(serverPlayer);
            SpinData.setCorpseRightArmAbsorbed(serverPlayer, true);
            SpinData.setCorpseLeftArmBound(serverPlayer, true);
            ModNetwork.sendSpinCorpseBinding(serverPlayer);
            ModNetwork.sendSpinSync(serverPlayer);

            if (!serverPlayer.getAbilities().instabuild) {
               stack.shrink(1);
            }

            TuskManager.tryAwakenAct1(serverPlayer);
            ServerLevel serverLevel = serverPlayer.serverLevel();
            serverLevel.sendParticles(
               ParticleTypes.TOTEM_OF_UNDYING,
               serverPlayer.getX(),
               serverPlayer.getY() + 1.0,
               serverPlayer.getZ(),
               32,
               0.45,
               0.65,
               0.45,
               0.15
            );
            serverLevel.playSound(
               null,
               serverPlayer.getX(),
               serverPlayer.getY(),
               serverPlayer.getZ(),
               SoundEvents.TOTEM_USE,
               SoundSource.PLAYERS,
               0.85F,
               1.15F
            );
            serverPlayer.awardStat(Stats.ITEM_USED.get(this));
         }

         return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
      } else {
         if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            if (serverPlayer.getCooldowns().isOnCooldown(this)) {
               return InteractionResultHolder.pass(stack);
            }

            ServerLevel serverLevel = serverPlayer.serverLevel();
            boolean hasAnyStand = StandManager.ownsAnyStand(serverPlayer) || StandMobSupport.hasJCraftStand(serverPlayer);
            if (!serverPlayer.getAbilities().instabuild) {
               stack.shrink(1);
            }

            // Non-Right-Arm Corpse Parts NEVER awaken Tusk ACT 1,
            // but have a low probability of awakening ANOTHER Stand if the player has no Stand yet.
            if (!hasAnyStand
               && serverPlayer.getRandom().nextFloat() < SaintsCorpseEvents.OTHER_PART_STAND_CHANCE
               && SaintsCorpseEvents.grantRandomOtherStandFromCorpse(serverPlayer)) {
               SaintsCorpseEvents.playCorpseStandAwakenedEffects(serverLevel, serverPlayer);
               serverPlayer.awardStat(Stats.ITEM_USED.get(this));
               return InteractionResultHolder.sidedSuccess(stack, false);
            }

            serverPlayer.getCooldowns().addCooldown(this, 60);
            serverPlayer.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 600, 1, false, true));
            serverPlayer.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1, false, true));
            serverPlayer.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 400, 0, false, true));
            serverLevel.sendParticles(
               ParticleTypes.END_ROD,
               serverPlayer.getX(),
               serverPlayer.getY() + 1.0,
               serverPlayer.getZ(),
               20,
               0.35,
               0.55,
               0.35,
               0.06
            );
            serverLevel.playSound(
               null,
               serverPlayer.getX(),
               serverPlayer.getY(),
               serverPlayer.getZ(),
               SoundEvents.BEACON_POWER_SELECT,
               SoundSource.PLAYERS,
               0.8F,
               1.2F
            );
            serverPlayer.displayClientMessage(
               Component.translatable("message.jojo.corpse.other_part_blessing").withStyle(ChatFormatting.YELLOW),
               true
            );
            serverPlayer.awardStat(Stats.ITEM_USED.get(this));
         }

         return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
      }
   }

   @Override
   public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
      if (this.part == SaintsCorpsePartItem.Part.RIGHT_ARM) {
         tooltip.add(Component.translatable("item.jojo.saints_corpse_right_arm.desc").withStyle(ChatFormatting.GOLD));
      } else {
         tooltip.add(Component.translatable("item.jojo.saints_corpse_part.desc").withStyle(ChatFormatting.YELLOW));
      }
   }
}
