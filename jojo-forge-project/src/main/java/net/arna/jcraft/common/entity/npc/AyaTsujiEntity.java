package net.arna.jcraft.common.entity.npc;

import lombok.NonNull;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.tickable.JEnemies;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsTargetGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class AyaTsujiEntity extends PathfinderMob implements Merchant {
   private Player tradingPlayer;
   private final MerchantOffers merchantOffers = new MerchantOffers();

   public AyaTsujiEntity(Level world) {
      super((EntityType)JEntityTypeRegistry.AYA_TSUJI.get(), world);
      CommonStandComponent standData = JComponentPlatformUtils.getStandComponent(this);
      standData.setType((StandType)JStandTypeRegistry.CINDERELLA.get());
      standData.setSkin(0);
      if (!world.isClientSide()) {
         JEnemies.add(this);
         ItemStack[] masks = new ItemStack[4];

         for (int i = 0; i <= 3; i++) {
            masks[i] = new ItemStack((ItemLike)JItemRegistry.CINDERELLA_MASK.get());
            if (i > 0) {
               CompoundTag nbt = masks[i].getOrCreateTag();
               ListTag enchantments = new ListTag();
               CompoundTag enchantment = new CompoundTag();
               enchantment.putString("id", "jcraft:cinderellas_kiss");
               enchantment.putShort("lvl", (short)i);
               enchantments.add(enchantment);
               nbt.put("Enchantments", enchantments);
            }
         }

         this.merchantOffers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 15), masks[0], 4, 0, 1.0F));
         this.merchantOffers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 25), masks[1], 3, 0, 1.0F));
         this.merchantOffers.add(new MerchantOffer(new ItemStack(Items.EMERALD, 35), masks[2], 2, 0, 1.0F));
         this.merchantOffers.add(new MerchantOffer(new ItemStack(Items.ENDER_PEARL, 16), masks[0], 4, 0, 1.0F));
         this.merchantOffers.add(new MerchantOffer(new ItemStack(Items.ENDER_EYE, 8), masks[1], 3, 0, 1.0F));
         this.merchantOffers.add(new MerchantOffer(new ItemStack(Items.ENDER_EYE, 10), masks[2], 2, 0, 1.0F));
         this.merchantOffers.add(new MerchantOffer(new ItemStack(Items.ENDER_EYE, 12), masks[3], 1, 0, 1.0F));
         this.merchantOffers.add(new MerchantOffer(new ItemStack((ItemLike)JItemRegistry.STELLAR_IRON_INGOT.get()), masks[1], 3, 0, 1.0F));
         this.merchantOffers.add(new MerchantOffer(new ItemStack((ItemLike)JItemRegistry.STAND_ARROW.get(), 1), masks[2], 2, 0, 1.0F));
         this.merchantOffers.add(new MerchantOffer(new ItemStack((ItemLike)JItemRegistry.STAND_ARROW.get(), 2), masks[3], 1, 0, 1.0F));
      }
   }

   protected void registerGoals() {
      this.goalSelector.addGoal(10, new OpenDoorGoal(this, true));
      this.goalSelector.addGoal(8, new RandomStrollGoal(this, 1.0));
      this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
      this.goalSelector.addGoal(4, new LookAtPlayerGoal(this, LivingEntity.class, 32.0F));
      this.goalSelector.addGoal(4, new MoveTowardsTargetGoal(this, 1.0, 32.0F));
      this.targetSelector.addGoal(1, new HurtByTargetGoal(this, new Class[0]).setAlertOthers(new Class[]{IronGolem.class}));
   }

   public static Builder createAyaTsujiAttributes() {
      return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 0.25);
   }

   @NonNull
   protected InteractionResult mobInteract(@NonNull Player player, @NonNull InteractionHand hand) {
      if (player == null) {
         throw new NullPointerException("player is marked non-null but is null");
      } else if (hand == null) {
         throw new NullPointerException("hand is marked non-null but is null");
      } else {
         if (!this.getOffers().isEmpty()) {
            if (this.getTarget() == player) {
               return InteractionResult.FAIL;
            }

            if (!this.level().isClientSide) {
               this.setTradingPlayer(player);
               this.openTradingScreen(player, this.getDisplayName(), 1);
            }
         }

         return InteractionResult.sidedSuccess(this.isClientSide());
      }
   }

   public void setTradingPlayer(@Nullable Player tradingPlayer) {
      this.tradingPlayer = tradingPlayer;
   }

   @Nullable
   public Player getTradingPlayer() {
      return this.tradingPlayer;
   }

   @NotNull
   public MerchantOffers getOffers() {
      return this.merchantOffers;
   }

   public void overrideOffers(@NonNull MerchantOffers offers) {
      if (offers == null) {
         throw new NullPointerException("offers is marked non-null but is null");
      }
   }

   public void notifyTrade(@NonNull MerchantOffer offer) {
      if (offer == null) {
         throw new NullPointerException("offer is marked non-null but is null");
      }
   }

   public void notifyTradeUpdated(@NonNull ItemStack stack) {
      if (stack == null) {
         throw new NullPointerException("stack is marked non-null but is null");
      }
   }

   public int getVillagerXp() {
      return 0;
   }

   public void overrideXp(int xp) {
   }

   public boolean showProgressBar() {
      return false;
   }

   @Nullable
   public SoundEvent getNotifyTradeSound() {
      return null;
   }

   public boolean isClientSide() {
      return this.level().isClientSide();
   }

   public void tick() {
      if (this.tradingPlayer != null) {
         if (this.navigation.isInProgress()) {
            this.navigation.stop();
         }

         this.lookAt(Anchor.EYES, this.tradingPlayer.getEyePosition());
      }

      super.tick();
   }
}
