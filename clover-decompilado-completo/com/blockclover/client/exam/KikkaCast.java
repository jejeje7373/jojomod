package com.blockclover.client.exam;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.ceremony.CeremonyPortraits;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.character.SceneNpcMotion;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class KikkaCast {
   private static CompletableFuture<KikkaCastData.Extras> extrasFuture;
   private static final List<CompletableFuture<KikkaCastData.Rig>> rigs = new ArrayList<>();
   private static int uploaded;
   private static int people;
   private static int articulatedPeople;
   private static int crowdPeople;
   private static boolean drewArena;
   private static KikkaCastData.Extras extras;
   private static Matrix4f[][] trackPoses;
   private static Matrix4f[][] crowdPoses;
   private static final float[][] BASE_ANGLES = new float[11][3];
   private static final float[] CROWD_MATRIX = new float[16];
   private static final Set<CloverAppearance> warmed = new HashSet<>();
   private static final Set<CloverAppearance> warmedCrowd = new HashSet<>();
   private static final Vector3f FIELD_LIGHT = new Vector3f(1.045F, 1.015F, 0.97F);
   private static final Vector3f STREET_LIGHT = new Vector3f(1.03F, 1.0F, 0.96F);

   private KikkaCast() {
   }

   public static void register(RegisterRenderPipelinesEvent event) {
      KikkaCaptains.register(event);
      KikkaShadows.register(event);
   }

   public static int lastPeople() {
      return people;
   }

   public static int lastArticulatedPeople() {
      return articulatedPeople;
   }

   public static int lastCrowdPeople() {
      return crowdPeople;
   }

   public static boolean lastCue(String clip) {
      return drewArena && KikkaCaptains.lastCue(clip);
   }

   public static boolean prepare() {
      Minecraft mc = Minecraft.getInstance();
      ResourceManager resources = mc.getResourceManager();
      if (extrasFuture == null) {
         extrasFuture = CompletableFuture.supplyAsync(() -> {
            SceneNpcMotion.preload();

            try {
               return KikkaCastData.extras(resources);
            } catch (IOException var2x) {
               throw new UncheckedIOException(var2x);
            }
         });
      }

      if (!extrasFuture.isDone()) {
         return false;
      } else {
         extras = extrasFuture.join();
         if (trackPoses == null) {
            trackPoses = palettes(extras.tracks().size());
            crowdPoses = palettes(extras.catalog().crowd().length);
         }

         boolean arena = "arena".equals(ClientKikka.scene());
         if (arena && rigs.isEmpty() && uploaded == 0) {
            for (KikkaCastData.Captain[] group : List.of(extras.catalog().captains(), extras.catalog().cueRigs())) {
               for (KikkaCastData.Captain c : group) {
                  rigs.add(CompletableFuture.supplyAsync(() -> {
                     try {
                        return KikkaCastData.rig(resources, c);
                     } catch (IOException var3) {
                        throw new UncheckedIOException(var3);
                     }
                  }));
               }
            }
         }

         if (arena && uploaded < rigs.size() && rigs.get(uploaded).isDone()) {
            KikkaCaptains.upload(rigs.get(uploaded).join());
            rigs.set(uploaded++, null);
         }

         boolean ready = true;

         for (KikkaCastData.Extra e : extras.tracks()) {
            if (e.track().stage().equals(ClientKikka.scene())) {
               ready &= warm(look(e), false);
            }
         }

         if (arena) {
            for (CloverAppearance appearance : extras.crowdLooks()) {
               ready &= warm(appearance, true);
            }
         }

         return ready && (!arena || uploaded == rigs.size());
      }
   }

   private static CloverAppearance look(KikkaCastData.Extra extra) {
      return extra.appearance() != null ? extra.appearance() : ClientAppearances.effective(Minecraft.getInstance().player.getUUID());
   }

   private static boolean warm(CloverAppearance look, boolean crowd) {
      Set<CloverAppearance> cache = crowd ? warmedCrowd : warmed;
      if (cache.contains(look)) {
         return true;
      } else if (!CharacterRenderer.visitStoryPortrait(look, crowd ? CeremonyPortraits::warmCrowd : CeremonyPortraits::warm)) {
         return false;
      } else {
         cache.add(look);
         return true;
      }
   }

   public static void draw(boolean arena, double seconds, Matrix4f clip, Vec3 eye) {
      people = 0;
      articulatedPeople = 0;
      crowdPeople = 0;
      drewArena = arena;
      if (extras != null) {
         FrustumIntersection frustum = new FrustumIntersection(clip);
         KikkaShadows shadows = new KikkaShadows(clip);
         if (arena) {
            people = KikkaCaptains.draw(seconds, clip, eye, frustum);

            for (KikkaCastData.Captain c : extras.catalog().captains()) {
               double step = Math.clamp((seconds - 32.45) / 2.25, 0.0, 1.0);
               double x = c.origin()[0] - eye.x - (c.id().equals("william") ? 0.85 * step * step * (3.0 - 2.0 * step) : 0.0);
               double y = c.origin()[1] - eye.y;
               double z = c.origin()[2] - eye.z;
               if (visible(frustum, x, y, z)) {
                  shadows.add(x, y, z);
               }
            }
         }

         CeremonyPortraits portraits = new CeremonyPortraits(clip);

         for (int index = 0; index < extras.tracks().size(); index++) {
            KikkaCastData.Extra e = extras.tracks().get(index);
            if ("arena".equals(e.track().stage()) == arena) {
               KikkaCastData.Track track = e.track();
               float[] values = e.values();
               double time = Math.clamp(seconds * 20.0, 0.0, (double)(track.frames() - 1));
               int stride = 41;
               int a = (int)time * stride;
               int b = Math.min((int)time + 1, track.frames() - 1) * stride;
               float f = (float)(time - (int)time);
               double x = track.origin()[0] + lerp(values, a, b, 0, f) - eye.x;
               double y = track.origin()[1] + lerp(values, a, b, 1, f) - eye.y;
               double z = track.origin()[2] + lerp(values, a, b, 2, f) - eye.z;
               if (visible(frustum, x, y, z) && (arena || e.appearance() == null || !(Math.abs(x) >= 125.0) && !(eye.y >= 182.0))) {
                  if (arena) {
                     shadows.add(x, y, z);
                  }

                  trackPalette(trackPoses[index], values, a, b, f);
                  submit(portraits, look(e), x, y, z, lerp(values, a, b, 3, f), 1.0F, trackPoses[index], arena ? FIELD_LIGHT : STREET_LIGHT, false);
               }
            }
         }

         if (arena) {
            for (int indexx = 0; indexx < extras.catalog().crowd().length; indexx++) {
               KikkaCastData.Applicant a = extras.catalog().crowd()[indexx];
               double x = a.x() - eye.x;
               double y = 125.0 - eye.y;
               double z = a.z() - eye.z;
               if (visible(frustum, x, y, z)) {
                  shadows.add(x, y, z);
                  double anticip = Math.clamp((seconds - a.phase() * 0.06) / 2.8, 0.0, 1.0);
                  float yaw = (float)((-Math.PI / 2) + a.turn() * (1.0 - anticip * 0.68));
                  crowdPalette(crowdPoses[indexx], seconds + a.phase());
                  submit(portraits, extras.crowdLooks().get(a.variant()), x, y, z, yaw, a.scale(), crowdPoses[indexx], FIELD_LIGHT, true);
               }
            }
         }

         shadows.draw();
         portraits.draw();
      }
   }

   private static boolean visible(FrustumIntersection frustum, double x, double y, double z) {
      return frustum.testSphere((float)x, (float)y + 1.0F, (float)z, 1.8F);
   }

   private static float lerp(float[] values, int a, int b, int i, float f) {
      return values[a + i] + (values[b + i] - values[a + i]) * f;
   }

   private static Matrix4f[][] palettes(int count) {
      Matrix4f[][] poses = new Matrix4f[count][16];

      for (Matrix4f[] pose : poses) {
         for (int i = 0; i < pose.length; i++) {
            pose[i] = new Matrix4f();
         }
      }

      return poses;
   }

   private static void trackPalette(Matrix4f[] pose, float[] data, int a, int b, float fraction) {
      for (int bone = 0; bone < BASE_ANGLES.length; bone++) {
         for (int axis = 0; axis < 3; axis++) {
            BASE_ANGLES[bone][axis] = lerp(data, a, b, 8 + 3 * bone + axis, fraction);
         }
      }

      int first = (int)data[a + 4];
      int next = (int)data[b + 4];
      int clip = first >= 0 ? first : next;
      String id = clip >= 0 ? extras.catalog().clips().get(clip) : null;
      double time;
      if (a != b && fraction != 0.0F) {
         if (first == next && data[b + 5] >= data[a + 5]) {
            time = lerp(data, a, b, 5, fraction);
         } else if (first < 0) {
            time = Math.max(0.0F, data[b + 5] - (1.0F - fraction) / 20.0F);
         } else {
            time = data[a + 5] + fraction / 20.0F;
            if (first == next && id != null) {
               time %= SceneNpcMotion.duration(id);
            }
         }
      } else {
         time = data[a + 5];
      }

      SceneNpcMotion.fillPalette(pose, id, time, lerp(data, a, b, 6, fraction), lerp(data, a, b, 7, fraction), BASE_ANGLES);
   }

   private static void crowdPalette(Matrix4f[] pose, double clock) {
      KikkaCastData.Catalog catalog = extras.catalog();
      double duration = catalog.crowdDuration();
      double t = clock % (duration - 0.55);
      double rate = (catalog.crowdFrames() - 1) / duration;
      double at = (t + 0.55) * rate;
      double wrap = Math.max(0.0, t - (duration - 1.1)) * rate;
      int a = (int)at * 256;
      int b = Math.min((int)at + 1, catalog.crowdFrames() - 1) * 256;
      int w = (int)wrap * 256;
      int z = Math.min((int)wrap + 1, catalog.crowdFrames() - 1) * 256;
      float atFraction = (float)(at - (int)at);
      float wrapFraction = (float)(wrap - (int)wrap);
      float blend = (float)Math.clamp((t - duration + 1.1) / 0.55, 0.0, 1.0);
      blend = blend * blend * (3.0F - 2.0F * blend);
      float[] input = extras.crowdPalette();

      for (int i = 0; i < 16; i++) {
         for (int j = 0; j < 16; j++) {
            int offset = 16 * i + j;
            float value = lerp(input, a, b, offset, atFraction);
            CROWD_MATRIX[j] = blend > 0.0F ? value + (lerp(input, w, z, offset, wrapFraction) - value) * blend : value;
         }

         pose[i].set(CROWD_MATRIX);
      }
   }

   private static void submit(
      CeremonyPortraits portraits,
      CloverAppearance appearance,
      double x,
      double y,
      double z,
      float yaw,
      float scale,
      Matrix4f[] pose,
      Vector3f light,
      boolean crowd
   ) {
      Matrix4f model = new Matrix4f().translation((float)x, (float)y, (float)z).rotateY(yaw).scale(scale);
      if (CharacterRenderer.visitStoryPortrait(appearance, (mesh, tex, overhead) -> {
         if (crowd) {
            portraits.addCrowd(mesh, tex, overhead, model, pose, light);
         } else {
            portraits.addArticulated(mesh, tex, overhead, model, pose, light);
         }
      })) {
         people++;
         articulatedPeople++;
         if (crowd) {
            crowdPeople++;
         }
      }
   }

   public static void close() {
      if (extrasFuture != null) {
         extrasFuture.cancel(false);
      }

      for (CompletableFuture<KikkaCastData.Rig> job : rigs) {
         if (job != null) {
            job.cancel(false);
         }
      }

      extrasFuture = null;
      extras = null;
      trackPoses = null;
      crowdPoses = null;
      rigs.clear();
      uploaded = 0;
      people = 0;
      articulatedPeople = 0;
      crowdPeople = 0;
      drewArena = false;
      warmed.clear();
      warmedCrowd.clear();
      KikkaCaptains.close();
      KikkaShadows.close();
   }
}
