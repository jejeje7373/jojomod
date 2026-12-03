package net.arna.jcraft.common.item;

import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.network.s2c.ShaderActivationPacket;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public class DebugWand extends Item {
   public DebugWand(Properties settings) {
      super(settings);
   }

   public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
      if (world.isClientSide) {
         return InteractionResultHolder.pass(user.getItemInHand(hand));
      } else {
         if (user.isShiftKeyDown()) {
            world.playSound(null, user.blockPosition(), (SoundEvent)JSoundRegistry.TW_TS_CLEAN.get(), SoundSource.PLAYERS, 1.2F, 1.0F);
            ShaderActivationPacket.send((ServerPlayer)user, user, 0, 120, ShaderActivationPacket.Type.ZA_WARUDO);
         }

         return super.use(world, user, hand);
      }
   }

   public InteractionResult useOn(UseOnContext context) {
      Player player = context.getPlayer();
      Level level = context.getLevel();
      if (player != null && !level.isClientSide) {
         ArmorStand armorStand = (ArmorStand)level.getNearestEntity(
            ArmorStand.class, TargetingConditions.DEFAULT, player, player.getX(), player.getY(), player.getZ(), player.getBoundingBox().inflate(32.0)
         );
         JComponentPlatformUtils.getGrab(player).startGrab(armorStand, 80, 0.4);
         if (!player.isShiftKeyDown()) {
            JComponentPlatformUtils.getShockwaveHandler(context.getLevel()).addShockwave(context.getClickLocation(), player.getLookAngle());
         }

         return super.useOn(context);
      } else {
         return InteractionResult.PASS;
      }
   }
}
