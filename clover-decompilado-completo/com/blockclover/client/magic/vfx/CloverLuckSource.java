package com.blockclover.client.magic.vfx;

import com.blockclover.client.combat.ClientDodgePose;
import com.blockclover.client.combat.ClientMeleeCombo;
import com.blockclover.client.combat.ClientMeleeLocomotion;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.blockclover.client.magic.ClientLuckEffects;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.magic.anim.CloverModeBones;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverMarsGeometry;
import com.blockclover.magic.CloverModeClock;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.CloverUnrealMove;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverLuckEventPayload;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3d;

final class CloverLuckSource implements CloverVfxSource, CloverMoveCore.Env, CloverMoveMotion {
   private final ClientLuckEffects.Run run;
   private final CloverMoveDef def;
   private final CloverCastRig rig;
   private final CloverMoveMotion motion;
   private final String id;
   private final Map<String, CloverMoveCore.Frame> frames = new HashMap<>();
   private Vec3 pivot = Vec3.ZERO;
   private Vec3 aim = Vec3.ZERO;
   private CastStartPayload placement;
   private CloverMoveSpace space;
   private double now;
   private double entitySpeed;
   private boolean local;
   private boolean first;
   private int room;
   private int count;
   private static final double PLAYER_SCALE = 0.9375;
   private ComboOneMotion.Pose wornPose;
   private Matrix4d body;

   CloverLuckSource(ClientLuckEffects.Run run, CloverMoveDef def, CloverCastRig rig) {
      this.run = run;
      this.def = def;
      this.rig = rig;
      this.motion = CloverMoveMotion.forMove(def);
      this.id = def.id();
   }

   void prepare(CastStartPayload p, Vec3 pivot, double now) {
      this.now = now;
      this.pivot = pivot;
      this.placement = p;
      this.space = new CloverMoveSpace(pivot.x, pivot.y, pivot.z, p.yaw());
      this.aim = CloverMarsGeometry.local(pivot, p.yaw(), p.aim());
      Minecraft mc = Minecraft.getInstance();
      Entity viewer = (Entity)(mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player);
      this.local = CloverMoveVfxRenderer.safeEntityId(viewer) == p.entityId();
      this.rig.beginFrame();
      this.first = this.local && this.rig.firstPerson();
      this.frames.clear();
      this.wornPose = null;
      this.body = null;
      this.entitySpeed = 0.0;
      ClientLevel level = mc.level;
      if (level != null && level.getEntity(p.entityId()) instanceof AbstractClientPlayer player) {
         this.entitySpeed = Math.hypot(player.getX() - player.xo, player.getZ() - player.zo);
         if (this.id.equals("luck_thunder_god_boots") || this.id.equals("luck_thunder_god_gloves")) {
            CloverModeBones.Bones drawn = CloverModeBones.submitted(p.entityId());
            if (drawn != null && drawn.pose() != null) {
               this.wornPose = drawn.pose();
               this.body = new Matrix4d().translation(drawn.x(), drawn.y(), drawn.z()).mul(new Matrix4d(drawn.skin()));
            } else {
               float part = (float)(now - Math.floor(now));
               ClientSwordLocomotion.Frame frame = ClientSwordLocomotion.sampleForRender(player, part);
               if (frame == null) {
                  frame = ClientMeleeCombo.frame(player, part);
               }

               if (frame == null) {
                  frame = ClientMeleeLocomotion.sampleForRender(player, part);
               }

               if (frame == null) {
                  frame = ClientMeleeLocomotion.ordinaryFrame(player, part);
               }

               if (frame != null) {
                  this.wornPose = frame.pose();
                  Vec3 v = ClientDodgePose.renderFeet(player, part, player.getPosition(part));
                  this.body = new Matrix4d()
                     .translation(v.x, v.y, v.z)
                     .rotateY(Math.toRadians(180.0F - frame.bodyYaw()))
                     .scale(player.getScale() * 0.9375 / 16.0);
               }
            }
         }
      }
   }

   private Vec3 localPos(Vec3 world) {
      return CloverMarsGeometry.local(this.pivot, this.placement.yaw(), world);
   }

   private static double[] array(Vec3 p) {
      return new double[]{p.x, p.y, p.z};
   }

