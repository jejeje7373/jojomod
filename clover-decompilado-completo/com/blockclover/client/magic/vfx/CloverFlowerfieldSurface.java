package com.blockclover.client.magic.vfx;

import com.blockclover.aim.SpellClip;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.magic.CloverMimosaKit;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.motion.MimosaFlowerfieldMotion;
import com.blockclover.network.CloverMimosaEventPayload;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.jspecify.annotations.Nullable;

final class CloverFlowerfieldSurface {
   private static final double UNLOADED_SENTINEL = Double.POSITIVE_INFINITY;
   private final ClientLevel level;
   private final int casterId;
   private final long releaseTick;
   private CloverMoveSpace space;
   private double sinYaw;
   private double cosYaw;
   private final Vec3 origin;
   private final Vec3 heading;
   private final double[] labHeading;
   private final int duration;
   private final List<MimosaFlowerfieldMotion.Steer> syncedSteers = new ArrayList<>();
   private final List<MimosaFlowerfieldMotion.Steer> localSteers = new ArrayList<>();
   private List<MimosaFlowerfieldMotion.Steer> effectiveSteers = new ArrayList<>();
   private List<MimosaFlowerfieldMotion.Steer> prevEffective = new ArrayList<>();
   private final List<MimosaFlowerfieldMotion.State> states = new ArrayList<>();
   private int syncedCount = -1;
   private long lastSyncedEventTick = Long.MIN_VALUE;
   @Nullable
   private Vec3 lastSyncedEventPos;
   private int lastSyncedAge = Integer.MIN_VALUE;
   private boolean wasActive = true;
   private long localSampledTick = Long.MIN_VALUE;
   private MimosaFlowerfieldMotion.CorrectionBlend blend = MimosaFlowerfieldMotion.CorrectionBlend.NONE;
   private double frameAge = 0.0;
   private double lag = 0.0;
   private double sx;
   private double sy;
   private double sz;
   private final Long2DoubleOpenHashMap soil = new Long2DoubleOpenHashMap();
   private long sampledTick = Long.MIN_VALUE;

   CloverFlowerfieldSurface(ClientLevel level, CloverMoveSpace space, int casterId, CloverMimosaEventPayload release) {
      this.level = level;
      this.space = space;
      this.cacheTrig(space);
      this.casterId = casterId;
      this.releaseTick = release.tick();
      this.origin = release.pos();
      this.heading = MimosaFlowerfieldMotion.direction(release.value());
      this.labHeading = space.dirToLab(new double[]{this.heading.x, 0.0, this.heading.z});
      this.duration = CloverMimosaKit.page("mimosa_flowerbud_shot").duration();
      this.states.add(MimosaFlowerfieldMotion.startField(this.origin, null, this.heading));
   }

   private void cacheTrig(CloverMoveSpace s) {
      double rad = Math.toRadians(s.yawDeg());
      this.sinYaw = Math.sin(rad);
      this.cosYaw = Math.cos(rad);
   }

   void space(CloverMoveSpace current) {
      if (!this.space.equals(current)) {
         this.space = current;
         this.cacheTrig(current);
         double[] updated = current.dirToLab(new double[]{this.heading.x, 0.0, this.heading.z});
         System.arraycopy(updated, 0, this.labHeading, 0, 3);
      }
   }

   double[] labHeading() {
      return this.labHeading;
   }

