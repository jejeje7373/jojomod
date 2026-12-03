package com.jojo.mod.stand.theworld;

import com.jojo.mod.stand.entity.AbstractStandEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class TheWorldRushGeometry {
   private TheWorldRushGeometry() {
   }

   public static TheWorldRushGeometry.RushFrame serverFrame(Player owner, AbstractStandEntity stand) {
      return serverFrame(owner, stand, false);
   }

   public static TheWorldRushGeometry.RushFrame serverFrame(Player owner, AbstractStandEntity stand, boolean kick) {
      Vec3 feet = stand == null ? owner.position() : stand.position();
      float yaw = stand == null ? owner.yBodyRot : stand.yBodyRot;
      float height = stand == null ? owner.getBbHeight() : stand.getBbHeight();
      return frame(feet, height, yaw, kick);
   }

   public static TheWorldRushGeometry.RushFrame renderFrame(Player owner, AbstractStandEntity stand, float partialTick) {
      return renderFrame(owner, stand, partialTick, false);
   }

   public static TheWorldRushGeometry.RushFrame renderFrame(Player owner, AbstractStandEntity stand, float partialTick, boolean kick) {
      float partial = Mth.clamp(partialTick, 0.0F, 1.0F);
      Vec3 feet;
      float yaw;
      float height;
      if (stand == null) {
         feet = new Vec3(
            Mth.lerp((double)partial, owner.xOld, owner.getX()),
            Mth.lerp((double)partial, owner.yOld, owner.getY()),
            Mth.lerp((double)partial, owner.zOld, owner.getZ())
         );
         yaw = Mth.rotLerp(partial, owner.yBodyRotO, owner.yBodyRot);
         height = owner.getBbHeight();
      } else {
         feet = stand.getRenderAnchor(owner, partial);
         yaw = Mth.rotLerp(partial, stand.yBodyRotO, stand.yBodyRot);
         height = stand.getBbHeight();
      }

      return frame(feet, height, yaw, kick);
   }

   public static AABB rushHitbox(TheWorldRushGeometry.RushFrame frame) {
      return rushHitbox(frame, false);
   }

   public static AABB rushHitbox(TheWorldRushGeometry.RushFrame frame, boolean kick) {
      List<AABB> boxes = rushHitboxes(frame, kick);
      AABB combined = boxes.get(0);

      for (int i = 1; i < boxes.size(); i++) {
         combined = combined.minmax(boxes.get(i));
      }

      return combined;
   }

   public static List<AABB> rushHitboxes(TheWorldRushGeometry.RushFrame frame, boolean kick) {
      Vec3 start = frame.origin().add(frame.forward().scale(0.2));
      Vec3 end = frame.origin().add(frame.forward().scale(4.0));
      if (!kick) {
         return List.of(inflatedSegment(start, end));
      } else {
         int segments = Math.max(1, 8);
         List<AABB> boxes = new ArrayList<>(segments);

         for (int segment = 0; segment < segments; segment++) {
            double from = (double)segment / (double)segments;
            double to = (double)(segment + 1) / (double)segments;
            boxes.add(inflatedSegment(start.lerp(end, from), start.lerp(end, to)));
         }

         return boxes;
      }
   }

   public static Vec3 horizontalForward(float bodyYawDegrees) {
      float radians = bodyYawDegrees * 0.017453292F;
      Vec3 forward = new Vec3((double)(-Mth.sin(radians)), 0.0, (double)Mth.cos(radians));
      return forward.lengthSqr() < 1.0E-8 ? new Vec3(0.0, 0.0, 1.0) : forward.normalize();
   }

   private static TheWorldRushGeometry.RushFrame frame(Vec3 feet, float entityHeight, float yaw, boolean kick) {
      Vec3 origin = feet.add(0.0, (double)entityHeight * 0.52, 0.0);
      Vec3 horizontal = horizontalForward(yaw);
      if (!kick) {
         return new TheWorldRushGeometry.RushFrame(origin, horizontal);
      } else {
         float angle = Mth.clamp(40.0F, 0.0F, 80.0F) * 0.017453292F;
         Vec3 diagonal = horizontal.scale((double)Mth.cos(angle)).add(0.0, (double)(-Mth.sin(angle)), 0.0).normalize();
         return new TheWorldRushGeometry.RushFrame(origin, diagonal);
      }
   }

   private static AABB inflatedSegment(Vec3 start, Vec3 end) {
      return new AABB(start, end).inflate(1.0, 0.95, 1.0);
   }

   public static record RushFrame(Vec3 origin, Vec3 forward) {
   }
}
