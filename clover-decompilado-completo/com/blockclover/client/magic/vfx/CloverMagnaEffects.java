package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.ClientMagnaDash;
import com.blockclover.client.magic.ClientMagnaEyeFire;
import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.combat.CloverMagnaStatus;
import com.blockclover.magic.CloverCastRules;
import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.network.CloverMagnaScorchPayload;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.UnmodifiableIterator;
import com.google.common.reflect.TypeToken;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import org.jspecify.annotations.Nullable;

public final class CloverMagnaEffects {
   private static final int MAX_BODIES = 96;
   private static final int MAX_PATCHES = 128;
   private static final int HISTORY = 48;
   private static final long HELD = 1000000000L;
   private static final LinkedHashMap<Integer, CloverMagnaEffects.Body> BODIES = new LinkedHashMap<>();
   private static final LinkedHashMap<CloverMagnaScorchPayload, CloverMagnaEffectLayers> PUFFS = new LinkedHashMap<>();
   private static final Map<ClientMagnaDash.Run, CloverMagnaDashSource> DASH_SOURCES = new HashMap<>();
   private static final CloverMagnaEffects.Env STILL = new CloverMagnaEffects.Env();

   private CloverMagnaEffects() {
   }

   static void register(RegisterRenderStateModifiersEvent event) {
      ClientMagnaEyeFire.register();
      ClientMagnaDash.register();
      event.registerEntityModifier(new TypeToken<EntityRenderer<Entity, EntityRenderState>>() {}, (entity, state) -> {
         if (entity instanceof LivingEntity living) {
            observe(living);
         }
      });
   }

   static void observe(LivingEntity living) {
      if (!BODIES.containsKey(living.getId()) && CloverMagnaStatus.of(living).burnStacks() > 0) {
         if (BODIES.size() >= 96) {
            BODIES.pollFirstEntry();
         }

         BODIES.put(living.getId(), new CloverMagnaEffects.Body(living));
      }
   }

   static boolean active() {
      return !BODIES.isEmpty() || !PUFFS.isEmpty() || ClientMagnaDash.active();
   }