   void sync(List<CloverMimosaEventPayload> steerEvents, double currentFieldAge, double lag, float partial, boolean active) {
      this.lag = lag;
      double nextFrameAge = Math.clamp(currentFieldAge - lag, 0.0, (double)this.duration);
      int need = Math.min(this.duration, Math.max((int)Math.ceil(nextFrameAge), 1));
      boolean initialized = this.syncedCount >= 0;
      int count = steerEvents.size();
      CloverMimosaEventPayload last = count > 0 ? steerEvents.getLast() : null;
      boolean serverChanged = count != this.syncedCount
         || last != null && (last.tick() != this.lastSyncedEventTick || !last.pos().equals(this.lastSyncedEventPos));
      boolean activeChanged = initialized && active != this.wasActive;
      if (initialized) {
         this.ensureStatesUpTo(need);
      }

      this.frameAge = nextFrameAge;
      boolean localUpdated = !serverChanged && active && this.updateLocalPrediction(partial);
      if (!initialized || serverChanged || activeChanged || localUpdated) {
         Vec3 previousDrawn = null;
         if (initialized && (this.states.size() > 1 || nextFrameAge > 0.0)) {
            this.sampleBlendedInto(nextFrameAge);
            previousDrawn = new Vec3(this.sx, this.sy, this.sz);
         }

         List<MimosaFlowerfieldMotion.Steer> swap = this.prevEffective;
         this.prevEffective = this.effectiveSteers;
         this.effectiveSteers = swap;
         if (serverChanged) {
            this.syncedSteers.clear();
            this.lastSyncedAge = Integer.MIN_VALUE;

            for (CloverMimosaEventPayload e : steerEvents) {
               int age = (int)Math.max(0L, e.tick() - this.releaseTick);
               MimosaFlowerfieldMotion.insertSteer(this.syncedSteers, age, e.pos());
               if (age > this.lastSyncedAge) {
                  this.lastSyncedAge = age;
               }
            }

            this.syncedCount = count;
            this.lastSyncedEventTick = last == null ? Long.MIN_VALUE : last.tick();
            this.lastSyncedEventPos = last == null ? null : last.pos();
            this.localSteers.removeIf(s -> s.tick() <= this.lastSyncedAge);
            if (active) {
               this.updateLocalPrediction(partial);
            }
         }

         this.wasActive = active;
         this.rebuildEffective(active);
         int rewindAge = MimosaFlowerfieldMotion.firstDiffAge(this.prevEffective, this.effectiveSteers);
         if (!initialized) {
            MimosaFlowerfieldMotion.rewind(this.states, 0);
            this.ensureStatesUpTo(need);
            this.blend = MimosaFlowerfieldMotion.CorrectionBlend.NONE;
         } else if (rewindAge < Integer.MAX_VALUE) {
            MimosaFlowerfieldMotion.rewind(this.states, rewindAge);
            this.ensureStatesUpTo(need);
            if (previousDrawn != null) {
               Vec3 nextRaw = this.sampleRawWorld(nextFrameAge);
               this.blend = MimosaFlowerfieldMotion.CorrectionBlend.begin(previousDrawn, nextRaw, nextFrameAge, rewindAge);
            }
         }
      }
   }