   @Override
   public void evaluate(double clock, CloverVfxSource.Sink sink) {
      this.room = 2048;
      this.count = 0;
      boolean bootsMoving = this.entitySpeed > 0.04;
      boolean equipment = this.id.equals("luck_thunder_god_boots") || this.id.equals("luck_thunder_god_gloves");
      CloverMoveDef.Mode mode = this.def.mode();
      double age = Math.max(0.0, this.now - this.run.cast.start());
      double endAge = this.run.off == null ? Double.NaN : Math.max(0.0, this.now - this.run.off.tick());

      for (CloverMoveDef.Layer l : this.def.layers()) {
         if (!l.isSkillCueLayer()
            && l.activeFor(this.skills())
            && (this.first ? l.firstPerson() : l.thirdPerson())
            && (!equipment || !"screen".equals(l.kind()))
            && (!this.local || !this.id.equals("luck_lightning_blitz") || !l.id().equals("tell_ring"))) {
            if (this.id.equals("luck_thunder_god_boots") && this.run.formed != null && this.run.off == null && !bootsMoving) {
               String lid = l.id();
               if (lid.startsWith("print_") || lid.startsWith("trail") || lid.startsWith("wake") || lid.equals("launch_scorch") || lid.equals("land_scorch")) {
                  continue;
               }
            }

            if (this.id.equals("luck_mana_sense_flicker") && this.run.counter == null) {
               String lid = l.id();
               if (!lid.equals("book_aura") && !lid.equals("sense_ring") && !lid.equals("sense_halo")) {
                  continue;
               }
            }

            double layerClock = mode != null ? CloverModeClock.tick(CloverModeClock.kindOf(l, mode), mode, age, endAge) : clock;
            if (!Double.isNaN(layerClock)) {
               if (this.id.equals("luck_thunderclap_crumbling_orb") && isOrbImpactLayer(l.id())) {
                  int shot = trailingDigit(l.id()) - 1;
                  if (shot >= 0 && this.run.event("hit", shot) == null) {
                     continue;
                  }
               } else if (this.id.equals("luck_thunderclap_crumbling_orb")
                  && this.placement != null
                  && trailingDigit(l.id()) > 0
                  && layerClock
                     >= CloverClashEffects.stoppedAt(
                           this.placement.entityId(), "luck_thunderclap_crumbling_orb", this.placement.startTick(), trailingDigit(l.id()) - 1
                        )
                        - this.placement.startTick()) {
                  continue;
               }

               this.draw(l, layerClock, sink);
            }
         }
      }

      if (this.count > 0) {
         CloverLuckWorldVisuals.submitted(this.id, this.count);
      }
   }

   private static boolean isOrbImpactLayer(String lid) {
      return lid.startsWith("flash_")
         || lid.startsWith("burst_")
         || lid.startsWith("tendrils_")
         || lid.startsWith("cling_")
         || lid.startsWith("scorch_")
         || lid.startsWith("hit_zaps_")
         || lid.startsWith("hit_flecks_")
         || lid.equals("cling_sparks")
         || lid.equals("cinders");
   }

   private static int trailingDigit(String s) {
      char c = s.charAt(s.length() - 1);
      return Character.isDigit(c) ? c - 48 : -1;
   }

   private void draw(CloverMoveDef.Layer l, double clock, CloverVfxSource.Sink sink) {
      if (!(clock < l.start()) && !(clock >= l.end() + (l.isEmitter() ? l.lifetime() + l.lifetimeJitter() + 1.0 : 0.0))) {
         CloverMoveCore.LayerState s = CloverMoveCore.evaluateLayer(this.def, l, clock, this, this, this.room);
         if (s.visible()) {
            this.room = this.room - s.count();
            this.count = this.count + (l.isEmitter() ? s.count() : 1);
            CloverMoveCoreVfxSource.walkOne(s, l.index(), sink);
         }
      }
   }

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      if (this.id.equals("luck_thunderclap_crumbling_orb") && fn.equals("struck")) {
         int shot = (int)Math.round(ctx.params().num("shot", 0.0) / 3.0);
         CloverLuckEventPayload hit = this.run.event("hit", shot);
         if (hit != null) {
            return array(this.localPos(hit.pos()));
         }
      }

      if (this.id.equals("luck_lightning_blitz") && fn.equals("hitPoint")) {
         CloverLuckEventPayload hit = this.run.event("hit", -1);
         if (hit != null) {
            return array(this.localPos(hit.pos()));
         }
      }

