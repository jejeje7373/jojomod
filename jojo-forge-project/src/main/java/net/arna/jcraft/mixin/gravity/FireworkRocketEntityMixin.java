package net.arna.jcraft.mixin.gravity;

import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin({FireworkRocketEntity.class})
public abstract class FireworkRocketEntityMixin extends Entity {
   @Shadow
   @Nullable
   private LivingEntity attachedToEntity;

   public FireworkRocketEntityMixin(EntityType<?> type, Level world) {
      super(type, world);
   }

   @ModifyVariable(
      method = {"tick"},
      at = @At("STORE"),
      ordinal = 0
   )
   public Vec3 tick(Vec3 value) {
      if (this.attachedToEntity != null) {
         value = RotationUtil.vecWorldToPlayer(value, GravityChangerAPI.getGravityDirection(this.attachedToEntity));
      }

      return value;
   }
}
