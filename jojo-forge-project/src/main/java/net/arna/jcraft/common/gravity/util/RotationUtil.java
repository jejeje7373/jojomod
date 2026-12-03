package net.arna.jcraft.common.gravity.util;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public abstract class RotationUtil {
   private static final Vec3i[] ALL_TRANSFORMATIONS = new Vec3i[]{
      new Vec3i(0, 1, 2), new Vec3i(0, 2, 1), new Vec3i(2, 1, 0), new Vec3i(2, 0, 1), new Vec3i(1, 2, 0), new Vec3i(1, 0, 2)
   };
   private static final Vec3i[] ALL_SIGNS = new Vec3i[]{
      new Vec3i(1, 1, 1),
      new Vec3i(1, 1, -1),
      new Vec3i(1, -1, 1),
      new Vec3i(1, -1, -1),
      new Vec3i(-1, 1, 1),
      new Vec3i(-1, 1, -1),
      new Vec3i(-1, -1, 1),
      new Vec3i(-1, -1, -1)
   };
   private static final List<RotationUtil.VecTransform> VEC_WORLD_TO_PLAYER = new ArrayList<>();
   private static final List<RotationUtil.VecTransform> VEC_PLAYER_TO_WORLD = new ArrayList<>();
   private static final Direction[][] DIR_WORLD_TO_PLAYER;
   private static final Direction[][] DIR_PLAYER_TO_WORLD;

   public static boolean approximatelyEquals(Vector3f a, Vector3f b) {
      return Mth.equal(a.x(), b.x()) && Mth.equal(a.y(), b.y()) && Mth.equal(a.z(), b.z());
   }

   private static Vector3f transform(Vector3f v, RotationUtil.VecTransform t) {
      Vec3i position = t.pos;
      Vec3i sign = t.sign;
      float[] a = new float[]{v.x(), v.y(), v.z()};
      return new Vector3f(
         a[position.getX()] * (float)sign.getX(),
         a[position.getY()] * (float)sign.getY(),
         a[position.getZ()] * (float)sign.getZ()
      );
   }

   private static Vec3 transform(Vec3 v, RotationUtil.VecTransform t) {
      Vec3i position = t.pos;
      Vec3i sign = t.sign;
      double[] a = new double[]{v.x(), v.y(), v.z()};
      return new Vec3(
         a[position.getX()] * (double)sign.getX(),
         a[position.getY()] * (double)sign.getY(),
         a[position.getZ()] * (double)sign.getZ()
      );
   }

   public static Direction dirWorldToPlayer(Direction direction, Direction gravityDirection) {
      return DIR_WORLD_TO_PLAYER[gravityDirection.get3DDataValue()][direction.get3DDataValue()];
   }

   public static Direction dirPlayerToWorld(Direction direction, Direction gravityDirection) {
      return DIR_PLAYER_TO_WORLD[gravityDirection.get3DDataValue()][direction.get3DDataValue()];
   }

   public static Vec3 vecWorldToPlayer(double x, double y, double z, Direction gravityDirection) {
      return vecWorldToPlayer(new Vec3(x, y, z), gravityDirection);
   }

   public static Vec3 vecWorldToPlayer(Vec3 vec3d, Direction gravityDirection) {
      return transform(vec3d, VEC_WORLD_TO_PLAYER.get(gravityDirection.get3DDataValue()));
   }

   public static Vec3 vecPlayerToWorld(double x, double y, double z, Direction gravityDirection) {
      return vecPlayerToWorld(new Vec3(x, y, z), gravityDirection);
   }

   public static Vec3 vecPlayerToWorld(Vec3 vec3d, Direction gravityDirection) {
      return transform(vec3d, VEC_PLAYER_TO_WORLD.get(gravityDirection.get3DDataValue()));
   }

   public static Vector3f vecWorldToPlayer(float x, float y, float z, Direction gravityDirection) {
      return vecWorldToPlayer(new Vector3f(x, y, z), gravityDirection);
   }

   public static Vector3f vecWorldToPlayer(Vector3f vec3f, Direction gravityDirection) {
      return transform(vec3f, VEC_WORLD_TO_PLAYER.get(gravityDirection.get3DDataValue()));
   }

   public static Vector3f vecPlayerToWorld(float x, float y, float z, Direction gravityDirection) {
      return vecPlayerToWorld(new Vector3f(x, y, z), gravityDirection);
   }

   public static Vector3f vecPlayerToWorld(Vector3f vec3f, Direction gravityDirection) {
      return transform(vec3f, VEC_PLAYER_TO_WORLD.get(gravityDirection.get3DDataValue()));
   }

   public static Vec3 maskWorldToPlayer(double x, double y, double z, Direction gravityDirection) {
      RotationUtil.VecTransform vt = VEC_WORLD_TO_PLAYER.get(gravityDirection.get3DDataValue());
      vt = new RotationUtil.VecTransform(vt.pos, new Vec3i(1, 1, 1));
      return transform(new Vec3(x, y, z), vt);
   }

   public static Vec3 maskWorldToPlayer(Vec3 vec3d, Direction gravityDirection) {
      return maskWorldToPlayer(vec3d.x, vec3d.y, vec3d.z, gravityDirection);
   }

   public static Vec3 maskPlayerToWorld(double x, double y, double z, Direction gravityDirection) {
      RotationUtil.VecTransform vt = VEC_PLAYER_TO_WORLD.get(gravityDirection.get3DDataValue());
      vt = new RotationUtil.VecTransform(vt.pos, new Vec3i(1, 1, 1));
      return transform(new Vec3(x, y, z), vt);
   }

   public static Vec3 maskPlayerToWorld(Vec3 vec3d, Direction gravityDirection) {
      return maskPlayerToWorld(vec3d.x, vec3d.y, vec3d.z, gravityDirection);
   }

   public static AABB boxWorldToPlayer(AABB box, Direction gravityDirection) {
      return new AABB(
         vecWorldToPlayer(box.minX, box.minY, box.minZ, gravityDirection),
         vecWorldToPlayer(box.maxX, box.maxY, box.maxZ, gravityDirection)
      );
   }

   public static AABB boxPlayerToWorld(AABB box, Direction gravityDirection) {
      return new AABB(
         vecPlayerToWorld(box.minX, box.minY, box.minZ, gravityDirection),
         vecPlayerToWorld(box.maxX, box.maxY, box.maxZ, gravityDirection)
      );
   }

   public static Vec2 rotWorldToPlayer(float yaw, float pitch, Direction gravityDirection) {
      Vec3 vec3d = vecWorldToPlayer(rotToVec(yaw, pitch), gravityDirection);
      return vecToRot(vec3d.x, vec3d.y, vec3d.z);
   }

   public static Vec2 rotWorldToPlayer(Vec2 vec2f, Direction gravityDirection) {
      return rotWorldToPlayer(vec2f.x, vec2f.y, gravityDirection);
   }

   public static Vec2 rotPlayerToWorld(float yaw, float pitch, Direction gravityDirection) {
      Vec3 vec3d = vecPlayerToWorld(rotToVec(yaw, pitch), gravityDirection);
      return vecToRot(vec3d.x, vec3d.y, vec3d.z);
   }

   public static Vec2 rotPlayerToWorld(Vec2 vec2f, Direction gravityDirection) {
      return rotPlayerToWorld(vec2f.x, vec2f.y, gravityDirection);
   }

   public static Vec3 rotToVec(float yaw, float pitch) {
      double radPitch = (double)pitch * 0.017453292;
      double radNegYaw = (double)(-yaw) * 0.017453292;
      double cosNegYaw = Math.cos(radNegYaw);
      double sinNegYaw = Math.sin(radNegYaw);
      double cosPitch = Math.cos(radPitch);
      double sinPitch = Math.sin(radPitch);
      return new Vec3(sinNegYaw * cosPitch, -sinPitch, cosNegYaw * cosPitch);
   }

   public static Vec2 vecToRot(double x, double y, double z) {
      double sinPitch = -y;
      double radPitch = Math.asin(sinPitch);
      double cosPitch = Math.cos(radPitch);
      double sinNegYaw = x / cosPitch;
      double cosNegYaw = Mth.clamp(z / cosPitch, -1.0, 1.0);
      double radNegYaw = Math.acos(cosNegYaw);
      if (sinNegYaw < 0.0) {
         radNegYaw = 6.283185307179586 - radNegYaw;
      }

      return new Vec2(Mth.wrapDegrees((float)(-radNegYaw) / 0.017453292F), (float)radPitch / 0.017453292F);
   }

   public static Vec2 vecToRot(Vec3 vec3d) {
      return vecToRot(vec3d.x, vec3d.y, vec3d.z);
   }

   public static Quaternionf getWorldRotationQuaternion(Direction gravityDirection) {
      return getRotationBetween(gravityDirection, Direction.DOWN);
   }

   public static Quaternionf getCameraRotationQuaternion(Direction gravityDirection) {
      return getRotationBetween(Direction.DOWN, gravityDirection);
   }

   public static Quaternionf getRotationBetween(Direction d1, Direction d2) {
      Vec3 start = new Vec3(d1.step());
      Vec3 end = new Vec3(d2.step());
      return d1.getOpposite() == d2 ? QuaternionUtil.quaternionf(new Vector3f(0.0F, 0.0F, -1.0F), 180.0F, true) : QuaternionUtil.getRotationBetween(start, end);
   }

   public static Quaternionf multiply(Quaternionf quat, float val) {
      return new Quaternionf(quat.x() * val, quat.y() * val, quat.z() * val, quat.w() * val);
   }

   public static Quaternionf add(Quaternionf a, Quaternionf q) {
      return new Quaternionf(a.x() + q.x(), a.y() + q.y(), a.z() + q.z(), a.w() + q.w());
   }

   public static float dotProduct(Quaternionf a, Quaternionf q) {
      return a.x() * q.x() + a.y() * q.y() + a.z() * q.z() + a.w() * q.w();
   }

   public static Quaternionf getNormalized(Quaternionf a) {
      float lenSq = dotProduct(a, a);
      if (lenSq != 0.0F) {
         double len = Math.sqrt((double)lenSq);
         return multiply(a, 1.0F / (float)len);
      } else {
         return new Quaternionf(0.0F, 0.0F, 0.0F, 0.0F);
      }
   }

   public static Quaternionf interpolate(Quaternionf a, Quaternionf b, float t) {
      float dot = dotProduct(a, b);
      if (dot < 0.0F) {
         a = multiply(a, -1.0F);
         dot = -dot;
      }

      float DOT_THRESHOLD = 0.9995F;
      if (dot > DOT_THRESHOLD) {
         return getNormalized(add(multiply(a, 1.0F - t), multiply(b, t)));
      } else {
         float theta_0 = (float)Math.acos((double)dot);
         float theta = theta_0 * t;
         float sin_theta = (float)Math.sin((double)theta);
         float sin_theta_0 = (float)Math.sin((double)theta_0);
         float s0 = (float)Math.cos((double)theta) - dot * sin_theta / sin_theta_0;
         float s1 = sin_theta / sin_theta_0;
         return add(multiply(a, s0), multiply(b, s1));
      }
   }

   static {
      for (Direction d : Direction.values()) {
         Vector3f cameraRotation = new Vector3f(1.0F, 2.0F, 3.0F);
         cameraRotation.rotate(getCameraRotationQuaternion(d));
         Vector3f worldRotation = new Vector3f(1.0F, 2.0F, 3.0F);
         worldRotation.rotate(getWorldRotationQuaternion(d));
         Vector3f test = new Vector3f(1.0F, 2.0F, 3.0F);

         for (Vec3i pos : ALL_TRANSFORMATIONS) {
            for (Vec3i sign : ALL_SIGNS) {
               RotationUtil.VecTransform vt = new RotationUtil.VecTransform(pos, sign);
               if (approximatelyEquals(worldRotation, transform(test, vt))) {
                  VEC_WORLD_TO_PLAYER.add(vt);
               }

               if (approximatelyEquals(cameraRotation, transform(test, vt))) {
                  VEC_PLAYER_TO_WORLD.add(vt);
               }
            }
         }
      }

      DIR_WORLD_TO_PLAYER = new Direction[6][];

      for (Direction gravityDirection : Direction.values()) {
         DIR_WORLD_TO_PLAYER[gravityDirection.get3DDataValue()] = new Direction[6];

         for (Direction direction : Direction.values()) {
            Vec3 directionVector = Vec3.atLowerCornerOf(direction.getNormal());
            directionVector = vecWorldToPlayer(directionVector, gravityDirection);
            BlockPos vec = BlockPos.containing(directionVector);
            DIR_WORLD_TO_PLAYER[gravityDirection.get3DDataValue()][direction.get3DDataValue()] = Direction.fromDelta(vec.getX(), vec.getY(), vec.getZ());
         }
      }

      DIR_PLAYER_TO_WORLD = new Direction[6][];

      for (Direction gravityDirection : Direction.values()) {
         DIR_PLAYER_TO_WORLD[gravityDirection.get3DDataValue()] = new Direction[6];

         for (Direction direction : Direction.values()) {
            Vec3 directionVector = Vec3.atLowerCornerOf(direction.getNormal());
            directionVector = vecPlayerToWorld(directionVector, gravityDirection);
            BlockPos vec = BlockPos.containing(directionVector);
            DIR_PLAYER_TO_WORLD[gravityDirection.get3DDataValue()][direction.get3DDataValue()] = Direction.fromDelta(vec.getX(), vec.getY(), vec.getZ());
         }
      }
   }

   static record VecTransform(Vec3i pos, Vec3i sign) {
   }
}
