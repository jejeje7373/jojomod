package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonySite;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.customize.CustomizeScreen;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.raceroll.RaceRollScreen;
import com.blockclover.client.ui.skilltree.SkillTreeBackend;
import com.blockclover.client.ui.skilltree.SkillTreeScreen;
import com.blockclover.network.CeremonyActionPayload;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillTreeDef;
import com.blockclover.skill.SkillTreeRules;
import com.blockclover.skill.SkillTrees;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.XpAwards;
import com.blockclover.worldgen.HageWorld;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class SkillTreeFreshPlayerScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> ROLL = RaceRollScreen.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final Class<?> TREE = SkillTreeScreen.class;
   private String learnedNode = "";
   private int pointsBeforeLearn;

   @Override
   public String description() {
      return "Fresh Survival world non-op skill-tree flow: customize, roll, tower ceremony, earn point, E-menu pip, learn, equip, reset (zero commands)";
   }

   @Override
   public long timeoutSeconds() {
      return 360L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("customize_open", ANY, 0.0F, 90.0F, CustomizeScenario::open);
      s.action("customize_confirm", CustomizeScreen.class, 0.5F, (mc, x) -> ((CustomizeScreen)mc.gui.screen()).confirm());
      s.waitFor(
         "race_roll_open",
         ANY,
         0.0F,
         90.0F,
         mc -> mc.player != null && mc.gui.screen() instanceof RaceRollScreen && mc.level != null && mc.level.dimension() == HageWorld.LEVEL
      );
      s.key("roll_race", ROLL, 1.5F, 257);
      s.waitFor("race_landed", ROLL, 0.5F, 15.0F, RaceRollScenario::landed);
      s.key("roll_class", ROLL, 0.8F, 257);
      s.waitFor("class_landed", ROLL, 0.5F, 15.0F, mc -> mc.gui.screen() instanceof RaceRollScreen r && RaceRollScenario.landed(mc) && r.view().stepNow() == 3);
      s.key("roll_enter_hage", ROLL, 0.8F, 257);
      int[] clear = new int[]{0};
      s.waitFor("in_hage_playable", ANY, 0.2F, 30.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen m) {
            m.onClose();
         }

         clear[0] = mc.gui.screen() == null && mc.level != null && mc.level.dimension() == HageWorld.LEVEL ? clear[0] + 1 : 0;
         return clear[0] >= 5;
      });
      s.action(
         "verify_non_op_survival",
         GAME,
         0.1F,
         (mc, x) -> {
            boolean ok = HageQa.onServer(mc, p -> {
               boolean survival = p.gameMode.getGameModeForPlayer() == GameType.SURVIVAL;
               boolean nonOp = !p.level().getServer().getPlayerList().isOp(p.nameAndId());
               boolean noCheats = !p.level().getServer().getWorldData().isAllowCommands();
               return survival && nonOp && noCheats && CloverSkills.enabled();
            });
            HageQa.result(
               x, "brand_new_survival_non_op_no_cheats", ok, "clientEnabled=" + ClientSkills.enabled() + " level=" + CloverStats.stats(mc.player).level()
            );
         }
      );
      s.action("walk_to_tower_talker", GAME, 0.2F, (mc, x) -> HageQa.onServer(mc, p -> {
         Vec3 spot = CeremonySite.TALKER.add(-1.5, 0.0, 0.0);
         p.teleportTo(p.level(), spot.x, spot.y, spot.z, Set.of(), -90.0F, 0.0F, true);
         return null;
      }));
      s.action(
         "talk_to_tower_master", GAME, 0.4F, (mc, x) -> ClientPacketDistributor.sendToServer(new CeremonyActionPayload(0, -1L), new CustomPacketPayload[0])
      );
      s.waitFor("tower_spoken", GAME, 0.1F, 10.0F, mc -> ClientCeremony.state() != null && ClientCeremony.state().spoken());
      s.action("step_onto_tower_mark", GAME, 0.2F, (mc, x) -> HageQa.onServer(mc, p -> {
         Vec3 mark = CeremonySite.MARK;
         p.teleportTo(p.level(), mark.x, mark.y, mark.z, Set.of(), -90.0F, 0.0F, true);
         return null;
      }));
      s.action(
         "begin_real_ceremony", GAME, 0.3F, (mc, x) -> ClientPacketDistributor.sendToServer(new CeremonyActionPayload(1, -1L), new CustomPacketPayload[0])
      );
      s.waitFor(
         "ceremony_delivered_book", ANY, 0.5F, 60.0F, mc -> ClientCeremony.state() != null && ClientCeremony.state().received() && !ClientCeremony.active()
      );
      HageQa.putAwayReveal(s, "fresh_ceremony");
      s.waitFor(
         "book_and_lv1_point_synced",
         GAME,
         0.2F,
         15.0F,
         mc -> ClientSkills.enabled() && !ClientSkills.equippedBook().isEmpty() && ClientSkills.pointsTotal() >= 1 && ClientSkills.pointsUnspent() >= 1
      );
      int[] sparringEnemy = new int[]{-1};
      long[] lastSwing = new long[]{-100L};
      s.waitFor("earn_point_via_combat_xp", GAME, 0.2F, 55.0F, mc -> {
         if (CloverStats.stats(mc.player).level() >= 2) {
            return true;
         } else if (mc.gameMode != null && mc.level.getGameTime() - lastSwing[0] >= 12L) {
            lastSwing[0] = mc.level.getGameTime();
            int id = pollServer(mc, player -> {
               if (CloverStats.stats(player).level() >= 2) {
                  return -1;
               } else if (player.level().getEntity(sparringEnemy[0]) instanceof Husk existing && existing.isAlive()) {
                  return existing.getId();
               } else {
                  Husk enemy = (Husk)EntityTypes.HUSK.create(player.level(), EntitySpawnReason.NATURAL);
                  if (enemy == null) {
                     throw new IllegalStateException("Could not stage the XP target");
                  } else {
                     enemy.setNoAi(true);
                     enemy.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1.0);
                     enemy.setHealth(1.0F);
                     Vec3 spot = player.position().add(player.getLookAngle().multiply(1.5, 0.0, 1.5));
                     enemy.snapTo(spot.x, spot.y, spot.z, 0.0F, 0.0F);
                     XpAwards.setEnemy(enemy, 1, "standard");
                     player.level().addFreshEntity(enemy);
                     return enemy.getId();
                  }
               }
            });
            sparringEnemy[0] = id;
            if (mc.level.getEntity(id) instanceof Husk target && target.isAlive()) {
               mc.player.setYRot(mc.player.getYRot() + 2.0F);
               mc.gameMode.attack(mc.player, target);
            }

            return false;
         } else {
            return false;
         }
      });
      s.waitFor(
         "earned_second_point_synced",
         GAME,
         0.2F,
         10.0F,
         mc -> CloverStats.stats(mc.player).level() >= 2 && ClientSkills.pointsTotal() >= 2 && ClientSkills.pointsUnspent() >= 2
      );
      s.action(
         "record_earned_point",
         GAME,
         0.1F,
         (mc, x) -> {
            this.pointsBeforeLearn = ClientSkills.pointsUnspent();
            HageQa.result(
               x,
               "earned_point_without_commands",
               CloverStats.stats(mc.player).level() >= 2 && this.pointsBeforeLearn >= 2,
               "book="
                  + ClientSkills.equippedBook()
                  + " lv="
                  + CloverStats.stats(mc.player).level()
                  + " pts="
                  + ClientSkills.pointsTotal()
                  + " unspent="
                  + this.pointsBeforeLearn
            );
         }
      );
      s.action("open_e_menu", GAME, 0.1F, (mc, x) -> ClientAudit.Script.tapKey(mc, 69));
      s.waitFor("emenu_opened", SHEET, 0.1F, 5.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
      s.check("emenu_pip_and_available", SHEET, 0.1F, mc -> SkillTreeBackend.isAvailable(mc.player) && SkillTreeBackend.unspentPoints(mc.player) >= 2);
      s.capture("fresh_01_emenu_status_pip", SHEET, 0.2F);
      s.action("open_grimoire_tab", SHEET, 0.25F, (mc, x) -> ((CloverStatSheetScreen)mc.gui.screen()).setTab("grimoire"));
      s.waitFor(
         "skill_tree_entry_painted",
         SHEET,
         0.05F,
         5.0F,
         mc -> mc.gui.screen() instanceof CloverStatSheetScreen sheet && sheet.paintedRegions().stream().anyMatch(r -> r.id().equals("act.skill_tree"))
      );
      s.capture("fresh_02_emenu_grimoire_entry", SHEET, 0.2F);
      s.action("click_skill_tree_entry", SHEET, 0.25F, (mc, x) -> clickSkillTreeEntry(mc));
      s.waitFor("tree_screen_open", TREE, 0.1F, 5.0F, mc -> mc.gui.screen() instanceof SkillTreeScreen st && !st.regions().isEmpty());
      s.action(
         "learn_first_legal_node",
         TREE,
         0.2F,
         (mc, x) -> {
            SkillTreeScreen st = (SkillTreeScreen)mc.gui.screen();
            String book = st.openBookId();
            SkillTreeDef.Tree tree = SkillTrees.get(book);
            if (tree == null) {
               throw new IllegalStateException("No SkillTreeDef for rolled book: " + book);
            } else {
               SkillTreeRules.BuildContext ctx = new SkillTreeRules.BuildContext(
                  CloverStats.stats(mc.player).level(), ClientSkills.milestones(), ClientSkills.openPages(book), ClientSkills.bankedPoints()
               );
               SkillTreeRules.BuildState empty = SkillTreeRules.emptyBuild(ctx);

               for (SkillTreeDef.Node n : tree.nodes()) {
                  if (SkillTreeRules.canAllocate(tree, empty, n.id()).ok()) {
                     this.learnedNode = n.id();
                     break;
                  }
               }

               if (this.learnedNode.isEmpty()) {
                  throw new IllegalStateException(
                     "No legal root node for rolled book " + book + " lv=" + ctx.level() + " milestones=" + ctx.milestones() + " pages=" + ctx.pages()
                  );
               } else {
                  st.select(this.learnedNode);
                  x.log("Asking for root skill " + book + ":" + this.learnedNode);
               }
            }
         }
      );
      s.action(
         "click_first_legal_node",
         TREE,
         0.5F,
         (mc, x) -> {
            SkillTreeScreen st = (SkillTreeScreen)mc.gui.screen();
            SkillTreeScreenScenario.clickRegion(st, "node." + this.learnedNode);
            HageQa.result(
               x,
               "click_asks_nothing_spent",
               st.askOpen() && !ClientSkills.own().active(this.learnedNode) && ClientSkills.pointsUnspent() == this.pointsBeforeLearn,
               "ask=" + st.askOpen()
            );
         }
      );
      s.waitFor("yes_ready_after_pause", TREE, 0.0F, 5.0F, mc -> ((SkillTreeScreen)mc.gui.screen()).askReady());
      s.action("click_yes", TREE, 0.0F, (mc, x) -> SkillTreeScreenScenario.clickRegion((SkillTreeScreen)mc.gui.screen(), "ask.yes"));
      s.waitFor(
         "learned_node_synced",
         TREE,
         0.1F,
         8.0F,
         mc -> !this.learnedNode.isEmpty() && ClientSkills.own().active(this.learnedNode) && ClientSkills.pointsUnspent() == this.pointsBeforeLearn - 1
      );
      s.capture("fresh_03_tree_learned", TREE, 0.2F);
      s.key("close_selected_card", TREE, 0.25F, 256);
      s.key("close_tree_to_sheet", TREE, 0.5F, 256);
      s.key("close_sheet_to_world", SHEET, 0.25F, 256);
      s.waitFor("back_in_world", GAME, 0.1F, 5.0F, mc -> mc.gui.screen() == null);
      s.action("open_battle_mode", GAME, 0.1F, (mc, x) -> {
         if (!BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      s.waitFor("battle_mode_equipped", GAME, 0.1F, 5.0F, mc -> BattleMode.on() && ClientSkills.own().active(this.learnedNode));
      s.capture("fresh_04_equipped_in_world", GAME, 0.25F);
      s.action("close_battle_mode", GAME, 0.3F, (mc, x) -> {
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      s.action("reopen_e_menu", GAME, 0.15F, (mc, x) -> ClientAudit.Script.tapKey(mc, 69));
      s.waitFor("sheet_reopened", SHEET, 0.1F, 5.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
      s.action("reopen_grimoire_tab", SHEET, 0.1F, (mc, x) -> ((CloverStatSheetScreen)mc.gui.screen()).setTab("grimoire"));
      s.waitFor(
         "reopen_skill_tree_btn",
         SHEET,
         0.05F,
         5.0F,
         mc -> mc.gui.screen() instanceof CloverStatSheetScreen sheet && sheet.paintedRegions().stream().anyMatch(r -> r.id().equals("act.skill_tree"))
      );
      s.action("reopen_skill_tree", SHEET, 0.1F, (mc, x) -> clickSkillTreeEntry(mc));
      s.waitFor("tree_reopened", TREE, 0.1F, 5.0F, mc -> mc.gui.screen() instanceof SkillTreeScreen);
      s.waitFor("combat_clears_before_reset", TREE, 0.0F, 40.0F, mc -> pollServer(mc, p -> !CloverSkills.inCombat(p)));
      s.action("reset_tree_via_r", TREE, 0.2F, (mc, x) -> {
         SkillTreeScreen st = (SkillTreeScreen)mc.gui.screen();
         st.keyPressed(new KeyEvent(82, 0, 0));
         HageQa.result(x, "r_asks_nothing_refunded", st.askOpen() && ClientSkills.own().active(this.learnedNode), "ask=" + st.askOpen());
      });
      s.waitFor("reset_yes_ready", TREE, 0.0F, 5.0F, mc -> ((SkillTreeScreen)mc.gui.screen()).askReady());
      s.action("reset_click_yes", TREE, 0.0F, (mc, x) -> SkillTreeScreenScenario.clickRegion((SkillTreeScreen)mc.gui.screen(), "ask.yes"));
      s.waitFor("reset_synced", TREE, 0.1F, 8.0F, mc -> ClientSkills.own().isEmpty() && ClientSkills.pointsUnspent() == this.pointsBeforeLearn);
      s.capture("fresh_05_tree_reset", TREE, 0.2F);
      s.key("back_to_emenu_after_reset", TREE, 0.25F, 256);
      s.waitFor(
         "emenu_pip_back",
         SHEET,
         0.1F,
         5.0F,
         mc -> mc.gui.screen() instanceof CloverStatSheetScreen && SkillTreeBackend.unspentPoints(mc.player) == this.pointsBeforeLearn
      );
      s.capture("fresh_06_emenu_pip_returned", SHEET, 0.2F);
      s.done(SHEET, 0.3F);
   }

   private static void clickSkillTreeEntry(Minecraft mc) {
      CloverStatSheetScreen sheet = (CloverStatSheetScreen)mc.gui.screen();
      StatSheetLayout.Region btn = sheet.paintedRegions().stream().filter(r -> r.id().equals("act.skill_tree")).findFirst().orElseThrow();
      int[] d = sheet.drawn();
      double gs = mc.getWindow().getGuiScale();
      double gx = (d[0] + (btn.x() + btn.w() / 2.0) * d[2]) / gs;
      double gy = (d[1] + (btn.y() + btn.h() / 2.0) * d[2]) / gs;
      MouseButtonEvent down = new MouseButtonEvent(gx, gy, new MouseButtonInfo(0, 0));
      sheet.mouseClicked(down, false);
      sheet.mouseReleased(down);
   }

   private static <T> T pollServer(Minecraft mc, Function<ServerPlayer, T> check) {
      try {
         return HageQa.onServer(mc, check);
      } catch (InterruptedException var3) {
         Thread.currentThread().interrupt();
         throw new IllegalStateException("Interrupted while checking the fresh player's server state", var3);
      } catch (Exception var4) {
         throw new IllegalStateException("Could not check the fresh player's server state", var4);
      }
   }
}
