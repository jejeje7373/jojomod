package com.blockclover.client.camera;

import com.blockclover.BlockClover;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.combat.ClientComboOne;
import com.blockclover.client.cutscene.ClientRevchiCutscene;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.ComboOneChain;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

public final class ComboOneCamera {
   static final ComboOneCamera.Sample NEUTRAL = new ComboOneCamera.Sample(-1.0, 1.0, 0.0, 0.0, 0.0);
   private static volatile ComboOneCamera.Sample last = NEUTRAL;
   private static float yawOffset;
   private static float pitchOffset;
   private static float worldFovDelta;
   private static float handFovDelta;
   private static double thirdPersonDisplacement;
   private static int projectionCalls;
   private static volatile ComboOneCamera.Track track = new ComboOneCamera.Track(new double[0], new double[0][], 0.0);
   private static final int FILTER_HZ = 120;
   private static final double FILTER_SIGMA = 0.055;
   private static final double GAIN = 0.13;
   private static final double FADE_SECONDS = 0.115;
   private static final double ZOOM_LIMIT = 0.035;
   private static final double RIGHT_LIMIT = 0.095;
   private static final double UP_LIMIT = 0.07;
   private static final double BACK_LIMIT = 0.18;

   private ComboOneCamera() {
   }

   static void register(IEventBus modBus) {
      modBus.addListener(
         event -> event.addListener(
            BlockClover.id("combo_one_camera"),
            (ResourceManagerReloadListener)resources -> {
               try {
                  try (BufferedReader reader = resources.openAsReader(BlockClover.id("animations/unreal/combo_1_camera.json"))) {
                     JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                     JsonArray frames = json.getAsJsonArray("frames");
                     JsonArray times = json.getAsJsonArray("times");
                     if (!"ue_great_sword_s2_combo_attack_01_all".equals(json.get("clip").getAsString())
                        || times.size() < 2
                        || frames.size() != times.size()
                        || times.get(0).getAsDouble() != 0.0
                        || Math.abs(times.get(times.size() - 1).getAsDouble() - 4.166666666666667) > 1.0E-8) {
                        throw new IllegalArgumentException("Combo 1 camera and pose clocks differ");
                     }

                     double[] seconds = new double[times.size()];
                     double[][] rows = new double[frames.size()][4];

                     for (int i = 0; i < rows.length; i++) {
                        seconds[i] = times.get(i).getAsDouble();
                        if (i > 0 && seconds[i] <= seconds[i - 1]) {
                           throw new IllegalArgumentException("Unordered camera samples");
                        }

                        JsonArray row = frames.get(i).getAsJsonArray();

                        for (int j = 0; j < 4; j++) {
                           rows[i][j] = row.get(j).getAsDouble();
                        }
                     }

                     track = smooth(seconds, rows, rows[0]);
                     MeleeAnimationCamera.reload(resources);
                  }
               } catch (IOException var12) {
                  throw new UncheckedIOException("Reading Combo 1 lab camera", var12);
               }
            }
         )
      );
      NeoForge.EVENT_BUS.addListener(ComboOneCamera::angles);
      NeoForge.EVENT_BUS.addListener(ComboOneCamera::fov);
      NeoForge.EVENT_BUS.addListener(event -> {
         last = NEUTRAL;
         handFovDelta = 0.0F;
         worldFovDelta = 0.0F;
         pitchOffset = 0.0F;
         yawOffset = 0.0F;
         thirdPersonDisplacement = 0.0;
         MeleeAnimationCamera.reset();
      });
   }

   public static ComboOneCamera.Sample lastApplied() {
      return last;
   }

   public static float yawOffset() {
      return yawOffset;
   }

   public static float pitchOffset() {
      return pitchOffset;
   }

   public static float worldFovDelta() {
      return worldFovDelta;
   }

   public static float handFovDelta() {
      return handFovDelta;
   }

   public static double thirdPersonDisplacement() {
      return thirdPersonDisplacement;
   }

   public static String lastMeleeClip() {
      return MeleeAnimationCamera.lastClip();
   }