   static void accept(CloverMagnaScorchPayload event) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && CloverCastRules.finite(event.position())) {
         if (event.kind() == CloverMagnaScorchPayload.Kind.IMPACT) {
            CloverMagnaProjectileSource.accept(event);
         } else {
            CloverMoveDef atlas = CloverMoveVfxRenderer.def("magna_burn");
            if (atlas != null
               && event.stacks() >= 0
               && event.stacks() <= 3
               && Double.isFinite(event.radius())
               && !(event.radius() < 0.0)
               && !(event.radius() > 16.0)
               && event.ticks() >= 1
               && event.ticks() <= 200
               && event.start() + event.ticks() + 32L >= mc.level.getGameTime()) {
               if (!PUFFS.containsKey(event)) {
                  if (PUFFS.size() >= 128) {
                     PUFFS.pollFirstEntry();
                  }

                  if (event.stacks() > 0) {
                     PUFFS.put(event, CloverMagnaEffectLayers.flare(atlas, event.stacks()));
                     CloverMagnaEffects.Body body = BODIES.get(event.entityId());
                     if (body != null) {
                        body.releaseFlare(atlas, event.start());
                     }
                  } else {
                     PUFFS.put(event, CloverMagnaEffectLayers.patch(atlas, event.radius(), event.ticks()));
                  }
               }
            }
         }
      }
   }

   @Nullable
   static CloverMagnaScorchPayload patch(int entity, long castStart, Vec3 near) {
      CloverMagnaScorchPayload best = null;

      for (CloverMagnaScorchPayload e : PUFFS.keySet()) {
         if (e.stacks() == 0
            && e.entityId() == entity
            && !(e.position().distanceToSqr(near) > 36.0)
            && (best == null || e.position().distanceToSqr(near) < best.position().distanceToSqr(near))) {
            best = e;
         }
      }

      return best;
   }

   static void putOut(@Nullable CloverMagnaScorchPayload patch, long tick) {
      CloverMoveDef atlas = CloverMoveVfxRenderer.def("magna_burn");
      if (patch != null && atlas != null && PUFFS.containsKey(patch) && tick < patch.start() + patch.ticks()) {
         PUFFS.put(patch, CloverMagnaEffectLayers.out(atlas, patch.radius(), patch.ticks(), Math.max(0L, tick - patch.start())));
         UnmodifiableIterator var4 = ImmutableList.copyOf(CloverActiveCasts.all()).iterator();

         while (var4.hasNext()) {
            CloverActiveCasts.Cast cast = (CloverActiveCasts.Cast)var4.next();
            if (cast.entityId() == patch.entityId() && cast.startTick() <= patch.start() && CloverMagnaEffectLayers.GROUND.containsKey(cast.move().id())) {
               double at = tick - cast.startTick();
               if (cast.source() instanceof CloverMagnaProjectileSource shot) {
                  shot.putOut(patch, at);
               } else if (cast.source() instanceof CloverMoveCoreVfxSource s && s.env() instanceof CloverCastRig rig) {
                  CloverActiveCasts.swap(
                     cast,
                     new CloverMoveCoreVfxSource(
                        CloverMagnaEffectLayers.out(s.move(), at, rig.toLab(patch.position()), patch.radius(), rig, s.motion()), rig, s.motion(), s.only()
                     )
                  );
               }
            }
         }
      }
   }

   static int lit(int entity, Vec3 at, long tick) {
      int[] n = new int[]{0};

      for (Entry<CloverMagnaScorchPayload, CloverMagnaEffectLayers> e : PUFFS.entrySet()) {
         CloverMagnaScorchPayload p = e.getKey();
         if (p.stacks() == 0 && p.entityId() == entity && p.position().distanceToSqr(at) < 36.0) {
            e.getValue().draw(tick - p.start(), STILL, new CloverMagnaEffects.Count(n, null, null));
         }
      }

      for (CloverActiveCasts.Cast cast : CloverActiveCasts.all()) {
         Pattern ground = CloverMagnaEffectLayers.GROUND.get(cast.move().id());
         CloverMoveDef def = CloverMoveVfxRenderer.def(cast.move().id());
         if (cast.entityId() == entity && ground != null && def != null) {
            cast.source().evaluate(tick - cast.startTick(), new CloverMagnaEffects.Count(n, def, ground));
         }
      }

      return n[0];
   }

   static void draw(ClientLevel level, long tick, double partial, CloverMagnaEffects.Draw batch) {
      CloverMoveDef atlas = CloverMoveVfxRenderer.def("magna_burn");
      CloverVfxMove art = CloverMoveVfxRenderer.move("magna_burn");
      if (atlas != null && art != null) {
         PUFFS.entrySet()
            .removeIf(
               entry -> {
                  CloverMagnaScorchPayload event = entry.getKey();
                  double age = tick - event.start() + partial;
                  if (!(age > event.ticks() + 32) && !(age < -200.0)) {
                     if (age >= 0.0) {
                        Vec3 at = event.position();
                        batch.draw(
                           new CloverActiveCasts.Cast(
                              event.entityId(),
                              art,
                              (t, sink) -> ((CloverMagnaEffectLayers)entry.getValue()).draw(t, STILL, sink),
                              event.start(),
                              at.x,
                              at.y,
                              at.z,
                              180.0F
                           ),
                           age
                        );
                     }

                     return false;
                  } else {
                     return true;
                  }
               }
            );
         BODIES.values().removeIf(b -> level.getEntity(b.entity.getId()) != b.entity || !b.draw(atlas, art, tick, partial, batch));
         drawDashes(level, tick, partial, batch);
      }
   }

   private static void drawDashes(ClientLevel level, long tick, double partial, CloverMagnaEffects.Draw batch) {
      if (!ClientMagnaDash.active()) {
         DASH_SOURCES.clear();
      } else {
         CloverMoveDef stepDef = CloverMoveVfxRenderer.def("magna_cinder_step");
         CloverVfxMove stepArt = CloverMoveVfxRenderer.move("magna_cinder_step");
         if (stepDef != null && stepArt != null) {
            DASH_SOURCES.keySet().retainAll(ClientMagnaDash.runs());

            for (ClientMagnaDash.Run run : ClientMagnaDash.runs()) {
               double age = tick - run.startTick + partial;
               if (!(age < 0.0) && !(age > stepArt.lastTick()) && CloverActiveCasts.get(run.entityId, run.startTick, "magna_cinder_step") == null) {
                  CloverMagnaDashSource source = DASH_SOURCES.computeIfAbsent(run, r -> new CloverMagnaDashSource(stepDef, r));
                  source.updateFrame(level.getEntity(run.entityId), partial, age);
                  batch.draw(
                     new CloverActiveCasts.Cast(run.entityId, stepArt, source, run.startTick, run.startPos.x, run.startPos.y, run.startPos.z, source.yaw()),
                     age
                  );
               }
            }
         }
      }
   }

   public static void clearForQa() {
      CloverActiveCasts.clear();
      clear();
   }

   static void clear() {
      PUFFS.clear();
      BODIES.clear();
      DASH_SOURCES.clear();
      ClientMagnaDash.clear();
      ClientMagnaEyeFire.clear();
   }

   private static final class Body extends CloverMagnaEffects.Env {
      final LivingEntity entity;
      final List<CloverMagnaEffects.Fire> fires = new ArrayList<>();
      final Vec3[] history = new Vec3[48];
      long lastSample = Long.MIN_VALUE;
      long start;
      long flareTick = Long.MIN_VALUE;
      Vec3 current;
      double cos;
      double sin;

      Body(LivingEntity entity) {
         this.entity = entity;
         this.current = entity.position();
         Arrays.fill(this.history, this.current);
      }

      void releaseFlare(CloverMoveDef atlas, long tick) {
         this.flareTick = tick;

         for (CloverMagnaEffects.Fire fire : this.fires) {
            if (fire.end == 1000000000L || Math.abs(tick - fire.end) <= 2L) {
               fire.end(atlas, tick, true);
            }
         }
      }

      boolean draw(CloverMoveDef atlas, CloverVfxMove art, long tick, double partial, CloverMagnaEffects.Draw draw) {
         int stacks = this.entity.isAlive() && tick != this.flareTick ? CloverMagnaStatus.of(this.entity).burnStacks() : 0;

         for (int n = 1; n <= 3; n++) {
            CloverMagnaEffects.Fire live = null;

            for (CloverMagnaEffects.Fire fire : this.fires) {
               if (fire.stack == n && fire.end == 1000000000L) {
                  live = fire;
               }
            }

            if (live != null && n > stacks) {
               live.end(atlas, tick, false);
            }

            if (live == null && n <= stacks) {
               this.fires.add(new CloverMagnaEffects.Fire(atlas, n, tick));
            }
         }

         this.fires.removeIf(firex -> tick > firex.end + 32L);
         if (this.fires.isEmpty()) {
            return false;
         } else {
            if (tick != this.lastSample) {
               this.history[Math.floorMod(tick, 48)] = this.entity.position();
               this.lastSample = tick;
            }

            Minecraft mc = Minecraft.getInstance();
            if (mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == this.entity) {
               return true;
            } else {
               this.current = this.entity.getPosition((float)partial);
               float yaw = this.entity.yBodyRot;
               double angle = Math.toRadians(180.0F - yaw);
               this.cos = Math.cos(angle);
               this.sin = Math.sin(angle);

               for (CloverMagnaEffects.Fire firex : this.fires) {
                  this.start = firex.start;
                  draw.draw(
                     new CloverActiveCasts.Cast(
                        this.entity.getId(),
                        art,
                        (age, sink) -> fire.layers.draw(age, this, sink),
                        this.start,
                        this.current.x,
                        this.current.y,
                        this.current.z,
                        yaw
                     ),
                     tick + partial - this.start
                  );
               }

               return true;
            }
         }
      }

      @Override
      public CloverMoveCore.Frame frame(String name, double tick) {
         double game = this.start + tick;
         double[] offset = new double[3];
         if (game <= this.lastSample) {
            double t = Math.max((double)(this.lastSample - 48L + 1L), game);
            long from = (long)Math.floor(t);
            Vec3 a = this.history[Math.floorMod(from, 48)];
            Vec3 b = this.history[Math.floorMod(Math.min(this.lastSample, from + 1L), 48)];
            Vec3 d = a.lerp(b, t - from).subtract(this.current);
            offset = new double[]{this.cos * d.x - this.sin * d.z, d.y, this.sin * d.x + this.cos * d.z};
         }

         return new CloverMoveCore.Frame(offset, RIGHT, UP, FORWARD);
      }
   }

   private record Count(int[] n, @Nullable CloverMoveDef def, @Nullable Pattern only) implements CloverVfxSource.Sink {
      private void add(int layer) {
         if (this.def == null || this.only.matcher(this.def.layers().get(layer).id()).matches()) {
            this.n[0]++;
         }
      }

      @Override
      public void particle(
         int layer,
         double x,
         double y,
         double z,
         int sizePx,
         int frame,
         String palA,
         String palB,
         double mix,
         int shift,
         double dissolve,
         int seed,
         int rot,
         double[] span
      ) {
      }

      @Override
      public void sprite(
         int layer,
         double x,
         double y,
         double z,
         int widthPx,
         int heightPx,
         int frame,
         String palA,
         String palB,
         double mix,
         int shift,
         double dissolve,
         boolean hasSpan,
         double spanX,
         double spanY,
         double spanZ,
         double revealed
      ) {
         this.add(layer);
      }

      @Override
      public void model(
         int layer,
         double x,
         double y,
         double z,
         double rotX,
         double rotY,
         double rotZ,
         boolean hasFacing,
         double yaw,
         double pitch,
         double roll,
         double scale,
         String clip,
         double clipTime,
         int frame,
         String palA,
         String palB,
         double mix,
         int shift,
         double dissolve
      ) {
         this.add(layer);
      }

      @Override
      public void screen(int layer, double x, double y, double z, String mode, double intensity, double near, double far, double rays) {
      }
   }

   @FunctionalInterface
   interface Draw {
      void draw(CloverActiveCasts.Cast var1, double var2);
   }

   private static class Env implements CloverMoveCore.Env {
      static final double[] RIGHT = new double[]{1.0, 0.0, 0.0};
      static final double[] UP = new double[]{0.0, 1.0, 0.0};
      static final double[] FORWARD = new double[]{0.0, 0.0, -1.0};

      @Override
      public long castSeed() {
         return 0L;
      }

      @Override
      public double[][] bookRim(double tick) {
         return new double[0][];
      }

      @Override
      public CloverMoveCore.Frame frame(String name, double tick) {
         return new CloverMoveCore.Frame(new double[3], RIGHT, UP, FORWARD);
      }
   }

   private static final class Fire {
      final int stack;
      final long start;
      long end = 1000000000L;
      CloverMagnaEffectLayers layers;

      Fire(CloverMoveDef atlas, int stack, long start) {
         this.stack = stack;
         this.start = start;
         this.layers = CloverMagnaEffectLayers.body(atlas, stack, 1000000000L, false);
      }

      void end(CloverMoveDef atlas, long at, boolean flare) {
         this.end = Math.max(at, this.start + 4L);
         this.layers = CloverMagnaEffectLayers.body(atlas, this.stack, this.end - this.start, flare);
      }
   }
}
