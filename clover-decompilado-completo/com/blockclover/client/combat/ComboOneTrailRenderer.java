package com.blockclover.client.combat;

import com.blockclover.BlockClover;
import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.vfx.CloverSlamLandings;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverBladeTrail;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.network.SlamLandingPayload;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.PoseStack;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Map.Entry;
import java.util.function.Consumer;
import java.util.zip.GZIPInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class ComboOneTrailRenderer {
   private static final ContextKey<ComboOneTrailRenderer.Clock> CLOCK = new ContextKey(BlockClover.id("sword_trail_clock"));
   private static final Map<Integer, ComboOneTrailRenderer.Actor> ACTORS = new HashMap<>();
   private static final ComboOneTrailMesh.Vertices VERTICES = new ComboOneTrailMesh.Vertices();
   private static final ArrayList<ComboOneTrailRenderer.Draw> probes = new ArrayList<>();
   @Nullable
   private static Consumer<ComboOneTrailRenderer.Draw> observer;
   @Nullable
   private static ComboOneTrailRenderer.PassProbe passProbe;
   private static long skippedShadowAnchors;
   @Nullable
   private static ComboOneTrailMesh mesh;
   private static final Map<String, Optional<ComboOneTrailMesh>> MOVES = new HashMap<>();
   private static final float AVATAR_SCALE = 0.9375F;
   private static long renderFrame;
   private static long lastPaintFrame = -1L;

   private ComboOneTrailRenderer() {
   }

   public static void observe(@Nullable Consumer<ComboOneTrailRenderer.Draw> listener) {
      observer = listener;
   }

   public static void observePass(@Nullable ComboOneTrailRenderer.PassProbe listener) {
      passProbe = listener;
   }

   public static long skippedShadowAnchors() {
      return skippedShadowAnchors;
   }

   public static void register(IEventBus bus) {
      ComboOneTrailGpu.register(bus);
      bus.addListener(event -> event.addListener(BlockClover.id("combo_one_trail"), (ResourceManagerReloadListener)resources -> {
         Identifier file = BlockClover.id("vfx_models/moves/unreal_sword_combo_one/trail.json.gz");

         try {
            try (
               GZIPInputStream stream = new GZIPInputStream(resources.open(file));
               InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
            ) {
               mesh = ComboOneTrailMesh.read(reader);
               CloverAstaStrainAura.reload(resources);
               MOVES.clear();
               clear();
            }
         } catch (IOException var10) {
            throw new UncheckedIOException("Reading Combo 1 trail bake", var10);
         }
      }));
      NeoForge.EVENT_BUS.addListener(event -> {
         renderFrame++;
         CloverAstaStrainAura.beginFrame();
      });
      NeoForge.EVENT_BUS.addListener(ComboOneTrailRenderer::draw);
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getLevel().isClientSide()) {
            clear();
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> clear());
   }

   private static void clear() {
      ACTORS.clear();
      probes.clear();
      VERTICES.release();
      ComboOneTrailGpu.clear();
      lastPaintFrame = -1L;
   }

   public static void extract(AbstractClientPlayer player, AvatarRenderState state, ComboOneChain.Phase phase) {
      CloverUnrealSword.Start start = ClientComboOne.start(player);
      double now = (double)player.level().getGameTime() + state.partialTick;
      CloverUnrealSword.Start stroke = start.strokeAt(now);
      state.setRenderData(CLOCK, new ComboOneTrailRenderer.Clock(stroke.tick(), stroke.strikeTick(), phase.strike() + 1, now, stroke.rate()));
   }

   public static void extract(AvatarRenderState state, long chain, long strikeTick, int strike, double gameTick) {
      state.setRenderData(CLOCK, new ComboOneTrailRenderer.Clock(chain, strikeTick, strike, gameTick, 1.0));
   }

   public static void capture(AvatarRenderState state, CameraRenderState camera, PoseStack stack, ComboOneMotion.Pose pose) {
      ComboOneTrailRenderer.Clock clock = (ComboOneTrailRenderer.Clock)state.getRenderData(CLOCK);
      Minecraft mc = Minecraft.getInstance();
      if (mesh != null && !state.isInvisible && (mc.player == null || mc.player.getId() != state.id || !mc.options.getCameraType().isFirstPerson())) {
         if (CharacterOutline.renderingShadowPass()) {
            if (clock != null) {
               skippedShadowAnchors++;
            }
         } else if (clock == null) {
            if (mc.level != null && mc.level.getEntity(state.id) instanceof LivingEntity caster) {
               double at = (double)mc.level.getGameTime() + state.partialTick;
               ClientTakes.Play play = ClientTakes.of(caster, at);
               ComboOneTrailRenderer.Stroke stroke = play == null ? null : moveStroke(caster, play, at, new Vec3(state.x, state.y, state.z));
               if (stroke != null) {
                  ACTORS.get(state.id).seen = renderFrame;
                  stroke.capture(stroke.time(at), camera.pos, stack, pose, ComboOneMotion.take(play.posed(), true).swordMatrix(new Matrix4f()));
               }
            }
         } else {
            ComboOneTrailRenderer.Actor actor = ACTORS.computeIfAbsent(state.id, id -> new ComboOneTrailRenderer.Actor());
            actor.seen = renderFrame;
            actor.tick = clock.gameTick;
            actor.strokes.removeIf(s -> s.own == null && s.chain != clock.chain || s.time(clock.gameTick) > s.end());
            double t = clock.sourceTime();
            if (!(t > mesh.end(clock.strike))) {
               ComboOneTrailRenderer.Stroke current = null;

               for (ComboOneTrailRenderer.Stroke stroke : actor.strokes) {
                  if (stroke.own == null && stroke.start == clock.strikeTick && stroke.strike == clock.strike) {
                     current = stroke;
                  }
               }

               if (current == null) {
                  current = new ComboOneTrailRenderer.Stroke(clock, new Vec3(state.x, state.y, state.z));
                  actor.strokes.add(current);
               }

               current.capture(t, camera.pos, stack, pose, ComboOneMotion.sample(t).swordMatrix(new Matrix4f()));
            }
         }
      }
   }

   @Nullable
   private static ComboOneTrailMesh moveMesh(String moveId) {
      return mesh == null ? null : MOVES.computeIfAbsent(moveId, id -> {
         try {
            CloverBladeTrail trail = CloverBladeTrail.load(CloverMoveDef.load(id));
            return trail == null ? Optional.empty() : Optional.of(ComboOneTrailMesh.move(trail.json(), mesh));
         } catch (RuntimeException | IOException var2) {
            BlockClover.LOGGER.error("Blade trail: {} has no usable trail", id, var2);
            return Optional.empty();
         }
      }).orElse(null);
   }

   @Nullable
   private static ComboOneTrailRenderer.Stroke moveStroke(LivingEntity caster, ClientTakes.Play play, double at, Vec3 origin) {
      ComboOneTrailMesh own = moveMesh(play.moveId());
      if (own == null) {
         return null;
      } else {
         ComboOneTrailRenderer.Actor actor = ACTORS.computeIfAbsent(caster.getId(), id -> new ComboOneTrailRenderer.Actor());
         actor.tick = at;
         actor.strokes.removeIf(s -> s.time(at) > s.end());

         for (ComboOneTrailRenderer.Stroke stroke : actor.strokes) {
            if (play.key().equals(stroke.key)) {
               return stroke;
            }
         }

         ClientModes.Mode mode = play.cast() == null ? ClientModes.get(caster.getId(), at) : null;
         if (!(play.tick() / 20.0 > own.end()) && (mode == null || mode.phase(at) == ClientModes.Phase.ACTIVATION)) {
            ComboOneTrailRenderer.Stroke strokex = new ComboOneTrailRenderer.Stroke(own, play.key(), at - play.tick(), origin);
            actor.strokes.add(strokex);
            return strokex;
         } else {
            return null;
         }
      }
   }

   private static void follow(LivingEntity caster, double at, float partial) {
      ClientTakes.Play play = ClientTakes.of(caster, at);
      ComboOneTrailRenderer.Stroke stroke = play == null ? null : moveStroke(caster, play, at, caster.getPosition(partial));
      if (stroke != null) {
         Vec3 feet = caster.getPosition(partial);
         stroke.place(
            stroke.time(at),
            new Vector3f((float)(feet.x - stroke.origin.x), (float)(feet.y - stroke.origin.y), (float)(feet.z - stroke.origin.z)),
            new Quaternionf().rotationY((float)Math.toRadians(180.0F - play.yaw()))
         );
      }
   }

   private static void sample(int entityId, ComboOneTrailRenderer.Stroke stroke, ComboOneTrailMesh bake, int strike, double released, @Nullable String key) {
      ComboOneTrailMesh.Counts count = bake.sample(strike, stroke.now, stroke, VERTICES, released, ComboOneTrailMesh.Pass.SWING);
      if ((observer != null || passProbe != null) && count.emissiveVertices() > 0) {
         probes.add(
            new ComboOneTrailRenderer.Draw(
               entityId,
               strike,
               stroke.now,
               count.ribbonVertices(),
               count.flecks(),
               count.globs(),
               count.emissiveVertices(),
               stroke.attachmentError,
               count.detachedDistance(),
               key != null && !key.isEmpty() ? key.substring(0, key.indexOf(64)) : ""
            )
         );
      }
   }

   private static void sampleLandings(double now, Vec3 camera) {
      for (CloverSlamLandings.Landing landing : CloverSlamLandings.active()) {
         SlamLandingPayload event = landing.event();
         String move = event.cast().moveId();
         ComboOneTrailMesh bake = moveMesh(move);
         double tick = landing.moveTick(now);
         if (bake != null && !(tick < landing.arrival()) && !(tick / 20.0 > bake.end())) {
            ComboOneTrailRenderer.LandingSpace space = new ComboOneTrailRenderer.LandingSpace(
               event.feet().subtract(camera).toVector3f(), new Quaternionf().rotationY((float)Math.toRadians(180.0F - event.cast().yaw()))
            );

            for (int cut = 1; cut <= bake.cuts(); cut++) {
               ComboOneTrailMesh.Counts count = bake.sample(cut, tick / 20.0, space, VERTICES, Double.POSITIVE_INFINITY, ComboOneTrailMesh.Pass.LANDING);
               if ((observer != null || passProbe != null) && count.emissiveVertices() > 0) {
                  probes.add(
                     new ComboOneTrailRenderer.Draw(
                        event.cast().entityId(),
                        cut,
                        tick / 20.0,
                        0,
                        count.flecks(),
                        count.globs(),
                        count.emissiveVertices(),
                        0.0F,
                        count.detachedDistance(),
                        move
                     )
                  );
               }
            }
         }
      }
   }

   private static void draw(AfterLevel event) {
      VERTICES.clear();
      probes.clear();
      Minecraft mc = Minecraft.getInstance();
      float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      boolean firstPerson = mc.options.getCameraType().isFirstPerson();
      if (firstPerson) {
         CloverAstaStrainAura.firstPerson(event.getLevelRenderState().cameraRenderState.pos, partial);
      }

      if (mesh != null && mc.level != null && mc.player != null && firstPerson) {
         follow(mc.player, (double)mc.level.getGameTime() + partial, partial);
      }

      if (mesh != null && !ACTORS.isEmpty()) {
         Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
         Iterator<Entry<Integer, ComboOneTrailRenderer.Actor>> iterator = ACTORS.entrySet().iterator();

         while (iterator.hasNext()) {
            Entry<Integer, ComboOneTrailRenderer.Actor> entry = iterator.next();
            ComboOneTrailRenderer.Actor actor = entry.getValue();
            boolean visible = actor.seen == renderFrame;
            if (!visible) {
               if (mc.level == null || !(mc.level.getEntity(entry.getKey()) instanceof LivingEntity caster) || !caster.isAlive() || caster.isInvisible()) {
                  iterator.remove();
                  continue;
               }

               boolean local = caster == mc.player && firstPerson;
               boolean combo = caster instanceof AbstractClientPlayer player && CloverUnrealSword.held(player) && !local;
               actor.tick = (double)mc.level.getGameTime() + partial;
               actor.strokes.removeIf(s -> s.time(actor.tick) > s.end() || s.own == null && !combo);
               if (!local) {
                  follow(caster, actor.tick, partial);
               }

               if (actor.strokes.isEmpty()) {
                  iterator.remove();
                  continue;
               }
            }

            for (ComboOneTrailRenderer.Stroke stroke : actor.strokes) {
               stroke.now = stroke.time(actor.tick);
               stroke.viewOffset.set(stroke.origin.x - camera.x, stroke.origin.y - camera.y, stroke.origin.z - camera.z);
               stroke.attachmentError = 0.0F;
               double released = visible ? Double.POSITIVE_INFINITY : stroke.lastTime;
               if (stroke.own == null) {
                  sample(entry.getKey(), stroke, mesh, stroke.strike, released, "");
               } else {
                  for (int cut = 1; cut <= stroke.own.cuts(); cut++) {
                     sample(entry.getKey(), stroke, stroke.own, cut, released, stroke.key);
                  }
               }
            }
         }
      }

      if (mc.level != null && mesh != null) {
         sampleLandings((double)mc.level.getGameTime() + partial, event.getLevelRenderState().cameraRenderState.pos);
      }

      if (VERTICES.count() > 0) {
         lastPaintFrame = renderFrame;
      } else if (lastPaintFrame >= 0L && renderFrame - lastPaintFrame >= 600L) {
         VERTICES.release();
         lastPaintFrame = -1L;
      }

      ComboOneTrailRenderer.PassProbe probe = passProbe != null && !probes.isEmpty() && passProbe.select(probes) ? passProbe : null;
      if (ComboOneTrailGpu.draw(event, VERTICES.data(), VERTICES.count(), probe) && observer != null) {
         for (ComboOneTrailRenderer.Draw submitted : probes) {
            observer.accept(submitted);
         }
      }
   }

   private static final class Actor {
      long seen;
      double tick;
      final ArrayList<ComboOneTrailRenderer.Stroke> strokes = new ArrayList<>();
   }

   private record Anchor(double time, Vector3f position, Quaternionf rotation, float scale) {
   }

   private record Clock(long chain, long strikeTick, int strike, double gameTick, double rate) {
      double sourceTime() {
         return ComboOneChain.startFrame(this.strike - 1) / 60.0 + (this.gameTick - this.strikeTick) * this.rate / 20.0;
      }
   }

   public record Draw(
      int entityId,
      int strike,
      double sourceSeconds,
      int ribbonVertices,
      int flecks,
      int globs,
      int emissiveVertices,
      float attachmentError,
      float detachedDistance,
      String move
   ) {
   }

   private record LandingSpace(Vector3f offset, Quaternionf yaw) implements ComboOneTrailMesh.Space {
      @Override
      public void at(double time, Vector3f p) {
         p.rotate(this.yaw).add(this.offset);
      }

      @Override
      public void direction(double time, Vector3f p) {
         p.rotate(this.yaw);
      }
   }

   public interface PassProbe {
      boolean select(List<ComboOneTrailRenderer.Draw> var1);

      void before();

      void afterPaint();

      void afterGlow(RenderPipeline var1);
   }

   private static final class Stroke implements ComboOneTrailMesh.Space {
      final int strike;
      final long chain;
      final long start;
      @Nullable
      final ComboOneTrailMesh own;
      @Nullable
      final String key;
      final double zero;
      final double rate;
      final Vec3 origin;
      final ArrayList<ComboOneTrailRenderer.Anchor> anchors = new ArrayList<>();
      final Vector3f viewOffset = new Vector3f();
      final Vector3f headBase = new Vector3f();
      final Vector3f headTip = new Vector3f();
      final Vector3f scratch = new Vector3f();
      final Vector3f position = new Vector3f();
      final Quaternionf rotation = new Quaternionf();
      float scale = 0.9375F;
      float attachmentError;
      double lastTime = Double.NaN;
      double cached = Double.NaN;
      double now;
      boolean steelHead;

      Stroke(ComboOneTrailRenderer.Clock clock, Vec3 origin) {
         this.chain = clock.chain;
         this.start = clock.strikeTick;
         this.strike = clock.strike;
         this.origin = origin;
         this.own = null;
         this.key = null;
         this.zero = 0.0;
         this.rate = clock.rate;
      }

      Stroke(ComboOneTrailMesh own, String key, double zero, Vec3 origin) {
         this.chain = this.start = 0L;
         this.strike = 0;
         this.own = own;
         this.key = key;
         this.zero = zero;
         this.origin = origin;
         this.rate = 1.0;
      }

      double time(double tick) {
         return this.own != null ? (tick - this.zero) / 20.0 : ComboOneChain.startFrame(this.strike - 1) / 60.0 + (tick - this.start) * this.rate / 20.0;
      }

      double end() {
         return this.own != null ? this.own.end() : ComboOneTrailRenderer.mesh.end(this.strike);
      }

      void capture(double t, Vec3 camera, PoseStack stack, ComboOneMotion.Pose painted, Matrix4f original) {
         if (!(t < this.lastTime)) {
            ComboOneTrailMesh bake = this.own != null ? this.own : ComboOneTrailRenderer.mesh;
            Matrix4f steel = new Matrix4f()
               .translation((float)(camera.x - this.origin.x), (float)(camera.y - this.origin.y), (float)(camera.z - this.origin.z))
               .mul(stack.last().pose())
               .scale(0.0625F)
               .mul(painted.swordMatrix(new Matrix4f()));
            steel.transformPosition(0.0F, 0.0F, bake.bladeZ(0), this.headBase);
            steel.transformPosition(0.0F, 0.0F, bake.bladeZ(1), this.headTip);
            Matrix4f map = steel.mul(original.invert()).scale(16.0F);
            this.add(
               new ComboOneTrailRenderer.Anchor(
                  t, map.getTranslation(new Vector3f()), map.getUnnormalizedRotation(new Quaternionf()).normalize(), map.getScale(new Vector3f()).x
               )
            );
            this.steelHead = true;
         }
      }

      void place(double t, Vector3f feet, Quaternionf heading) {
         if (!(t < this.lastTime)) {
            this.add(new ComboOneTrailRenderer.Anchor(t, feet, heading, this.anchors.isEmpty() ? 0.9375F : this.anchors.getLast().scale));
            this.steelHead = false;
         }
      }

      private void add(ComboOneTrailRenderer.Anchor anchor) {
         if (!this.anchors.isEmpty() && anchor.time == this.lastTime) {
            this.anchors.set(this.anchors.size() - 1, anchor);
         } else {
            this.anchors.add(anchor);
         }

         this.lastTime = anchor.time;
         this.cached = Double.NaN;
      }

      private void transform(double t) {
         if (this.cached != t) {
            this.cached = t;
            int low = 0;
            int high = this.anchors.size() - 1;

            while (low < high) {
               int mid = low + high >>> 1;
               if (this.anchors.get(mid).time < t) {
                  low = mid + 1;
               } else {
                  high = mid;
               }
            }

            ComboOneTrailRenderer.Anchor b = this.anchors.get(low);
            ComboOneTrailRenderer.Anchor a = this.anchors.get(Math.max(0, low - 1));
            float weight = b.time == a.time ? 0.0F : (float)Math.clamp((t - a.time) / (b.time - a.time), 0.0, 1.0);
            a.position.lerp(b.position, weight, this.position);
            a.rotation.slerp(b.rotation, weight, this.rotation);
            this.scale = a.scale + (b.scale - a.scale) * weight;
         }
      }

      @Override
      public void direction(double t, Vector3f p) {
         this.transform(t);
         p.rotate(this.rotation).mul(this.scale);
      }

      @Override
      public void at(double t, Vector3f p) {
         this.direction(t, p);
         p.add(this.position).add(this.viewOffset);
      }

      @Override
      public void head(double t, Vector3f base, Vector3f tip) {
         this.at(t, base);
         this.at(t, tip);
         if (this.steelHead && !(Math.abs(t - this.lastTime) > 1.0E-6)) {
            this.scratch.set(this.headBase).add(this.viewOffset);
            this.attachmentError = base.distance(this.scratch);
            base.set(this.scratch);
            this.scratch.set(this.headTip).add(this.viewOffset);
            this.attachmentError = Math.max(this.attachmentError, tip.distance(this.scratch));
            tip.set(this.scratch);
         }
      }
   }
}
