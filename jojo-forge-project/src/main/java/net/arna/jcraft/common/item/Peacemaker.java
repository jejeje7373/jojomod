package net.arna.jcraft.common.item;

import java.util.List;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.common.entity.projectile.BulletProjectile;
import net.arna.jcraft.common.system.GunAiming;
import net.arna.jcraft.common.tickable.PeacemakerReload;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class Peacemaker extends Item {
   public static final String SHOTS_ID = "Shots";
   public static final String RELOADING_ID = "Reloading";
   public static final String ANIMATION_ID = "Animation";
   public static final String ANIMATION_SEQUENCE_ID = "AnimationSequence";
   public static final String COCKED_ID = "Cocked";
   public static final int MAX_ROUNDS = 6;
   private static final int FIRE_TICKS = 8;
   private static final int COCK_INPUT_LOCKOUT = 2;
   public static final AzCommand FIRE = Attacks.createAnimationCommand("fire_controller", "fire", AzPlayBehaviors.PLAY_ONCE);
   public static final AzCommand COCK = Attacks.createAnimationCommand("base_controller", "cock", AzPlayBehaviors.PLAY_ONCE);

   public Peacemaker(Properties settings) {
      super(settings);
   }

   public static void markAnimation(ItemStack stack, String animation) {
      if (animation != null && !animation.isEmpty()) {
         CompoundTag data = stack.getOrCreateTag();
         data.putString("Animation", animation);
         data.putLong("AnimationSequence", data.getLong("AnimationSequence") + 1L);
      }
   }

   public void appendHoverText(ItemStack stack, @Nullable Level world, List<Component> tooltip, TooltipFlag context) {
      CompoundTag itemData = stack.getTag();
      if (itemData != null && itemData.contains("Shots")) {
         tooltip.add(Component.translatable("tooltip.jcraft.peacemaker.shots").append(" §e" + itemData.get("Shots")));
      }

      super.appendHoverText(stack, world, tooltip, context);
   }

   public boolean canAttackBlock(BlockState state, Level world, BlockPos pos, Player player) {
      return false;
   }

   public float getDestroySpeed(ItemStack stack, BlockState state) {
      return 0.0F;
   }

   public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
      return false;
   }

   public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
      return InteractionResultHolder.fail(user.getItemInHand(hand));
   }

   public void inventoryTick(ItemStack stack, Level world, Entity entity, int slot, boolean selected) {
      super.inventoryTick(stack, world, entity, slot, selected);
      if (!world.isClientSide) {
         CompoundTag data = stack.getTag();
         if (data != null && data.getBoolean("Reloading") && !PeacemakerReload.isReloading(stack)) {
            abortReload(stack, entity instanceof LivingEntity living ? living : null);
         }
      }
   }

   private static void startReload(ItemStack itemStack, Level world, Player user, InteractionHand hand) {
      CompoundTag data = itemStack.getOrCreateTag();
      data.putBoolean("Reloading", true);
      data.putBoolean("Cocked", false);
      int cooldownTicks = PeacemakerReload.totalTicks(plannedRounds(itemStack, user));
      user.getCooldowns().addCooldown((Item)JItemRegistry.PEACEMAKER.get(), cooldownTicks);
      user.getCooldowns().addCooldown((Item)JItemRegistry.FV_REVOLVER.get(), cooldownTicks);
      PeacemakerReload.start(user, world, hand, itemStack);
   }

   private static int plannedRounds(ItemStack itemStack, Player user) {
      int empty = 6 - itemStack.getOrCreateTag().getInt("Shots");
      return user.isCreative() ? empty : Math.min(empty, countBulletsInInventory(user));
   }

   public static boolean canLoadMore(ItemStack itemStack, LivingEntity user) {
      if (itemStack.getOrCreateTag().getInt("Shots") >= 6) {
         return false;
      } else {
         return !(user instanceof Player player) ? false : player.isCreative() || hasBulletInInventory(player);
      }
   }

   public static void loadRound(ItemStack itemStack, LivingEntity user) {
      if (user instanceof Player player) {
         CompoundTag data = itemStack.getOrCreateTag();
         int shots = data.getInt("Shots");
         if (shots < 6) {
            if (player.isCreative() || consumeBulletFromInventory(player)) {
               data.putInt("Shots", shots + 1);
            }
         }
      }
   }

   public static void finishReload(ItemStack itemStack, LivingEntity user) {
      clearReloadState(itemStack, user);
   }

   public static void abortReload(ItemStack itemStack, LivingEntity user) {
      clearReloadState(itemStack, user);
   }

   private static void clearReloadState(ItemStack itemStack, LivingEntity user) {
      itemStack.getOrCreateTag().putBoolean("Reloading", false);
   }

   public static boolean handleLeftClick(Player player) {
      return handleLeftClick(player, null);
   }

   public static boolean handleLeftClick(Player player, @Nullable Vec3 muzzle) {
      ItemStack peacemakerStack = player.getMainHandItem();
      if (!(peacemakerStack.getItem() instanceof Peacemaker)) {
         return false;
      } else {
         Level world = player.level();
         if (player.getCooldowns().isOnCooldown((Item)JItemRegistry.PEACEMAKER.get())) {
            return true;
         } else if (player.hasEffect((MobEffect)JStatusRegistry.DAZED.get())) {
            return true;
         } else {
            CompoundTag data = peacemakerStack.getOrCreateTag();
            if (data.getBoolean("Reloading")) {
               if (!world.isClientSide) {
                  PeacemakerReload.finishEarly(peacemakerStack, world);
                  int cooldownTicks = PeacemakerReload.endTicks();
                  player.getCooldowns().addCooldown((Item)JItemRegistry.PEACEMAKER.get(), cooldownTicks);
                  player.getCooldowns().addCooldown((Item)JItemRegistry.FV_REVOLVER.get(), cooldownTicks);
               }

               return true;
            } else if (data.getInt("Shots") < 1 && !player.isCreative()) {
               return true;
            } else {
               if (!world.isClientSide) {
                  if (data.getBoolean("Cocked")) {
                     data.putBoolean("Cocked", false);
                     player.getCooldowns().addCooldown((Item)JItemRegistry.PEACEMAKER.get(), 8);
                     player.getCooldowns().addCooldown((Item)JItemRegistry.FV_REVOLVER.get(), 8);
                     FIRE.sendForItem(player, peacemakerStack);
                     world.playSound(
                        null,
                        player.getX(),
                        player.getY(),
                        player.getZ(),
                        (SoundEvent)JSoundRegistry.PEACEMAKER_FIRE.get(),
                        SoundSource.PLAYERS,
                        1.0F,
                        1.0F
                     );
                     shoot(peacemakerStack, world, player, muzzle);
                  } else {
                     data.putBoolean("Cocked", true);
                     player.getCooldowns().addCooldown((Item)JItemRegistry.PEACEMAKER.get(), 2);
                     player.getCooldowns().addCooldown((Item)JItemRegistry.FV_REVOLVER.get(), 2);
                     COCK.sendForItem(player, peacemakerStack);
                     world.playSound(
                        null,
                        player.getX(),
                        player.getY(),
                        player.getZ(),
                        (SoundEvent)JSoundRegistry.GUN_COCK.get(),
                        SoundSource.PLAYERS,
                        1.0F,
                        1.0F
                     );
                  }
               }

               return true;
            }
         }
      }
   }

   public static boolean handleReloadInput(Player player) {
      ItemStack peacemakerStack = player.getMainHandItem();
      if (!(peacemakerStack.getItem() instanceof Peacemaker)) {
         return false;
      } else {
         Level world = player.level();
         if (!player.hasEffect((MobEffect)JStatusRegistry.DAZED.get()) && !player.isSpectator()) {
            CompoundTag data = peacemakerStack.getOrCreateTag();
            if (data.getInt("Shots") < 6 && !data.getBoolean("Reloading") && canLoadMore(peacemakerStack, player)) {
               if (!world.isClientSide) {
                  startReload(peacemakerStack, world, player, InteractionHand.MAIN_HAND);
               }

               return true;
            } else {
               return true;
            }
         } else {
            return true;
         }
      }
   }

   public static boolean isReloading(ItemStack itemStack) {
      CompoundTag data = itemStack.getTag();
      return data != null && data.getBoolean("Reloading");
   }

   public static void shoot(ItemStack itemStack, Level world, LivingEntity user) {
      shoot(itemStack, world, user, null);
   }

   public static void shoot(ItemStack itemStack, Level world, LivingEntity user, @Nullable Vec3 muzzle) {
      label54: {
         CompoundTag data = itemStack.getOrCreateTag();
         int shots = data.getInt("Shots");
         if (user instanceof Player player && player.isCreative()) {
            break label54;
         }

         if (shots < 1) {
            return;
         }

         data.putInt("Shots", shots - 1);
      }

      boolean aiming = GunAiming.isAiming(user);
      float inaccuracy = 2.5F;
      if (aiming) {
         inaccuracy *= 0.25F;
      }

      BulletProjectile bullet = new BulletProjectile(world, user, 9.0F, 10.0F, 2, 7.0F);
      bullet.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, 10.0F, inaccuracy);
      Vec3 forward = Vec3.directionFromRotation(0.0F, user.getYRot());
      boolean offhand = user.getOffhandItem() == itemStack;
      boolean rightArm = user.getMainArm() == HumanoidArm.RIGHT;
      double side = rightArm != offhand ? 0.35 : -0.35;
      if (aiming) {
         side = 0.0;
      }

      Vec3 eye = user.getEyePosition();
      Vec3 spawn;
      if (muzzle != null && muzzle.distanceToSqr(eye) < 6.25) {
         spawn = muzzle;
      } else {
         spawn = eye.add(forward.scale(0.25)).add(forward.cross(new Vec3(0.0, 1.0, 0.0)).scale(side)).add(0.0, -0.35, 0.0);
      }

      bullet.setPos(spawn);
      bullet.xo = spawn.x;
      bullet.yo = spawn.y;
      bullet.zo = spawn.z;
      world.addFreshEntity(bullet);
      if (user instanceof Player player) {
         player.awardStat(Stats.ITEM_USED.get((Item)JItemRegistry.PEACEMAKER.get()));
      }
   }

   private static boolean hasBulletInInventory(Player player) {
      return player.getInventory().contains(new ItemStack((ItemLike)JItemRegistry.BULLET.get()));
   }

   private static int countBulletsInInventory(Player player) {
      int count = 0;

      for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
         ItemStack stack = player.getInventory().getItem(i);
         if (stack.getItem() == JItemRegistry.BULLET.get()) {
            count += stack.getCount();
         }
      }

      return count;
   }

   private static boolean consumeBulletFromInventory(Player player) {
      for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
         ItemStack stack = player.getInventory().getItem(i);
         if (stack.getItem() == JItemRegistry.BULLET.get()) {
            if (!player.isCreative()) {
               stack.shrink(1);
            }

            return true;
         }
      }

      return false;
   }

   public ItemStack getDefaultInstance() {
      ItemStack stack = new ItemStack(this);
      CompoundTag nbt = stack.getOrCreateTag();
      nbt.putInt("Shots", 6);
      nbt.putBoolean("Reloading", false);
      return stack;
   }
}
