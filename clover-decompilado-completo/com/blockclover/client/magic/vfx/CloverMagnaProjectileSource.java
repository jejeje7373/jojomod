package com.blockclover.client.magic.vfx;

import com.blockclover.aim.SpellClip;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CloverMagnaScorchPayload;
import com.blockclover.network.CloverNoelleEventPayload;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCueState;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import org.jspecify.annotations.Nullable;

final class CloverMagnaProjectileSource implements CloverVfxSource, CloverVfxLook, CloverMoveCore.Env {
   private static final double[] WARN_RIGHT = new double[]{-1.0, 0.0, 0.0};
   private static final double[] WARN_UP = new double[]{0.0, 1.0, 0.0};
   private static final double[] WARN_FWD = new double[]{0.0, 0.0, 1.0};
   private static final double FACE_MARGIN = 0.015625;
   private CloverMoveDef move;
   private final CloverCastRig caster;
   private final CloverMoveMotion motion;
   private final double impact;
   private final double release;
   private final double travel;
   private final boolean fireball;
   private int burst = Integer.MAX_VALUE;
   @Nullable
   private Vec3 hit;
   private double[] feet;
   private boolean flown;
   private final int entity;
   private final int ballLayer;
   private final long start;
   private final CastStartPayload initialCast;
   private double united = Double.NaN;
   private double age;
   @Nullable
   private double[] ball;
   private boolean stokedCast;
   @Nullable
   private Vec3 warningWorld;
   @Nullable
   private double[] warningFeet;
   @Nullable
   private float[] warningWallCut;
   private boolean wallCutChecked;
   @Nullable
   private float[] wallCut;
   @Nullable
   private Vec3 wallGroundAnchor;
   static CloverMagnaScorchPayload lastAuditImpact;
   private static final boolean AUDIT_IMPACT = "skill_two_player".equals(System.getProperty("blockclover.clientAuditScenario"));

   CloverMagnaProjectileSource(CloverMoveDef move, CloverCastRig caster, CastStartPayload cast) {
      this.move = move;
      this.caster = caster;
      this.initialCast = cast;
      this.entity = cast.entityId();
      this.start = cast.startTick();
      this.fireball = "magna_exploding_fireball".equals(move.id());
      int comet = -1;

      for (CloverMoveDef.Layer l : move.layers()) {
         if (l.id().equals("comet")) {
            comet = l.index();
         }
      }

      this.ballLayer = comet;
      this.motion = CloverMoveMotion.forMove(move);
      this.impact = move.beat("impact");
      this.release = move.beat("release");
      this.travel = move.beat("travel");
   }

   static boolean uses(String moveId) {
      return "magna_exploding_fireball".equals(moveId) || "magna_grand_slam".equals(moveId) || "noelle_sea_dragons_waterball".equals(moveId);
   }

   static void waterImpact(CloverNoelleEventPayload event) {
      CloverActiveCasts.Cast cast = CloverActiveCasts.get(event.ownerId(), event.startTick(), "noelle_sea_dragons_waterball");
      if (cast != null && cast.source() instanceof CloverMagnaProjectileSource source) {
         source.burst = (int)Math.clamp(event.tick() - event.startTick(), (long)source.move.beat("travel"), (long)source.impact);
         source.hit = event.at();
      }
   }

   static void accept(CloverMagnaScorchPayload event) {
      for (String id : new String[]{"magna_exploding_fireball", "magna_grand_slam"}) {
         CloverActiveCasts.Cast cast = CloverActiveCasts.get(event.entityId(), event.start(), id);
         if (cast != null
            && cast.source() instanceof CloverMagnaProjectileSource source
            && event.ticks() >= source.move.beat("travel")
            && event.ticks() <= source.impact) {
            source.burst = event.ticks();
            source.hit = event.position();
            if (AUDIT_IMPACT) {
               lastAuditImpact = event;
            }

            source.wallCutChecked = false;
            return;
         }
      }
   }

   @Override
   public SkillBuild skills() {
      if (!ClientSkills.enabled()) {
         return SkillBuild.EMPTY;
      } else {
         SkillBuild raw = ClientSkills.ofCast(this.entity, CloverSkills.castId(this.start));
         if (raw.book().isEmpty()) {
            raw = ClientSkills.ofPlayer(this.entity);
         }

         if (this.fireball && !raw.isEmpty() && raw.active("stoked_embers")) {
            if (!this.stokedCast) {
               String startKey = String.valueOf(this.start);

               for (SkillCueState cue : ClientSkills.cues(this.entity)) {
                  if ("magna_stoked_cast".equals(cue.kind()) && startKey.equals(cue.text("cast", ""))) {
                     this.stokedCast = true;
                     break;
                  }
               }
            }

            if (this.stokedCast) {
               return raw;
            } else {
               Set<String> filtered = new LinkedHashSet<>(raw.nodes());
               filtered.remove("stoked_embers");
               return filtered.isEmpty() ? SkillBuild.EMPTY : new SkillBuild(raw.book(), filtered);
            }
         } else {
            return raw;
         }
      }
   }

