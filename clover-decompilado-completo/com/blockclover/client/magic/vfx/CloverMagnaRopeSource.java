package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.combat.CloverMagnaStatus;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.network.CastStartPayload;
import com.blockclover.quest.site.DrillProp;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class CloverMagnaRopeSource implements CloverVfxSource, CloverMoveCore.Env {
   private final CloverMoveDef def;
   private final CloverMoveMotion motion;
   private final CloverCastRig caster;
   private final CastStartPayload cast;
   private final CloverMagnaKit.Page page = CloverMagnaKit.page("magna_flame_rope_binding");
   private final Vec3[] history = new Vec3[112];
   private int caught = -1;
   private boolean miss;
   private double ended = Double.POSITIVE_INFINITY;
   private double now;
   @Nullable
   private Vec3 current;
   private long sampled;

   CloverMagnaRopeSource(CloverMoveDef def, CloverCastRig caster, CastStartPayload cast) {
      this.def = def;
      this.caster = caster;
      this.cast = cast;
      this.motion = CloverMoveMotion.forMove(def);
   }

   @Override
   public void evaluate(double age, CloverVfxSource.Sink sink) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null) {
         this.caster.beginFrame();
         this.now = age;
         if (mc.level.getEntity(this.cast.entityId()) instanceof LivingEntity source) {
            CloverMagnaStatus status = CloverMagnaStatus.of(source);
            if (status.ropeStart() == this.cast.startTick() && age >= this.page.catchTick()) {
               this.caught = status.ropeTarget();
               this.miss = this.caught < 0;
               if (status.ropeEnd() >= this.cast.startTick()) {
                  this.ended = status.ropeEnd() - this.cast.startTick();
               }
            }
         }

         Entity target = this.caught < 0 ? null : mc.level.getEntity(this.caught);
         if (target != null) {
            Vec3 feet = target instanceof DrillProp ? target.getBoundingBox().getCenter().subtract(0.0, 0.9, 0.0) : target.position();
            if (this.current == null) {
               Arrays.fill(this.history, feet);
            }

            this.current = target instanceof LivingEntity ? target.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)) : feet;
            this.sampled = (long)Math.floor(age);
            this.history[Math.floorMod(this.sampled, this.history.length)] = feet;
         }

         double drawTick = this.now >= this.ended && this.ended < this.page.letGo() ? age - this.ended + this.page.letGo() : age;
         CloverMoveCore.State state = CloverMoveCore.evaluate(
            this.def,
            drawTick,
            this,
            this.motion,
            layer -> !this.miss
               || this.now < this.page.catchTick()
               || !layer.anchor().startsWith("target") && (this.now <= this.page.catchTick() + 5 || layer.anchor().startsWith("hand"))
         );
         CloverMoveCoreVfxSource.walk(state.layers(), sink);
      }
   }

   private double realTick(double t) {
      return this.now >= this.ended && this.ended < this.page.letGo() && t > this.ended ? Math.max(this.ended, t - this.page.letGo() + this.ended) : t;
   }

   @Override
   public CloverMoveCore.Frame frame(String name, double tick) {
      double real = this.realTick(tick);
      if (this.current != null && name.startsWith("target") && !(this.now < this.page.catchTick())) {
         Vec3 point = this.current;
         if (real < this.sampled) {
            double t = Math.max((double)(this.sampled - this.history.length + 1L), real);
            long left = (long)Math.floor(t);
            point = this.history[Math.floorMod(left, this.history.length)].lerp(this.history[Math.floorMod(left + 1L, this.history.length)], t - left);
         }

         CloverMoveCore.Frame frame = this.caster.frame(name, real);
         double[] feet = this.caster.frame("target_feet", real).at();
         double[] pos = this.caster.toLab(point);

         for (int i = 0; i < 3; i++) {
            pos[i] += frame.at()[i] - feet[i];
         }

         return new CloverMoveCore.Frame(pos, frame.right(), frame.up(), frame.forward());
      } else {
         return this.caster.frame(name, real);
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
      return this.caster.targetDistance(authored);
   }

   @Override
   public double feetY() {
      return this.caster.feetY();
   }

   @Override
   public double standY(double feet) {
      return this.caster.standY(feet);
   }
}
