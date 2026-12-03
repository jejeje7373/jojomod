package net.arna.jcraft.api.splatter;

import dev.architectury.registry.registries.RegistrySupplier;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import net.arna.jcraft.common.splatter.SplatterSection;
import net.arna.jcraft.common.splatter.SplatterSplitter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

public abstract class Splatter {
   public static final int MAX_AGE = 80;
   private final Level world;
   private final Vec3 pos;
   private final Direction direction;
   private final int maxAge;
   @Nullable
   private final LivingEntity creator;
   private final float xRange;
   private final float zRange;
   private final List<SplatterSection> sections;
   private final AtomicReference<Object> anchor = new AtomicReference<>();
   private final float offset = (float)(Math.random() * 0.0019 + 1.0E-4);
   private final AABB mainBox;
   private int age;
   private boolean removed;
   protected SplatterRotation rotation = SplatterRotation.getRandom();

   protected Splatter(Level world, Vec3 pos, Direction direction, float xRange, float zRange, int maxAge, @Nullable LivingEntity creator) {
      this.world = world;
      this.pos = pos;
      this.direction = direction;
      this.xRange = xRange;
      this.zRange = zRange;
      this.maxAge = maxAge;
      this.creator = creator;
      this.sections = SplatterSplitter.splitAndWrap(this);
      Vector3f min = findEdge(this.sections, false);
      Vector3f max = findEdge(this.sections, true);
      this.mainBox = new AABB(new Vec3(min), new Vec3(max)).inflate(0.1);
   }

   public abstract ResourceLocation getTexture();

   public abstract RegistrySupplier<SplatterFactory> getType();

   private static Vector3f findEdge(List<SplatterSection> sections, boolean max) {
      float f = max ? -1.0F / 0.0F : 1.0F / 0.0F;
      BiFunction<Float, Float, Float> function = max ? Math::max : Math::min;
      return sections.stream().map(max ? SplatterSection::getMaxPos : SplatterSection::getMinPos).reduce(new Vector3f(f, f, f), (current, vec) -> {
         float x = function.apply(current.x(), vec.x());
         float y = function.apply(current.y(), vec.y());
         float z = function.apply(current.z(), vec.z());
         current.set(x, y, z);
         return current;
      });
   }

   public float getStrength(float tickDelta) {
      return (double)tickDelta <= 0.001
         ? getStrength(this.maxAge, this.age)
         : Mth.lerp(tickDelta, getStrength(this.maxAge, this.age - 1), getStrength(this.maxAge, this.age));
   }

   private static float getStrength(int maxAge, int age) {
      return Mth.clamp((float)(maxAge - age) / 20.0F, 0.0F, 1.0F);
   }

   public List<Runnable> tick() {
      List<Runnable> toRunAfterTick = new ArrayList<>();
      if (this.removed) {
         return toRunAfterTick;
      } else if (this.age++ == this.maxAge) {
         this.removed = true;
         return toRunAfterTick;
      } else {
         if (!this.world.isClientSide) {
            this.baseTick(toRunAfterTick);
         }

         this.removed = this.sections.stream().filter(section -> !section.isRemoved()).peek(SplatterSection::tick).allMatch(SplatterSection::isRemoved);
         return toRunAfterTick;
      }
   }

   protected void baseTick(List<Runnable> toRunAfterTick) {
   }

   public boolean intersects(AABB box) {
      return box != null && this.mainBox.intersects(box)
         ? this.sections.stream().filter(section -> !section.isRemoved()).map(SplatterSection::getHitBox).anyMatch(box::intersects)
         : false;
   }

   public Level getWorld() {
      return this.world;
   }

   public Vec3 getPos() {
      return this.pos;
   }

   public Direction getDirection() {
      return this.direction;
   }

   public int getMaxAge() {
      return this.maxAge;
   }

   @Nullable
   public LivingEntity getCreator() {
      return this.creator;
   }

   public float getXRange() {
      return this.xRange;
   }

   public float getZRange() {
      return this.zRange;
   }

   public List<SplatterSection> getSections() {
      return this.sections;
   }

   public float getOffset() {
      return this.offset;
   }

   public AABB getMainBox() {
      return this.mainBox;
   }

   public int getAge() {
      return this.age;
   }

   public boolean isRemoved() {
      return this.removed;
   }

   public void setAge(int age) {
      this.age = age;
   }

   public void setRemoved(boolean removed) {
      this.removed = removed;
   }

   public void setRotation(SplatterRotation rotation) {
      this.rotation = rotation;
   }