   private void updateWarningPoint() {
      this.warningWorld = null;
      this.warningFeet = null;
      this.warningWallCut = null;
      if (this.fireball && !this.flown && !(this.age < this.release)) {
         ClientLevel level = Minecraft.getInstance().level;
         if (level != null) {
            CastStartPayload cur = ClientCasts.current(this.entity, this.start, this.move.id());
            if (cur == null) {
               cur = this.initialCast;
            }

            Entity casterEntity = level.getEntity(this.entity);
            Vec3 from = cur.origin();
            Vec3 target = cur.aim();
            Vec3 eyeFrom = from.add(0.0, 1.0, 0.0);
            Vec3 eyeTo = new Vec3(target.x, cur.groundY() + 1.0, target.z);
            BlockHitResult wall = casterEntity != null ? SpellClip.clip(level, eyeFrom, eyeTo, casterEntity) : null;
            boolean hitWall = wall != null && wall.getType() == Type.BLOCK;
            Vec3 end = hitWall ? wall.getLocation().subtract(0.0, 1.0, 0.0) : new Vec3(target.x, cur.groundY(), target.z);
            CloverMagnaKit.Page page = CloverMagnaKit.page("magna_exploding_fireball");
            double pathRadius = page != null ? page.hit().pathRadius() : 0.45;
            double height = page != null ? page.hit().height() : 2.0;
            double bestSq = from.distanceToSqr(end);
            Vec3 best = end;
            boolean hitBody = false;

            for (LivingEntity other : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(pathRadius + 1.0, height, pathRadius + 1.0))) {
               if (other.getId() != this.entity
                  && other.isAlive()
                  && !other.isSpectator()
                  && (casterEntity == null || !other.isAlliedTo(casterEntity))
                  && !(Math.abs(other.getY() - end.y) > height)) {
                  double dx = end.x - from.x;
                  double dz = end.z - from.z;
                  double len2 = dx * dx + dz * dz;
                  double u = len2 < 1.0E-8 ? 0.0 : Math.clamp(((other.getX() - from.x) * dx + (other.getZ() - from.z) * dz) / len2, 0.0, 1.0);
                  double sep = Math.hypot(other.getX() - (from.x + dx * u), other.getZ() - (from.z + dz * u));
                  if (sep <= pathRadius + other.getBbWidth() * 0.5) {
                     double d2 = from.distanceToSqr(other.position());
                     if (d2 < bestSq) {
                        bestSq = d2;
                        best = other.position();
                        hitBody = true;
                     }
                  }
               }
            }

            this.warningWorld = best;
            this.warningFeet = this.caster.toLab(best);
            if (hitWall && !hitBody) {
               Vec3 normal = wall.getDirection().getUnitVec3();
               if (Math.abs(normal.y) < 0.5) {
                  double nx = normal.x;
                  double nz = normal.z;
                  Vec3 face = wall.getLocation();
                  this.warningFeet = this.caster.toLab(groundAnchorAtFace(best, face, wall.getDirection()));
                  float d = (float)(-(nx * face.x + nz * face.z) + 0.06);
                  this.warningWallCut = new float[]{(float)nx, 0.0F, (float)nz, d, 0.0F, 0.0F, 0.0F, -1.0F};
               }
            }
         }
      }
   }

   private void updateWallCut() {
      if (this.fireball && this.flown && this.hit != null && !this.wallCutChecked) {
         this.wallCutChecked = true;
         this.wallCut = null;
         this.wallGroundAnchor = null;
         ClientLevel level = Minecraft.getInstance().level;
         if (level != null) {
            CastStartPayload cur = ClientCasts.current(this.entity, this.start, this.move.id());
            if (cur == null) {
               cur = this.initialCast;
            }

            Entity casterEntity = level.getEntity(this.entity);
            if (casterEntity != null) {
               Vec3 from = cur.origin().add(0.0, 1.0, 0.0);
               Vec3 dir = this.hit.add(0.0, 1.0, 0.0).subtract(from);
               double len = dir.length();
               if (!(len < 0.2)) {
                  Vec3 unit = dir.scale(1.0 / len);
                  BlockHitResult probe = SpellClip.clip(
                     level, this.hit.add(0.0, 1.0, 0.0).subtract(unit.scale(0.8)), this.hit.add(0.0, 1.0, 0.0).add(unit.scale(0.6)), casterEntity
                  );
                  if (probe.getType() == Type.BLOCK) {
                     Vec3 normal = probe.getDirection().getUnitVec3();
                     if (!(Math.abs(normal.y) >= 0.5)) {
                        double nx = normal.x;
                        double nz = normal.z;
                        Vec3 face = probe.getLocation();
                        this.wallGroundAnchor = groundAnchorAtFace(this.hit, face, probe.getDirection());
                        float d = (float)(-(nx * face.x + nz * face.z) + 0.06);
                        this.wallCut = new float[]{(float)nx, 0.0F, (float)nz, d, 0.0F, 0.0F, 0.0F, -1.0F};
                     }
                  }
               }
            }
         }
      }
   }

   static Vec3 groundAnchorAtFace(Vec3 hit, Vec3 face, Direction side) {
      int nx = side.getStepX();
      int nz = side.getStepZ();
      double separation = (hit.x - face.x) * nx + (hit.z - face.z) * nz;
      return side.getStepY() == 0 && !(Math.abs(separation) >= 0.015625) ? hit.add(nx * (0.015625 - separation), 0.0, nz * (0.015625 - separation)) : hit;
   }

   @Override
   public void evaluate(double age, CloverVfxSource.Sink sink) {
      this.caster.beginFrame();
      this.flown = age >= this.burst && this.hit != null;
      double time = this.flown ? age - this.burst + this.impact : age;
      this.age = age;
      this.updateWarningPoint();
      this.updateWallCut();
      if (this.flown) {
         this.feet = this.caster.toLab(this.wallGroundAnchor != null ? this.wallGroundAnchor : this.hit);
      }

      this.united = this.ballLayer < 0 ? Double.NaN : CloverClashEffects.unitedAt(this.entity, this.start) - this.start;
      List<CloverMoveCore.LayerState> layers = CloverMoveCore.evaluate(this.move, time, this, this.motion, l -> !l.isSkillCueLayer()).layers();
      CloverMoveCore.LayerState comet = this.ballLayer >= 0 && !this.flown ? layers.get(this.ballLayer) : null;
      this.ball = comet != null && comet.visible() ? comet.pos() : null;
      CloverMoveCoreVfxSource.walk(layers, sink);
   }

   void putOut(CloverMagnaScorchPayload patch, double at) {
      if (this.hit != null) {
         this.flown = true;
         this.feet = this.caster.toLab(this.wallGroundAnchor != null ? this.wallGroundAnchor : this.hit);
         this.move = CloverMagnaEffectLayers.out(
            this.move, at - this.burst + this.impact, this.caster.toLab(patch.position()), patch.radius(), this, this.motion
         );
      }
   }

   @Nullable
   double[] ball() {
      return this.ball;
   }

   @Nullable
   Vec3 landing() {
      return this.burst == Integer.MAX_VALUE ? null : this.hit;
   }

   double landedAt() {
      return this.burst;
   }

   private boolean cannon() {
      return this.age >= this.united;
   }

   @Override
   public int tint() {
      return this.cannon() ? 1 : 0;
   }

   @Override
   public double scale() {
      return this.cannon() && this.flown ? CloverClashEffects.cannonScale() : 1.0;
   }

   @Nullable
   @Override
   public double[] pivot() {
      return this.flown ? this.feet : null;
   }

   @Nullable
   @Override
   public float[] cut() {
      return this.cannon() ? null : (this.flown ? this.wallCut : this.warningWallCut);
   }

   @Override
   public double modelScale(CloverMoveDef.Layer layer, double tick) {
      return this.cannon() && !this.flown ? 1.0 + (CloverClashEffects.cannonScale() - 1.0) * Math.min(1.0, (this.age - this.united) / 3.0) : 1.0;
   }

   private double realTick(double tick) {
      return !this.flown ? tick : (tick >= this.impact ? tick - this.impact + this.burst : Math.min(tick, (double)this.burst));
   }

   double groundBase(double lockedGround) {
      if (this.flown && this.hit != null) {
         return this.hit.y;
      } else {
         return !this.flown && this.warningWorld != null ? this.warningWorld.y : lockedGround;
      }
   }

   @Override
   public CloverMoveCore.Frame frame(String name, double tick) {
      if (!this.flown && this.fireball && "target_feet".equals(name) && this.warningFeet != null) {
         return new CloverMoveCore.Frame((double[])this.warningFeet.clone(), WARN_RIGHT, WARN_UP, WARN_FWD);
      } else {
         double real = this.realTick(tick);
         CloverMoveCore.Frame original = this.caster.frame(name, real);
         if (this.flown && name.startsWith("target")) {
            double[] oldFeet = this.caster.frame("target_feet", real).at();
            double[] at = original.at();
            return new CloverMoveCore.Frame(
               new double[]{this.feet[0] + at[0] - oldFeet[0], this.feet[1] + at[1] - oldFeet[1], this.feet[2] + at[2] - oldFeet[2]},
               original.right(),
               original.up(),
               original.forward()
            );
         } else {
            return original;
         }
      }
   }

   @Override
   public double[][] bookRim(double tick) {
      return this.caster.bookRim(this.realTick(tick));
   }

   @Override
   public long castSeed() {
      return this.caster.castSeed();
   }

   @Override
   public double targetDistance(double authored) {
      return this.flown ? Math.hypot(this.feet[0], this.feet[2]) : this.caster.targetDistance(authored);
   }

   @Override
   public double feetY() {
      return this.caster.feetY();
   }

   @Override
   public double standY(double y) {
      return this.caster.standY(y);
   }

   @Override
   public boolean firstPerson() {
      return this.caster.firstPerson();
   }

   @Override
   public double groundY(double x, double z, double y) {
      return this.caster.groundY(x, z, y);
   }
}
