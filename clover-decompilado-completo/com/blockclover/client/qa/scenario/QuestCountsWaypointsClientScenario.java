package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.client.worldevent.FieldDispatchHud;
import com.blockclover.quest.QuestView;
import com.blockclover.worldgen.HageWorld;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

public final class QuestCountsWaypointsClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final Path coord = Path.of(System.getProperty("blockclover.qa.coordDir"));
   private final String role = System.getProperty("blockclover.qa.role");
   private final String address = System.getProperty("blockclover.qa.server");

   @Override
   public String description() {
      return "Wave 2026-12-10b Points 8 & 31 two-client dedicated QA, player " + this.role;
   }

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   private boolean signal(String name) {
      return Files.isRegularFile(this.coord.resolve(name + ".txt"));
   }

   private void ack(String name) throws IOException {
      Files.writeString(this.coord.resolve(name + "_" + this.role + ".txt"), this.role);
   }

   private void writeMetric(String name, String value) throws IOException {
      Files.writeString(this.coord.resolve(name + ".txt"), value);
   }

   private long readLong(String name) {
      try {
         return Long.parseLong(Files.readString(this.coord.resolve(name + ".txt")).trim());
      } catch (Exception var3) {
         return -1L;
      }
   }

   private void connect(Minecraft mc) {
      ConnectScreen.startConnecting(
         new TitleScreen(), mc, ServerAddress.parseString(this.address), new ServerData("quest counts & waypoints QA", this.address, Type.OTHER), false, null
      );
   }

   private static boolean inHage(Minecraft mc) {
      return mc.player != null
         && mc.level != null
         && mc.getSingleplayerServer() == null
         && mc.level.dimension() == HageWorld.LEVEL
         && QuestClientModel.view().started();
   }

   private static boolean onStep(String quest, String step) {
      QuestView.TrackerView t = QuestClientModel.view().tracker();
      return t != null && quest.equals(t.quest()) && step.equals(t.step());
   }

   private static boolean onStepCount(String quest, String step, int expectedCount) {
      QuestView.TrackerView t = QuestClientModel.view().tracker();
      if (t != null && quest.equals(t.quest()) && step.equals(t.step())) {
         int count = t.counter() != null ? t.counter().count() : t.count();
         return count == expectedCount;
      } else {
         return false;
      }
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("title_ready", ANY, 0.1F, 60.0F, mc -> mc.level == null && mc.gui.overlay() == null && mc.gui.screen() != null);
      s.action("connect", ANY, 0.1F, (mc, log) -> this.connect(mc));
      s.waitFor("joined_hage", ANY, 0.1F, 90.0F, QuestCountsWaypointsClientScenario::inHage);
      s.action("ack_joined", ANY, 0.1F, (mc, log) -> this.ack("joined"));
      if ("A".equals(this.role)) {
         s.waitFor("a_approach_shown", ANY, 0.1F, 180.0F, mc -> this.signal("a_approach") && QuestUiQa.guideShown() && !QuestUiQa.trackerWhere().isEmpty());
         s.capture("01_mission_approach", ANY, 0.25F);
         s.action("ack_a_approach", ANY, 0.1F, (mc, log) -> {
            log.log("Approach where='" + QuestUiQa.trackerWhere() + "', guideShown=" + QuestUiQa.guideShown());
            this.ack("a_approach");
         });
         s.waitFor(
            "a_inside_hidden",
            ANY,
            0.1F,
            45.0F,
            mc -> this.signal("a_inside") && !QuestUiQa.guideShown() && QuestUiQa.trackerWhere().isEmpty() && QuestClientModel.waypoint().shown()
         );
         s.capture("02_mission_in_area_hidden", ANY, 0.25F);
         s.action("ack_a_inside", ANY, 0.1F, (mc, log) -> {
            log.log("Inside area where='" + QuestUiQa.trackerWhere() + "', guideShown=" + QuestUiQa.guideShown());
            this.ack("a_inside");
         });
         s.waitFor("a_hysteresis_hidden", ANY, 0.25F, 30.0F, mc -> this.signal("a_hysteresis") && !QuestUiQa.guideShown() && QuestUiQa.trackerWhere().isEmpty());
         s.action("ack_a_hysteresis", ANY, 0.1F, (mc, log) -> this.ack("a_hysteresis"));
         s.waitFor("a_left_returned", ANY, 0.1F, 45.0F, mc -> this.signal("a_left") && QuestUiQa.guideShown() && !QuestUiQa.trackerWhere().isEmpty());
         s.capture("03_mission_left_area_returned", ANY, 0.25F);
         s.action("ack_a_left", ANY, 0.1F, (mc, log) -> this.ack("a_left"));
         s.waitFor("a_reentered_hidden", ANY, 0.1F, 45.0F, mc -> this.signal("a_reenter_for_death") && !QuestUiQa.guideShown());
         s.action("ack_a_reenter_for_death", ANY, 0.1F, (mc, log) -> this.ack("a_reenter_for_death"));
         s.waitFor("a_death_screen", ANY, 0.05F, 45.0F, mc -> mc.gui.screen() instanceof DeathScreen);
         s.action("a_click_respawn", ANY, 0.1F, (mc, log) -> {
            if (mc.player != null) {
               mc.player.respawn();
            }
         });
         s.waitFor(
            "a_after_death_returned",
            ANY,
            0.1F,
            60.0F,
            mc -> this.signal("a_after_death")
               && mc.player != null
               && mc.player.isAlive()
               && mc.gui.screen() == null
               && QuestUiQa.guideShown()
               && !QuestUiQa.trackerWhere().isEmpty()
         );
         s.capture("04_mission_after_death_returned", ANY, 0.25F);
         s.action("ack_a_after_death", ANY, 0.1F, (mc, log) -> this.ack("a_after_death"));
         s.waitFor("a_ready_for_tusks_hidden", ANY, 0.1F, 45.0F, mc -> this.signal("a_ready_for_tusks") && !QuestUiQa.guideShown());
         s.action("ack_a_ready_for_tusks", ANY, 0.1F, (mc, log) -> this.ack("a_ready_for_tusks"));
         s.waitFor(
            "a_third_tusk_instant_s3_and_arrow",
            ANY,
            0.02F,
            45.0F,
            mc -> this.signal("a_tusk3_at") && onStep("prelude/er_tusks", "s3") && QuestUiQa.guideShown() && !QuestUiQa.trackerWhere().isEmpty()
         );
         s.action("record_a_tusk3_ms", ANY, 0.02F, (mc, log) -> {
            long sent = this.readLong("a_tusk3_at");
            long dt = sent > 0L ? Math.max(0L, System.currentTimeMillis() - sent) : -1L;
            this.writeMetric("a_tusk3_client_ms", Long.toString(dt));
            log.log("Client A (0ms loopback) 3rd tusk -> s3 & arrow elapsed: " + dt + " ms");
         });
         s.capture("05_third_tusk_instant_next_step", ANY, 0.2F);
         s.action("ack_a_tusk3", ANY, 0.1F, (mc, log) -> this.ack("a_tusk3"));
         s.waitFor("a_we_invite", ANY, 0.1F, 90.0F, mc -> this.signal("we_join") && "invite".equals(FieldDispatchHud.current().member()));
         s.action("a_we_enlist", ANY, 0.1F, (mc, log) -> mc.player.connection.sendCommand("cloverevent join"));
         s.waitFor("a_we_joined", ANY, 0.1F, 30.0F, mc -> "joined".equals(FieldDispatchHud.current().member()));
         s.action("ack_we_joined", ANY, 0.1F, (mc, log) -> this.ack("we_joined"));
         s.waitFor(
            "a_we_far_shown",
            ANY,
            0.1F,
            60.0F,
            mc -> this.signal("we_far") && FieldDispatchHud.rallyPinShown() && !"arrived".equals(FieldDispatchHud.lastBearing())
         );
         s.capture("07_world_event_approach", ANY, 0.25F);
         s.action("ack_we_far", ANY, 0.1F, (mc, log) -> this.ack("we_far"));
         s.waitFor(
            "a_we_inside_hidden",
            ANY,
            0.1F,
            45.0F,
            mc -> this.signal("we_inside") && !FieldDispatchHud.rallyPinShown() && "arrived".equals(FieldDispatchHud.lastBearing())
         );
         s.capture("08_world_event_in_battle_hidden", ANY, 0.25F);
         s.action("ack_we_inside", ANY, 0.1F, (mc, log) -> this.ack("we_inside"));
         s.waitFor("a_we_hysteresis_hidden", ANY, 0.25F, 30.0F, mc -> this.signal("we_hysteresis") && !FieldDispatchHud.rallyPinShown());
         s.action("ack_we_hysteresis", ANY, 0.1F, (mc, log) -> this.ack("we_hysteresis"));
         s.waitFor("a_we_left_returned", ANY, 0.1F, 45.0F, mc -> this.signal("we_left") && FieldDispatchHud.rallyPinShown());
         s.action("ack_we_left", ANY, 0.1F, (mc, log) -> this.ack("we_left"));
         s.waitFor("a_we_reenter_hidden", ANY, 0.1F, 45.0F, mc -> this.signal("we_reenter_for_death") && !FieldDispatchHud.rallyPinShown());
         s.action("ack_we_reenter_for_death", ANY, 0.1F, (mc, log) -> this.ack("we_reenter_for_death"));
         s.waitFor("a_we_death_screen", ANY, 0.05F, 45.0F, mc -> mc.gui.screen() instanceof DeathScreen);
         s.action("a_we_respawn", ANY, 0.1F, (mc, log) -> {
            if (mc.player != null) {
               mc.player.respawn();
            }
         });
         s.waitFor(
            "a_we_after_death_returned",
            ANY,
            0.1F,
            60.0F,
            mc -> this.signal("we_after_death") && mc.player != null && mc.player.isAlive() && mc.gui.screen() == null && FieldDispatchHud.rallyPinShown()
         );
         s.capture("09_world_event_after_death_returned", ANY, 0.25F);
         s.action("ack_we_after_death", ANY, 0.1F, (mc, log) -> this.ack("we_after_death"));
      } else {
         s.waitFor("b_preheld_s3", ANY, 0.05F, 60.0F, mc -> this.signal("b_preheld_ready") && onStep("prelude/er_tusks", "s3"));
         s.action("ack_b_preheld", ANY, 0.1F, (mc, log) -> this.ack("b_preheld"));
         s.waitFor("b_ready_for_tusks", ANY, 0.1F, 180.0F, mc -> this.signal("b_ready_for_tusks") && onStepCount("prelude/er_tusks", "s2", 0));
         s.action("ack_b_ready_for_tusks", ANY, 0.1F, (mc, log) -> this.ack("b_ready_for_tusks"));
         s.waitFor("b_third_tusk_120ms_s3", ANY, 0.02F, 60.0F, mc -> this.signal("b_tusk3_at") && onStep("prelude/er_tusks", "s3"));
         s.action("record_b_tusk3_ms", ANY, 0.02F, (mc, log) -> {
            long sent = this.readLong("b_tusk3_at");
            long dt = sent > 0L ? Math.max(0L, System.currentTimeMillis() - sent) : -1L;
            this.writeMetric("b_tusk3_client_ms", Long.toString(dt));
            log.log("Client B (120ms ping) 3rd tusk -> s3 elapsed: " + dt + " ms");
            this.ack("b_tusk3");
         });
         s.waitFor(
            "b_inside_hidden_before_reconnect",
            ANY,
            0.1F,
            60.0F,
            mc -> this.signal("b_inside_for_reconnect") && !QuestUiQa.guideShown() && QuestUiQa.trackerWhere().isEmpty()
         );
         s.action("ack_b_inside_before_reconnect", ANY, 0.1F, (mc, log) -> this.ack("b_inside_for_reconnect"));
         s.waitFor("b_wait_disconnect", ANY, 0.1F, 45.0F, mc -> this.signal("b_disconnect_now"));
         s.action("b_disconnect", ANY, 0.1F, (mc, log) -> mc.disconnectFromWorld(Component.empty()));
         s.waitFor("b_disconnected", ANY, 0.2F, 30.0F, mc -> mc.level == null);
         s.action("b_reconnect", ANY, 0.2F, (mc, log) -> this.connect(mc));
         s.waitFor(
            "b_after_reconnect_guide_returned",
            ANY,
            0.1F,
            90.0F,
            mc -> inHage(mc) && this.signal("b_reconnected_server") && QuestUiQa.guideShown() && !QuestUiQa.trackerWhere().isEmpty()
         );
         s.capture("06_mission_after_reconnect_returned", ANY, 0.25F);
         s.action("ack_b_reconnected", ANY, 0.1F, (mc, log) -> this.ack("b_reconnected"));
         s.waitFor("b_we_invite", ANY, 0.1F, 90.0F, mc -> this.signal("we_join") && "invite".equals(FieldDispatchHud.current().member()));
         s.action("b_we_enlist", ANY, 0.1F, (mc, log) -> mc.player.connection.sendCommand("cloverevent join"));
         s.waitFor("b_we_joined", ANY, 0.1F, 30.0F, mc -> "joined".equals(FieldDispatchHud.current().member()));
         s.action("ack_b_we_joined", ANY, 0.1F, (mc, log) -> this.ack("we_joined"));
      }

      s.waitFor("server_done", ANY, 0.1F, 180.0F, mc -> this.signal("done"));
      s.action("ack_done", ANY, 0.1F, (mc, log) -> this.ack("done"));
      s.done(ANY, 0.1F);
   }
}
