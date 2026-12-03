package net.arna.jcraft.common.entity.projectile;

import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

public class StandArrowEntity extends AbstractArrow {
   public StandArrowEntity(Level level) {
      super((EntityType)JEntityTypeRegistry.STAND_ARROW_PROJECTILE.get(), level);
   }

   public StandArrowEntity(LivingEntity shooter, Level level) {
      super((EntityType)JEntityTypeRegistry.STAND_ARROW_PROJECTILE.get(), shooter, level);
   }

   @NonNull
   protected ItemStack getPickupItem() {
      return new ItemStack((ItemLike)JItemRegistry.STAND_ARROW.get());
   }

   protected void onHitEntity(@NonNull EntityHitResult result) {
      if (result == null) {
         throw new NullPointerException("result is marked non-null but is null");
      } else {
         super.onHitEntity(result);
         if (result.getEntity() instanceof LivingEntity mob) {
            Level level = mob.level();
            if (level.isClientSide()) {
               return;
            }

            CommonStandComponent standData = JComponentPlatformUtils.getStandComponent(mob);
            if (standData.getType() == null && !mob.getType().is(JTagRegistry.CAN_NEVER_HAVE_STAND)) {
               standData.setType(StandTypeUtil.getRandomRegular(this.random));
               mob.unRide();
               JCraft.summon(mob.level(), mob);
            } else {
               this.setDeltaMovement(this.getDeltaMovement().scale(-0.1));
               this.setYRot(this.getYRot() + 180.0F);
               this.yRotO += 180.0F;
            }
         }
      }
   }
}
