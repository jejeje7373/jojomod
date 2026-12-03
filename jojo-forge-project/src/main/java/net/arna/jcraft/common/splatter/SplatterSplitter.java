package net.arna.jcraft.common.splatter;

import com.google.common.collect.Streams;
import it.unimi.dsi.fastutil.Pair;
import it.unimi.dsi.fastutil.objects.ObjectBooleanPair;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import java.util.stream.Stream.Builder;
import net.arna.jcraft.api.splatter.Splatter;
import net.arna.jcraft.common.util.extensions.VecExtensions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class SplatterSplitter {
   public static boolean isValidAnchor(Level world, BlockPos pos) {
      return world.getBlockState(pos).isCollisionShapeFullBlock(world, pos);
   }

   public static List<SplatterSection> splitAndWrap(Splatter splatter) {
      return wrap(splatter, split(splatter));
   }

   private static Stream<SplatterSection> split(Splatter splatter) {
      Direction direction = splatter.getDirection();
      boolean flipUvHorizontally = direction.getAxisDirection() == AxisDirection.NEGATIVE;
      Vec2 minUv = new Vec2(flipUvHorizontally ? 1.0F : 0.0F, 0.0F);
      Vec2 maxUv = new Vec2(flipUvHorizontally ? 0.0F : 1.0F, 1.0F);
      Pair<Axis, Axis> axes = getAxesForDirection(direction);
      Axis a1 = (Axis)axes.first();
      Axis a2 = (Axis)axes.second();
      float xRange = splatter.getXRange();
      float zRange = splatter.getZRange();
      Vec3 center = splatter.getPos();
      Vec3 min = add(add(center, a1, (double)(-xRange)), a2, (double)(-zRange));
      Vec3 max = add(add(center, a1, (double)xRange), a2, (double)zRange);
      return Streams.stream(BlockPos.betweenClosed(BlockPos.containing(min), BlockPos.containing(max)))
         .map(
            pos -> {
               double c1 = center.get(a1);
               double c2 = center.get(a2);
               int p1 = pos.get(a1);
               int p2 = pos.get(a2);
               double min1 = 1.0 - Mth.clamp((double)(p1 + 1) - (c1 - (double)xRange), 0.0, 1.0);
               double max1 = Mth.clamp(c1 + (double)xRange - (double)p1, 0.0, 1.0);
               double min2 = 1.0 - Mth.clamp((double)(p2 + 1) - (c2 - (double)zRange), 0.0, 1.0);
               double max2 = Mth.clamp(c2 + (double)zRange - (double)p2, 0.0, 1.0);
               if (!(Math.abs(max1 - min1) < 0.001) && !(Math.abs(max2 - min2) < 0.001)) {
                  min1 += (double)pos.get(a1);
                  max1 += (double)pos.get(a1);
                  min2 += (double)pos.get(a2);
                  max2 += (double)pos.get(a2);
                  float minU = calcUv(min1, c1, xRange, minUv.x, maxUv.x);
                  float maxU = calcUv(max1, c1, xRange, minUv.x, maxUv.x);
                  float minV = calcUv(min2, c2, zRange, minUv.y, maxUv.y);
                  float maxV = calcUv(max2, c2, zRange, minUv.y, maxUv.y);
                  Pair<Vec2, Vec2> uv = packUv(minU, maxU, minV, maxV, direction);
                  return new SplatterSection(
                     splatter.getWorld(),
                     direction,
                     pack((float)min1, (float)min2, a1, a2, center),
                     pack((float)max1, (float)max2, a1, a2, center),
                     (Vec2)uv.left(),
                     (Vec2)uv.right()
                  );
               } else {
                  return null;
               }
            }
         )
         .filter(Objects::nonNull);
   }

   private static Vec3 add(Vec3 vec, Axis axis, double value) {
      return vec.add(axis == Axis.X ? value : 0.0, axis == Axis.Y ? value : 0.0, axis == Axis.Z ? value : 0.0);
   }

   private static void add(Vector3f vec, Axis axis, float value) {
      vec.add(axis == Axis.X ? value : 0.0F, axis == Axis.Y ? value : 0.0F, axis == Axis.Z ? value : 0.0F);
   }

   private static Vector3f pack(float v1, float v2, Axis a1, Axis a2, Vec3 fallback) {
      Vector3f res = new Vector3f();

      for (Axis axis : Axis.values()) {
         if (axis == a1) {
            add(res, axis, v1);
         } else if (axis == a2) {
            add(res, axis, v2);
         } else {
            add(res, axis, (float)fallback.get(axis));
         }
      }

      return res;
   }

   private static Pair<Vec2, Vec2> packUv(float minU, float maxU, float minV, float maxV, Direction direction) {
      boolean flipU = direction == Direction.EAST;
      boolean flipV = direction == Direction.SOUTH;
      Vec2 min = new Vec2(flipU ? maxU : minU, flipV ? maxV : minV);
      Vec2 max = new Vec2(flipU ? minU : maxU, flipV ? minV : maxV);
      return Pair.of(min, max);
   }

   private static float calcUv(double sectionCoord, double centerCoord, float range, float min, float max) {
      return Mth.lerp((float)((sectionCoord - centerCoord + (double)range) / (double)(2.0F * range)), min, max);
   }

   private static List<SplatterSection> wrap(Splatter splatter, Stream<SplatterSection> sections) {
      return sections.flatMap(section -> {
         List<ObjectBooleanPair<Direction>> anchors = findAnchors(splatter, section);
         if (anchors == null) {
            return Stream.of((SplatterSection)section);
         } else {
            Builder<SplatterSection> res = Stream.builder();
            Vector3f minP = new Vector3f(section.getMinPos());
            Vector3f maxP = new Vector3f(section.getMaxPos());

            for (ObjectBooleanPair<Direction> anchor : anchors) {
               boolean inside = anchor.rightBoolean();
               res.add(wrapToFace((Direction)anchor.left(), section, minP, maxP, inside));
            }

            return res.build().peek(s -> {
               float offset = 2.0F * splatter.getOffset();
               if (s.getDirection() == Direction.UP) {
                  s.getMinPos().add(offset, 0.0F, -offset);
                  s.getMaxPos().add(offset, 0.0F, offset);
               } else {
                  s.getMaxPos().add(0.0F, offset, 0.0F);
               }
            });
         }
      }).toList();
   }

   private static SplatterSection wrapToFace(Direction target, SplatterSection section, Vector3f min, Vector3f max, boolean inside) {
      Axis ta = target.getAxis();
      Axis sa = section.getDirection().getAxis();
      boolean tp = target.getAxisDirection() == AxisDirection.POSITIVE;
      boolean sp = section.getDirection().getAxisDirection() == AxisDirection.POSITIVE;
      float fold = VecExtensions.getComponentAlongAxis(max, ta) - VecExtensions.getComponentAlongAxis(min, ta);
      Vector3f newMin = new Vector3f(min);
      Vector3f newMax = new Vector3f(max);
      float pinValue = inside == tp ? VecExtensions.getComponentAlongAxis(max, ta) : VecExtensions.getComponentAlongAxis(min, ta);
      setAxis(newMin, ta, pinValue);
      setAxis(newMax, ta, pinValue);
      if (sp == inside) {
         setAxis(newMax, sa, VecExtensions.getComponentAlongAxis(max, sa) + fold);
      } else {
         setAxis(newMin, sa, VecExtensions.getComponentAlongAxis(min, sa) - fold);
      }

      return section.wrapped(target, newMin, newMax, getUvModification(target, section.getDirection()));
   }

   private static void setAxis(Vector3f vec, Axis axis, float value) {
      switch (axis) {
         case X:
            vec.set(value, vec.y(), vec.z());
            break;
         case Y:
            vec.set(vec.x(), value, vec.z());
            break;
         case Z:
            vec.set(vec.x(), vec.y(), value);
      }
   }

   private static SplatterSection.UvModification getUvModification(Direction target, Direction source) {
      if (source == Direction.UP || target == Direction.UP) {
         return SplatterSection.UvModification.NONE;
      } else if (source != Direction.DOWN && target != Direction.DOWN) {
         return switch (target) {
            case NORTH -> source == Direction.WEST ? SplatterSection.UvModification.FLIP_U_FLIP : SplatterSection.UvModification.SWAP_U_FLIP;
            case SOUTH -> source == Direction.WEST ? SplatterSection.UvModification.SWAP_U_FLIP : SplatterSection.UvModification.SWAP_V_FLIP;
            case WEST -> source == Direction.NORTH ? SplatterSection.UvModification.SWAP_U_FLIP : SplatterSection.UvModification.SWAP_V_FLIP;
            case EAST -> source == Direction.NORTH ? SplatterSection.UvModification.SWAP_V_FLIP : SplatterSection.UvModification.SWAP_U_FLIP;
            default -> throw new IllegalStateException("Non-horizontal target in horizontal wrap: " + target);
         };
      } else {
         Direction horizontal = source == Direction.DOWN ? target : source;
         return horizontal.getAxis() == Axis.Z ? SplatterSection.UvModification.V_FLIP : SplatterSection.UvModification.U_FLIP;
      }
   }

   private static List<ObjectBooleanPair<Direction>> findAnchors(Splatter splatter, SplatterSection section) {
      BlockPos anchor = section.getBlockPos().relative(splatter.getDirection().getOpposite());
      if (isValidAnchor(splatter.getWorld(), anchor) && !isValidAnchor(splatter.getWorld(), section.getBlockPos())) {
         return null;
      } else {
         Pair<Axis, Axis> axes = getAxesForDirection(section.getDirection());
         Axis a1 = (Axis)axes.first();
         Axis a2 = (Axis)axes.second();
         Vector3f sectionCenter = section.getCenter();
         double dx = (double)VecExtensions.getComponentAlongAxis(sectionCenter, a1) - splatter.getPos().get(a1);
         double dz = (double)VecExtensions.getComponentAlongAxis(sectionCenter, a2) - splatter.getPos().get(a2);
         Direction horizontal = Direction.fromAxisAndDirection(a1, dx >= 0.0 ? AxisDirection.POSITIVE : AxisDirection.NEGATIVE);
         Direction vertical = Direction.fromAxisAndDirection(a2, dz >= 0.0 ? AxisDirection.POSITIVE : AxisDirection.NEGATIVE);
         return Stream.of(vertical, horizontal).map(direction -> {
            if (isValidAnchor(splatter.getWorld(), section.getBlockPos())) {
               return ObjectBooleanPair.of(direction.getOpposite(), true);
            } else {
               return isValidAnchor(splatter.getWorld(), anchor.relative(direction.getOpposite())) ? ObjectBooleanPair.of(direction, false) : null;
            }
         }).filter(Objects::nonNull).toList();
      }
   }

   private static Pair<Axis, Axis> getAxesForDirection(Direction direction) {
      Axis axis = direction.getAxis();

      Axis a1 = switch (axis) {
         case X -> Axis.Y;
         case Y, Z -> Axis.X;
         default -> throw new IncompatibleClassChangeError();
      };

      Axis a2 = switch (axis) {
         case X, Y -> Axis.Z;
         case Z -> Axis.Y;
         default -> throw new IncompatibleClassChangeError();
      };
      return Pair.of(a1, a2);
   }

   private SplatterSplitter() {
      throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
   }
}