   @Override
   public boolean equals(Object o) {
      if (o == this) {
         return true;
      } else if (!(o instanceof Splatter other)) {
         return false;
      } else if (!other.canEqual(this)) {
         return false;
      } else if (this.getMaxAge() != other.getMaxAge()) {
         return false;
      } else if (Float.compare(this.getXRange(), other.getXRange()) != 0) {
         return false;
      } else if (Float.compare(this.getZRange(), other.getZRange()) != 0) {
         return false;
      } else if (Float.compare(this.getOffset(), other.getOffset()) != 0) {
         return false;
      } else if (this.getAge() != other.getAge()) {
         return false;
      } else if (this.isRemoved() != other.isRemoved()) {
         return false;
      } else {
         Object this$world = this.getWorld();
         Object other$world = other.getWorld();
         if (this$world == null ? other$world == null : this$world.equals(other$world)) {
            Object this$pos = this.getPos();
            Object other$pos = other.getPos();
            if (this$pos == null ? other$pos == null : this$pos.equals(other$pos)) {
               Object this$direction = this.getDirection();
               Object other$direction = other.getDirection();
               if (this$direction == null ? other$direction == null : this$direction.equals(other$direction)) {
                  Object this$creator = this.getCreator();
                  Object other$creator = other.getCreator();
                  if (this$creator == null ? other$creator == null : this$creator.equals(other$creator)) {
                     Object this$sections = this.getSections();
                     Object other$sections = other.getSections();
                     if (this$sections == null ? other$sections == null : this$sections.equals(other$sections)) {
                        Object this$anchor = this.getAnchor();
                        Object other$anchor = other.getAnchor();
                        if (this$anchor == null ? other$anchor == null : this$anchor.equals(other$anchor)) {
                           Object this$mainBox = this.getMainBox();
                           Object other$mainBox = other.getMainBox();
                           if (this$mainBox == null ? other$mainBox == null : this$mainBox.equals(other$mainBox)) {
                              Object this$rotation = this.getRotation();
                              Object other$rotation = other.getRotation();
                              return this$rotation == null ? other$rotation == null : this$rotation.equals(other$rotation);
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
      return other instanceof Splatter;
   }

   @Override
   public int hashCode() {
      int PRIME = 59;
      int result = 1;
      result = result * 59 + this.getMaxAge();
      result = result * 59 + Float.floatToIntBits(this.getXRange());
      result = result * 59 + Float.floatToIntBits(this.getZRange());
      result = result * 59 + Float.floatToIntBits(this.getOffset());
      result = result * 59 + this.getAge();
      result = result * 59 + (this.isRemoved() ? 79 : 97);
      Object $world = this.getWorld();
      result = result * 59 + ($world == null ? 43 : $world.hashCode());
      Object $pos = this.getPos();
      result = result * 59 + ($pos == null ? 43 : $pos.hashCode());
      Object $direction = this.getDirection();
      result = result * 59 + ($direction == null ? 43 : $direction.hashCode());
      Object $creator = this.getCreator();
      result = result * 59 + ($creator == null ? 43 : $creator.hashCode());
      Object $sections = this.getSections();
      result = result * 59 + ($sections == null ? 43 : $sections.hashCode());
      Object $anchor = this.getAnchor();
      result = result * 59 + ($anchor == null ? 43 : $anchor.hashCode());
      Object $mainBox = this.getMainBox();
      result = result * 59 + ($mainBox == null ? 43 : $mainBox.hashCode());
      Object $rotation = this.getRotation();
      return result * 59 + ($rotation == null ? 43 : $rotation.hashCode());
   }

   @Override
   public String toString() {
      return "Splatter(world="
         + this.getWorld()
         + ", pos="
         + this.getPos()
         + ", direction="
         + this.getDirection()
         + ", maxAge="
         + this.getMaxAge()
         + ", creator="
         + this.getCreator()
         + ", xRange="
         + this.getXRange()
         + ", zRange="
         + this.getZRange()
         + ", sections="
         + this.getSections()
         + ", anchor="
         + this.getAnchor()
         + ", offset="
         + this.getOffset()
         + ", mainBox="
         + this.getMainBox()
         + ", age="
         + this.getAge()
         + ", removed="
         + this.isRemoved()
         + ", rotation="
         + this.getRotation()
         + ")";
   }

   public BlockPos getAnchor() {
      Object $value = this.anchor.get();
      if ($value == null) {
         synchronized (this.anchor) {
            $value = this.anchor.get();
            if ($value == null) {
               BlockPos actualValue = BlockPos.containing(this.pos).below();
               $value = actualValue == null ? this.anchor : actualValue;
               this.anchor.set($value);
            }
         }
      }

      return (BlockPos)($value == this.anchor ? null : $value);
   }

   public SplatterRotation getRotation() {
      return this.rotation;
   }
}
