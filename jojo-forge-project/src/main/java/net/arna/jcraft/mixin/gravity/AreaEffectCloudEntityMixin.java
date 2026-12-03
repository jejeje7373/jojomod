package net.arna.jcraft.mixin.gravity;

import java.util.List;
import java.util.Map;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin({AreaEffectCloud.class})
public abstract class AreaEffectCloudEntityMixin extends Entity {
   @Shadow
   private int duration;
   @Shadow
   private int waitTime;
   @Shadow
   private float radiusPerTick;
   @Shadow
   @Final
   private Map<Entity, Integer> victims;
   @Shadow
   private Potion potion;
   @Shadow
   @Final
   private List<MobEffectInstance> effects;
   @Shadow
   private int reapplicationDelay;
   @Shadow
   private float radiusOnUse;
   @Shadow
   private int durationOnUse;

   @Shadow
   public abstract boolean isWaiting();

   @Shadow
   public abstract float getRadius();

   @Shadow
   public abstract ParticleOptions getParticle();

   @Shadow
   public abstract int getColor();

   @Shadow
   protected abstract void setWaiting(boolean var1);

   @Shadow
   public abstract void setRadius(float var1);

   @Shadow
   @Nullable
   public abstract LivingEntity getOwner();

   public AreaEffectCloudEntityMixin(EntityType<?> type, Level world) {
      super(type, world);
   }

   @ModifyArg(
      method = {"tick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/Level;addAlwaysVisibleParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"
      ),
      index = 1
   )
   private double modify_move_multiply_0(double x) {
      return this.mod().x;
   }

   @ModifyArg(
      method = {"tick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/Level;addAlwaysVisibleParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"
      ),
      index = 2
   )
   private double modify_move_multiply_1(double y) {
      return this.mod().y;
   }

   @ModifyArg(
      method = {"tick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/level/Level;addAlwaysVisibleParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"
      ),
      index = 3
   )
   private double modify_move_multiply_2(double z) {
      return this.mod().z;
   }

   private Vec3 mod() {
      boolean bl = this.isWaiting();
      float f = this.getRadius();
      float g;
      if (bl) {
         g = 0.2F;
      } else {
         g = f;
      }

      float h = this.random.nextFloat() * 6.2831855F;
      float k = Mth.sqrt(this.random.nextFloat()) * g;
      double d = this.getX();
      double e = this.getY();
      double l = this.getZ();
      Vec3 modify = RotationUtil.vecWorldToPlayer(d, e, l, GravityChangerAPI.getGravityDirection(this));
      d = modify.x + (double)(Mth.cos(h) * k);
      e = modify.y;
      l = modify.z + (double)(Mth.sin(h) * k);
      return RotationUtil.vecPlayerToWorld(d, e, l, GravityChangerAPI.getGravityDirection(this));
   }
}