   public static ComboOneCamera.Sample sampleMelee(String clip, double seconds, double strength) {
      return MeleeAnimationCamera.sample(clip, seconds, strength);
   }

   static ComboOneCamera.Track smooth(double[] times, double[][] rows, double[] home) {
      double duration = times[times.length - 1];
      int count = (int)Math.ceil(duration * 120.0 - 1.0E-6) + 1;
      double[][] offsets = new double[count][4];
      int radius = (int)Math.ceil(17.820000000000004);
      double[] weights = new double[radius * 2 + 1];
      double sum = 0.0;

      for (int j = -radius; j <= radius; j++) {
         double sigma = j / 6.6;
         weights[j + radius] = Math.exp(-0.5 * sigma * sigma);
         sum += weights[j + radius];
      }

      for (int i = 0; i < count; i++) {
         for (int j = -radius; j <= radius; j++) {
            double t = Math.clamp((i + j) / 120.0, times[0], times[times.length - 1]);
            int k = Arrays.binarySearch(times, t);
            int a = k >= 0 ? k : -k - 2;
            int b = Math.min(a + 1, times.length - 1);
            double mix = a == b ? 0.0 : (t - times[a]) / (times[b] - times[a]);

            for (int axis = 0; axis < 4; axis++) {
               double v = rows[a][axis] + mix * (rows[b][axis] - rows[a][axis]);
               offsets[i][axis] = offsets[i][axis] + (v - home[axis]) * (weights[j + radius] / sum);
            }
         }
      }

      return new ComboOneCamera.Track(home, offsets, duration);
   }

   public static ComboOneCamera.Sample sample(double seconds, double strength) {
      int strike = 0;

      while (strike + 1 < ComboOneChain.COUNT && seconds >= ComboOneChain.startFrame(strike + 1) / 60.0) {
         strike++;
      }

      return sample(strike, seconds, strength);
   }

   public static ComboOneCamera.Sample sample(int strike, double seconds, double strength) {
      ComboOneCamera.Track data = track;
      if (data.offsets.length != 0 && !(seconds < 0.0) && !(seconds > 4.166666666666667) && !(strength <= 0.0)) {
         double enter = fade(seconds - ComboOneChain.startFrame(strike) / 60.0);
         double exit = fade(ComboOneChain.chainFrame(strike) / 60.0 - seconds);
         double weight = enter * exit * Math.min(1.0, strength);
         return sampleTrack(data, seconds, weight);
      } else {
         return NEUTRAL;
      }
   }

   static ComboOneCamera.Sample sampleTrack(ComboOneCamera.Track data, double seconds, double weight) {
      double key = Math.min(seconds * 120.0, (double)(data.offsets.length - 1));
      int i = (int)key;
      double[] a = data.offsets[i];
      double[] b = data.offsets[Math.min(i + 1, data.offsets.length - 1)];
      double t = key - i;
      double dolly = lerp(a, b, 0, t);
      return new ComboOneCamera.Sample(
         seconds,
         1.0 + limit(dolly / data.home[0], 0.035) * weight,
         limit(lerp(a, b, 1, t), 0.095) * weight,
         limit(lerp(a, b, 2, t), 0.07) * weight,
         limit(dolly + lerp(a, b, 3, t), 0.18) * weight
      );
   }

   private static double lerp(double[] a, double[] b, int axis, double t) {
      return a[axis] + (b[axis] - a[axis]) * t;
   }

   static double fade(double seconds) {
      double x = Math.clamp(seconds / 0.115, 0.0, 1.0);
      return x * x * (3.0 - 2.0 * x);
   }

   private static double limit(double delta, double cap) {
      return cap * Math.tanh(delta * 0.13 / cap);
   }

