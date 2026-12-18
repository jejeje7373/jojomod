package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterOutline;
import com.blockclover.client.cutscene.FarSceneRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.CameraType;
import net.neoforged.neoforge.common.NeoForge;

public final class FarSkullScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final int ROUNDS = 4;
   private static final float SECONDS = 4.0F;
   private final List<String> rows = new ArrayList<>();
   private long windowStart;
   private volatile int windowFrames;
   private boolean armed;

   @Override
   public String description() {
      return "Far Demon Skull: frames, frame cost and the hand-off to real chunks";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_loaded", ANY, 0.0F, 120.0F, mc -> {
         if (mc.player != null && mc.player.isDeadOrDying()) {
            mc.player.respawn();
            return false;
         } else {
            RoadQuestScenario.closeChapterCards(mc);
            return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null && mc.gui.screen() == null;
         }
      });
      s.command("clear_weather", ANY, 0.05F, "execute in blockclover:hage run weather clear");
      s.command("spectate", ANY, 0.1F, "gamemode spectator @a");
      s.command("to_overlook", ANY, 0.1F, "execute in blockclover:hage run tp @a 70.5 122 -86.5 facing -420 140 16");
      s.command("evening", ANY, 0.1F, "execute in blockclover:hage run time set " + Integer.getInteger("blockclover.qa.skullTime", 11600));
      s.action("view", ANY, 0.1F, (mc, log) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.enableVsync().set(false);
         mc.options.framerateLimit().set(260);
         NeoForge.EVENT_BUS.addListener(e -> this.windowFrames++);
      });
      s.waitFor("overlook_built", ANY, 1.0F, 120.0F, mc -> mc.level != null && mc.levelRenderer.hasRenderedAllSections());
      s.action("off", ANY, 6.0F, (mc, log) -> FarSceneRenderer.qaOff = true);
      s.capture("overlook_off", ANY, 0.5F);
      s.action("on", ANY, 0.1F, (mc, log) -> {
         FarSceneRenderer.qaOff = false;
         FarSceneRenderer.qaForce = true;
      });
      s.capture("overlook_on", ANY, 0.5F);
      s.action("overlook_state", ANY, 0.1F, (mc, log) -> {
         this.rows.add("\"overlook\": \"" + FarSceneRenderer.metrics() + "\"");
         HageQa.result(s, "far_skull_drawn_from_overlook", FarSceneRenderer.lastQuads() > 40000, FarSceneRenderer.lastQuads() + " quads");
      });

      for (int round = 0; round < 4; round++) {
         for (boolean on : new boolean[]{false, true}) {
            String name = "bench_" + round + (on ? "_on" : "_off");
            s.action(name + "_start", ANY, 0.0F, (mc, log) -> {
               FarSceneRenderer.qaOff = !on;
               FarSceneRenderer.metrics();
               this.armed = true;
            });
            s.waitFor(name + "_settle", ANY, 0.0F, 30.0F, mc -> {
               if (this.armed) {
                  this.armed = false;
                  this.windowStart = System.nanoTime() + 1000000000L;
               }

               if (System.nanoTime() < this.windowStart) {
                  this.windowFrames = 0;
               }

               return System.nanoTime() - this.windowStart > 4.0E9;
            });
            s.action(
               name,
               ANY,
               0.0F,
               (mc, log) -> {
                  double ms = (System.nanoTime() - this.windowStart) / 1000000.0 / Math.max(1, this.windowFrames);
                  this.rows
                     .add(
                        String.format(
                           Locale.ROOT,
                           "\"%s\": {\"frame_ms\": %.4f, \"frames\": %d, \"renderer\": \"%s\"}",
                           name,
                           ms,
                           this.windowFrames,
                           FarSceneRenderer.metrics()
                        )
                     );
               }
            );
         }
      }

      s.command("to_skull", ANY, 0.2F, "execute in blockclover:hage run tp @a -230 130 60 facing -420 140 16");
      s.waitFor("skull_built", ANY, 3.0F, 120.0F, mc -> mc.levelRenderer.hasRenderedAllSections());
      s.action("near_on", ANY, 0.0F, (mc, log) -> {
         FarSceneRenderer.qaOff = false;
         this.windowStart = System.nanoTime();
      });
      s.waitFor("near_settle", ANY, 0.0F, 30.0F, mc -> System.nanoTime() - this.windowStart > 4.0E9 && mc.levelRenderer.hasRenderedAllSections());
      s.capture("near_on", ANY, 1.0F);
      s.action(
         "near_state",
         ANY,
         0.1F,
         (mc, log) -> {
            this.rows.add("\"near\": \"" + FarSceneRenderer.metrics() + "\"");
            boolean pack = CharacterOutline.shaderPackInUse();
            HageQa.result(
               s,
               "real_sections_take_over",
               !pack || FarSceneRenderer.lastQuads() < 20000,
               FarSceneRenderer.lastQuads() + " quads left near the real skull" + (pack ? "" : " (no pack: distance hand-off, not checked)")
            );
            FarSceneRenderer.qaOff = true;
         }
      );
      s.capture("near_off", ANY, 0.5F);
      s.action("report", ANY, 0.2F, (mc, log) -> {
         FarSceneRenderer.qaForce = false;
         FarSceneRenderer.qaOff = false;

         try {
            Files.writeString(s.output().resolve("far-skull.json"), "{\n  " + String.join(",\n  ", this.rows) + "\n}\n");
         } catch (IOException var5) {
            s.fail("report: " + var5);
         }
      });
      s.command("survival", ANY, 0.2F, "gamemode survival @a");
      s.command("back", ANY, 0.2F, "execute in blockclover:hage run tp @a 70.5 110 -86.5");
      s.done(ANY, 1.0F);
   }
}
