package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestJournalScreen;
import com.blockclover.worldgen.HageWorld;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

public final class StoryDaysClientScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final Path coord = Path.of(System.getProperty("blockclover.qa.coordDir"));
   private final String role = System.getProperty("blockclover.qa.role");
   private final String address = System.getProperty("blockclover.qa.server");

   @Override
   public String description() {
      return "Personal Hage story days on dedicated server, player " + this.role;
   }

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 540L;
   }

   private boolean signal(String which) {
      return Files.isRegularFile(this.coord.resolve(which + ".txt"));
   }

   private void ack(String which) throws IOException {
      Files.writeString(this.coord.resolve(which + "_" + this.role + ".txt"), this.role);
   }

   private void connect(Minecraft mc) {
      ConnectScreen.startConnecting(
         new TitleScreen(), mc, ServerAddress.parseString(this.address), new ServerData("story days QA", this.address, Type.OTHER), false, null
      );
   }

   private static boolean inHage(Minecraft mc) {
      return mc.player != null
         && mc.level != null
         && mc.getSingleplayerServer() == null
         && mc.level.dimension() == HageWorld.LEVEL
         && QuestClientModel.view().started();
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("title_ready", ANY, 0.2F, 55.0F, mc -> mc.level == null && mc.gui.overlay() == null && mc.gui.screen() != null);
      s.action("join_dedicated", ANY, 0.1F, (mc, log) -> this.connect(mc));
      s.waitFor("own_hage_story_loaded", ANY, 0.1F, 90.0F, StoryDaysClientScenario::inHage);
      s.action("notify_join", ANY, 0.1F, (mc, log) -> this.ack("joined"));
      s.waitFor("own_date_received", ANY, 0.1F, 220.0F, mc -> this.signal("journals") && QuestClientModel.view().day() == ("A".equals(this.role) ? 8 : 1));
      s.action("open_journal", ANY, 0.1F, (mc, log) -> ClientAudit.Script.tapKey(mc, 74));
      s.capture("player_" + this.role + "_personal_journal", QuestJournalScreen.class, 0.3F);
      s.action("report_journal", QuestJournalScreen.class, 0.1F, (mc, log) -> {
         log.log("J journal role " + this.role + ", day " + QuestClientModel.view().day() + ", period " + QuestClientModel.view().periodId());
         this.ack("journal");
      });
      s.key("close_journal", QuestJournalScreen.class, 0.1F, 74);
      if ("B".equals(this.role)) {
         s.waitFor("server_observed_both_journals", ANY, 0.1F, 60.0F, mc -> this.signal("disconnect_b"));
         s.action("disconnect", ANY, 0.1F, (mc, log) -> mc.disconnectFromWorld(Component.empty()));
         s.waitFor("remain_offline_until_realm_jumps", ANY, 0.1F, 60.0F, mc -> mc.level == null && this.signal("rejoin_b"));
         s.action("rejoin", ANY, 0.1F, (mc, log) -> this.connect(mc));
         s.waitFor("same_saved_date_after_rejoin", ANY, 0.1F, 70.0F, mc -> inHage(mc) && QuestClientModel.view().day() == 1);
         s.action("report_rejoin", ANY, 0.1F, (mc, log) -> this.ack("rejoined"));
      }

      s.waitFor("server_checked_both_owners", ANY, 0.1F, 130.0F, mc -> this.signal("done"));
      s.action("finish", ANY, 0.1F, (mc, log) -> this.ack("done"));
      s.done(ANY, 0.1F);
   }
}
