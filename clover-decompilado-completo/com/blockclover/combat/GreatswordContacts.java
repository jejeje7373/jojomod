package com.blockclover.combat;

import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.quest.site.DrillProp;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.function.ToDoubleFunction;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class GreatswordContacts {
   @Nullable
   private static volatile int[][] cutWindows;

   private GreatswordContacts() {
   }

   public static int[] cutWindow(int strike) {
      if (strike >= 0 && strike < ComboOneChain.COUNT) {
         int[][] table = cutWindows;
         if (table == null) {
            table = new int[ComboOneChain.COUNT][];

            for (int s = 0; s < ComboOneChain.COUNT; s++) {
               int from = ComboOneChain.startFrame(s);
               int contact = ComboOneChain.contactFrame(s);
               int len = contact + 8 - from + 1;
               double[][] tips = new double[len][];
               double[] zero = new double[3];

               for (int i = 0; i < len; i++) {
                  tips[i] = SwordContactRules.point(swordPose(ComboOneMotion.sampleInPlace((from + i) / 60.0)), 0.0, -36.5, zero, 0.0, 1.0);
               }

               table[s] = SwordContactRules.cutWindow(tips, from, contact, 1.0);
            }

            cutWindows = table;
         }

         return table[strike];
      } else {
         int hit = GreatswordCues.strike(strike).hit().frame();
         return new int[]{14, hit};
      }
   }

   static double[] swordPose(ComboOneMotion.Pose pose) {
      Vector3f socket = new Vector3f();
      pose.sword(socket, new Vector3f());
      Vector3f y = new Vector3f(0.0F, 1.0F, 0.0F);
      pose.sword(y, new Vector3f());
      y.sub(socket);
      Vector3f z = new Vector3f(0.0F, 0.0F, 1.0F);
      pose.sword(z, new Vector3f());
      z.sub(socket);
      return new double[]{socket.x, socket.y, socket.z, y.x, y.y, y.z, z.x, z.y, z.z};
   }

   private static Vec3 world(float scale, Vec3 feet, float yaw, Vector3f pos) {
      pos.rotateY((float)Math.toRadians(180.0F - yaw)).mul(0.9375F * scale / 16.0F);
      return feet.add(pos.x, pos.y, pos.z);
   }

   static GreatswordContacts.Sample nativeAt(float scale, CloverUnrealSword.Start s, int frame, Vec3 feet) {
      double seconds = frame / 60.0;
      if (s.runAttack()) {
         return new GreatswordContacts.Sample(scale, feet, s.yaw(), ComboOneMotion.sampleLocomotion("ue_great_sword_s2_run_attack_02", seconds));
      } else {
         double age = (frame - ComboOneChain.startFrame(s.strike())) / 60.0;
         return new GreatswordContacts.Sample(scale, feet, s.bodyYaw(s.strikeTick() + age * 20.0 / s.rate()), ComboOneMotion.sampleInPlace(seconds));
      }
   }

   public static GreatswordContacts.Blade blade(ServerPlayer p, CloverUnrealSword.Start s, int frame) {
      GreatswordContacts.Sample sample = nativeAt(p.getScale(), s, frame, p.position());
      return new GreatswordContacts.Blade(sample.base(0), sample.tip());
   }

   public static boolean enemy(Player p, LivingEntity e) {
      return e.isAlive()
         && e.isAttackable()
         && !e.isInvulnerable()
         && !p.isAlliedTo(e)
         && Combat.canHarm(p, e)
         && (e instanceof Enemy || e instanceof Player || Combat.claimOf(e).present() || e instanceof Mob mob && mob.getTarget() == p);
   }

   private static boolean clearToHit(ServerPlayer p, Entity entity, AABB body, Vec3 hit) {
      BlockHitResult wall = p.level().clip(new ClipContext(p.getEyePosition(), hit, Block.COLLIDER, Fluid.NONE, p));
      return wall.getType() == Type.MISS || entity instanceof DrillProp && body.contains(wall.getLocation());
   }

   private static Vec3 clampToBox(AABB box, double x, double y, double z) {
      return new Vec3(Math.max(box.minX, Math.min(box.maxX, x)), Math.max(box.minY, Math.min(box.maxY, y)), Math.max(box.minZ, Math.min(box.maxZ, z)));
   }

   private static boolean validTarget(ServerPlayer p, Entity candidate, Set<Entity> exclude) {
      if (exclude.contains(candidate)) {
         return false;
      } else {
         return candidate instanceof LivingEntity living
            ? enemy(p, living)
            : candidate instanceof DrillProp prop
               && (prop.kind() == DrillProp.Kind.DUMMY || prop.kind() == DrillProp.Kind.SWING || prop.kind() == DrillProp.Kind.TARGET)
               && prop.isPickable()
               && prop.broadcastToPlayer(p);
      }
   }

   public static List<GreatswordContacts.Hit> sweptContacts(
      ServerPlayer p, CloverUnrealSword.Start s, int fromFrame, int toFrame, IntFunction<Vec3> feetAt, IntFunction<Float> yawAt, Set<Entity> alreadyHit
   ) {
      return sweptContacts(p, s, fromFrame, toFrame, feetAt, yawAt, alreadyHit, e -> 0.0, 0.0);
   }

   public static List<GreatswordContacts.Hit> sweptContacts(
      ServerPlayer p,
      CloverUnrealSword.Start s,
      int fromFrame,
      int toFrame,
      IntFunction<Vec3> feetAt,
      IntFunction<Float> yawAt,
      Set<Entity> alreadyHit,
      ToDoubleFunction<Entity> reachBonus,
      double maxBonus
   ) {
      if (fromFrame > toFrame) {
         return List.of();
      } else {
         float scale = p.getScale();
         int winStart = s.runAttack() ? 14 : cutWindow(s.strike())[0];
         int n = toFrame - fromFrame + 1;
         double[][] poses = new double[n][];
         double[][] feet = new double[n][];
         double[] yaws = new double[n];
         AABB broad = null;

         for (int idx = 0; idx < n; idx++) {
            int f = fromFrame + idx;
            Vec3 ft = feetAt.apply(f);
            float y = yawAt.apply(f);
            ComboOneMotion.Pose mp = s.runAttack()
               ? ComboOneMotion.sampleLocomotion("ue_great_sword_s2_run_attack_02", f / 60.0)
               : ComboOneMotion.sampleInPlace(f / 60.0);
            poses[idx] = swordPose(mp);
            feet[idx] = new double[]{ft.x, ft.y, ft.z};
            yaws[idx] = y;
            double[] hilt = SwordContactRules.point(poses[idx], 0.0, 0.0, feet[idx], y, scale);
            double[] tip = SwordContactRules.point(poses[idx], 0.0, -36.5, feet[idx], y, scale);
            AABB seg = new AABB(hilt[0], hilt[1], hilt[2], tip[0], tip[1], tip[2]).inflate(0.55 * scale);
            broad = broad == null ? seg : broad.minmax(seg);
         }

         double[] prevPose = null;
         double[] prevFeet = null;
         double prevYaw = 0.0;
         if (fromFrame > winStart) {
            int pf = fromFrame - 1;
            Vec3 pft = feetAt.apply(pf);
            float py = yawAt.apply(pf);
            ComboOneMotion.Pose pmp = s.runAttack()
               ? ComboOneMotion.sampleLocomotion("ue_great_sword_s2_run_attack_02", pf / 60.0)
               : ComboOneMotion.sampleInPlace(pf / 60.0);
            prevPose = swordPose(pmp);
            prevFeet = new double[]{pft.x, pft.y, pft.z};
            prevYaw = py;
            double[] hilt = SwordContactRules.point(prevPose, 0.0, 0.0, prevFeet, py, scale);
            double[] tip = SwordContactRules.point(prevPose, 0.0, -36.5, prevFeet, py, scale);
            broad = broad.minmax(new AABB(hilt[0], hilt[1], hilt[2], tip[0], tip[1], tip[2]).inflate(0.55 * scale));
         }

         if (maxBonus > 0.0) {
            broad = broad.inflate(maxBonus, 0.0, maxBonus);
         }

         List<GreatswordContacts.Hit> out = new ArrayList<>();
         List<Entity> candidates = p.level().getEntities(p, broad, c -> validTarget(p, c, alreadyHit));
         if (candidates.isEmpty()) {
            return List.of();
         } else {
            for (Entity entity : candidates) {
               AABB body = entity.getBoundingBox();
               Vec3 point = sweptPoint(p, entity, body, body, n, poses, feet, yaws, prevPose, prevFeet, prevYaw, scale);
               boolean reachUsed = false;
               double reach = point == null ? reachBonus.applyAsDouble(entity) : 0.0;
               if (reach > 0.0) {
                  double dx = p.getX() - entity.getX();
                  double dz = p.getZ() - entity.getZ();
                  double d = Math.hypot(dx, dz);
                  double shift = Math.min(reach, d);
                  AABB nearer = d > 1.0E-9 ? body.move(dx / d * shift, 0.0, dz / d * shift) : body;
                  point = sweptPoint(p, entity, body, nearer, n, poses, feet, yaws, prevPose, prevFeet, prevYaw, scale);
                  reachUsed = point != null;
               }

               if (point != null) {
                  out.add(new GreatswordContacts.Hit(entity, point, reachUsed));
               }
            }

            return out;
         }
      }
   }

   @Nullable
   private static Vec3 sweptPoint(
      ServerPlayer p,
      Entity entity,
      AABB body,
      AABB tested,
      int n,
      double[][] poses,
      double[][] feet,
      double[] yaws,
      @Nullable double[] prevPose,
      @Nullable double[] prevFeet,
      double prevYaw,
      float scale
   ) {
      double[] box = new double[]{tested.minX, tested.minY, tested.minZ, tested.maxX, tested.maxY, tested.maxZ};

      for (int idx = 0; idx < n; idx++) {
         double[] p0 = idx == 0 ? prevPose : poses[idx - 1];
         double[] f0 = idx == 0 ? prevFeet : feet[idx - 1];
         double y0 = idx == 0 ? prevYaw : yaws[idx - 1];
         boolean hit = p0 == null
            ? SwordContactRules.touches(poses[idx], feet[idx], yaws[idx], scale, box)
            : SwordContactRules.sweeps(p0, poses[idx], f0, feet[idx], y0, yaws[idx], scale, box);
         if (hit) {
            double[] mid = SwordContactRules.point(poses[idx], 0.0, -13.0, feet[idx], yaws[idx], scale);
            Vec3 point = clampToBox(body, mid[0], mid[1], mid[2]);
            if (clearToHit(p, entity, body, point)) {
               return point;
            }
         }
      }

      return null;
   }

   public static List<GreatswordContacts.Hit> closeConeContacts(ServerPlayer p, float yaw, Set<Entity> alreadyHit) {
      float scale = p.getScale();
      AABB me = p.getBoundingBox();
      double[] attacker = new double[]{me.minX, me.minY, me.minZ, me.maxX, me.maxY, me.maxZ};
      AABB query = me.inflate(1.95 * scale, 2.7 * scale, 1.95 * scale);
      List<GreatswordContacts.Hit> out = new ArrayList<>();

      for (Entity entity : p.level().getEntities(p, query, c -> validTarget(p, c, alreadyHit))) {
         AABB body = entity.getBoundingBox();
         double[] box = new double[]{body.minX, body.minY, body.minZ, body.maxX, body.maxY, body.maxZ};
         if (SwordContactRules.inCone(attacker, yaw, box, scale)) {
            Vec3 point = body.getCenter();
            if (clearToHit(p, entity, body, point)) {
               out.add(new GreatswordContacts.Hit(entity, point));
            }
         }
      }

      return out;
   }

   public static List<GreatswordContacts.Hit> contactsAt(ServerPlayer p, CloverUnrealSword.Start s, int fromFrame, int toFrame, IntFunction<Vec3> feetAt) {
      return sweptContacts(p, s, fromFrame, toFrame, feetAt, f -> {
         if (s.runAttack()) {
            return s.yaw();
         } else {
            double age = (f - ComboOneChain.startFrame(s.strike())) / 60.0;
            return s.bodyYaw(s.strikeTick() + age * 20.0 / s.rate());
         }
      }, Set.of());
   }

   @Nullable
   public static Vec3 floorAt(ServerPlayer p, CloverUnrealSword.Start s, int frame, IntFunction<Vec3> feetAt) {
      for (int i = frame - 2; i <= frame; i++) {
         GreatswordContacts.Sample sample = nativeAt(p.getScale(), s, i, feetAt.apply(i));
         Vec3 point = world(sample.scale, sample.feet, sample.yaw, sample.pose.lowestSteel());
         BlockHitResult floor = p.level()
            .clip(new ClipContext(point.add(0.0, 0.35 * p.getScale(), 0.0), point.add(0.0, -0.045 * p.getScale(), 0.0), Block.COLLIDER, Fluid.NONE, p));
         if (floor.getType() == Type.BLOCK && floor.getDirection() == Direction.UP) {
            return floor.getLocation();
         }
      }

      return null;
   }

   public record Blade(Vec3 start, Vec3 end) {
   }

   public record Hit(Entity entity, Vec3 point, boolean reachUsed) {
      public Hit(Entity entity, Vec3 point) {
         this(entity, point, false);
      }
   }

   record Sample(float scale, Vec3 feet, float yaw, ComboOneMotion.Pose pose) {
      Vec3 base(int edge) {
         return this.at(edge * 4.8212F, -3.625F);
      }

      Vec3 shoulder(int edge) {
         return this.at(edge * 3.9F, -25.81F);
      }

      Vec3 tip() {
         return this.at(0.0F, -36.5F);
      }

      private Vec3 at(float y, float z) {
         Vector3f point = new Vector3f(0.0F, y, z);
         this.pose.sword(point, new Vector3f());
         return GreatswordContacts.world(this.scale, this.feet, this.yaw, point);
      }
   }
}