   private static ComboOneCamera.Sample active(Camera camera, float partial) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null
         && camera.entity() == mc.player
         && mc.getCameraEntity() == mc.player
         && !mc.player.isSpectator()
         && !mc.player.isPassenger()
         && !mc.player.isSleeping()
         && !ClientCeremony.active()
         && !ClientRevchiCutscene.active()
         && !CloverTaskCamera.inTask()
         && !(CloverTaskCamera.easedZoom(mc.player) > 0.0)
         && CloverLuckStatus.of(mc.player).meleeStep() < 0) {
         ComboOneChain.Phase phase = ClientComboOne.phase(mc.player.getId(), partial);
         double strength = (Double)mc.options.screenEffectScale().get();
         if (phase == null && !mc.options.getCameraType().isFirstPerson() && strength > 0.0) {
            return MeleeAnimationCamera.active(mc.player, partial, strength);
         } else {
            MeleeAnimationCamera.leave();
            return phase == null ? NEUTRAL : sample(phase.strike(), phase.sourceSeconds(), strength);
         }
      } else {
         MeleeAnimationCamera.leave();
         return NEUTRAL;
      }
   }

   private static void angles(ComputeCameraAngles event) {
      ComboOneCamera.Sample s = active(event.getCamera(), (float)event.getPartialTick());
      last = s;
      pitchOffset = 0.0F;
      yawOffset = 0.0F;
      if (s != NEUTRAL && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
         double[] home = track.home;
         double depth = home[0] + home[3];
         double dx = Math.atan2(home[1] + s.right, depth + s.back) - Math.atan2(home[1], depth);
         double dy = Math.atan2(home[2] + s.up, depth + s.back) - Math.atan2(home[2], depth);
         yawOffset = (float)Math.toDegrees(dx);
         pitchOffset = (float)(-Math.toDegrees(dy));
         event.setYaw(event.getYaw() + yawOffset);
         event.setPitch(event.getPitch() + pitchOffset);
      }
   }

   private static void fov(ComputeFov event) {
      if (Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
         ComboOneCamera.Sample s = last;
         if (s != NEUTRAL) {
            double strength = (Double)Minecraft.getInstance().options.fovEffectScale().get();
            double ratio = 1.0 + (s.zoomRatio - 1.0) * strength;
            float base = event.getFOV();
            float fov = (float)Math.toDegrees(2.0 * Math.atan(Math.tan(Math.toRadians(base) * 0.5) * ratio));
            event.setFOV(fov);
            if (projectionCalls++ == 0) {
               worldFovDelta = fov - base;
            } else {
               handFovDelta = fov - base;
            }
         }
      }
   }

   @Nullable
   public static Vec3 thirdPersonPosition(Camera camera, float partial) {
      ComboOneCamera.Sample s = active(camera, partial);
      last = s;
      projectionCalls = 0;
      handFovDelta = 0.0F;
      worldFovDelta = 0.0F;
      thirdPersonDisplacement = 0.0;
      if (s == NEUTRAL) {
         pitchOffset = 0.0F;
         yawOffset = 0.0F;
      }

      if (s != NEUTRAL && camera.isDetached() && (s.right != 0.0 || s.up != 0.0 || s.back != 0.0)) {
         LocalPlayer player = Minecraft.getInstance().player;
         if (player == null) {
            return null;
         } else {
            Vec3 eye = player.getEyePosition(partial);
            Vec3 up = vector(camera.upVector());
            Vec3 right = vector(camera.leftVector()).scale(-1.0);
            Vec3 back = vector(camera.forwardVector()).scale(-1.0);
            double distance = MeleeAnimationCamera.homeDistance();
            if (distance <= 0.0) {
               distance = track.home[0];
            }

            double scale = Math.clamp(camera.position().subtract(eye).dot(back) / distance, 0.0, 1.0);
            Vec3 goal = camera.position().add(right.scale(s.right * scale)).add(up.scale(s.up * scale)).add(back.scale(s.back * scale));
            Vec3 placed = CloverFollowCamera.visiblePosition(player, eye, camera.position(), goal, up, right);
            thirdPersonDisplacement = placed.distanceTo(camera.position());
            return placed;
         }
      } else {
         return null;
      }
   }

   private static Vec3 vector(Vector3fc v) {
      return new Vec3(v.x(), v.y(), v.z());
   }

   public record Sample(double seconds, double zoomRatio, double right, double up, double back) {
   }

   record Track(double[] home, double[][] offsets, double duration) {
   }
}
