package net.arna.jcraft.common.attack.moves.aerosmith;

import com.mojang.datafixers.Products.P3;
import com.mojang.datafixers.kinds.App;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Set;
import javax.annotation.Nullable;
import lombok.NonNull;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.common.attack.core.data.BaseMoveExtras;
import net.arna.jcraft.common.entity.projectile.KnifeProjectile;
import net.arna.jcraft.common.entity.stand.AerosmithEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.item.KnifeBundleItem;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class ItemDropAttack extends AbstractMove<ItemDropAttack, AerosmithEntity> {
   public static final float BASE_DROP_RANGE = 1.5F;
   public static final float DROP_RANGE_INCREASE = 0.01F;
   private float range;
   private float dropRange;
   @Nullable
   private Vec3 dropLocation;

   public ItemDropAttack(int cooldown, float range) {
      super(cooldown, 0, 0, 0.0F);
      this.withRange(range);
   }

   public ItemDropAttack withRange(float range) {
      this.range = range;
      return this.getThis();
   }

   @NonNull
   public Set<LivingEntity> perform(AerosmithEntity attacker, LivingEntity user) {
      if (user != null) {
         ItemStack itemStack = user.getItemInHand(InteractionHand.MAIN_HAND);
         if (itemStack.isEmpty() && !itemStack.is(JTagRegistry.UNTHROWABLE)) {
            return Set.of();
         }

         attacker.setHeldItem(itemStack.copyWithCount(1));
         if (!(user instanceof Player player) || !player.isCreative()) {
            itemStack.setCount(itemStack.getCount() - 1);
         }

         Vec3 userEyePos = user.position().add(GravityChangerAPI.getEyeOffset(user));
         Vec3 rotVec = user.getLookAngle();
         HitResult goal = JUtils.raycastAll(
            user, userEyePos, userEyePos.add(rotVec.scale((double)this.getRange())), Fluid.NONE, EntitySelector.LIVING_ENTITY_STILL_ALIVE.and(EntitySelector.NO_SPECTATORS)
         );
         this.dropLocation = goal.getLocation().add(0.0, 6.0, 0.0);
         attacker.setFlyState(AerosmithEntity.FlyState.FLYBY);
         attacker.lookAt(Anchor.FEET, this.dropLocation);
         attacker.setFlyTarget(this.dropLocation);
         this.dropRange = 1.5F;
         if (!attacker.isRemote()) {
            attacker.setRemote(true);
         }
      }

      return Set.of();
   }

   public boolean conditionsMet(AerosmithEntity attacker) {
      return super.conditionsMet(attacker) && JUtils.isHoldingSomethingThrowable(attacker.getUser());
   }

   public void tick(AerosmithEntity attacker) {
      if (this.dropLocation == null) {
         this.dropRange = 1.5F;
      } else {
         Vec3 pos = attacker.position();
         double dx = pos.x - this.dropLocation.x;
         double dz = pos.z - this.dropLocation.z;
         float rangeSqr = this.dropRange * this.dropRange;
         if (dx * dx + dz * dz <= (double)rangeSqr && pos.y >= this.dropLocation.y) {
            attacker.playSound((SoundEvent)JSoundRegistry.AS_BOMB_DROP.get());
            this.dropItem(attacker);
            this.dropLocation = null;
            attacker.setFlyState(AerosmithEntity.FlyState.RETURN);
         }

         this.dropRange += 0.01F;
      }
   }

   private void dropItem(AerosmithEntity attacker) {
      if (attacker.getHeldItem().getItem() instanceof KnifeBundleItem) {
         LivingEntity knifeOwner = JUtils.getUserIfStand(attacker);

         for (int i = 0; i < 9; i++) {
            KnifeProjectile knife = new KnifeProjectile(attacker.level(), knifeOwner);
            knife.setPos(attacker.position().subtract(0.0, 2.5, 0.0));
            knife.setPos(
               knife.position()
                  .add(
                     attacker.level().random.triangle(0.0, 0.5),
                     attacker.level().random.triangle(0.0, 0.5),
                     attacker.level().random.triangle(0.0, 0.5)
                  )
            );
            knife.shootFromRotation(attacker, attacker.getXRot(), attacker.getYRot(), 0.0F, -0.2F, 0.0F);
            attacker.level().addFreshEntity(knife);
         }

         attacker.getHeldItem().shrink(1);
      } else {
         Entity projectile = JUtils.tossItem(attacker, attacker.level(), attacker.getHeldItem(), -0.5F, 0.0F, true);
         if (projectile != null) {
            projectile.setPos(projectile.position().subtract(0.0, 2.5, 0.0));
         }
      }
   }

   @NonNull
   @Override
   public MoveType<ItemDropAttack> getMoveType() {
      return ItemDropAttack.Type.INSTANCE.cast();
   }

   @NonNull
   protected ItemDropAttack getThis() {
      return this;
   }

   @NonNull
   public ItemDropAttack copy() {
      return this.copyExtras(new ItemDropAttack(this.getCooldown(), this.getRange()));
   }

   public void clearDropLocation() {
      this.dropLocation = null;
   }

   public float getRange() {
      return this.range;
   }

   public float getDropRange() {
      return this.dropRange;
   }

   @Nullable
   public Vec3 getDropLocation() {
      return this.dropLocation;
   }

   public void setDropLocation(@Nullable Vec3 dropLocation) {
      this.dropLocation = dropLocation;
   }

   public static class Type extends AbstractMove.Type<ItemDropAttack> {
      public static final ItemDropAttack.Type INSTANCE = new ItemDropAttack.Type();

      protected RecordCodecBuilder<ItemDropAttack, Float> range() {
         return Codec.FLOAT.fieldOf("range").forGetter(ItemDropAttack::getRange);
      }

      protected P3<Mu<ItemDropAttack>, BaseMoveExtras, Integer, Float> bombDefault(Instance<ItemDropAttack> instance) {
         return instance.group(this.extras(), this.cooldown(), this.range());
      }

      @NonNull
      @Override
      protected App<Mu<ItemDropAttack>, ItemDropAttack> buildCodec(Instance<ItemDropAttack> instance) {
         return this.bombDefault(instance).apply(instance, this.applyExtras(ItemDropAttack::new));
      }
   }
}
