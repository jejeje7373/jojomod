package com.blockclover.client.qa.scenario;

import com.blockclover.client.cutscene.ClientOverlookCutscene;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.cutscene.HageOverlookCutsceneData;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;

public final class SceneCameraScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final Path dir = Path.of(System.getProperty("blockclover.qa.coordDir"));
   private final String role = System.getProperty("blockclover.qa.role", "A");

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 1700L;
   }

   @Override
   public String description() {
      return "Scene camera endings and privacy on a dedicated server";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("launch_ready", ANY, 0.0F, 120.0F, mc -> mc.gui.overlay() == null && mc.gui.screen() instanceof TitleScreen);
      this.join(s, "join");
      String var2 = this.role;
      switch (var2) {
         case "B":
            this.watcher(s);
            break;
         case "A2":
            this.afterCrash(s);
            break;
         default:
            this.viewer(s);
      }

      s.done(ANY, 0.2F);
   }

   private void viewer(ClientAudit.Script s) {
      s.action("pid", ANY, 0.0F, (mc, a) -> this.write("A.pid", Long.toString(ProcessHandle.current().pid())));
      this.step(s, "staged", mc -> this.body(mc, "B"));
      this.waitSignal(s, "play");
      s.waitFor("play_active", ANY, 0.0F, 20.0F, mc -> ClientOverlookCutscene.active());
      List<SkullSceneCaptureScenario.Shot> shots = SkullSceneCaptureScenario.storyboard();
      this.frame(s, 0, shots.getFirst());
      this.waitSignal(s, "away");
      s.waitFor(
         "away_view",
         ANY,
         0.0F,
         30.0F,
         mc -> ClientOverlookCutscene.away()
            && SkullSceneCaptureScenario.viewLoaded(mc, shots.get(1).middle())
            && !mc.level.getChunkSource().hasChunk(home(mc).x(), home(mc).z())
            && onlySelf(mc)
      );
      s.action("away_log", ANY, 0.0F, (mc, a) -> s.log("away: " + this.describe(mc)));
      s.action("away_ack", ANY, 0.0F, (mc, a) -> this.write("away.A"));

      for (int i = 1; i < shots.size(); i++) {
         this.frame(s, i, shots.get(i));
      }

      s.waitFor("play_done", ANY, 0.0F, 60.0F, mc -> !ClientOverlookCutscene.active());
      this.step(s, "finished", mc -> home(mc, true) && this.body(mc, "B"));
      this.waitSignal(s, "replay");
      s.waitFor(
         "replay_away",
         ANY,
         0.0F,
         40.0F,
         mc -> ClientOverlookCutscene.active() && ClientOverlookCutscene.away() && !ClientOverlookCutscene.holding() && ClientOverlookCutscene.skippable()
      );
      s.action("replay_skip", ANY, 0.5F, (mc, a) -> ClientOverlookCutscene.skip());
      s.waitFor("replay_stopped", ANY, 0.0F, 20.0F, mc -> !ClientOverlookCutscene.active());
      this.step(s, "skipped", mc -> home(mc, true) && this.body(mc, "B"));
      this.step(s, "respawned", mc -> home(mc, true) && this.body(mc, "B"));
      this.waitSignal(s, "disconnect_now");
      s.action("disconnect", ANY, 0.0F, (mc, a) -> mc.disconnectFromWorld(Component.empty()));
      s.waitFor("left_world", ANY, 0.0F, 30.0F, mc -> mc.level == null);
      this.waitSignal(s, "rejoin");
      this.join(s, "rejoin1");
      this.step(s, "rejoined", mc -> home(mc, true) && this.body(mc, "B"));
      s.waitFor("kicked", ANY, 0.0F, 120.0F, mc -> mc.level == null);
      this.waitSignal(s, "rejoin2");
      this.join(s, "rejoin2_join");
      this.step(s, "rejoined2", mc -> home(mc, true) && this.body(mc, "B"));
      this.step(s, "dimension", mc -> home(mc, true) && this.body(mc, "B"));
      this.step(s, "teleported", mc -> home(mc, true) && this.body(mc, "B"));
      this.step(s, "party", mc -> this.gone(mc, "B") && ClientOverlookCutscene.active());
      this.step(s, "b_done", mc -> home(mc, true) && this.body(mc, "B"));
      this.waitSignal(s, "crash_now");
      s.waitFor("killed_by_runner", ANY, 0.0F, 120.0F, mc -> false);
   }

   private void watcher(ClientAudit.Script s) {
      this.step(s, "staged", mc -> this.body(mc, "A"));
      this.waitSignal(s, "play");
      s.waitFor("play_a_hidden", ANY, 0.0F, 20.0F, mc -> this.gone(mc, "A"));
      this.step(s, "away", mc -> this.gone(mc, "A") && onlySelf(mc));
      this.step(s, "finished", mc -> this.body(mc, "A"));
      this.step(s, "skipped", mc -> this.body(mc, "A"));
      this.step(s, "respawned", mc -> this.body(mc, "A"));
      this.step(s, "rejoined", mc -> this.body(mc, "A"));
      this.step(s, "rejoined2", mc -> this.body(mc, "A"));
      this.step(s, "dimension", mc -> this.body(mc, "A"));
      this.step(s, "teleported", mc -> this.body(mc, "A"));
      this.step(s, "party", mc -> this.gone(mc, "A") && !ClientOverlookCutscene.active() && onlySelf(mc));
      this.step(s, "b_done", mc -> this.body(mc, "A") && !ClientOverlookCutscene.active());
   }

   private void afterCrash(ClientAudit.Script s) {
      this.step(s, "crash_rejoined", mc -> home(mc, true) && !ClientOverlookCutscene.active());
      this.waitSignal(s, "server_stopping");
      s.waitFor("server_gone", ANY, 0.0F, 120.0F, mc -> mc.level == null);
      this.waitSignal(s, "server_restarted");
      this.join(s, "restart_join");
      this.step(s, "complete", mc -> home(mc, true) && !ClientOverlookCutscene.active());
   }

   private void frame(ClientAudit.Script s, int i, SkullSceneCaptureScenario.Shot shot) {
      HageOverlookCutsceneData data = HageOverlookCutsceneData.scene("skull_reveal");
      boolean remote = "skull".equals(data.shotAt(shot.middle()).region());
      s.waitFor(
         "frame_" + shot.id(),
         ANY,
         0.0F,
         60.0F,
         mc -> noScreen(mc) && ClientOverlookCutscene.active() && !ClientOverlookCutscene.holding() && ClientOverlookCutscene.seconds(0.0F) >= shot.middle()
      );
      s.action(
         "frame_log_" + i,
         ANY,
         0.0F,
         (mc, a) -> {
            HageOverlookCutsceneData.CameraFrame frame = ClientOverlookCutscene.currentFrame();
            String shown = ClientOverlookCutscene.presentedShot();
            String problem = SkullSceneCaptureScenario.eyeProblem(mc);
            HageQa.result(
               a,
               "clear_" + shot.id(),
               frame != null && shot.id().equals(frame.shot()) && frame.veil() == 0.0 && shot.id().equals(shown) && problem.isEmpty(),
               "at " + ClientOverlookCutscene.seconds(0.0F) + " frame=" + frame + " shown=" + shown + " " + problem
            );
            HageQa.result(
               a,
               "view_" + shot.id(),
               remote == ClientOverlookCutscene.away() && SkullSceneCaptureScenario.viewLoaded(mc, shot.middle()) && (!remote || onlySelf(mc)),
               this.describe(mc)
            );
            a.captureFrame(mc, String.format("A_%02d_%s", i + 1, shot.id()));
         }
      );
   }

   private void join(ClientAudit.Script s, String name) {
      s.action(
         name,
         ANY,
         0.0F,
         (mc, a) -> {
            String host = System.getProperty("blockclover.qa.server");
            ConnectScreen.startConnecting(
               new TitleScreen(), mc, ServerAddress.parseString(host), new ServerData("Clover scene camera QA", host, Type.OTHER), false, null
            );
         }
      );
      s.waitFor(name + "_world", ANY, 0.0F, 180.0F, mc -> mc.player != null && mc.level != null && !mc.hasSingleplayerServer());
      s.waitFor(name + "_no_screen", ANY, 0.0F, 30.0F, SceneCameraScenario::noScreen);
   }

   private static boolean noScreen(Minecraft mc) {
      if (mc.gui.screen() instanceof CustomizeScreen) {
         mc.gui.setScreen(null);
      }

      return mc.gui.screen() == null;
   }

   private void step(ClientAudit.Script s, String signal, Predicate<Minecraft> expected) {
      this.waitSignal(s, signal);
      s.waitFor(signal + "_view", ANY, 0.0F, 30.0F, mc -> mc.level != null && mc.player != null && noScreen(mc) && expected.test(mc));
      s.action(signal + "_log", ANY, 0.0F, (mc, a) -> s.log(signal + ": " + this.describe(mc)));
      s.action(signal + "_ack", ANY, 0.0F, (mc, a) -> this.write(signal + "." + this.role));
   }

   private String describe(Minecraft mc) {
      if (mc.level != null && mc.player != null) {
         int entities = 0;

         for (Entity ignored : mc.level.entitiesForRendering()) {
            entities++;
         }

         return "players="
            + mc.level.players().size()
            + " entities="
            + entities
            + " pos="
            + mc.player.position()
            + " homeLoaded="
            + mc.level.getChunkSource().hasChunk(home(mc).x(), home(mc).z())
            + " viewLoaded="
            + SkullSceneCaptureScenario.viewLoaded(mc, ClientOverlookCutscene.seconds(0.0F))
            + " scene="
            + ClientOverlookCutscene.active()
            + " away="
            + ClientOverlookCutscene.away()
            + " returnVeil="
            + ClientOverlookCutscene.returnVeil();
      } else {
         return "no world";
      }
   }

   private static ChunkPos home(Minecraft mc) {
      return ChunkPos.containing(mc.player.blockPosition());
   }

   private static boolean home(Minecraft mc, boolean settled) {
      return mc.level.getChunkSource().hasChunk(home(mc).x(), home(mc).z())
         && !ClientOverlookCutscene.active()
         && (!settled || !ClientOverlookCutscene.returnVeil());
   }

   private static boolean onlySelf(Minecraft mc) {
      return mc.level.players().size() == 1;
   }

   private int id(String r) {
      try {
         return Integer.parseInt(Files.readString(this.dir.resolve(r + ".id")).trim());
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private boolean body(Minecraft mc, String r) {
      return mc.level.getEntity(this.id(r)) instanceof Player;
   }

   private boolean gone(Minecraft mc, String r) {
      return mc.level.getEntity(this.id(r)) == null;
   }

   private void waitSignal(ClientAudit.Script s, String name) {
      s.waitFor("signal_" + name, ANY, 0.0F, 900.0F, mc -> {
         if (Files.exists(this.dir.resolve("failure.txt"))) {
            throw new IllegalStateException("Dedicated server failed");
         } else {
            return Files.exists(this.dir.resolve(name));
         }
      });
   }

   private void write(String name) {
      this.write(name, "ok");
   }

   private void write(String name, String value) {
      try {
         Files.writeString(this.dir.resolve(name), value);
      } catch (IOException var4) {
         throw new UncheckedIOException(var4);
      }
   }
}
