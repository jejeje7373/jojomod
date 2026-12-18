package com.blockclover.client.qa.scenario;

import com.blockclover.client.audio.CloverSceneMusic;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.exam.ClientKikka;
import com.blockclover.client.exam.KikkaCast;
import com.blockclover.client.exam.KikkaSceneAudio;
import com.blockclover.client.exam.KikkaSceneHud;
import com.blockclover.client.exam.KikkaScenery;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import net.minecraft.client.CameraType;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

public final class KikkaScenesScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Vec3 PALACE = new Vec3(4606.0, 495.0, -149.0);
   private final List<KikkaScenesScenario.CameraSample> palaceFrames = new ArrayList<>();
   private double music;
   private double master;
   private Vec3 feet;
   private CameraType perspective;

   @Override
   public String description() {
      return "Rehearse Kikka's native gate and exam, tracking the palace, cards, cast and score";
   }

   @Override
   public long timeoutSeconds() {
      return 260L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("participant_on_flat", GAME, 0.0F, 15.0F, mc -> mc.player != null && (mc.player.onGround() || mc.player.getAbilities().flying));
      s.action("enable_qa_sound", GAME, 0.0F, (mc, audit) -> {
         this.master = (Double)mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).get();
         this.music = CloverClientConfig.modMusicVolume();
         mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.08);
         CloverSceneMusic.option().set(1.0);
         this.feet = mc.player.position();
         this.perspective = mc.options.getCameraType();
      });
      command(s, "play arrival");
      s.waitFor("prepared_arrival", GAME, 0.0F, 65.0F, mc -> ClientKikka.active() && ClientKikka.scene().equals("arrival"));
      at(s, "gate", 0.62);
      s.capture("western_gate", GAME, 0.0F);
      at(s, "above_roofs", 3.7);
      s.capture("above_roofs", GAME, 0.0F);
      s.check("rooftop_rail", GAME, 0.0F, mc -> ClientKikka.shot().equals("rooftops") && KikkaScenery.lastDraws() > 0);
      s.waitFor("arrival_score_playing", GAME, 0.0F, 3.0F, mc -> KikkaSceneAudio.playing());

      for (int i = 0; i < 5; i++) {
         String name = "capital_" + i;
         at(s, name, 6.6 + i * 0.44);
         s.action(
            "measure_" + name,
            GAME,
            0.0F,
            (mc, audit) -> {
               this.palaceFrames.add(new KikkaScenesScenario.CameraSample(name, ClientKikka.eye(), ClientKikka.direction(), ClientKikka.fov()));
               boolean ownSkyline = ClientKikka.shot().equals("capital")
                  && ClientKikka.eye().y > 1600.0
                  && KikkaScenery.lastDraws() > 0
                  && KikkaSceneHud.visibleCue().equals("location");
               HageQa.result(audit, name + "_native_aerial", ownSkyline, ClientKikka.eye().toString());
            }
         );
         s.capture(name, GAME, 0.0F);
      }

      at(s, "handoff", 12.67);
      s.capture("gate_handoff", GAME, 0.0F);
      ended(s, "arrival");
      command(s, "play arena");
      s.waitFor("prepared_arena", GAME, 0.0F, 65.0F, mc -> ClientKikka.active() && ClientKikka.scene().equals("arena"));
      cue(s, "crowd", 1.2);
      at(s, "all_nine", 5.2);
      s.capture("captains_wide", GAME, 0.0F);
      s.check("drawn_ensemble", GAME, 0.0F, mc -> KikkaCast.lastPeople() >= 10 && KikkaScenery.lastDraws() > 0);
      s.check("arena_score_playing", GAME, 0.0F, mc -> KikkaSceneAudio.playing());
      s.action("compare_palace_in_moving_frames", GAME, 0.0F, (mc, audit) -> this.checkPalace(audit));
      String[] ids = new String[]{"nozel", "fuegoleon", "jack", "charlotte", "gueldre", "dorothy", "rill", "william", "yami"};
      double[] beats = new double[]{9.0, 12.5, 16.0, 19.5, 23.0, 26.5, 30.0, 34.0, 38.0};

      for (int i = 0; i < ids.length; i++) {
         String id = ids[i];
         cue(s, id, beats[i]);
         s.check(id + "_portrait", GAME, 0.0F, mc -> ClientKikka.shot().equals(id) && KikkaCast.lastPeople() > 0);
      }

      cue(s, "welcome", 42.0);
      cue(s, "trials", 47.0);
      cue(s, "offers", 52.0);
      cue(s, "no_offer", 56.0);
      cue(s, "choice", 60.0);
      ended(s, "arena");
      command(s, "play arrival");
      s.waitFor("replay_after_cleanup", GAME, 0.0F, 35.0F, mc -> ClientKikka.active() && KikkaSceneAudio.playing());
      command(s, "stop");
      ended(s, "interrupted");
      s.action(
         "restore_audio_and_verify_player",
         GAME,
         0.0F,
         (mc, audit) -> {
            CloverSceneMusic.option().set(this.music);
            mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(this.master);
            HageQa.result(
               audit,
               "participant_preserved",
               mc.options.getCameraType() == this.perspective && mc.player.position().distanceToSqr(this.feet) < 1.0,
               mc.player.position().toString()
            );
         }
      );
      s.done(GAME, 0.2F);
   }

   private static void command(ClientAudit.Script s, String argument) {
      s.action(argument.replace(' ', '_'), GAME, 0.0F, (mc, audit) -> mc.player.connection.sendCommand("blockclover kikka " + argument));
   }

   private static void at(ClientAudit.Script s, String name, double time) {
      s.waitFor(name + "_clock", GAME, 0.0F, 15.0F, mc -> ClientKikka.active() && ClientKikka.seconds(0.0F) >= time);
   }

   private static void cue(ClientAudit.Script s, String id, double time) {
      at(s, id, time);
      s.check(id + "_localized_overlay", GAME, 0.0F, mc -> KikkaSceneHud.visibleCue().equals(id));
      s.capture(id, GAME, 0.0F);
   }

   private static void ended(ClientAudit.Script s, String name) {
      s.waitFor(name + "_releases", GAME, 0.0F, 12.0F, mc -> !ClientKikka.active() && ClientKikka.scene().isEmpty());
      s.check(name + "_cleans_up", GAME, 0.0F, mc -> !KikkaSceneAudio.playing() && KikkaSceneHud.visibleCue().isEmpty());
   }

   private void checkPalace(ClientAudit.Script audit) throws Exception {
      KikkaScenesScenario.CameraSample first = this.palaceFrames.getFirst();
      KikkaScenesScenario.CameraSample last = this.palaceFrames.getLast();
      HageQa.result(audit, "moving_palace_camera", first.eye.distanceTo(last.eye) > 35.0, first.eye + " to " + last.eye);
      KikkaScenesScenario.Patch previous = null;

      for (KikkaScenesScenario.CameraSample shot : this.palaceFrames) {
         Path file = audit.output().resolve("screenshots").resolve(shot.capture + ".png");
         BufferedImage image = ImageIO.read(file.toFile());
         KikkaScenesScenario.Patch patch = palacePatch(image, shot);
         HageQa.result(audit, shot.capture + "_palace_detail", patch.contrast > 12.0, "screen-space palace luminance range " + Math.round(patch.contrast));
         if (previous != null) {
            double delta = 0.0;

            for (int i = 0; i < patch.rgb.length; i++) {
               delta += Math.abs(patch.rgb[i] - previous.rgb[i]);
            }

            delta /= patch.rgb.length;
            HageQa.result(audit, shot.capture + "_palace_stable", delta < 24.0, "registered mean RGB change " + Math.round(delta));
         }

         previous = patch;
      }
   }

   private static KikkaScenesScenario.Patch palacePatch(BufferedImage image, KikkaScenesScenario.CameraSample shot) {
      Vec3 d = shot.forward.normalize();
      Vec3 right = d.cross(new Vec3(0.0, 1.0, 0.0)).normalize();
      Vec3 up = right.cross(d);
      Vec3 delta = PALACE.subtract(shot.eye);
      double focal = image.getHeight() * 0.5 / Math.tan(Math.toRadians(shot.fov * 0.5));
      double scale = focal / delta.dot(d);
      double cx = image.getWidth() * 0.5 + delta.dot(right) * scale;
      double cy = image.getHeight() * 0.5 - delta.dot(up) * scale;
      int[] rgb = new int[120];
      double min = 255.0;
      double max = 0.0;

      for (int y = 0; y < 5; y++) {
         for (int x = 0; x < 8; x++) {
            int idx = (y * 8 + x) * 3;
            int count = 0;
            int x0 = (int)Math.round(cx + (x - 4) * 36 * scale);
            int x1 = (int)Math.round(cx + (x - 3) * 36 * scale);
            int y0 = (int)Math.round(cy + (y - 2.5) * 28.0 * scale);
            int y1 = (int)Math.round(cy + (y - 1.5) * 28.0 * scale);

            for (int v = y0; v < Math.max(y0 + 1, y1); v++) {
               for (int u = x0; u < Math.max(x0 + 1, x1); u++) {
                  int c = image.getRGB(u, v);
                  int r = c >> 16 & 0xFF;
                  int g = c >> 8 & 0xFF;
                  int b = c & 0xFF;
                  rgb[idx] += r;
                  rgb[idx + 1] = rgb[idx + 1] + g;
                  rgb[idx + 2] = rgb[idx + 2] + b;
                  double lum = 0.2126 * r + 0.7152 * g + 0.0722 * b;
                  min = Math.min(min, lum);
                  max = Math.max(max, lum);
                  count++;
               }
            }

            for (int k = 0; k < 3; k++) {
               rgb[idx + k] = rgb[idx + k] / count;
            }
         }
      }

      return new KikkaScenesScenario.Patch(rgb, max - min);
   }

   private record CameraSample(String capture, Vec3 eye, Vec3 forward, float fov) {
   }

   private record Patch(int[] rgb, double contrast) {
   }
}