   private boolean updateLocalPrediction(float partial) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer local = mc.player;
      if (local != null && local.getId() == this.casterId && local.isAlive()) {
         long tick = this.level.getGameTime();
         if (tick == this.localSampledTick) {
            return false;
         } else {
            this.localSampledTick = tick;
            int nowAge = Math.clamp((long)((int)Math.floor(this.frameAge)), 0, this.duration - 1);
            if (nowAge <= this.lastSyncedAge) {
               return false;
            } else {
               Vec3 clamped = this.localClampedSteer(local, partial);
               if (clamped == null) {
                  return false;
               } else {
                  Vec3 ref = !this.localSteers.isEmpty()
                     ? this.localSteers.getLast().point()
                     : (!this.syncedSteers.isEmpty() ? this.syncedSteers.getLast().point() : null);
                  if (ref != null && ref.subtract(clamped).horizontalDistanceSqr() < 0.0016) {
                     return false;
                  } else {
                     MimosaFlowerfieldMotion.insertSteer(this.localSteers, nowAge, clamped);
                     return true;
                  }
               }
            }
         }
      } else {
         return false;
      }
   }

   @Nullable
   private Vec3 localClampedSteer(LocalPlayer player, float partial) {
      Vec3 eye = player.getEyePosition(partial);
      Vec3 feet = player.getPosition(partial);
      Vec3 look = player.getViewVector(partial);
      Vec3 aim = CloverShoulderAim.castTarget(player, partial, 16.0);
      if (aim == null) {
         Vec3 end = eye.add(look.scale(16.0));
         BlockHitResult block = SpellClip.clip(this.level, eye, end, player);
         Vec3 to = block.getType() == Type.MISS ? end : block.getLocation();
         EntityHitResult hit = ProjectileUtil.getEntityHitResult(
            player, eye, to, new AABB(eye, to).inflate(1.0), e -> EntitySelector.CAN_BE_PICKED.test(e) && e != player && e.isAlive(), eye.distanceToSqr(to)
         );
         aim = hit != null ? hit.getLocation() : to;
      }

      return MimosaFlowerfieldMotion.resolveSteer(this.level, player, aim, eye, feet, look);
   }

   private void rebuildEffective(boolean active) {
      this.effectiveSteers.clear();
      this.effectiveSteers.addAll(this.syncedSteers);
      if (active) {
         for (MimosaFlowerfieldMotion.Steer s : this.localSteers) {
            if (s.tick() > this.lastSyncedAge) {
               this.effectiveSteers.add(s);
            }
         }
      }
   }

   private void ensureStatesUpTo(int targetMaxAge) {
      int maxAge = Math.clamp((long)targetMaxAge, 0, this.duration);
      MimosaFlowerfieldMotion.advanceStates(this.states, this.origin, this.heading, this.effectiveSteers, maxAge, this::stepGroundHeight);
   }

   private Vec3 sampleRawWorld(double age) {
      if (this.states.isEmpty()) {
         return this.origin;
      } else {
         double clamped = Math.clamp(age, 0.0, (double)(this.states.size() - 1));
         int n = (int)Math.floor(clamped);
         double part = clamped - n;
         Vec3 a = this.states.get(n).point();
         if (!(part <= 1.0E-9) && n + 1 < this.states.size()) {
            Vec3 b = this.states.get(n + 1).point();
            return new Vec3(a.x + (b.x - a.x) * part, a.y + (b.y - a.y) * part, a.z + (b.z - a.z) * part);
         } else {
            return a;
         }
      }
   }

   private void sampleBlendedInto(double age) {
      if (this.states.isEmpty()) {
         this.sx = this.origin.x;
         this.sy = this.origin.y;
         this.sz = this.origin.z;
      } else {
         double clamped = Math.clamp(age, 0.0, (double)(this.states.size() - 1));
         int n = (int)Math.floor(clamped);
         double part = clamped - n;
         Vec3 a = this.states.get(n).point();
         this.sx = a.x;
         this.sy = a.y;
         this.sz = a.z;
         if (part > 1.0E-9 && n + 1 < this.states.size()) {
            Vec3 b = this.states.get(n + 1).point();
            this.sx = this.sx + (b.x - a.x) * part;
            this.sy = this.sy + (b.y - a.y) * part;
            this.sz = this.sz + (b.z - a.z) * part;
         }
      }

      double w = this.blend.weight(age, this.frameAge);
      if (w > 0.0) {
         Vec3 o = this.blend.offset();
         this.sx = this.sx + o.x * w;
         this.sy = this.sy + o.y * w;
         this.sz = this.sz + o.z * w;
      }
   }

   boolean centerLabInto(double age, double[] out, int at) {
      if (!(age < 0.0) && !(age > this.duration)) {
         double drawn = Math.clamp(age - this.lag, 0.0, (double)this.duration);
         int need = Math.min(this.duration, (int)Math.ceil(drawn));
         if (this.states.size() <= need) {
            this.ensureStatesUpTo(need);
         }

         this.sampleBlendedInto(drawn);
         double dx = this.sx - this.space.originX();
         double dz = this.sz - this.space.originZ();
         out[at] = -this.cosYaw * dx - this.sinYaw * dz;
         out[at + 1] = this.sy - this.space.groundY();
         out[at + 2] = this.sinYaw * dx - this.cosYaw * dz;
         return true;
      } else {
         return false;
      }
   }

   double drawnAge() {
      return this.frameAge;
   }

   Vec3 drawnWorld() {
      this.sampleBlendedInto(this.frameAge);
      return new Vec3(this.sx, this.sy, this.sz);
   }

   @Nullable
   double[] centerLab(double age) {
      double[] out = new double[3];
      return this.centerLabInto(age, out, 0) ? out : null;
   }

   @Nullable
   private Double stepGroundHeight(double x, double z, double fromY) {
      return MimosaFlowerfieldMotion.groundHeight(this.level, x, z, fromY);
   }

   static long soilKey(double x, double z, double hintY) {
      long sx = (long)Math.floor(x * 16.0) & 67108863L;
      long sz = (long)Math.floor(z * 16.0) & 67108863L;
      long sy = (long)Math.floor(hintY * 4.0) & 4095L;
      return sx << 38 | sz << 12 | sy;
   }

   private double cachedFloorRaw(double x, double z, double hintY) {
      long tick = this.level.getGameTime();
      if (this.sampledTick != tick) {
         this.soil.clear();
         this.sampledTick = tick;
      }

      long key = soilKey(x, z, hintY);
      if (this.soil.containsKey(key)) {
         return this.soil.get(key);
      } else {
         Double h = MimosaFlowerfieldMotion.groundHeight(this.level, x, z, hintY);
         double stored = h == null ? Double.POSITIVE_INFINITY : h;
         this.soil.put(key, stored);
         return stored;
      }
   }

   private double worldFloor(double x, double z, double hintY) {
      double raw = this.cachedFloorRaw(x, z, hintY);
      return Double.isFinite(raw) ? raw : Double.NaN;
   }

   double floor(double x, double z, double hintY) {
      double wx = this.space.originX() - this.cosYaw * x + this.sinYaw * z;
      double wy = this.space.groundY() + hintY;
      double wz = this.space.originZ() - this.sinYaw * x - this.cosYaw * z;
      double y = this.worldFloor(wx, wz, wy);
      return Double.isFinite(y) ? y - this.space.groundY() : Double.NaN;
   }
}
