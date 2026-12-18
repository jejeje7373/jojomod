package com.blockclover.client.ceremony;

import com.blockclover.BlockClover;
import com.blockclover.ceremony.CeremonySite;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.character.SceneNpcMotion;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.blockclover.worldgen.HageWorld;
import com.mojang.blaze3d.pipeline.RenderTarget;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent.Unload;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

public final class CeremonyVisuals {
   private static CeremonyVisualData data;
   private static final double TAU = Math.PI * 2;
   private static final Vec3 NOSE = new Vec3(0.0, 0.0, 1.0);
   private static final float MOUNT = (float)Math.atan2(CeremonySite.worldDirection(NOSE).x, CeremonySite.worldDirection(NOSE).z);
   private static int lastPeople;
   private static int lastBooks;
   private static int lastSparkles;
   private static final boolean AUDITING = Boolean.getBoolean("blockclover.clientAudit");
   private static final CeremonyVisuals.AuraBook[] auditBooks = new CeremonyVisuals.AuraBook[24];
   @Nullable
   private static Identifier lastHandoff;
   private static final String[] lastTakes = new String[25];
   private static final Matrix4f[][] castPalette = new Matrix4f[25][16];
   private static long entryTick;

   private CeremonyVisuals() {
   }

   public static void register(IEventBus bus) {
      bus.addListener(CeremonyGeometry::register);
      bus.addListener(CeremonyPortraits::register);
      bus.addListener(AddClientReloadListenersEvent.class, e -> e.addListener(BlockClover.id("ceremony_visuals"), (ResourceManagerReloadListener)m -> {
         CeremonyGeometry.close();
         CeremonyPortraits.close();

         try {
            data = new CeremonyVisualData(m);
         } catch (IOException var2) {
            throw new UncheckedIOException(var2);
         }
      }));
      NeoForge.EVENT_BUS.addListener(CeremonyVisuals::warmCast);
      NeoForge.EVENT_BUS.addListener(CeremonyVisuals::render);
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, e -> {
         CeremonyGeometry.close();
         CeremonyPortraits.close();
      });
      NeoForge.EVENT_BUS.addListener(Unload.class, e -> {
         if (e.getLevel().isClientSide()) {
            CeremonyGeometry.close();
            CeremonyPortraits.close();
         }
      });
   }

   @Nullable
   public static CeremonyVisuals.AuraBook auraBook(int index) {
      return auditBooks[index];
   }

   public static int auraId(int index) {
      return Integer.MIN_VALUE + index;
   }

   public static int lastCastCount() {
      return lastPeople;
   }

   public static int lastBookCount() {
      return lastBooks;
   }

   public static int lastSparkleCount() {
      return lastSparkles;
   }

   public static void probeSparkles(Runnable before, Runnable after) {
      if (AUDITING) {
         CeremonyGeometry.sparkleProbe = new CeremonyGeometry.SparkleProbe(before, after);
      }
   }

   @Nullable
   public static Identifier lastHandoff() {
      return lastHandoff;
   }

   public static String lastTake(int actor) {
      return lastTakes[actor] == null ? "" : lastTakes[actor];
   }

   public static Vec3 personalPosition(double seconds, int leaf, Vec3 feet, double yaw) {
      return data == null ? feet.add(0.0, 1.2, 0.0) : data.bookPosition(data.clips.get("leaf" + leaf).at(seconds), 23, feet, yaw);
   }

   private static boolean visible(float partial) {
      Minecraft mc = Minecraft.getInstance();
      return data != null
            && mc.player != null
            && mc.level != null
            && mc.level.dimension() == HageWorld.LEVEL
            && !(ClientCeremony.cohortOpacity(partial) <= 0.0F)
         ? ClientCeremony.active() || ClientCeremony.inHall() || ClientCeremony.completed() && mc.player.position().distanceToSqr(CeremonySite.MARK) < 2304.0
         : false;
   }

   private static double smooth(double lo, double hi, double t) {
      double a = Math.clamp((t - lo) / (hi - lo), 0.0, 1.0);
      return a * a * (3.0 - 2.0 * a);
   }

   private static double wrap(double a) {
      return Math.atan2(Math.sin(a), Math.cos(a));
   }

   private static CeremonyVisualData.Sample castSample(float partial) {
      CeremonyVisualData.Clip clip = data.clips.get("leaf" + ClientCeremony.leaf());
      if (ClientCeremony.active()) {
         return clip.at(ClientCeremony.seconds(partial));
      } else {
         double anticipate = ClientCeremony.anticipation(partial);
         String phase = ClientCeremony.completed()
            ? "complete" + ClientCeremony.leaf()
            : (anticipate > 0.0 ? "anticipation" : (ClientCeremony.conversing() ? "conversation" : "walk"));
         CeremonyVisualData.Clip live = data.clips.get(phase);
         double clock = ((float)Minecraft.getInstance().level.getGameTime() + partial) * 0.05;
         double cycle = clock % (2.0 * live.seconds());
         return live.at(anticipate > 0.0 ? anticipate : Math.min(cycle, 2.0 * live.seconds() - cycle));
      }
   }

   private static void warmCast(Post event) {
      Minecraft mc = Minecraft.getInstance();
      if (!ClientCeremony.inHall()) {
         entryTick = -1L;
      } else if (entryTick < 0L) {
         entryTick = mc.level.getGameTime();
      }

      if (data != null
         && mc.player != null
         && mc.level != null
         && mc.level.dimension() == HageWorld.LEVEL
         && !(ClientCeremony.cohortOpacity(0.0F) <= 0.0F)
         && mc.player.tickCount % 20 == 0
         && !(mc.player.position().distanceToSqr(CeremonySite.TALKER) > 2304.0)) {
         for (int i = 1; i < 25; i++) {
            CharacterRenderer.visitStoryPortrait(data.cast.get(i), CeremonyPortraits::warm);
         }
      }
   }

   private static void submitCast(AfterLevel event, CeremonyPortraits portraits) {
      lastPeople = 0;
      Arrays.fill(lastTakes, null);
      Minecraft mc = Minecraft.getInstance();
      float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      CeremonyVisualData.Sample frame = castSample(partial);
      boolean active = ClientCeremony.active();
      boolean done = ClientCeremony.completed();
      Vec3 feet = ClientCeremony.localPlayerFeet();
      Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
      double playerYaw = ClientCeremony.localPlayerYaw();
      CeremonyCastMotion.Phase phase = active
         ? CeremonyCastMotion.Phase.FILM
         : (
            done
               ? CeremonyCastMotion.Phase.COMPLETE
               : (
                  ClientCeremony.anticipation(partial) > 0.0
                     ? CeremonyCastMotion.Phase.ANTICIPATION
                     : (ClientCeremony.conversing() ? CeremonyCastMotion.Phase.CONVERSATION : CeremonyCastMotion.Phase.WALK)
               )
         );
      double tick = (float)mc.level.getGameTime() + partial;
      double shot = ClientCeremony.seconds(partial);
      double castClock = entryTick < 0L ? shot : Math.max(0.0, (tick - entryTick) * 0.05);
      double talk = ClientCeremony.conversing() ? (tick - ClientCeremony.state().talkTick()) * 0.05 : 0.0;

      for (int i = 0; i < 25; i++) {
         if (i != 0 || ClientCeremony.showPlayer()) {
            int k = i * 25;
            Vec3 local = frame.point(k);
            if (i == 0) {
               local = feet;
            } else if (active && CeremonyDirector.crowdsLens(ClientCeremony.currentFrame(), local)) {
               continue;
            }

            float[] angles = new float[18];

            for (int j = 0; j < 18; j++) {
               angles[j] = frame.get(k + 4 + j);
            }

            double yaw = i == 0 ? playerYaw : frame.get(k + 3);
            if (i == 0) {
               double t = ClientCeremony.seconds(partial);
               double receipt = data.personal.get(ClientCeremony.leaf() - 3).receipt();
               double wait = ClientCeremony.leaf() > 3
                  ? smooth(23.45, 24.47, t)
                     * (
                        1.0
                           - smooth(data.personal.get(ClientCeremony.leaf() - 3).begin() + 0.16, data.personal.get(ClientCeremony.leaf() - 3).begin() + 0.95, t)
                     )
                  : 0.0;
               angles[1] = (float)Math.clamp(angles[1] + wrap(playerYaw) * 0.83 * (1.0 - wait) * (1.0 - smooth(receipt - 1.2, receipt + 0.25, t)), -0.96, 0.96);
            } else if (i == 2 && !active && !done && ClientCeremony.anticipation(partial) <= 0.0) {
               double interest = Math.clamp((10.0 - Math.hypot(local.x - feet.x, local.z - feet.z)) / 4.0, 0.0, 1.0);
               yaw = -0.66 + wrap(Math.atan2(local.x - feet.x, local.z - feet.z) + 0.66) * interest;
               angles[1] *= 1.0F - (float)interest;
            }

            Matrix4f model = model(local, camera).rotateY((float)yaw);
            CeremonyCastMotion.Cue cue = data.actors.cue(i, phase, ClientCeremony.leaf(), shot, castClock, talk);
            Matrix4f[] palette = castPalette[i];
            SceneNpcMotion.fillPalette(
               palette, cue.weight() > 0.0F ? cue.id() : null, cue.seconds(), cue.weight(), cue.headWeight(), CeremonyCastMotion.base(angles, i, castClock)
            );
            Vector3f level = new Vector3f(frame.get(k + 22), frame.get(k + 23), frame.get(k + 24));
            if (CharacterRenderer.visitStoryPortrait(
               i == 0 ? ClientAppearances.effective(mc.player.getUUID()) : data.cast.get(i),
               (mesh, atlas, overhead) -> portraits.addArticulated(mesh, atlas, overhead, model, palette, level)
            )) {
               lastPeople++;
               if (cue.weight() > 0.0F) {
                  lastTakes[i] = cue.id();
               }
            }
         }
      }
   }

   private static Matrix4f model(Vec3 local, Vec3 camera) {
      Vec3 p = CeremonySite.toWorld(local).subtract(camera);
      return new Matrix4f().translation((float)p.x, (float)p.y, (float)p.z).rotateY(MOUNT);
   }

   private static void render(AfterLevel event) {
      lastPeople = 0;
      lastBooks = 0;
      if (AUDITING) {
         Arrays.fill(auditBooks, null);
      }

      lastSparkles = 0;
      Minecraft mc = Minecraft.getInstance();
      float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      if (visible(partial)) {
         float opacity = ClientCeremony.cohortOpacity(partial);
         int leaf = ClientCeremony.leaf();
         boolean active = ClientCeremony.active();
         CeremonyVisualData.Clip clip = data.clips.get("leaf" + leaf);
         double t = active ? ClientCeremony.seconds(partial) : (ClientCeremony.completed() ? clip.seconds() : 0.0);
         CeremonyVisualData.Sample sample = clip.at(t);
         Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
         CeremonyGeometry geometry = new CeremonyGeometry(event, data);
         CeremonyPortraits portraits = new CeremonyPortraits(new Matrix4f(CloverBookViewProjection.worldProjection()).mul(event.getModelViewMatrix()));
         portraits.fade(1.0F - opacity);
         if (active && leaf > 3) {
            CeremonyVisualData.Personal ending = data.personal.get(leaf - 3);
            Vec3 book = data.bookPosition(sample, 23, ClientCeremony.localPlayerFeet(), ClientCeremony.localPlayerYaw());
            portraits.light(CeremonySite.toWorld(book).subtract(camera), leaf, revealPower(t, leaf, ending));
         }

         submitCast(event, portraits);
         portraits.draw();
         Vec3 feet = ClientCeremony.localPlayerFeet();
         double yaw = ClientCeremony.localPlayerYaw();
         Vec3 master = sample.point(25);

         for (int i = 0; i < 25; i++) {
            if ((i != 0 || active && ClientCeremony.showPlayer()) && (i != 1 || !(master.y > 8.01))) {
               Vec3 foot = i == 0 ? feet : sample.point(i * 25);
               if (i <= 0 || !active || !CeremonyDirector.crowdsLens(ClientCeremony.currentFrame(), foot)) {
                  geometry.add(
                     CeremonyGeometry.Material.SHADOW,
                     "plane",
                     model(foot.add(0.0, 0.017, 0.0), camera).rotateY(i == 0 ? (float)yaw : sample.get(i * 25 + 3)).scale(1.18F, 1.0F, 0.9F)
                  );
               }
            }
         }

         float size = (float)Math.clamp((master.y - 8.0) / 2.9, 0.0, 1.0);
         if (size > 0.01F) {
            Matrix4f m = model(master.add(0.0, -0.005, 0.0), camera).rotateY(0.23F).scale(size);
            CeremonyGeometry.Draw platform = geometry.add(CeremonyGeometry.Material.SOLID, "platform", m);
            platform.map = platform.foil = CeremonyVisualData.texture("platform");
            platform.state.z = -1.0F;
            CeremonyGeometry.Draw glow = geometry.add(
               CeremonyGeometry.Material.HALO, "plane", new Matrix4f(m).translate(0.0F, -0.12F, 0.0F).scale(3.225F, 1.0F, 3.225F)
            );
            glow.state.z = -1.0F;
         }

         if (active || ClientCeremony.completed()) {
            for (int ix = 0; ix < 24; ix++) {
               boolean hero = ix == 23;
               CeremonyVisualData.Personal ending = data.personal.get(leaf - 3);
               double begin = hero ? ending.begin() : data.starts[ix];
               if (!(t < begin) && (!hero || active)) {
                  CeremonyVisualData.Binding b = hero ? data.handoff(leaf, ClientCeremony.book()) : data.bindings.get(ix);
                  if (hero) {
                     lastHandoff = b.art();
                  }

                  int k = 625 + ix * 8;
                  Vec3 point = data.bookPosition(sample, ix, feet, yaw);
                  float facing = sample.get(k + 3);
                  float opened = sample.get(k + 6);
                  float glow = sample.get(k + 7);
                  if (hero) {
                     double base = -0.61;
                     double spin = ending.flightYaw();
                     double target = yaw + base + (Math.PI * 2) * Math.round((spin - yaw - base) / (Math.PI * 2));
                     double canonical = base + (Math.PI * 2) * Math.round((spin - base) / (Math.PI * 2));
                     facing += (float)((target - canonical) * smooth(ending.receipt() - 0.95, ending.receipt(), t));
                  }

                  Matrix4f m = model(point, camera).rotateYXZ(facing, sample.get(k + 4), sample.get(k + 5));
                  int frame = Math.min(b.count(), (int)(opened * b.count()));
                  CeremonyGeometry.Draw surface = geometry.add(CeremonyGeometry.Material.SOLID, data.meshes.get(b.start() + frame), m);
                  surface.state.set((float)t, glow, hero ? leaf : 0.0F, 0.0F);
                  surface.map = b.art();
                  surface.foil = b.foil();
                  surface.dye.set(b.color(), 0.0F);
                  surface.paper.set(b.leatherLuma(), b.foilLuma(), 0.5F, 0.0F);
                  float beat = (float)(t - ending.receipt());
                  surface.lighting.set(opened * b.count() - frame, (float)(smooth(-0.46, -0.025, beat) * (1.0 - smooth(0.09, 0.84, beat))), 0.0F, 0.0F);
                  CeremonyBookLight.submit(data, b, frame, surface.lighting.x, m, auraId(ix), glow * opacity, (float)((t - begin) * 20.0 + ix * 3.7), hero);
                  if (AUDITING) {
                     CeremonyCastMotion.Role role = data.recipients.get(hero ? leaf + 20 : ix);
                     auditBooks[ix] = new CeremonyVisuals.AuraBook(
                        b.id(), b.element(), b.foilOnly(), glow, CeremonySite.toWorld(point), t, role.role(), hero ? ending.receipt() : role.arrival()
                     );
                  }

                  if (hero && leaf > 3) {
                     reveal(geometry, m, point, feet, yaw, camera, leaf, t, ending);
                  }

                  lastBooks++;
               }
            }
         }

         if (active) {
            CeremonyGeometry.Draw sparkles = geometry.add(CeremonyGeometry.Material.SPARKLES, "sparkles", model(Vec3.ZERO, camera));
            RenderTarget target = mc.gameRenderer.mainRenderTarget();
            sparkles.state.set((float)t, 0.0F, (float)data.personal.get(leaf - 3).receipt(), leaf == 5 ? 1.0F : 0.0F);
            sparkles.viewport.set(0.0F, target.height * sparkles.projection.m11() * 0.5F, target.width, target.height);
         }

         geometry.fade(1.0F - opacity);
         lastSparkles = geometry.flush();
      }
   }

   private static float revealPower(double time, int leaf, CeremonyVisualData.Personal ending) {
      double age = time - ending.receipt();
      double fade = 1.0 - smooth(0.54, 1.9, age);
      double light = leaf == 5
         ? (0.32 + 0.76 * smooth(-2.3, -0.12, age)) * fade
         : (0.22 + 0.54 * smooth(-2.15, -0.38, age) + 0.56 * smooth(-0.9, -0.19, age) * (1.0 - smooth(0.12, 0.8, age))) * fade;
      return (float)(light * smooth(ending.begin(), ending.begin() + 0.55, time));
   }

   private static void reveal(
      CeremonyGeometry g, Matrix4f book, Vec3 p, Vec3 feet, double yaw, Vec3 camera, int leaf, double time, CeremonyVisualData.Personal ending
   ) {
      double age = time - ending.receipt();
      float power = revealPower(time, leaf, ending);
      if (!(power <= 0.003F)) {
         float t = (float)time;
         float dark = leaf == 5 ? 1.0F : 0.0F;
         Matrix4f centered = model(p, camera);
         double distance = Math.hypot(p.x - feet.x, p.z - feet.z);
         float ground = (float)(power * (1.0 - smooth(0.7, 4.3, distance)) * (1.0 - smooth(1.5, 4.0, p.y - feet.y)));
         if (ground > 0.005F) {
            g.add(CeremonyGeometry.Material.POOL, "pool", model(new Vec3(p.x, feet.y + 0.014, p.z), camera)).state.set(t, ground, 0.0F, dark);
         }

         if (leaf == 4) {
            float flash = (float)(smooth(-0.8, -0.08, age) * (1.0 - smooth(0.13, 0.96, age)));
            if (flash > 0.003F) {
               g.add(CeremonyGeometry.Material.SCATTER, "scatter", centered).state.set(t, flash, 0.0F, 0.0F);
            }

            g.add(CeremonyGeometry.Material.SHAFTS, "shafts", new Matrix4f(centered).rotateY((float)(yaw + 0.06 * Math.sin(time * 0.63))))
               .state
               .set(t, power, 0.0F, 0.0F);
         } else {
            for (int i = 0; i < 3; i++) {
               CeremonyGeometry.Draw soot = g.add(
                  i == 0 ? CeremonyGeometry.Material.MIST : (i == 1 ? CeremonyGeometry.Material.SOOT : CeremonyGeometry.Material.FLARE),
                  i == 0 ? "soot_mist" : (i == 1 ? "soot_smoke" : "soot_flare"),
                  book
               );
               soot.state.set(t, power, i, 1.0F);
               soot.map = CeremonyVisualData.texture("field");
            }
         }

         CeremonyGeometry.Draw dust = g.add(CeremonyGeometry.Material.DUST, "dust", centered);
         RenderTarget target = Minecraft.getInstance().gameRenderer.mainRenderTarget();
         dust.state.set(t, power, 0.0F, dark);
         dust.viewport.set((float)(feet.y - p.y), target.height * dust.projection.m11() * 0.5F, target.width, target.height);
         double release = 1.0 - smooth(0.4, 1.9, age);
         float gold = leaf == 4 ? (float)(smooth(-2.65, -0.18, age) * release) : 0.0F;
         float soot = leaf == 5 ? (float)(smooth(-3.5, -0.8, age) * release) : 0.0F;
         if (gold + soot > 0.001F) {
            Vector4f projected = dust.projection.transform(dust.modelView.transform(new Vector4f(0.0F, 0.0F, 0.0F, 1.0F)));

            for (CeremonyGeometry.Material m : new CeremonyGeometry.Material[]{CeremonyGeometry.Material.DARK_GRADE, CeremonyGeometry.Material.LIGHT_GRADE}) {
               CeremonyGeometry.Draw grade = g.add(m, "plane", centered);
               grade.eye.set(0.5F + 0.5F * projected.x / projected.w, 0.5F + 0.5F * projected.y / projected.w, 0.0F, 0.0F);
               grade.viewport.x = (float)target.width / target.height;
               grade.state.set(t, gold, m == CeremonyGeometry.Material.DARK_GRADE ? 0.0F : 1.0F, soot);
            }
         }
      }
   }

   static {
      for (Matrix4f[] actor : castPalette) {
         Arrays.setAll(actor, i -> new Matrix4f());
      }

      entryTick = -1L;
   }

   public record AuraBook(String edition, String element, boolean foilOnly, float strength, Vec3 world, double seconds, String recipient, double receipt) {
   }
}
