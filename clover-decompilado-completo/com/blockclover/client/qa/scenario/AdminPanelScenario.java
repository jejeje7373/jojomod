package com.blockclover.client.qa.scenario;

import com.blockclover.admin.AdminAnalytics;
import com.blockclover.admin.AdminSnapshot;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.admin.AdminClient;
import com.blockclover.client.ui.admin.AdminPanelScreen;
import com.blockclover.client.ui.relic.RelicChoiceScreen;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.network.AdminQueryPayload;
import com.blockclover.worldgen.HageWorld;
import com.blockclover.worldgen.rules.HageSpawn;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.io.BufferedReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.server.players.PlayerList;
import net.minecraft.server.players.ServerOpListEntry;
import net.minecraft.util.Util;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

public final class AdminPanelScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> PANEL = AdminPanelScreen.class;
   private AdminPanelScenario.Saved saved;
   private int before;
   private int denied;
   private long limitedExportAt;
   private AdminPanelScenario.Fall fall;
   private LocalPlayer firstLife;

   @Override
   public String description() {
      return "Kingdom Records through P and a rebind, operator queries, exports and access revocation";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("arrival", ClientAudit.AnyScreen.class, 0.0F, 40.0F, mc -> {
         Screen screen = mc.gui.screen();
         if (screen instanceof DeathScreen && mc.player != null) {
            mc.player.respawn();
         }

         if (screen instanceof RelicChoiceScreen || screen instanceof QuestMonthScreen) {
            screen.onClose();
         }

         return screen == null && mc.player != null && mc.player.isAlive() && mc.player.tickCount > 30;
      });
      s.action(
         "ordinary_player",
         GAME,
         0.0F,
         (mc, log) -> {
            IntegratedServer server = mc.getSingleplayerServer();
            if (server != null && !server.isPublished()) {
               GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
               Key key = AdminClient.KEY.getKey();
               KeyModifier mod = AdminClient.KEY.getKeyModifier();
               this.saved = HageQa.onServer(
                  mc,
                  p -> new AdminPanelScenario.Saved(
                     server.getWorldData().isAllowCommands(),
                     (ServerOpListEntry)server.getPlayerList().getOps().get(p.nameAndId()),
                     key,
                     mod,
                     CloverServerConfig.economyViewers()
                  )
               );
               purchaseAccess(mc, false);
               bind(80);
               HageQa.result(log, "default_p", AdminClient.KEY.getDefaultKey().getValue() == 80, "Kingdom Records");
               permission(mc, log, false);
            } else {
               throw new IllegalStateException("Requires isolated QA world");
            }
         }
      );
      s.waitFor("ordinary_synced", GAME, 0.0F, 10.0F, mc -> !hint(mc));
      s.action("non_op_p", GAME, 0.0F, (mc, log) -> {
         this.before = AdminClient.recordsReceived();
         this.denied = AdminClient.denialsReceived();
         ClientAudit.Script.tapKey(mc, 80);
      });
      s.check(
         "p_did_not_request_or_open",
         GAME,
         0.0F,
         mc -> !AdminClient.pending() && this.before == AdminClient.recordsReceived() && this.denied == AdminClient.denialsReceived()
      );
      this.requestsDenied(s, "ordinary");
      s.action("grant_operator", GAME, 0.0F, (mc, log) -> permission(mc, log, true));
      s.waitFor("operator_synced", GAME, 0.0F, 10.0F, AdminPanelScenario::hint);
      this.fallAndRespawn(s);
      this.limitedOperator(s);
      this.open(s, "p", 80);
      s.check("purchase_tab_granted", PANEL, 0.0F, mc -> screen(mc).economyVisible() && screen(mc).hasRegion("tab.4"));
      s.capture("overview", PANEL, 0.25F);
      this.navigate(s, "players", "tab.1", 1);
      s.capture("players", PANEL, 0.0F);
      s.action("find_self", PANEL, 0.0F, (mc, log) -> {
         this.before = AdminClient.recordsReceived();
         AdminPanelScreen panel = screen(mc);
         panel.activate("find");
         panel.charTyped(new CharacterEvent(mc.player.getPlainTextName().codePointAt(0)));
         ClientAudit.Script.press(mc, 257);
      });
      this.page(s, "matched", 1);
      this.navigate(s, "sort", "sort.1", 1);
      this.navigate(s, "inspect", "row.0", 5);
      s.capture("player_detail", PANEL, 0.0F);
      this.navigate(s, "activity", "view.1", 5);
      s.capture("player_activity", PANEL, 0.0F);
      this.navigate(s, "progress", "view.2", 5);
      s.capture("player_progress", PANEL, 0.0F);
      this.navigate(s, "rewards", "view.3", 5);
      s.check("purchase_rewards_granted", PANEL, 0.0F, mc -> screen(mc).economyVisible());
      s.capture("player_rewards", PANEL, 0.0F);
      this.navigate(s, "back", "back", 1);
      this.export(s, "players", "uuid,name,");
      this.navigate(s, "story", "tab.2", 2);
      s.capture("story_funnel", PANEL, 0.0F);
      s.waitFor("export_budget_restored", PANEL, 0.0F, 10.0F, mc -> Util.getMillis() - this.limitedExportAt >= 5100L);
      this.export(s, "story", "step,quest,");
      this.navigate(s, "levels", "order.4", 2);
      s.capture("progression", PANEL, 0.0F);
      this.navigate(s, "danger", "tab.3", 3);
      s.capture("deaths", PANEL, 0.0F);
      this.navigate(s, "zoom", "zoom", 3);
      s.capture("all_hage", PANEL, 0.0F);
      this.navigate(s, "flow", "tab.4", 4);
      s.capture("economy", PANEL, 0.0F);
      s.key("close", PANEL, 0.0F, 256);
      s.waitFor("closed", GAME, 0.0F, 10.0F, mc -> !AdminClient.pending());
      s.action("rebind", GAME, 0.0F, (mc, log) -> bind(298));
      this.open(s, "rebound", 298);
      s.action("revoke_while_open", PANEL, 0.0F, (mc, log) -> permission(mc, log, false));
      s.waitFor("deop_dismissed", GAME, 0.0F, 10.0F, mc -> !hint(mc) && !AdminClient.pending());
      this.requestsDenied(s, "revoked");
      s.action("restore", GAME, 0.0F, (mc, log) -> this.cleanup(mc));
      s.done(GAME, 0.25F);
   }

   private static void purchaseAccess(Minecraft mc, boolean allow) throws Exception {
      HageQa.onServer(mc, p -> {
         CloverServerConfig.qaEconomyViewers(List.of(allow ? p.getUUID().toString() : "disabled", "disabled"));
         return null;
      });
   }

   private void limitedOperator(ClientAudit.Script s) {
      this.open(s, "limited", 80);
      s.check("limited_no_purchase_tab", PANEL, 0.0F, mc -> !screen(mc).economyVisible() && !screen(mc).hasRegion("tab.4"));
      s.capture("limited_overview", PANEL, 0.0F);
      s.action("limited_direct_economy", PANEL, 0.0F, (mc, log) -> {
         this.before = AdminClient.recordsReceived();
         this.denied = AdminClient.refusalsReceived();
         ClientPacketDistributor.sendToServer(new AdminQueryPayload(-20, 4, 0, "", 0, false, ""), new CustomPacketPayload[0]);
      });
      s.waitFor(
         "limited_no_economy_data",
         PANEL,
         0.0F,
         15.0F,
         mc -> AdminClient.refusalsReceived() == this.denied + 1 && AdminClient.recordsReceived() == this.before && screen(mc).page() == 0
      );
      this.navigate(s, "limited_players", "tab.1", 1);
      this.navigate(s, "limited_inspect", "row.0", 5);
      s.capture("limited_player_profile", PANEL, 0.0F);
      this.navigate(s, "limited_rewards", "view.3", 5);
      s.check("limited_earned_only", PANEL, 0.0F, mc -> !screen(mc).economyVisible() && !screen(mc).hasRegion("tab.4"));
      s.capture("limited_player_rewards", PANEL, 0.0F);
      this.navigate(s, "limited_back", "back", 1);
      this.export(s, "limited_players", "uuid,name,");
      s.key("limited_close", PANEL, 0.0F, 256);
      s.waitFor("limited_closed", GAME, 0.0F, 10.0F, mc -> !AdminClient.pending());
      s.action("grant_purchase_access", GAME, 0.0F, (mc, log) -> purchaseAccess(mc, true));
   }

   private void fallAndRespawn(ClientAudit.Script s) {
      s.action(
         "arrive_at_church",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               MinecraftServer server = p.level().getServer();
               if (!server.isPublished() && !server.isHardcore() && server.getPlayerList().getPlayerCount() == 1 && server.getPlayerList().isOp(p.nameAndId())) {
                  ServerLevel hage = HageQa.hage(p);
                  GameRules rules = hage.getGameRules();
                  this.fall = new AdminPanelScenario.Fall(
                     p.level(),
                     p.position(),
                     p.getYRot(),
                     p.getXRot(),
                     p.getHealth(),
                     p.gameMode(),
                     (Boolean)rules.get(GameRules.KEEP_INVENTORY),
                     (Boolean)rules.get(GameRules.FALL_DAMAGE),
                     AdminAnalytics.snapshot(server).causes().getOrDefault("fall", 0L)
                  );
                  rules.set(GameRules.KEEP_INVENTORY, true, server);
                  rules.set(GameRules.FALL_DAMAGE, true, server);
                  p.setGameMode(GameType.SURVIVAL);
                  Vec3 at = HageSpawn.position();
                  return p.teleportTo(hage, at.x, at.y, at.z, Set.of(), 0.0F, 40.0F, true);
               } else {
                  throw new IllegalStateException("Needs private QA host");
               }
            }
         )
      );
      s.waitFor(
         "church_loaded",
         ClientAudit.AnyScreen.class,
         0.0F,
         35.0F,
         mc -> mc.player != null
            && mc.player.level().dimension() == HageWorld.LEVEL
            && mc.player.isAlive()
            && mc.player.tickCount >= 25
            && mc.gui.screen() == null
      );
      s.action("fall_damage_at_church", GAME, 0.0F, (mc, log) -> {
         this.firstLife = mc.player;
         boolean died = HageQa.onServer(mc, p -> {
            p.setHealth(1.0F);
            p.causeFallDamage(110.0, 1.0F, p.damageSources().fall());
            return p.isDeadOrDying();
         });
         HageQa.result(log, "fall_damage", died, "Hage");
      });
      s.waitFor("respawn_after_fall", ClientAudit.AnyScreen.class, 0.0F, 35.0F, mc -> {
         Screen screen = mc.gui.screen();
         if (screen instanceof DeathScreen && mc.player != null) {
            mc.player.respawn();
         }

         if (screen instanceof RelicChoiceScreen || screen instanceof QuestMonthScreen) {
            screen.onClose();
         }

         return mc.player != null && mc.player != this.firstLife && mc.player.isAlive() && mc.player.tickCount >= 15 && screen == null && hint(mc);
      });
      s.action(
         "check_real_death",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               AdminSnapshot snapshot = AdminAnalytics.snapshot(p.level().getServer());
               AdminSnapshot.Player row = snapshot.players().stream().filter(a -> a.id().equals(p.getUUID())).findFirst().orElseThrow();
               AdminSnapshot.Death death = row.recentDeaths().getFirst();
               boolean mapped = snapshot.cells()
                  .stream()
                  .anyMatch(
                     c -> c.dimension().equals(death.dimension())
                        && c.x() == Math.floorDiv(death.x(), 128) * 128
                        && c.z() == Math.floorDiv(death.z(), 128) * 128
                        && c.deaths() > 0L
                  );
               HageQa.result(
                  log,
                  "fall_cause_and_cell",
                  mapped
                     && death.cause().equals("fall")
                     && death.dimension().equals(HageWorld.LEVEL.identifier().toString())
                     && snapshot.causes().getOrDefault("fall", 0L) > this.fall.previous(),
                  death.toString()
               );
               return null;
            }
         )
      );
   }

   private static void bind(int glfw) {
      AdminClient.KEY.setKeyModifierAndCode(KeyModifier.NONE, Type.KEYSYM.getOrCreate(glfw));
      KeyMapping.resetMapping();
   }

   private static AdminPanelScreen screen(Minecraft mc) {
      return (AdminPanelScreen)mc.gui.screen();
   }

   private static boolean hint(Minecraft mc) {
      return mc.player.permissions().hasPermission(Permissions.COMMANDS_MODERATOR);
   }

   private static void permission(Minecraft mc, ClientAudit.Script log, boolean operator) throws Exception {
      IntegratedServer server = mc.getSingleplayerServer();
      boolean actual = HageQa.onServer(mc, player -> {
         PlayerList roster = server.getPlayerList();
         if (roster.getOps().get(player.nameAndId()) != null) {
            roster.deop(player.nameAndId());
         }

         server.setWorldAllowCommands(operator);
         return roster.isOp(player.nameAndId());
      });
      HageQa.result(log, "server_permission", actual == operator, "operator=" + actual);
   }

   private void requestsDenied(ClientAudit.Script s, String tag) {
      s.action(
         tag + "_direct_queries",
         GAME,
         0.0F,
         (mc, log) -> {
            this.before = AdminClient.recordsReceived();
            this.denied = AdminClient.denialsReceived();

            for (int i = 0; i < 8; i++) {
               ClientPacketDistributor.sendToServer(
                  new AdminQueryPayload(-1 - i, i, 0, "", 0, false, i == 5 ? mc.player.getUUID().toString() : ""), new CustomPacketPayload[0]
               );
            }
         }
      );
      s.waitFor(tag + "_no_records", GAME, 0.0F, 15.0F, mc -> AdminClient.denialsReceived() == this.denied + 8 && AdminClient.recordsReceived() == this.before);
   }

   private void open(ClientAudit.Script s, String name, int key) {
      s.action("press_" + name, GAME, 0.0F, (mc, log) -> {
         this.before = AdminClient.recordsReceived();
         ClientAudit.Script.tapKey(mc, key);
      });
      this.page(s, name, 0);
   }

   private void navigate(ClientAudit.Script s, String name, String action, int expected) {
      s.action("click_" + name, PANEL, 0.0F, (mc, log) -> {
         this.before = AdminClient.recordsReceived();
         screen(mc).activate(action);
      });
      this.page(s, name, expected);
   }

   private void page(ClientAudit.Script s, String name, int expected) {
      s.waitFor(
         "loaded_" + name,
         PANEL,
         0.0F,
         60.0F,
         mc -> !AdminClient.pending() && AdminClient.recordsReceived() > this.before && screen(mc).page() == expected && screen(mc).drawn()
      );
   }

   private void export(ClientAudit.Script s, String name, String header) {
      s.action("export_" + name, PANEL, 0.0F, (mc, log) -> screen(mc).activate("export"));
      s.waitFor(name + "_csv_ready", PANEL, 0.0F, 60.0F, mc -> !AdminClient.pending() && !screen(mc).exportPath().isEmpty());
      s.action(
         name + "_csv_contents",
         PANEL,
         0.0F,
         (mc, log) -> {
            Path path = Path.of(screen(mc).exportPath());

            try (BufferedReader reader = Files.newBufferedReader(path)) {
               String first = reader.readLine();
               HageQa.result(log, name + "_csv", first != null && first.replace("\ufeff", "").startsWith(header), path.toString());
               if (name.equals("limited_players")) {
                  this.limitedExportAt = Util.getMillis();
               }

               if (first == null) {
                  return;
               }

               if (name.equals("limited_players") || name.equals("players")) {
                  List<String> columns = List.of(first.split(","));
                  boolean gameplay = columns.containsAll(
                     List.of("reroll.drop.grimoire", "reroll.drop.race", "reroll.drop.status", "boss_starts", "dungeon_starts", "scroll_uses")
                  );
                  boolean privacy = name.equals("players")
                     ? columns.containsAll(
                        List.of("essence_in", "essence_out", "reroll.bought.grimoire", "reroll.pack.race", "reroll.admin.status", "reroll.refund.status")
                     )
                     : columns.stream().noneMatch(c -> c.startsWith("essence") || c.startsWith("reroll.") && !c.startsWith("reroll.drop."));
                  HageQa.result(log, name + "_csv_visibility", gameplay && privacy, first);
               }
            }
         }
      );
      s.capture(name + "_csv_path", PANEL, 0.0F);
   }

   @Override
   public void cleanup(Minecraft mc) {
      if (this.saved != null && mc.getSingleplayerServer() != null) {
         AdminClient.KEY.setKeyModifierAndCode(this.saved.modifier(), this.saved.key());
         KeyMapping.resetMapping();

         try {
            IntegratedServer server = mc.getSingleplayerServer();
            HageQa.onServer(
               mc,
               player -> {
                  CloverServerConfig.qaEconomyViewers(this.saved.viewers());
                  if (this.fall != null) {
                     GameRules rules = HageQa.hage(player).getGameRules();
                     rules.set(GameRules.KEEP_INVENTORY, this.fall.keepInventory(), server);
                     rules.set(GameRules.FALL_DAMAGE, this.fall.fallDamage(), server);
                     player.setGameMode(this.fall.mode());
                     player.setHealth(this.fall.health());
                     Vec3 at = this.fall.pos();
                     player.teleportTo(this.fall.level(), at.x, at.y, at.z, Set.of(), this.fall.yaw(), this.fall.pitch(), true);
                     this.fall = null;
                  }

                  server.setWorldAllowCommands(this.saved.commands());
                  if (this.saved.explicit() != null) {
                     server.getPlayerList()
                        .op(player.nameAndId(), Optional.of(this.saved.explicit().permissions()), Optional.of(this.saved.explicit().getBypassesPlayerLimit()));
                  }

                  return null;
               }
            );
            this.saved = null;
         } catch (Exception var3) {
            throw new IllegalStateException("Could not restore QA permissions", var3);
         }
      }
   }

   private record Fall(
      ServerLevel level, Vec3 pos, float yaw, float pitch, float health, GameType mode, boolean keepInventory, boolean fallDamage, long previous
   ) {
   }

   private record Saved(boolean commands, ServerOpListEntry explicit, Key key, KeyModifier modifier, List<String> viewers) {
   }
}
