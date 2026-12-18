package com.blockclover.client.magic;

import com.blockclover.aim.SpellClip;
import com.blockclover.client.combat.ClientTakes;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.book.NpcBooks;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.combat.FighterBindView;
import com.blockclover.combat.FighterWardView;
import com.blockclover.combat.PhaseArenaRules;
import com.blockclover.magic.CloverBookSpring;
import com.blockclover.magic.CloverCastRigCore;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.magic.CloverSwordAbility;
import com.blockclover.magic.CloverUnrealMove;
import com.blockclover.magic.CloverYunoKit;
import com.blockclover.magic.CloverYunoPose;
import com.blockclover.magic.motion.GreatTreeEnv;
import com.blockclover.network.CastStartPayload;
import com.blockclover.relic.spell.EarthshakerSpiresRules;
import com.blockclover.relic.spell.GreatTreeEntity;
import com.blockclover.relic.spell.JudgmentPillarsRules;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.Map.Entry;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public final class CloverCastRig implements CloverMoveCore.Env, GreatTreeEnv {
   private static final int CACHE_TICKS = 1024;
   private final CastStartPayload cast;
   private final CloverCastRigCore core;
   @Nullable
   private final CloverMagnaHands hands;
   private final boolean wind;
   @Nullable
   private CloverMoveCore.Frame knightBook;
   @Nullable
   private ClientModes.Mode windMode;
   private double windNow;
   private double windScale = 1.0;
   @Nullable
   private final NavigableMap<Long, CloverCastRig.Footstep> spiritSteps;
   private CastStartPayload aimed;
   private Vec3 wardFeet;
   @Nullable
   private Map<Integer, Vec3> waveCenters;
   private static final int ROPE_HIT = 26;
   private Boolean ropeBound;
   private Vec3 ropeFeet;
   private CloverMoveSpace space;
   private CloverCastRigCore.Target target;
   private double feetY;
   private double hawkHeadroom = 2.5;
   private long hawkTerrainTick = Long.MIN_VALUE;
   private long terrainKey = Long.MIN_VALUE;
   @Nullable
   private double[][] terrainSteps;
   @Nullable
   private CloverCastRigCore.Layer layer;
   private final Map<String, CloverMoveCore.Frame[]> frames = new HashMap<>();
   private final Map<String, CloverMoveCore.Frame> liveFrames = new HashMap<>();
   private double liveTick = Double.NaN;
   private double[][][] rims = new double[0][][];
   private double liveRimTick = Double.NaN;
   @Nullable
   private double[][] liveRim;
   @Nullable
   private CloverCastRigCore.Situation situation;
   private boolean authoredEnds;

   public CloverCastRigCore core() {
      return this.core;
   }

   private CloverCastRig(CastStartPayload cast, CloverCastRigCore core) {
      this.cast = cast;
      this.core = core;
      this.wind = CloverYunoPose.articulated(cast.moveId());
      this.spiritSteps = "yuno_spirit_dive".equals(cast.moveId()) ? new TreeMap<>() : null;
      this.hands = !CloverMagnaKit.PAGES.contains(cast.moveId())
            && !"noelle_sea_dragons_waterball".equals(cast.moveId())
            && !"lotus_smoke_garden".equals(cast.moveId())
            && !cast.moveId().equals("sekke_mana_blast")
            && !cast.moveId().equals("sekke_mana_whip")
         ? null
         : new CloverMagnaHands();
      this.aim(cast);
   }

   private void aim(CastStartPayload aimed) {
      this.aimed = aimed;
      this.space = space(aimed);
      double[] aim = this.space.toLab(new double[]{aimed.aim().x, aimed.aim().y, aimed.aim().z});
      this.target = target(this.core, aimed, aim);
      this.feetY = aimed.origin().y - aimed.groundY();
      this.terrainKey = Long.MIN_VALUE;
      this.terrainSteps = null;
   }

   private static CloverMoveSpace space(CastStartPayload aimed) {
      return new CloverMoveSpace(aimed.origin().x, aimed.groundY(), aimed.origin().z, aimed.yaw());
   }

   private static CloverCastRigCore.Target target(CloverCastRigCore core, CastStartPayload cast, double[] aim) {
      CloverSwordAbility ability = CloverSwordAbility.of(cast.moveId());
      return ability != null && ability.flank()
         ? new CloverCastRigCore.Target(0.0, Math.hypot(aim[0], aim[2]), aim[1])
         : CloverCastRigCore.target(core.aimPoint(), aim);
   }

   public static double aimPitch(CloverCastRigCore core, CastStartPayload aimed) {
      CloverCastRigCore.Target target = target(core, aimed, space(aimed).toLab(new double[]{aimed.aim().x, aimed.aim().y, aimed.aim().z}));
      return CloverCastRigCore.aimPitch(target.distance(), target.height(), aimed.origin().y - aimed.groundY());
   }

   @Nullable
   public static CloverUnrealMove.Pose takePose(CloverCastRigCore core, CastStartPayload aimed, double tick) {
      return takePose(core, aimed, tick, null);
   }

   @Nullable
   public static CloverUnrealMove.Pose takePose(CloverCastRigCore core, CastStartPayload aimed, double tick, @Nullable CloverUnrealMove.Sample sample) {
      CloverCastRigCore.Target target = target(core, aimed, space(aimed).toLab(new double[]{aimed.aim().x, aimed.aim().y, aimed.aim().z}));
      return core.takePose(
         tick,
         new CloverCastRigCore.Situation(
            target.distance(),
            target.height(),
            aimed.origin().y - aimed.groundY(),
            null,
            0.0,
            aimed.startTick(),
            CloverSwordAbility.side(aimed.seed()),
            target.x(),
            null
         ),
         sample
      );
   }

   @Nullable
   public static CloverCastRig of(CastStartPayload cast) {
      CloverCastRigCore core = CloverPlayerAnimations.rig(cast);
      return core == null ? null : new CloverCastRig(cast, core);
   }

   private static int slot(double tick) {
      return tick >= 0.0 && tick < 1024.0 && tick == Math.floor(tick) ? (int)tick : -1;
   }

   @Override
   public CloverMoveCore.Frame frame(String rigName, double tick) {
      if (this.knightBook != null && rigName.equals("book")) {
         return this.knightBook;
      } else if (rigName.equals("target_feet") && this.cast.moveId().startsWith("knight_")) {
         CloverMoveCore.Frame frame = this.rigFrame(rigName, tick).copy();
         double[] foot = this.toLab(new Vec3(this.aimed.aim().x, this.aimed.groundY(), this.aimed.aim().z));
         System.arraycopy(foot, 0, frame.at(), 0, 3);
         return frame;
      } else {
         if (this.hands != null
            && (!"noelle_sea_dragons_waterball".equals(this.cast.moveId()) && !this.cast.moveId().startsWith("sekke_") || !this.firstPerson())) {
            if (rigName.equals("sword") && this.cast.moveId().equals("magna_grand_slam")) {
               CloverMoveCore.Frame live = this.hands.at(false, tick, this.space);
               if (live != null) {
                  return CloverMagnaHands.carry(this.rigFrame("sword", tick), this.rigFrame("right_hand", tick), live);
               }
            } else if (rigName.equals("right_hand") || rigName.equals("left_hand")) {
               CloverMoveCore.Frame live = this.hands.at(rigName.equals("left_hand"), tick, this.space);
               if (live != null) {
                  return live;
               }
            }
         }

         CloverMoveCore.Frame f = this.rigFrame(rigName, tick);
         if (this.spiritSteps != null && this.windMode != null && CloverUnrealMove.Pose.hasAnchor(rigName)) {
            f = f.copy();
            this.placeSpiritSocket(f, tick);
         }

         CloverBookFloatRenderer.BookShift shift = rigName.equals("book") ? CloverBookFloatRenderer.shift(this.cast.entityId()) : null;
         if (shift == null) {
            return f;
         } else {
            double[] r = shift.pose().matrix();
            return new CloverMoveCore.Frame(this.moved(f.at(), shift, r), this.turned(f.right(), r), this.turned(f.up(), r), this.turned(f.forward(), r));
         }
      }
   }

   private double[] moved(double[] lab, CloverBookFloatRenderer.BookShift shift, double[] r) {
      double[] w = this.space.toWorld(lab);
      double[] c = shift.pivot();
      double[] o = shift.pose().offset();
      double[] d = CloverBookSpring.Pose.turn(r, new double[]{w[0] - c[0], w[1] - c[1], w[2] - c[2]});
      return this.space.toLab(new double[]{d[0] + c[0] + o[0], d[1] + c[1] + o[1], d[2] + c[2] + o[2]});
   }

   private double[] turned(double[] lab, double[] r) {
      double[] o = this.space.toWorld(new double[3]);
      double[] w = this.space.toWorld(lab);
      return this.space.dirToLab(CloverBookSpring.Pose.turn(r, new double[]{w[0] - o[0], w[1] - o[1], w[2] - o[2]}));
   }

   private CloverMoveCore.Frame rigFrame(String rigName, double tick) {
      CloverCastRigCore.Situation sit = this.situation();
      int slot = slot(tick);
      if (slot < 0) {
         if (tick != this.liveTick) {
            this.liveTick = tick;
            this.liveFrames.clear();
         }

         CloverMoveCore.Frame cached = this.liveFrames.get(rigName);
         if (cached == null) {
            cached = this.sampleFrame(rigName, tick, sit);
            this.liveFrames.put(rigName, cached);
         }

         return cached;
      } else {
         CloverMoveCore.Frame[] byTick = this.frames.get(rigName);
         if (byTick == null || byTick.length <= slot) {
            byTick = byTick == null ? new CloverMoveCore.Frame[slot + 16] : Arrays.copyOf(byTick, Math.min(1024, slot * 2 + 16));
            this.frames.put(rigName, byTick);
         }

         if (byTick[slot] == null) {
            byTick[slot] = this.sampleFrame(rigName, tick, sit);
         }

         return byTick[slot];
      }
   }

   private CloverMoveCore.Frame sampleFrame(String name, double tick, CloverCastRigCore.Situation sit) {
      if (this.wind && !name.equals("sword") && CloverUnrealMove.Pose.hasAnchor(name)) {
         CloverUnrealMove.Sample sample = this.windMode == null
            ? null
            : ClientTakes.windSample(this.core, this.cast.moveId(), tick, this.windMode, this.cast.startTick(), this.windNow);
         CloverMoveCore.Frame f = this.core.takePose(tick, sit, sample).anchor(name);
         double lift = "yuno_swift_white_hawk".equals(this.cast.moveId()) ? this.core.takes(1).lift(tick) : 0.0;
         f.at()[0] *= this.windScale;
         f.at()[1] = (f.at()[1] - lift) * this.windScale + lift + sit.feetY() + this.hawkLiftCorrection(tick);
         f.at()[2] *= this.windScale;
         return f;
      } else {
         return this.core.frame(name, tick, sit);
      }
   }

   private void placeSpiritSocket(CloverMoveCore.Frame frame, double tick) {
      double worldTick = tick >= this.windMode.def().mode().end() && !this.windMode.state().held()
         ? this.windMode.state().endTick() + tick - this.windMode.def().mode().end()
         : this.cast.startTick() + tick;
      long whole = (long)Math.floor(worldTick);
      Entry<Long, CloverCastRig.Footstep> lower = this.spiritSteps.floorEntry(whole);
      if (lower != null) {
         CloverCastRig.Footstep a = lower.getValue();
         CloverCastRig.Footstep next = this.spiritSteps.get(whole + 1L);
         double w = next == null ? 0.0 : worldTick - whole;
         Vec3 feet = next == null ? a.feet : a.feet.lerp(next.feet, w);
         float yaw = next == null ? a.yaw : Mth.rotLerp((float)w, a.yaw, next.yaw);
         double angle = Math.toRadians(this.space.yawDeg() - yaw);
         double c = Math.cos(angle);
         double s = Math.sin(angle);

         for (double[] v : new double[][]{frame.at(), frame.right(), frame.up(), frame.forward()}) {
            double x = v[0];
            double z = v[2];
            v[0] = c * x + s * z;
            v[2] = c * z - s * x;
         }

         double[] offset = this.toLab(feet);
         frame.at()[0] += offset[0];
         frame.at()[1] += offset[1] - this.feetY;
         frame.at()[2] += offset[2];
      }
   }

   @Override
   public double[][] bookRim(double tick) {
      double[][] rim = this.rigRim(tick);
      if (this.knightBook != null) {
         CloverMoveCore.Frame authored = this.rigFrame("book", tick);
         double[][] out = new double[rim.length][];

         for (int i = 0; i < rim.length; i++) {
            out[i] = CloverMagnaHands.carryPoint(rim[i], authored, this.knightBook);
         }

         return out;
      } else {
         CloverBookFloatRenderer.BookShift shift = CloverBookFloatRenderer.shift(this.cast.entityId());
         if (shift == null) {
            return rim;
         } else {
            double[] r = shift.pose().matrix();
            double[][] out = new double[rim.length][];

            for (int i = 0; i < rim.length; i++) {
               out[i] = this.moved(rim[i], shift, r);
            }

            return out;
         }
      }
   }

   private double[][] rigRim(double tick) {
      CloverCastRigCore.Situation sit = this.situation();
      int slot = slot(tick);
      if (slot >= 0) {
         if (this.rims.length <= slot) {
            this.rims = Arrays.copyOf(this.rims, Math.min(1024, slot * 2 + 16));
         }

         if (this.rims[slot] == null) {
            this.rims[slot] = this.core.bookRim(tick, sit);
         }

         return this.rims[slot];
      } else {
         if (tick != this.liveRimTick || this.liveRim == null) {
            this.liveRimTick = tick;
            this.liveRim = this.core.bookRim(tick, sit);
         }

         return this.liveRim;
      }
   }

   @Override
   public long castSeed() {
      return this.cast.seed() & 4294967295L;
   }

   public void authoredEnds(boolean on) {
      this.authoredEnds = on;
   }

   @Override
   public double closeEnd(CloverMoveDef.Layer layer, double extendedEnd) {
      return this.authoredEnds ? Math.min(extendedEnd, layer.end()) : extendedEnd;
   }

   @Override
   public SkillBuild skills() {
      if (!ClientSkills.enabled()) {
         return SkillBuild.EMPTY;
      } else {
         SkillBuild snap = ClientSkills.ofCast(this.cast.entityId(), CloverSkills.castId(this.cast.startTick()));
         return snap.book().isEmpty() ? ClientSkills.ofPlayer(this.cast.entityId()) : snap;
      }
   }

   @Override
   public double feetY() {
      this.situation();
      return this.feetY;
   }

   @Override
   public double targetDistance(double authored) {
      return this.hands == null ? authored : this.situation().targetDistance();
   }

   @Override
   public double[] worldAnchor(CloverMoveDef.Layer layer) {
      return !this.cast.moveId().equals("mage_tide_ward")
         ? CloverMoveCore.Env.super.worldAnchor(layer)
         : this.toLab(this.wardFeet != null ? this.wardFeet : this.aimed.aim().add(0.0, -1.0, 0.0));
   }

   public double[] toLab(Vec3 point) {
      return this.space.toLab(new double[]{point.x, point.y, point.z});
   }

   public double yaw() {
      return this.space.yawDeg();
   }

   public CloverMoveSpace space() {
      return this.space;
   }

   @Override
   public boolean firstPerson() {
      return this.situation().view() != null;
   }

   @Override
   public boolean settleOnTerrain() {
      String var1 = this.cast.moveId();

      return switch (var1) {
         case "yuno_towering_tornado", "yuno_swift_white_hawk", "yuno_spirit_dive", "mage_ember_bolt", "mage_flame_ring", "mage_gale_fan", "mage_gust_push", "mage_water_lash", "mage_tide_ward", "scroll_earthshaker_spires", "scroll_judgment_pillars" -> true;
         default -> CloverGrimoires.banditSpell(this.cast.moveId());
      };
   }

   @Nullable
   @Override
   public double[][] terrain(double dx, double dz) {
      String id = this.cast.moveId();
      boolean spires = "scroll_earthshaker_spires".equals(id);
      boolean pillars = "scroll_judgment_pillars".equals(id);
      if (!spires && !pillars) {
         return null;
      } else {
         ClientLevel level = Minecraft.getInstance().level;
         if (level != null && this.space != null) {
            long key = Math.round(Math.atan2(dx, dz) * 10000.0);
            if (key == this.terrainKey && this.terrainSteps != null) {
               return this.terrainSteps;
            } else {
               double[] worldEnd = this.space.toWorld(new double[]{dx, 0.0, dz});
               double wx = worldEnd[0] - this.space.originX();
               double wz = worldEnd[2] - this.space.originZ();
               double len = Math.hypot(wx, wz);
               if (len <= 1.0E-6) {
                  return null;
               } else {
                  wx /= len;
                  wz /= len;
                  double[][] out = spires ? this.spiresTerrain(level, wx, wz) : this.pillarsTerrain(level, wx, wz);
                  this.terrainKey = key;
                  this.terrainSteps = out;
                  return out;
               }
            }
         } else {
            return null;
         }
      }
   }

   private double[][] spiresTerrain(Level level, double wx, double wz) {
      MutableBlockPos pos = new MutableBlockPos();
      EarthshakerSpiresRules.Cells cells = (x, y, z) -> {
         pos.set(x, y, z);
         if (!level.hasChunkAt(pos)) {
            return EarthshakerSpiresRules.Fill.AIR;
         } else {
            BlockState state = level.getBlockState(pos);
            if (!state.getFluidState().isEmpty()) {
               return EarthshakerSpiresRules.Fill.WATER;
            } else {
               return state.getCollisionShape(level, pos).isEmpty() ? EarthshakerSpiresRules.Fill.AIR : EarthshakerSpiresRules.Fill.SOLID;
            }
         }
      };
      double ox = this.aimed.origin().x;
      double oy = this.aimed.origin().y;
      double oz = this.aimed.origin().z;
      EarthshakerSpiresRules.Line ln = new EarthshakerSpiresRules.Line(ox, oy, oz, wx, wz);
      List<EarthshakerSpiresRules.Section> plan = EarthshakerSpiresRules.plan(cells, ln, 0);
      if (plan.isEmpty()) {
         return new double[][]{{0.0, Double.NaN}};
      } else {
         int count = plan.size();
         boolean cutoff = count < 7;
         double[][] steps = new double[count + (cutoff ? 1 : 0)][2];
         double prevY = oy;

         for (int i = 0; i < count; i++) {
            EarthshakerSpiresRules.Section sec = plan.get(i);
            double worldY = sec.y();
            int bx = (int)Math.floor(sec.x());
            int by = (int)Math.floor(sec.y()) - 1;
            int bz = (int)Math.floor(sec.z());
            pos.set(bx, by, bz);
            if (level.hasChunkAt(pos)) {
               VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
               if (!shape.isEmpty()) {
                  double h = shape.max(Axis.Y, sec.z() - bz, sec.x() - bx);
                  if (Double.isFinite(h)) {
                     worldY = by + h;
                  }
               }
            }

            worldY = Math.max(prevY - 3.0, Math.min(prevY + 1.0, worldY));
            prevY = worldY;
            steps[i][0] = i == 0 ? 0.0 : EarthshakerSpiresRules.middle(sec.k()) - 0.5;
            steps[i][1] = worldY - this.space.groundY();
         }

         if (cutoff) {
            steps[count][0] = EarthshakerSpiresRules.middle(count) - 0.5;
            steps[count][1] = Double.NaN;
         }

         return steps;
      }
   }

   private double[][] pillarsTerrain(Level level, double wx, double wz) {
      double ox = this.aimed.origin().x;
      double oy = this.aimed.origin().y;
      double oz = this.aimed.origin().z;
      int n = 5;
      double[][] steps = new double[n][2];
      double reach = 3.0;
      double fromY = oy + reach + 0.5;
      double depth = 2.0 * reach + 0.5;

      for (int k = 0; k < n; k++) {
         double d = JudgmentPillarsRules.distance(k);
         Vec3 from = new Vec3(ox + wx * d, fromY, oz + wz * d);
         double wy = Double.NaN;
         if (level.hasChunkAt(BlockPos.containing(from))) {
            BlockHitResult hit = SpellClip.ground(level, from, from.subtract(0.0, depth, 0.0));
            if (hit.getType() == Type.BLOCK && !hit.isInside() && hit.getLocation().y < fromY - 1.0E-4) {
               wy = hit.getLocation().y;
            }
         }

         steps[k][0] = k == 0 ? 0.0 : d - 0.5;
         steps[k][1] = Double.isFinite(wy) ? wy - this.space.groundY() : Double.NaN;
      }

      return steps;
   }

   @Nullable
   @Override
   public double[] greatTreeRoot() {
      if (!"scroll_great_tree_sanctuary".equals(this.cast.moveId())) {
         return null;
      } else {
         ClientLevel level = Minecraft.getInstance().level;
         if (level != null) {
            Vec3 origin = this.cast.origin();
            AABB box = new AABB(origin.x - 18.0, origin.y - 26.0, origin.z - 18.0, origin.x + 18.0, origin.y + 18.0, origin.z + 18.0);

            for (GreatTreeEntity tree : level.getEntitiesOfClass(GreatTreeEntity.class, box)) {
               if (tree.casterId() == this.cast.entityId()) {
                  return this.toLab(tree.position());
               }
            }
         }

         return this.toLab(new Vec3(this.aimed.aim().x, this.aimed.groundY(), this.aimed.aim().z));
      }
   }

   @Override
   public double[] lockedLanding() {
      return this.cast.moveId().equals("knight_flash_step") ? this.toLab(this.cast.aim()) : null;
   }

   @Nullable
   @Override
   public double[] waveFoot(int tick) {
      if (this.waveCenters == null) {
         this.waveCenters = new HashMap<>();
      }

      Vec3 center = this.waveCenters.computeIfAbsent(tick, t -> ClientCasts.waveCenter(this.cast, t));
      return center == null ? null : this.toLab(center);
   }

   @Override
   public double plantedGroundY(double x, double z, double stage) {
      double[] p = this.space.toWorld(new double[]{x, stage, z});
      double floor = CloverMoveVfxRenderer.terrainAt(p[0], p[2], p[1]);
      return PhaseArenaRules.stands(floor, p[1]) ? floor - this.space.groundY() : Double.NaN;
   }

   @Override
   public double groundY(double x, double z, double feetY) {
      double[] world = this.space.toWorld(new double[]{x, feetY, z});
      if (this.settleOnTerrain()) {
         return CloverMoveVfxRenderer.terrainAt(world[0], world[2], world[1]) - this.space.groundY();
      } else {
         return this.cast.moveId().startsWith("sekke_")
            ? CloverMoveVfxRenderer.solidGroundAt(world[0], world[2], world[1]) - this.space.groundY()
            : CloverMoveVfxRenderer.groundAt(world[0], world[2], world[1]) - this.space.groundY();
      }
   }

   @Override
   public Boolean bound() {
      return this.ropeBound;
   }

   @Override
   public double[] boundFeet() {
      return this.ropeFeet == null ? null : this.toLab(this.ropeFeet);
   }

   @Override
   public double standY(double feetY) {
      return 0.0;
   }

   @Override
   public double hiltClip(CloverMoveDef.Layer layer, double localTick) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
         return 1.0;
      } else {
         Entity caster = mc.level.getEntity(this.cast.entityId());
         if (caster == null) {
            return 1.0;
         } else {
            double reach = layer.params().num("reach", 1.25);
            if (!(reach > 0.0)) {
               return 1.0;
            } else {
               float yawDeg = this.aimed.yaw();
               double rad = Math.toRadians(yawDeg);
               Vec3 forward = new Vec3(-Math.sin(rad), 0.0, Math.cos(rad));
               Vec3 right = new Vec3(-Math.cos(rad), 0.0, -Math.sin(rad));
               Vec3 origin = this.cast.origin();
               double curY = origin.y;
               double prevD = 0.0;
               double best = reach;
               double[] heights = new double[]{0.65, 1.0, 1.3};
               double[] offsets = new double[]{0.0, -0.25, 0.25};

               for (double d = 0.25; d <= reach + 1.0E-6; d += 0.25) {
                  double segEnd = Math.min(d, reach);
                  double prevX = origin.x + forward.x * prevD;
                  double prevZ = origin.z + forward.z * prevD;
                  double nextX = origin.x + forward.x * segEnd;
                  double nextZ = origin.z + forward.z * segEnd;
                  double segBest = Double.POSITIVE_INFINITY;

                  for (double h : heights) {
                     for (double side : offsets) {
                        Vec3 s = new Vec3(prevX + right.x * side, curY + h, prevZ + right.z * side);
                        Vec3 e = new Vec3(nextX + right.x * side, curY + h, nextZ + right.z * side);
                        BlockHitResult hit = mc.level.clip(new ClipContext(s, e, Block.COLLIDER, Fluid.NONE, caster));
                        if (hit.getType() == Type.BLOCK) {
                           double along = prevD + hit.getLocation().subtract(s).dot(forward);
                           if (along >= 0.0 && along < segBest) {
                              segBest = along;
                           }
                        }
                     }
                  }

                  if (segBest < best) {
                     best = segBest;
                     break;
                  }

                  BlockHitResult floorHit = mc.level
                     .clip(new ClipContext(new Vec3(nextX, curY + 0.65, nextZ), new Vec3(nextX, curY - 1.05, nextZ), Block.COLLIDER, Fluid.NONE, caster));
                  if (floorHit.getType() == Type.BLOCK) {
                     double fy = floorHit.getLocation().y;
                     if (fy <= curY + 0.61 && fy >= curY - 1.01) {
                        curY = fy;
                     }
                  }

                  prevD = segEnd;
               }

               return Math.clamp(best / reach, 0.0, 1.0);
            }
         }
      }
   }

   @Override
   public double hawkLiftCorrection(double tick) {
      return !"yuno_swift_white_hawk".equals(this.cast.moveId()) ? 0.0 : Math.min(0.0, this.hawkHeadroom - CloverYunoKit.hawkLift(tick));
   }

   private void sampleHawkCeiling() {
      if ("yuno_swift_white_hawk".equals(this.cast.moveId())) {
         ClientLevel level = Minecraft.getInstance().level;
         if (level != null && level.getGameTime() != this.hawkTerrainTick) {
            this.hawkTerrainTick = level.getGameTime();
            Entity caster = level.getEntity(this.cast.entityId());
            if (caster != null) {
               AABB box = caster.getBoundingBox().move(this.cast.origin().subtract(caster.position()));
               double lift = 2.5;
               double headroom = Shapes.collide(Axis.Y, box, level.getBlockCollisions(caster, box.expandTowards(0.0, lift, 0.0)), lift);
               if (headroom != this.hawkHeadroom) {
                  this.hawkHeadroom = headroom;
                  this.frames.clear();
               }
            }
         }
      }
   }

   private void sampleRope() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && mc.level.getEntity(this.cast.entityId()) instanceof LivingEntity caster) {
         FighterBindView view = FighterBindView.of(caster);
         if (view.entityId() >= 0 && view.castStart() == this.cast.startTick()) {
            this.ropeBound = true;
            Entity held = mc.level.getEntity(view.entityId());
            if (held != null) {
               this.ropeFeet = held.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
            }
         } else if (mc.level.getGameTime() - this.cast.startTick() > 28L) {
            this.ropeBound = false;
         }
      }
   }

   public void beginFrame() {
      if (this.cast.moveId().startsWith("knight_")) {
         CloverMoveCore.Frame live = NpcBooks.carriesTrialBook(this.cast.entityId()) ? CloverBookFloatRenderer.openBookFrame(this.cast.entityId()) : null;
         this.knightBook = live != null && this.space != null
            ? new CloverMoveCore.Frame(
               this.space.toLab(live.at()), this.space.dirToLab(live.right()), this.space.dirToLab(live.up()), this.space.dirToLab(live.forward())
            )
            : null;
      }

      if (this.cast.moveId().equals("mage_tide_ward")) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level != null && mc.level.getEntity(this.cast.entityId()) instanceof LivingEntity caster) {
            FighterWardView ward = FighterWardView.of(caster);
            Entity recipient = mc.level.getEntity(ward.entityId());
            if (ward.entityId() >= 0 && recipient != null && ward.start() >= this.cast.startTick()) {
               this.wardFeet = recipient.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
            }
         }
      }

      if (this.cast.moveId().equals("bandit_flame_rope")) {
         this.sampleRope();
      }

      this.sampleHawkCeiling();
      CloverCastRigCore.Situation sit = this.readSituation();
      if (this.hands != null) {
         this.hands.record(this.cast.entityId(), this.cast.startTick());
      }

      boolean windChanged = false;
      if (this.wind) {
         Minecraft mc = Minecraft.getInstance();
         if (mc.level != null && mc.level.getEntity(this.cast.entityId()) instanceof LivingEntity living) {
            this.windNow = (double)mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            ClientModes.Mode current = ClientModes.get(this.cast.entityId(), this.windNow);
            if (current != null && !"yuno_spirit_dive".equals(current.state().moveId())) {
               current = null;
            }

            double scale = sit.view() != null ? 1.0 : living.getScale() * (living instanceof Player ? 0.9375 : 1.0);
            windChanged = this.windMode != current || this.windScale != scale;
            this.windMode = current;
            this.windScale = scale;
            if (this.spiritSteps != null) {
               long now = mc.level.getGameTime();
               if (!this.spiritSteps.containsKey(now)) {
                  this.spiritSteps.put(now, new CloverCastRig.Footstep(living.getPosition(0.0F), living.yBodyRotO));
               }

               this.spiritSteps.put(now + 1L, new CloverCastRig.Footstep(living.position(), living.yBodyRot));

               while (this.spiritSteps.size() > 128) {
                  this.spiritSteps.pollFirstEntry();
               }
            }
         }
      }

      this.liveTick = Double.NaN;
      this.liveFrames.clear();
      this.liveRimTick = Double.NaN;
      this.liveRim = null;
      this.terrainKey = Long.MIN_VALUE;
      this.terrainSteps = null;
      if (windChanged || !sit.equals(this.situation)) {
         this.situation = sit;
         this.frames.clear();
         Arrays.fill(this.rims, null);
      }
   }

   private CloverCastRigCore.Situation situation() {
      if (this.situation == null) {
         this.beginFrame();
      }

      return this.situation;
   }

   private CloverCastRigCore.Situation readSituation() {
      CastStartPayload now = ClientCasts.current(this.cast.entityId(), this.cast.startTick(), this.cast.moveId());
      if (now != null && now != this.aimed) {
         this.aim(now);
      }

      Minecraft mc = Minecraft.getInstance();
      Camera camera = mc.gameRenderer.mainCamera();
      Entity caster = mc.level == null ? null : mc.level.getEntity(this.cast.entityId());
      CloverCastRigCore.View view = null;
      if (caster != null && caster == camera.entity() && !camera.isDetached()) {
         Vec3 eye = camera.position();
         Vector3fc f = camera.forwardVector();
         double[] e = this.space.toLab(new double[]{eye.x, eye.y, eye.z});
         double[] d = this.space.dirToLab(new double[]{f.x(), f.y(), f.z()});
         view = new CloverCastRigCore.View(e[0], e[1], e[2], d[0], d[1], d[2]);
      }

      float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      boolean lockedRevchi = CloverRevchiKit.isPage(this.cast.moveId()) && ClientCasts.locked(this.cast.entityId(), this.cast.startTick());
      double bookYaw = caster != null && !lockedRevchi ? -Math.toRadians(caster.getViewYRot(partial) - this.aimed.yaw()) : 0.0;
      if (this.core.upper() && caster instanceof LivingEntity living) {
         if (CloverPlayerAnimations.nativeKeyedCast(living, this.core)) {
            this.layer = null;
         } else if (ClientCasts.following(this.cast.entityId(), this.cast.startTick())) {
            this.layer = CloverPlayerAnimations.layer(living, this.aimed, partial);
         }
      }

      return new CloverCastRigCore.Situation(
         this.target.distance(),
         this.target.height(),
         this.feetY,
         view,
         bookYaw,
         this.cast.startTick(),
         CloverSwordAbility.side(this.cast.seed()),
         this.target.x(),
         this.layer
      );
   }

   private record Footstep(Vec3 feet, float yaw) {
   }
}
