package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.book.CloverBookInk;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.network.CastStartPayload;
import com.blockclover.registry.CloverItems;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.state.level.CameraEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredItem;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;

public final class GrimoireAuraMotionScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private ResourceKey<Level> homeDimension;
   private Vec3 home;
   private Vec3 eyeToBook = Vec3.ZERO;
   private ItemStack originalHand;
   private float yaw;
   private float pitch;
   private boolean flying;
   private boolean bob;
   private boolean running;
   private CameraType camera;
   private GameType gameMode;
   private int fov;
   private GrimoireAuraMotionScenario.View view = GrimoireAuraMotionScenario.View.BACK;
   private CloverBookInk.Mesh bookMesh;
   private GrimoireAuraMotionScenario.Measure measurement;
   private long diveStart;
   private ClientAudit.Script audit;
   private final Map<String, GrimoireAuraPixels.Pair> pixels = new LinkedHashMap<>();

   @Override
   public String description() {
      return "Moving aura registration on four elemental books and during a Wind cast in Spirit Dive";
   }

   @Override
   public void build(ClientAudit.Script script) {
      HageQa.allPages(script);
      this.audit = script;
      NeoForge.EVENT_BUS.addListener(this::run);
      NeoForge.EVENT_BUS.addListener(this::look);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::sample);
      script.action("prepare", GAME, 0.5F, (mc, s) -> {
         this.camera = mc.options.getCameraType();
         this.fov = (Integer)mc.options.fov().get();
         this.bob = (Boolean)mc.options.bobView().get();
         mc.options.bobView().set(true);
         mc.options.fov().set(64);
         CloverBookFloatRenderer.observePageMesh((idx, mesh) -> {
            if (mc.player != null && mc.player.getId() == idx) {
               this.bookMesh = mesh;
            }
         });
         CloverBookFloatRenderer.observeMotion(sample -> {
            if (mc.player != null && mc.player.getId() == sample.entityId()) {
               this.eyeToBook = sample.book().subtract(sample.camera());
            }
         });
         HageQa.onServer(mc, p -> {
            this.homeDimension = p.level().dimension();
            this.home = p.position();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.flying = p.getAbilities().flying;
            this.gameMode = p.gameMode();
            this.originalHand = p.getMainHandItem().copy();
            ServerLevel flat = p.level().getServer().overworld();
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            return p.teleportTo(flat, 20.5, flat.getHeight(Types.MOTION_BLOCKING, 20, 20), 20.5, Set.of(), 0.0F, 0.0F, true);
         });
      });
      script.command("daylight", GAME, 0.0F, "time set noon");
      script.waitFor(
         "flat_ground", GAME, 0.0F, 12.0F, mc -> mc.level.dimension() == Level.OVERWORLD && mc.player.onGround() && Math.abs(mc.player.getX() - 20.5) < 0.2
      );
      script.action("begin_running", GAME, 0.0F, (mc, s) -> this.running = true);

      for (DeferredItem<CloverGrimoireItem> entry : CloverItems.GRIMOIRES) {
         CloverGrimoireItem item = (CloverGrimoireItem)entry.get();
         if (item.book().move() != null) {
            String id = item.book().id();
            this.equip(script, item);
            this.cast(script, item, GrimoireAuraMotionScenario.View.FIRST, false, id);
         }
      }

      CloverGrimoireItem yuno = CloverItems.GRIMOIRES
         .stream()
         .map(e -> (CloverGrimoireItem)e.get())
         .filter(i -> i.book().id().equals("yuno"))
         .findFirst()
         .orElseThrow();
      this.equip(script, yuno);
      script.action("toggle_dive", GAME, 0.0F, (mc, s) -> KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey()));
      script.waitFor("dive_held", GAME, 0.0F, 10.0F, GrimoireAuraMotionScenario::held);
      script.action("record_dive", GAME, 0.0F, (mc, s) -> this.diveStart = mode(mc).state().startTick());

      for (GrimoireAuraMotionScenario.View angle : GrimoireAuraMotionScenario.View.values()) {
         String label = "dive_" + angle.name().toLowerCase(Locale.ROOT);
         script.action(label + "_move", GAME, 0.0F, (mc, s) -> this.begin(mc, angle, false, true, "wind", label));
         script.waitFor(label + "_moving_frames", GAME, 0.0F, 7.0F, mc -> this.measurement.frames >= 12 && this.measurement.travel > 1.5);
         script.capture(label, GAME, 0.0F);
         script.action(label + "_registered", GAME, 0.0F, (mc, s) -> this.finish(s, label));
      }

      this.cast(script, yuno, GrimoireAuraMotionScenario.View.BACK, true, "transformed_wind");
      script.action(
         "same_form_after_cast",
         GAME,
         0.0F,
         (mc, s) -> {
            ClientModes.Mode m = mode(mc);
            CloverBookAuraPose aura = CloverBookAura.lastDrawn(mc.player.getId());
            HageQa.result(
               s,
               "same_form_after_cast",
               held(mc) && m.state().startTick() == this.diveStart && aura != null && "wind".equals(aura.element()),
               "mode start " + this.diveStart
            );
            KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey());
         }
      );
      script.waitFor("normal_form", GAME, 0.0F, 8.0F, mc -> mode(mc) == null && CloverBookAura.lastDrawn(mc.player.getId()) == null);
      script.waitFor(
         "book_pixels_written",
         GAME,
         0.0F,
         12.0F,
         mc -> this.pixels.size() == 2 && this.pixels.values().stream().allMatch(pair -> pair.written == 2 && pair.silhouette != null)
      );
      script.action("moving_book_pixels", GAME, 0.0F, (mc, s) -> {
         for (Entry<String, GrimoireAuraPixels.Pair> entryx : this.pixels.entrySet()) {
            GrimoireAuraPixels.check(s, entryx.getKey(), entryx.getValue());
         }
      });
      script.action(
         "restore",
         GAME,
         0.0F,
         (mc, s) -> {
            this.running = false;
            CloverBookFloatRenderer.observeMotion(null);
            CloverBookFloatRenderer.observePageMesh(null);
            mc.options.keyUp.setDown(false);
            mc.options.keySprint.setDown(false);
            mc.player.setSprinting(false);
            mc.options.setCameraType(this.camera);
            mc.options.fov().set(this.fov);
            mc.options.bobView().set(this.bob);
            HageQa.onServer(
               mc,
               p -> {
                  p.setItemInHand(InteractionHand.MAIN_HAND, this.originalHand);
                  p.setGameMode(this.gameMode);
                  p.getAbilities().flying = this.flying;
                  p.onUpdateAbilities();
                  return p.teleportTo(
                     p.level().getServer().getLevel(this.homeDimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true
                  );
               }
            );
         }
      );
      script.done(GAME, 0.25F);
   }

   private void equip(ClientAudit.Script script, CloverGrimoireItem item) {
      String id = item.book().id();
      script.action("equip_" + id, GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
         return null;
      }));
      script.waitFor(
         id + "_equipped", GAME, 0.25F, 8.0F, mc -> mc.player.getMainHandItem().is(item) && !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem())
      );
   }

   private void cast(ClientAudit.Script script, CloverGrimoireItem item, GrimoireAuraMotionScenario.View angle, boolean transformed, String label) {
      String move = item.book().move().id();
      script.action(label + "_cast", GAME, 0.0F, (mc, s) -> {
         CloverMoveDef.Layer layer = CloverMoveDef.load(move).layers().stream().filter(l -> l.kind().equals("bookAura")).findFirst().orElseThrow();
         this.begin(mc, angle, true, transformed, layer.element(), label);
         HageQa.castPage(mc, move);
      });
      script.waitFor(
         label + "_moving_charge",
         GAME,
         0.0F,
         7.0F,
         mc -> this.measurement.frames >= 4 && this.measurement.travel > 0.35 && this.measurement.peakStrength >= (transformed ? 0.8 : 0.45)
      );
      script.capture(label + "_casting", GAME, 0.0F);
      script.waitFor(
         label + "_release",
         GAME,
         0.3F,
         14.0F,
         mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null && !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem())
      );
      script.action(label + "_registered", GAME, 0.0F, (mc, s) -> this.finish(s, label));
   }

   private static ClientModes.Mode mode(Minecraft mc) {
      return ClientModes.get(mc.player.getId(), mc.level.getGameTime());
   }

   private static boolean held(Minecraft mc) {
      ClientModes.Mode m = mode(mc);
      return m != null && m.phase(mc.level.getGameTime()) == ClientModes.Phase.HELD;
   }

   private void begin(Minecraft mc, GrimoireAuraMotionScenario.View angle, boolean casting, boolean transformed, String element, String label) {
      this.view = angle;
      mc.options.setCameraType(this.view == GrimoireAuraMotionScenario.View.FIRST ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
      this.measurement = new GrimoireAuraMotionScenario.Measure(element, casting, transformed, label);
   }

   private void finish(ClientAudit.Script audit, String label) {
      GrimoireAuraMotionScenario.Measure m = this.measurement;
      String detail = String.format(
         Locale.ROOT,
         "%d moving frames, %.2f blocks, %.1f degrees turned, %.4f px maximum cover/rim error, %.2f px with unbobbed camera. %d ray intersections, %.4f px maximum error, %.2f px with eye at zero. Peak strength %.2f",
         m.frames,
         m.travel,
         m.turn,
         m.error,
         m.unbobbedError,
         m.rays,
         m.rayError,
         m.zeroEyeError,
         m.peakStrength
      );
      HageQa.result(
         audit,
         label + "_registration",
         m.frames >= 4
            && m.travel > 0.35
            && m.turn > 2.0
            && m.error < 0.8
            && m.unbobbedError > 1.0
            && m.rays >= 4
            && m.rayError < 0.8
            && m.zeroEyeError > 1.0
            && !m.lostForm
            && (!m.transformed || !m.casting || m.observedSpellCharge),
         detail
      );
      this.measurement = null;
   }

   private void run(Pre event) {
      Minecraft mc = Minecraft.getInstance();
      if (this.running && mc.player != null) {
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
         mc.player.setSprinting(true);
         mc.player.setYRot(mc.player.getYRot() + 3.0F);
      }
   }

   private void look(ComputeCameraAngles event) {
      if (this.running) {
         if (this.view == GrimoireAuraMotionScenario.View.SIDE) {
            event.setYaw(event.getYaw() - 75.0F);
         }

         if (this.view == GrimoireAuraMotionScenario.View.FIRST && this.eyeToBook.lengthSqr() > 0.001) {
            event.setYaw((float)Math.toDegrees(Math.atan2(-this.eyeToBook.x, this.eyeToBook.z)));
            event.setPitch((float)(-Math.toDegrees(Math.atan2(this.eyeToBook.y, this.eyeToBook.horizontalDistance()))));
         }
      }
   }

   private void sample(AfterLevel event) {
      CloverBookInk.Mesh mesh = this.bookMesh;
      this.bookMesh = null;
      Minecraft mc = Minecraft.getInstance();
      GrimoireAuraMotionScenario.Measure m = this.measurement;
      if (m != null && mesh != null && mc.player != null) {
         if (m.transformed && (!held(mc) || mode(mc).state().startTick() != this.diveStart)) {
            m.lostForm = true;
         }

         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (!m.casting
            || cast != null && mc.player.getMainHandItem().getItem() instanceof CloverGrimoireItem item && item.book().move().id().equals(cast.moveId())) {
            CloverBookAuraPose aura = CloverBookAura.lastDrawn(mc.player.getId());
            Matrix4fc clip = CloverBookAura.lastClip(mc.player.getId());
            Vector3fc eye = CloverBookAura.lastRayEye(mc.player.getId());
            if (aura != null
               && clip != null
               && eye != null
               && aura.firstPerson() == (this.view == GrimoireAuraMotionScenario.View.FIRST)
               && m.element.equals(aura.element())) {
               if (!(mc.player.getDeltaMovement().horizontalDistance() < 0.04) && mc.player.isSprinting()) {
                  CameraRenderState cameraState = event.getLevelRenderState().cameraRenderState;
                  Matrix4f cleanView = mc.gameRenderer.mainCamera().getViewRotationMatrix(new Matrix4f());
                  Matrix4f expected = walkingProjection(cameraState).mul(cleanView);
                  Matrix4f raw = new Matrix4f(cameraState.projectionMatrix).mul(cleanView);
                  Matrix4f inverse = new Matrix4f(clip).invert();
                  RenderTarget target = mc.gameRenderer.mainRenderTarget();
                  Vector3f[] roots = boardRoots(mesh, aura.surfaces());
                  double frameBob = 0.0;
                  int samples = 0;

                  for (int i = 0; i < roots.length; i++) {
                     Vector3f root = roots[i];
                     if (root != null) {
                        Vector2f pixel = pixel(expected, root, target.width, target.height);
                        if (!(pixel.x < 0.0F) && !(pixel.x > target.width) && !(pixel.y < 0.0F) && !(pixel.y > target.height)) {
                           Vector3f rim = aura.surfaces().get(i / 4).get(i % 4);
                           m.error = Math.max(m.error, (double)pixel.distance(pixel(clip, rim, target.width, target.height)));
                           frameBob = Math.max(frameBob, (double)pixel.distance(pixel(raw, root, target.width, target.height)));
                           samples++;
                        }
                     }
                  }

                  if (samples >= 4) {
                     m.unbobbedError = Math.max(m.unbobbedError, frameBob);

                     for (int board = 0; board < 2; board++) {
                        Vector3f top = roots[board * 4];
                        Vector3f fore = roots[board * 4 + 1];
                        Vector3f bottom = roots[board * 4 + 3];
                        if (top != null && fore != null && bottom != null) {
                           Vector3f middle = new Vector3f(fore).lerp(bottom, 0.5F);
                           Vector3f normal = new Vector3f(fore).sub(top).cross(new Vector3f(bottom).sub(top)).normalize();
                           Vector3f ndc = expected.transformProject(new Vector3f(middle));
                           if (!(Math.abs(ndc.x) > 1.0F) && !(Math.abs(ndc.y) > 1.0F)) {
                              Vector3f through = inverse.transformProject(new Vector3f(ndc.x, ndc.y, 0.5F));
                              Vector3f correct = intersect(eye, through, middle, normal);
                              Vector3f previous = intersect(new Vector3f(), through, middle, normal);
                              if (correct != null && previous != null) {
                                 Vector2f physical = pixel(expected, middle, target.width, target.height);
                                 m.rayError = Math.max(m.rayError, (double)physical.distance(pixel(expected, correct, target.width, target.height)));
                                 m.zeroEyeError = Math.max(m.zeroEyeError, (double)physical.distance(pixel(expected, previous, target.width, target.height)));
                                 m.rays++;
                              }
                           }
                        }
                     }

                     if (m.label.equals("yuno") || m.label.equals("dive_first")) {
                        this.probe(mc, m.label, mesh, expected, target.width, target.height, aura.strength(), frameBob);
                     }

                     m.frames++;
                     m.peakStrength = Math.max(m.peakStrength, aura.strength());
                     if (m.casting && m.transformed && aura.strength() > 0.8 && aura.chargeTick() < aura.tick() - 20.0F) {
                        m.observedSpellCharge = true;
                     }

                     Vec3 pos = mc.player.position();
                     if (m.position != null) {
                        m.travel = m.travel + pos.subtract(m.position).horizontalDistance();
                        m.turn = m.turn + Math.abs(Mth.wrapDegrees(mc.player.getYRot() - m.yaw));
                     }

                     m.position = pos;
                     m.yaw = mc.player.getYRot();
                  }
               }
            }
         }
      }
   }

   private static Vector3f intersect(Vector3fc eye, Vector3f through, Vector3f point, Vector3f normal) {
      Vector3f ray = new Vector3f(through).sub(eye).normalize();
      float slope = ray.dot(normal);
      if (Math.abs(slope) < 0.15F) {
         return null;
      } else {
         float distance = new Vector3f(point).sub(eye).dot(normal) / slope;
         return distance > 0.0F ? new Vector3f(eye).fma(distance, ray) : null;
      }
   }

   private void probe(Minecraft mc, String label, CloverBookInk.Mesh mesh, Matrix4fc expected, int width, int height, float strength, double frameBob) {
      GrimoireAuraPixels.Pair active = this.pixels.get(label);
      if (active != null) {
         if (active.drew && active.silhouette == null) {
            active.silhouette = GrimoireAuraPixels.silhouette(mesh, expected, width, height);
         }
      } else if (!(strength < 0.52) && !(frameBob < 4.0)) {
         GrimoireAuraPixels.Pair pair = new GrimoireAuraPixels.Pair();
         this.pixels.put(label, pair);
         CloverBookAura.probePixels(mc.player.getId(), () -> this.image(mc, label + "_before", pair), () -> {
            pair.drew = true;
            this.image(mc, label + "_after", pair);
         });
      }
   }

   private void image(Minecraft mc, String name, GrimoireAuraPixels.Pair pair) {
      Screenshot.grab(this.audit.output().toFile(), name + ".png", mc.gameRenderer.mainRenderTarget(), 1, msg -> mc.execute(() -> pair.written++));
   }

   private static Matrix4f walkingProjection(CameraRenderState camera) {
      CameraEntityRenderState entity = camera.entityRenderState;
      PoseStack bob = new PoseStack();
      if (entity.isPlayer) {
         float phase = entity.backwardsInterpolatedWalkDistance * (float) Math.PI;
         float amount = entity.bob;
         bob.translate(Mth.sin(phase) * amount * 0.5F, -Math.abs(Mth.cos(phase) * amount), 0.0F);
         bob.mulPose(Axis.ZP.rotationDegrees(Mth.sin(phase) * amount * 3.0F));
         bob.mulPose(Axis.XP.rotationDegrees(Math.abs(Mth.cos(phase - 0.2F) * amount) * 5.0F));
      }

      return new Matrix4f(camera.projectionMatrix).mul(bob.last().pose());
   }

   private static Vector2f pixel(Matrix4fc matrix, Vector3f pos, int width, int height) {
      Vector4f p = matrix.transform(new Vector4f(pos, 1.0F));
      return new Vector2f((p.x / p.w + 1.0F) * width * 0.5F, (1.0F - p.y / p.w) * height * 0.5F);
   }

   private static Vector3f[] boardRoots(CloverBookInk.Mesh mesh, List<List<Vector3f>> surfaces) {
      float[] data = mesh.data();
      Vector3f[] roots = new Vector3f[8];
      int[] counts = new int[8];

      for (int v = 0; v < mesh.vertices(); v += 4) {
         int at = v * 6;
         float minU = 32.0F * Math.min(data[at + 3], data[at + 15]);
         float minV = 16.0F * Math.min(data[at + 4], data[at + 16]);
         float w = 32.0F * Math.abs(data[at + 3] - data[at + 15]);
         float h = 16.0F * Math.abs(data[at + 4] - data[at + 16]);
         if (!(w < 4.5) && !(h < 6.5) && !(Math.abs(minV) > 0.01)) {
            int island = Math.round(minU / w);
            if (island >= 0 && island <= 3 && !(Math.abs(minU / w - island) > 0.01)) {
               int board = island != 0 && island != 2 ? 0 : 1;

               for (int i = 0; i < 4; i++) {
                  Vector3f corner = surfaces.get(board).get(i);
                  Vector3f nearest = new Vector3f();
                  float distance = Float.POSITIVE_INFINITY;

                  for (int j = 0; j < 4; j++) {
                     int k = at + j * 6;
                     float d = corner.distanceSquared(data[k], data[k + 1], data[k + 2]);
                     if (d < distance) {
                        distance = d;
                        nearest.set(data[k], data[k + 1], data[k + 2]);
                     }
                  }

                  int k = board * 4 + i;
                  if (roots[k] == null) {
                     roots[k] = new Vector3f();
                  }

                  roots[k].add(nearest);
                  counts[k]++;
               }
            }
         }
      }

      for (int k = 0; k < 8; k++) {
         if (counts[k] == 2) {
            roots[k].mul(0.5F);
         } else {
            roots[k] = null;
         }
      }

      return roots;
   }

   private static final class Measure {
      final String element;
      final String label;
      final boolean casting;
      final boolean transformed;
      Vec3 position;
      float yaw;
      float peakStrength;
      int frames;
      int rays;
      double travel;
      double turn;
      double error;
      double unbobbedError;
      double rayError;
      double zeroEyeError;
      boolean lostForm;
      boolean observedSpellCharge;

      Measure(String element, boolean casting, boolean transformed, String label) {
         this.element = element;
         this.casting = casting;
         this.transformed = transformed;
         this.label = label;
      }
   }

   private static enum View {
      FIRST,
      BACK,
      SIDE;
   }
}
