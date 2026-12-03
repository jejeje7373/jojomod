package net.samuel.softandwet.util;

import java.util.Optional;
import net.arna.jcraft.common.entity.projectile.KnifeProjectile;
import net.arna.jcraft.common.item.KnifeBundleItem;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;

public final class CollectedProjectileLauncher {
   private CollectedProjectileLauncher() {
   }

   public static Vec3 aimPoint(LivingEntity owner) {
      Vec3 start = owner.getEyePosition();
      Vec3 end = start.add(owner.getLookAngle().scale(64.0));
      BlockHitResult block = owner.level().clip(new ClipContext(start, end, Block.COLLIDER, Fluid.NONE, owner));
      Vec3 aim = block.getType() == Type.MISS ? end : block.getLocation();
      double nearest = start.distanceToSqr(aim);

      for (Entity target : BubbleTargets.candidates(owner.level(), owner, new AABB(start, aim).inflate(1.0))) {
         if (BubbleTargets.canCollide(target, owner, owner, false) && !(target instanceof Projectile) && !SoftAndWetBubbleEntity.isCollectCaptured(target)) {
            AABB box = target.getBoundingBox().inflate(Math.max(0.05, (double)target.getPickRadius()));
            Optional<Vec3> hit = box.clip(start, end);
            if (hit.isPresent() && start.distanceToSqr(hit.get()) < nearest) {
               aim = hit.get();
               nearest = start.distanceToSqr(aim);
            }
         }
      }

      return aim;
   }

   public static void launch(LivingEntity owner, ItemStack ammo, Vec3 origin, Vec3 aim) {
      BlockHitResult obstruction = owner.level().clip(new ClipContext(origin, aim, Block.COLLIDER, Fluid.NONE, owner));
      if (obstruction.getType() != Type.MISS && obstruction.getLocation().distanceToSqr(aim) > 0.01) {
         origin = owner.getEyePosition();
      }

      if (ammo.getItem() instanceof KnifeBundleItem) {
         for (int i = 0; i < 9; i++) {
            KnifeProjectile knife = new KnifeProjectile(owner.level(), JUtils.getUserIfStand(owner));
            knife.setPos(origin);
            aim(knife, origin, aim);
            owner.level().addFreshEntity(knife);
         }
      } else if (JUtils.tossItem(owner, owner.level(), ammo, 1.45F, 0.0F, false, origin) instanceof Projectile projectile) {
         aim(projectile, origin, aim);
      }
   }

   private static void aim(Projectile projectile, Vec3 origin, Vec3 target) {
      double gravity = projectile.isNoGravity() ? 0.0 : (projectile instanceof ThrownPotion ? 0.05 : (projectile instanceof ThrowableProjectile ? 0.03 : 0.05));
      Vec3 velocity = ProjectileAim.velocity(origin, target, 1.45, gravity);
      projectile.shoot(velocity.x, velocity.y, velocity.z, (float)velocity.length(), 0.0F);
      projectile.hurtMarked = true;
   }
}
