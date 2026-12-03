package net.samuel.softandwet.util;

import java.util.LinkedHashSet;
import java.util.List;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.EnderDragonPart;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;
import org.jetbrains.annotations.Nullable;

public final class BubbleTargets {
   private BubbleTargets() {
   }

   @Nullable
   public static LivingEntity livingTarget(Entity entity) {
      if (entity instanceof EnderDragonPart part) {
         return part.parentMob;
      } else {
         return entity instanceof LivingEntity living ? living : null;
      }
   }

   public static boolean canCollide(Entity target, Entity bubble, @Nullable Entity owner, boolean hitOtherBubbles) {
      if (target != bubble && target != owner && !target.isRemoved() && target.isAlive() && !target.isSpectator() && !(target instanceof EnderDragon)) {
         LivingEntity living = livingTarget(target);
         if (living == null || living.isAlive() && JUtils.getUserIfStand(living) != owner) {
            return target instanceof SoftAndWetBubbleEntity
               ? hitOtherBubbles
               : living != null
                  || target.canBeHitByProjectile()
                  || target instanceof Projectile
                  || target instanceof ItemEntity
                  || target instanceof PrimedTnt
                  || target instanceof FallingBlockEntity;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public static List<Entity> candidates(Level level, Entity except, AABB area) {
      LinkedHashSet<Entity> entities = new LinkedHashSet<>(level.getEntities(except, area));

      for (EnderDragon dragon : level.getEntitiesOfClass(EnderDragon.class, area.inflate(16.0), Entity::isAlive)) {
         for (EnderDragonPart part : dragon.getSubEntities()) {
            if (part.getBoundingBox().intersects(area)) {
               entities.add(part);
            }
         }
      }

      entities.removeIf(entity -> entity instanceof EnderDragon);
      return List.copyOf(entities);
   }
}
