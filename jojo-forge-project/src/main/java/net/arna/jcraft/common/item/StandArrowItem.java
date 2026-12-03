package net.arna.jcraft.common.item;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.common.entity.damage.JDamageSources;
import net.arna.jcraft.common.entity.projectile.StandArrowEntity;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public class StandArrowItem extends ArrowItem {
   public static final ResourceKey<DamageType> STAND_ARROW = JDamageSources.createDamageType("stand_arrow");
   protected Set<Player> warned = Collections.newSetFromMap(new WeakHashMap<>());

   public StandArrowItem(Properties settings) {
      super(settings);
   }

   @NonNull
   public UseAnim getUseAnimation(@NonNull ItemStack stack) {
      if (stack == null) {
         throw new NullPointerException("stack is marked non-null but is null");
      } else {
         return UseAnim.EAT;
      }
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
         CommonStandComponent standData = JComponentPlatformUtils.getStandComponent(user);
         StandEntity<?, ?> oldStand = standData.getStand();
         ItemStack itemStack = user.getItemInHand(hand);
         if (!StandTypeUtil.isNone(standData.getType()) && !this.warned.contains(user)) {
            if (!world.isClientSide()) {
               user.sendSystemMessage(Component.translatable("warning.jcraft.stand.change"));
               this.warned.add(user);
            }

            return InteractionResultHolder.fail(itemStack);
         } else {
            if (!user.isCreative()) {
               itemStack.shrink(1);
            }

            user.getCooldowns().addCooldown(this, 20);
            int damage = Math.max(world.getGameRules().getInt(JCraft.STAND_ARROW_BASE_DAMAGE), 0);
            if (world.getDifficulty() == Difficulty.HARD) {
               damage *= 2;
            } else if (world.getDifficulty() == Difficulty.EASY) {
               damage /= 2;
            } else if (world.getDifficulty() == Difficulty.PEACEFUL) {
               damage = 0;
            }

            if (damage > 0) {
               user.hurt(JDamageSources.create(world, STAND_ARROW, user), (float)damage);
            }

            if (!world.isClientSide()) {
               this.warned.remove(user);
               if (oldStand != null) {
                  oldStand.desummon();
                  oldStand.discard();
               }

               RandomSource random = RandomSource.create();
               StandType oldType = standData.getType();

               StandType newType;
               do {
                  newType = StandTypeUtil.getRandomRegular(random);
               } while (newType == oldType);

               standData.setType(newType);
               JCraft.summon(world, user);
               user.awardStat(Stats.ITEM_USED.get(this));
            }

            return InteractionResultHolder.consume(itemStack);
         }
      }
   }

   @NonNull
   public AbstractArrow createArrow(@NonNull Level level, @NonNull ItemStack stack, @Nullable LivingEntity shooter) {
      if (level == null) {
         throw new NullPointerException("level is marked non-null but is null");
      } else if (stack == null) {
         throw new NullPointerException("stack is marked non-null but is null");
      } else {
         if (!(shooter instanceof ServerPlayer)) {
            stack.shrink(1);
         }

         return new StandArrowEntity(shooter, level);
      }
   }
}
