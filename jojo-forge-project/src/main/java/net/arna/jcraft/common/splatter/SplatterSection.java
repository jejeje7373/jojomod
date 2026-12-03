package net.arna.jcraft.common.splatter;

import lombok.NonNull;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class SplatterSection {
   private final Level world;
   private final Direction direction;
   @NonNull
   private final Vector3f minPos;
   @NonNull
   private final Vector3f maxPos;
   private final Vector3f center;
   private final BlockPos blockPos;
   private final Vec2 minUv;
   private final Vec2 maxUv;
   private final AABB hitBox;
   private boolean removed;

   public SplatterSection(Level world, Direction direction, @NonNull Vector3f minPos, @NonNull Vector3f maxPos, Vec2 minUv, Vec2 maxUv) {
      if (minPos == null) {
         throw new NullPointerException("minPos is marked non-null but is null");
      } else if (maxPos == null) {
         throw new NullPointerException("maxPos is marked non-null but is null");
      } else {
         this.world = world;
         this.direction = direction;
         this.minPos = minPos;
         this.maxPos = maxPos;
         this.center = calcCenter(minPos, maxPos);
         this.blockPos = getAnchor(this.center, direction);
         this.minUv = minUv;
         this.maxUv = maxUv;
         this.hitBox = new AABB(new Vec3(minPos), new Vec3(maxPos)).expandTowards(new Vec3(direction.step()).scale(0.1));
      }
   }

   public static BlockPos getAnchor(Vector3f center, Direction facing) {
      return BlockPos.containing(new Vec3(center).add(new Vec3(facing.step()).scale(0.05)));
   }

   public static Vector3f calcCenter(Vector3f min, Vector3f max) {
      Vector3f center = new Vector3f(min);
      Vector3f delta = new Vector3f(max);
      delta.sub(min);
      delta = delta.div(2.0F);
      center.add(delta);
      return center;
   }

   public SplatterSection wrapped(Direction direction, Vector3f min, Vector3f max) {
      return this.wrapped(direction, min, max, SplatterSection.UvModification.NONE);
   }

   public SplatterSection wrapped(Direction direction, Vector3f min, Vector3f max, SplatterSection.UvModification uvModification) {
      Vec2 minUv = this.minUv;
      Vec2 maxUv = this.maxUv;
      if (uvModification.isFlip()) {
         minUv = new Vec2(minUv.y, minUv.x);
         maxUv = new Vec2(maxUv.y, maxUv.x);
      }

      if (uvModification.isSwap()) {
         Vec2 intermediary = minUv;
         minUv = maxUv;
         maxUv = intermediary;
      }

      if (uvModification.isUFlip()) {
         float intermediary = minUv.x;
         minUv = new Vec2(maxUv.x, minUv.y);
         maxUv = new Vec2(intermediary, maxUv.y);
      }

      if (uvModification.isVFlip()) {
         float intermediary = minUv.y;
         minUv = new Vec2(minUv.x, maxUv.y);
         maxUv = new Vec2(maxUv.x, intermediary);
      }

      return new SplatterSection(this.world, direction, new Vector3f(min), new Vector3f(max), minUv, maxUv);
   }

   public boolean hasValidAnchor() {
      BlockPos pos = this.blockPos.relative(this.direction.getOpposite());
      return SplatterSplitter.isValidAnchor(this.world, pos);
   }

   public void tick() {
      if (!this.removed) {
         if (!this.hasValidAnchor() || SplatterSplitter.isValidAnchor(this.world, this.blockPos)) {
            this.removed = true;
         }
      }
   }

   @Override
   public String toString() {
      return "Section{direction="
         + this.direction
         + ", minPos="
         + this.minPos
         + ", maxPos="
         + this.maxPos
         + ", center="
         + this.center
         + ", minUv="
         + String.format("[%f, %f]", this.minUv.x, this.minUv.y)
         + ", maxUv="
         + String.format("[%f, %f]", this.maxUv.x, this.maxUv.y)
         + "}";
   }

   public Level getWorld() {
      return this.world;
   }

   public Direction getDirection() {
      return this.direction;
   }

   @NonNull
   public Vector3f getMinPos() {
      return this.minPos;
   }

   @NonNull
   public Vector3f getMaxPos() {
      return this.maxPos;
   }

   public Vector3f getCenter() {
      return this.center;
   }

   public BlockPos getBlockPos() {
      return this.blockPos;
   }

   public Vec2 getMinUv() {
      return this.minUv;
   }

   public Vec2 getMaxUv() {
      return this.maxUv;
   }

   public AABB getHitBox() {
      return this.hitBox;
   }

   public boolean isRemoved() {
      return this.removed;
   }

   public void setRemoved(boolean removed) {
      this.removed = removed;
   }

   @Override
   public boolean equals(Object o) {
      if (o == this) {
         return true;
      } else if (!(o instanceof SplatterSection other)) {
         return false;
      } else if (!other.canEqual(this)) {
         return false;
      } else if (this.isRemoved() != other.isRemoved()) {
         return false;
      } else {
         Object this$world = this.getWorld();
         Object other$world = other.getWorld();
         if (this$world == null ? other$world == null : this$world.equals(other$world)) {
            Object this$direction = this.getDirection();
            Object other$direction = other.getDirection();
            if (this$direction == null ? other$direction == null : this$direction.equals(other$direction)) {
               Object this$minPos = this.getMinPos();
               Object other$minPos = other.getMinPos();
               if (this$minPos == null ? other$minPos == null : this$minPos.equals(other$minPos)) {
                  Object this$maxPos = this.getMaxPos();
                  Object other$maxPos = other.getMaxPos();
                  if (this$maxPos == null ? other$maxPos == null : this$maxPos.equals(other$maxPos)) {
                     Object this$center = this.getCenter();
                     Object other$center = other.getCenter();
                     if (this$center == null ? other$center == null : this$center.equals(other$center)) {
                        Object this$blockPos = this.getBlockPos();
                        Object other$blockPos = other.getBlockPos();
                        if (this$blockPos == null ? other$blockPos == null : this$blockPos.equals(other$blockPos)) {
                           Object this$minUv = this.getMinUv();
                           Object other$minUv = other.getMinUv();
                           if (this$minUv == null ? other$minUv == null : this$minUv.equals(other$minUv)) {
                              Object this$maxUv = this.getMaxUv();
                              Object other$maxUv = other.getMaxUv();
                              if (this$maxUv == null ? other$maxUv == null : this$maxUv.equals(other$maxUv)) {
                                 Object this$hitBox = this.getHitBox();
                                 Object other$hitBox = other.getHitBox();
                                 return this$hitBox == null ? other$hitBox == null : this$hitBox.equals(other$hitBox);
                              } else {
                                 return false;
                              }
                           } else {
                              return false;
                           }
                        } else {
                           return false;
                        }
                     } else {
                        return false;
                     }
                  } else {
                     return false;
                  }
               } else {
                  return false;
               }
            } else {
               return false;
            }
         } else {
            return false;
         }
      }
   }

   protected boolean canEqual(Object other) {
      return other instanceof SplatterSection;
   }

   @Override
   public int hashCode() {
      int PRIME = 59;
      int result = 1;
      result = result * 59 + (this.isRemoved() ? 79 : 97);
      Object $world = this.getWorld();
      result = result * 59 + ($world == null ? 43 : $world.hashCode());
      Object $direction = this.getDirection();
      result = result * 59 + ($direction == null ? 43 : $direction.hashCode());
      Object $minPos = this.getMinPos();
      result = result * 59 + ($minPos == null ? 43 : $minPos.hashCode());
      Object $maxPos = this.getMaxPos();
      result = result * 59 + ($maxPos == null ? 43 : $maxPos.hashCode());
      Object $center = this.getCenter();
      result = result * 59 + ($center == null ? 43 : $center.hashCode());
      Object $blockPos = this.getBlockPos();
      result = result * 59 + ($blockPos == null ? 43 : $blockPos.hashCode());
      Object $minUv = this.getMinUv();
      result = result * 59 + ($minUv == null ? 43 : $minUv.hashCode());
      Object $maxUv = this.getMaxUv();
      result = result * 59 + ($maxUv == null ? 43 : $maxUv.hashCode());
      Object $hitBox = this.getHitBox();
      return result * 59 + ($hitBox == null ? 43 : $hitBox.hashCode());
   }

   public static enum UvModification {
      NONE(false, false, false, false),
      FLIP(true, false, false, false),
      FLIP_U_FLIP(true, false, true, false),
      FLIP_V_FLIP(true, false, false, true),
      SWAP(true, true, false, false),
      SWAP_U_FLIP(true, true, true, false),
      SWAP_V_FLIP(true, true, false, true),
      U_FLIP(false, false, true, false),
      V_FLIP(false, false, false, true);

      private final boolean flip;
      private final boolean swap;
      private final boolean uFlip;
      private final boolean vFlip;

      private UvModification(boolean flip, boolean swap, boolean uFlip, boolean vFlip) {
         this.flip = flip;
         this.swap = swap;
         this.uFlip = uFlip;
         this.vFlip = vFlip;
      }

      public boolean isFlip() {
         return this.flip;
      }

      public boolean isSwap() {
         return this.swap;
      }

      public boolean isUFlip() {
         return this.uFlip;
      }

      public boolean isVFlip() {
         return this.vFlip;
      }
   }
}
