package com.blockclover.client.cutscene;

import com.blockclover.cutscene.HageOverlookCutsceneData;
import com.blockclover.cutscene.SceneCamera;
import com.blockclover.cutscene.SceneFootprint;
import com.mojang.blaze3d.platform.Window;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;

final class SceneWarmup {
   private static final int DWELL_FRAMES = 3;
   private static final long PREWARM_BUDGET_MS = 1050L;
   private static final int SETTLE_MIN_FRAMES = 4;
   private static final int GRID_X = 7;
   private static final int GRID_Y = 5;
   private static final double MAX_RAY = 320.0;
   private static String lastMiss = "";
   private final List<SceneWarmup.Pose> poses;
   private final boolean[] built;
   private final SceneWarmup.Pose hold;
   private final int centreX;
   private final int centreZ;
   private final long startMs = Util.getMillis();
   private int index;
   private int dwell;
   private int rounds;
   private long holdBuiltMs = -1L;
   private int holdBuiltFrames;
   private boolean ready;

   SceneWarmup(HageOverlookCutsceneData data, HageOverlookCutsceneData.View entry, double holdAt, Vec3 centre) {
      this.centreX = Mth.floor(centre.x) >> 4;
      this.centreZ = Mth.floor(centre.z) >> 4;
      HageOverlookCutsceneData.CameraFrame first = data.sample(holdAt, entry, centre);
      this.hold = new SceneWarmup.Pose(first.eye(), first.at(), first.fov(), first.shot());
      String region = data.shotAt(holdAt).region();
      double end = data.duration;

      for (HageOverlookCutsceneData.Veil veil : data.veils) {
         if (veil.at() > holdAt + 1.0E-6) {
            end = Math.min(end, veil.at());
         }
      }

      List<SceneWarmup.Pose> list = new ArrayList<>();

      for (HageOverlookCutsceneData.ShotMeta shot : data.shots()) {
         if (shot.start() > holdAt + 1.0E-6 && shot.start() < end && region.equals(shot.region())) {
            list.add(pose(data, shot.start(), entry));
         }
      }

      this.poses = List.copyOf(list);
      this.built = new boolean[this.poses.size()];
   }

   private static SceneWarmup.Pose pose(HageOverlookCutsceneData data, double t, HageOverlookCutsceneData.View entry) {
      HageOverlookCutsceneData.CameraFrame f = data.sample(t, entry);
      return new SceneWarmup.Pose(f.eye(), f.at(), f.fov(), f.shot());
   }

   boolean ready() {
      return this.ready;
   }

   SceneWarmup.Pose frame(Minecraft mc) {
      long now = Util.getMillis();
      boolean prewarming = !this.allBuilt() && now - this.startMs < 1050L;
      if (!prewarming) {
         if (!this.ready) {
            if (!built(mc, this.hold, this.centreX, this.centreZ)) {
               this.holdBuiltMs = -1L;
               this.holdBuiltFrames = 0;
            } else if (this.holdBuiltMs < 0L) {
               this.holdBuiltMs = now;
            } else {
               this.holdBuiltFrames++;
               double fade = (Double)mc.options.chunkSectionFadeInTime().get() * 1000.0;
               if (this.holdBuiltFrames >= 4 && now - this.holdBuiltMs >= fade) {
                  this.ready = true;
               }
            }
         }

         return this.hold;
      } else if (++this.dwell <= 3) {
         return this.poses.get(this.index);
      } else {
         if (!this.built[this.index]) {
            this.built[this.index] = built(mc, this.poses.get(this.index), this.centreX, this.centreZ);
         }

         this.dwell = 0;

         for (int i = 1; i <= this.poses.size(); i++) {
            int next = (this.index + i) % this.poses.size();
            if (!this.built[next]) {
               if (next <= this.index) {
                  this.rounds++;
               }

               this.index = next;
               break;
            }
         }

         return this.poses.get(this.index);
      }
   }

   private boolean allBuilt() {
      for (boolean b : this.built) {
         if (!b) {
            return false;
         }
      }

      return true;
   }

   String summary() {
      int n = 0;

      for (boolean b : this.built) {
         if (b) {
            n++;
         }
      }

      return n
         + " of "
         + this.poses.size()
         + " poses built, "
         + this.rounds
         + " rounds, first shot built "
         + (this.holdBuiltMs >= 0L)
         + ", "
         + (Util.getMillis() - this.startMs)
         + " ms; last miss "
         + lastMiss;
   }

