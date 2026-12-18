package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.ClientMagnaDash;
import com.blockclover.client.magic.anim.CloverModeBones;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverMoveSpace;
import com.blockclover.skill.SkillBuild;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.Map.Entry;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class CloverMagnaDashSource implements CloverVfxSource, CloverMoveCore.Env {
   private static final double[] RIGHT = new double[]{1.0, 0.0, 0.0};
   private static final double[] UP = new double[]{0.0, 1.0, 0.0};
   private static final double[] FORWARD = new double[]{0.0, 0.0, -1.0};
   private static final Pattern TRAVEL_FX = Pattern.compile("^(brake|flight_sparks|fp_rush|fp_embers|fp_motes)");
   private static final String[] BONES = new String[]{"right_leg", "left_leg", "chest", "eye"};
   private static final int HISTORY = 160;
   private final CloverMoveDef move;
   private final ClientMagnaDash.Run run;
   private final CloverMoveMotion motion;
   private final boolean[] travelFx;
   private final Map<String, TreeMap<Double, CloverMoveCore.Frame>> bones = new HashMap<>();
   private CloverMoveSpace space;
   private double partial;
   @Nullable
   private Entity entity;

   CloverMagnaDashSource(CloverMoveDef move, ClientMagnaDash.Run run) {
      this.move = move;
      this.run = run;
      this.motion = CloverMoveMotion.forMove(move);
      this.travelFx = new boolean[move.layers().size()];

      for (int i = 0; i < this.travelFx.length; i++) {
         this.travelFx[i] = TRAVEL_FX.matcher(move.layers().get(i).id()).lookingAt();
      }

      this.space = this.space();
   }

   private CloverMoveSpace space() {
      return new CloverMoveSpace(this.run.startPos.x, this.run.startPos.y, this.run.startPos.z, this.run.heading);
   }

   float yaw() {
      return this.run.heading;
   }

   void updateFrame(@Nullable Entity entity, double partial, double age) {
      this.entity = entity;
      this.partial = partial;
      if (this.space.yawDeg() != this.run.heading) {
         this.space = this.space();
      }

      CloverModeBones.Bones posed = CloverModeBones.submittedAny(this.run.entityId);
      if (posed != null) {
         for (String name : BONES) {
            CloverMoveCore.Frame f = posed.anchorFrame(name);
            if (f != null) {
               TreeMap<Double, CloverMoveCore.Frame> seen = this.bones.computeIfAbsent(name, k -> new TreeMap<>());
               Entry<Double, CloverMoveCore.Frame> last = seen.lastEntry();
               if (last == null || !(age < last.getKey() + 0.2)) {
                  seen.put(age, f.copy());
                  if (seen.size() > 160) {
                     seen.pollFirstEntry();
                  }
               }
            }
         }
      }
   }

   @Override
   public void evaluate(double age, CloverVfxSource.Sink sink) {
      if (!(age < 0.0) && !(age > this.move.lastTick())) {
         double c = this.run.crashAge;
         CloverMoveCore.State state = CloverMoveCore.evaluate(
            this.move, age, this, this.motion, l -> !l.isSkillCueLayer() && (!this.travelFx[l.index()] || !(l.start() >= c))
         );
         CloverMoveCoreVfxSource.walk(state.layers(), sink);
      }
   }

   @Override
   public double closeEnd(CloverMoveDef.Layer layer, double extendedEnd) {
      double c = this.run.crashAge;
      return this.travelFx[layer.index()] && extendedEnd > c ? Math.max(c, layer.start() + 0.001) : extendedEnd;
   }

   @Override
   public SkillBuild skills() {
      if (!ClientSkills.enabled()) {
         return SkillBuild.EMPTY;
      } else {
         SkillBuild snap = ClientSkills.ofCast(this.run.entityId, this.run.castId);
         return snap.book().isEmpty() ? ClientSkills.ofPlayer(this.run.entityId) : snap;
      }
   }

   @Override
   public CloverMoveCore.Frame frame(String rigName, double tick) {
      CloverMoveCore.Frame f = boneAt(this.bones.get(rigName), tick);
      if (f != null) {
         return new CloverMoveCore.Frame(
            this.space.toLab(f.at()), this.space.dirToLab(f.right()), this.space.dirToLab(f.up()), this.space.dirToLab(f.forward())
         );
      } else {
         Vec3 p = this.run.posAt(this.run.startTick + tick, this.entity, (float)this.partial);
         double[] lab = this.space.toLab(new double[]{p.x, p.y, p.z});

         double lift = switch (rigName) {
            case "eye" -> 1.62;
            case "head" -> 1.75;
            case "chest" -> 1.2;
            case "right_leg", "left_leg" -> 0.75;
            default -> 0.0;
         };
         double side = "right_leg".equals(rigName) ? 0.125 : ("left_leg".equals(rigName) ? -0.125 : 0.0);
         return new CloverMoveCore.Frame(new double[]{lab[0] + side, lab[1] + lift, lab[2]}, RIGHT, UP, FORWARD);
      }
   }

   @Nullable
   private static CloverMoveCore.Frame boneAt(@Nullable TreeMap<Double, CloverMoveCore.Frame> seen, double tick) {
      if (seen != null && !seen.isEmpty()) {
         Entry<Double, CloverMoveCore.Frame> a = seen.floorEntry(tick);
         Entry<Double, CloverMoveCore.Frame> b = seen.ceilingEntry(tick);
         if (a == null) {
            return b.getValue();
         } else if (b != null && !b.getKey().equals(a.getKey())) {
            double u = (tick - a.getKey()) / (b.getKey() - a.getKey());
            double[] at = new double[3];

            for (int n = 0; n < 3; n++) {
               at[n] = a.getValue().at()[n] + (b.getValue().at()[n] - a.getValue().at()[n]) * u;
            }

            CloverMoveCore.Frame near = u < 0.5 ? a.getValue() : b.getValue();
            return new CloverMoveCore.Frame(at, near.right(), near.up(), near.forward());
         } else {
            return a.getValue();
         }
      } else {
         return null;
      }
   }

   @Override
   public double[][] bookRim(double tick) {
      CloverMoveCore.Frame book = CloverBookFloatRenderer.openBookFrame(this.run.entityId);
      if (book == null) {
         return new double[0][];
      } else {
         double[] at = book.at();
         double[] r = book.right();
         double[] u = book.up();
         double hw = 0.25;
         double hh = 0.2;
         double[][] offsets = new double[][]{{-hw, -hh}, {0.0, -hh}, {hw, -hh}, {hw, 0.0}, {hw, hh}, {0.0, hh}, {-hw, hh}, {-hw, 0.0}};
         double[][] rim = new double[offsets.length][];

         for (int i = 0; i < offsets.length; i++) {
            double ox = offsets[i][0];
            double oy = offsets[i][1];
            rim[i] = this.space.toLab(new double[]{at[0] + r[0] * ox + u[0] * oy, at[1] + r[1] * ox + u[1] * oy, at[2] + r[2] * ox + u[2] * oy});
         }

         return rim;
      }
   }

   @Override
   public long castSeed() {
      return Integer.toUnsignedLong(this.run.castId);
   }

   @Override
   public boolean firstPerson() {
      Minecraft mc = Minecraft.getInstance();
      return mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == mc.player && mc.player != null && mc.player.getId() == this.run.entityId;
   }

   @Override
   public double groundY(double x, double z, double feetY) {
      double[] world = this.space.toWorld(new double[]{x, feetY, z});
      double g = CloverMoveVfxRenderer.solidGroundAt(world[0], world[2], world[1]);
      return Double.isFinite(g) ? g - this.space.groundY() : feetY;
   }

   @Override
   public boolean settleOnTerrain() {
      return true;
   }
}