      return this.id.equals("luck_mana_sense_flicker") && fn.equals("hitPoint") && this.run.counter != null
         ? array(this.localPos(this.run.counter.pos()))
         : this.motion.path(fn, t, ctx);
   }

   @Override
   public double scale(String fn, double t, CloverMoveMotion.Context ctx) {
      return this.motion.scale(fn, t, ctx);
   }

   @Override
   public CloverMoveMotion.Look look(String fn, double t, CloverMoveMotion.Context ctx) {
      return this.motion.look(fn, t, ctx);
   }

   @Override
   public SkillBuild skills() {
      if (this.placement == null) {
         return SkillBuild.EMPTY;
      } else {
         SkillBuild cast = ClientSkills.ofCast(this.placement.entityId(), CloverSkills.castId(this.placement.startTick()));
         return cast.isEmpty() ? ClientSkills.ofPlayer(this.placement.entityId()) : cast;
      }
   }

   @Override
   public CloverMoveCore.Frame frame(String name, double k) {
      if (name.startsWith("target")) {
         Vec3 p = this.aim;
         if (this.id.equals("luck_lightning_blitz")) {
            CloverLuckEventPayload hit = this.run.event("hit", -1);
            if (hit != null) {
               p = this.localPos(hit.pos());
            }
         } else if (this.id.equals("luck_mana_sense_flicker") && this.run.counter != null) {
            p = this.localPos(this.run.counter.pos());
         } else if (this.id.equals("luck_thunderclap_crumbling_orb")) {
            for (int i = 2; i >= 0; i--) {
               CloverLuckEventPayload hit = this.run.event("hit", i);
               if (hit != null) {
                  p = this.localPos(hit.pos());
                  break;
               }
            }
         }

         if (name.equals("target_chest")) {
            p = p.add(0.0, 1.0, 0.0);
         }

         if (name.equals("target_head")) {
            p = p.add(0.0, 1.62, 0.0);
         }

         return new CloverMoveCore.Frame(array(p), new double[]{1.0, 0.0, 0.0}, new double[]{0.0, 1.0, 0.0}, new double[]{0.0, 0.0, -1.0});
      } else {
         boolean worn = !this.first
            && (this.id.equals("luck_thunder_god_boots") || this.id.equals("luck_thunder_god_gloves"))
            && this.body != null
            && CloverUnrealMove.socket(name) != null;
         return worn ? this.frames.computeIfAbsent(name, this::bone) : this.rig.frame(name, k);
      }
   }

   private CloverMoveCore.Frame bone(String name) {
      CloverUnrealMove.Point s = CloverUnrealMove.socket(name);
      String boneName = CloverUnrealMove.BONES.get(s.bone());
      boolean upper = boneName.endsWith("Arm");
      Matrix4f b = this.wornPose.boneMatrix(boneName, (float)s.y() + (upper ? 2.0F : 0.0F), new Matrix4f());
      Matrix4d m = new Matrix4d(this.body).mul(new Matrix4d(b)).translate(s.x(), s.y(), s.z());
      Vec3 pos = new Vec3(m.m30(), m.m31(), m.m32());
      double[] center = array(this.localPos(pos));
      double[][] axes = new double[][]{{1.0, 0.0, 0.0}, {0.0, 1.0, 0.0}, {0.0, 0.0, -1.0}};

      for (int j = 0; j < 3; j++) {
         Vector3d v = m.transformDirection(new Vector3d(axes[j])).normalize();
         axes[j] = this.space.dirToLab(new double[]{v.x, v.y, v.z});
      }

      return new CloverMoveCore.Frame(center, axes[0], axes[1], axes[2]);
   }

   @Override
   public long castSeed() {
      return 0L;
   }

   @Override
   public boolean firstPerson() {
      return this.first;
   }

   @Override
   public double[][] bookRim(double k) {
      return this.rig.bookRim(k);
   }

   @Override
   public boolean settleOnTerrain() {
      return true;
   }

   @Override
   public double groundY(double x, double z, double y) {
      double[] p = this.space.toWorld(new double[]{x, y, z});
      return CloverMoveVfxRenderer.solidGroundAt(p[0], p[2], p[1]) - this.pivot.y;
   }
}