   static boolean built(Minecraft mc, SceneWarmup.Pose pose, int centreX, int centreZ) {
      ClientLevel level = mc.level;
      if (level != null && eyeClear(mc, pose.eye)) {
         int hits = 0;
         int distance = mc.options.getEffectiveRenderDistance();
         boolean remote = ClientOverlookCutscene.away();
         int radius = remote ? SceneCamera.PRELOAD_RADIUS : Math.min(distance, SceneCamera.PRELOAD_RADIUS);
         Vec3 tracking = remote ? ClientOverlookCutscene.trackingCentre(distance) : null;
         int trackX = tracking == null ? centreX : Mth.floor(tracking.x) >> 4;
         int trackZ = tracking == null ? centreZ : Mth.floor(tracking.z) >> 4;
         Vec3 fwd = pose.at.subtract(pose.eye).normalize();
         Vec3 right = fwd.cross(new Vec3(0.0, 1.0, 0.0));
         right = right.lengthSqr() < 1.0E-6 ? new Vec3(1.0, 0.0, 0.0) : right.normalize();
         Vec3 up = right.cross(fwd);
         double tanV = Math.tan(Math.toRadians(pose.fov) / 2.0);
         Window window = mc.getWindow();
         double tanH = tanV * Math.max(1.0, (double)window.getWidth()) / Math.max(1.0, (double)window.getHeight());
         MutableBlockPos pos = new MutableBlockPos();

         for (int gy = 0; gy < 5; gy++) {
            double v = (gy / 4.0 * 2.0 - 1.0) * 0.92;

            for (int gx = 0; gx < 7; gx++) {
               double u = (gx / 6.0 * 2.0 - 1.0) * 0.92;
               Vec3 dir = fwd.add(right.scale(u * tanH)).add(up.scale(v * tanV)).normalize();
               int result = rayBuilt(mc, level, pose.eye, dir, radius, centreX, centreZ, trackX, trackZ, remote, pos);
               if (result < 0) {
                  return false;
               }

               hits += result;
            }
         }

         if (hits <= 0 && !pose.shot.isEmpty()) {
            lastMiss = "no surfaces in " + pose.shot;
            return false;
         } else {
            return true;
         }
      } else {
         return false;
      }
   }

   static boolean eyeClear(Minecraft mc, Vec3 eye) {
      if (mc.level == null) {
         return false;
      } else {
         int cx = Mth.floor(eye.x) >> 4;
         int cz = Mth.floor(eye.z) >> 4;
         ClientChunkCache chunks = mc.level.getChunkSource();
         if (chunks.hasChunk(cx, cz) && chunks.getLightEngine().lightOnInColumn(SectionPos.getZeroNode(cx, cz))) {
            BlockPos pos = BlockPos.containing(eye);
            return mc.level.getBlockState(pos).getCollisionShape(mc.level, pos).isEmpty();
         } else {
            lastMiss = "eye chunk or light " + cx + "," + cz;
            return false;
         }
      }
   }

   private static int rayBuilt(
      Minecraft mc, ClientLevel level, Vec3 eye, Vec3 dir, int radius, int centreX, int centreZ, int trackX, int trackZ, boolean remote, MutableBlockPos pos
   ) {
      int distance = mc.options.getEffectiveRenderDistance();
      double reach = Math.min(320.0, distance * 16.0);
      double d = 0.5;

      while (d < reach) {
         double x = eye.x + dir.x * d;
         double y = eye.y + dir.y * d;
         double z = eye.z + dir.z * d;
         if (!(y < level.getMinY()) && !(y >= level.getMaxY())) {
            int cx = Mth.floor(x) >> 4;
            int cz = Mth.floor(z) >> 4;
            int dx = cx - centreX;
            int dz = cz - centreZ;
            if (remote ? SceneFootprint.contains(dx, dz, radius) : Math.max(Math.abs(dx), Math.abs(dz)) <= radius) {
               if (d > 16.0 && remote && !SceneFootprint.interior(dx, dz, radius)) {
                  return 0;
               }

               if (!ChunkTrackingView.isWithinDistance(trackX, trackZ, distance, cx, cz, false)) {
                  return 0;
               }

               if (!level.getChunkSource().hasChunk(cx, cz)) {
                  lastMiss = "chunk " + cx + "," + cz;
                  return -1;
               }

               pos.set(x, y, z);
               if (!level.getBlockState(pos).isAir()) {
                  if (mc.levelRenderer.isSectionCompiledAndVisible(pos)
                     && level.getChunkSource().getLightEngine().lightOnInColumn(SectionPos.getZeroNode(cx, cz))) {
                     return 1;
                  }

                  lastMiss = "section at " + pos.toShortString() + " (" + level.getBlockState(pos).getBlock() + ")";
                  return -1;
               }

               d++;
               continue;
            }

            return 0;
         }

         return 0;
      }

      return 0;
   }

   static String lastMiss() {
      return lastMiss;
   }

   record Pose(Vec3 eye, Vec3 at, double fov, String shot) {
   }
}
