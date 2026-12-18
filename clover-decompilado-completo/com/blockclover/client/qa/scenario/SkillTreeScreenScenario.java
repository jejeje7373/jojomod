package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.skill.ClientSkills;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.skilltree.SkillTreeBackend;
import com.blockclover.client.ui.skilltree.SkillTreeData;
import com.blockclover.client.ui.skilltree.SkillTreeNotices;
import com.blockclover.client.ui.skilltree.SkillTreeRules;
import com.blockclover.client.ui.skilltree.SkillTreeScreen;
import com.blockclover.client.ui.skilltree.SkillTreeText;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.quest.QuestQa;
import com.blockclover.registry.CloverSounds;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillSave;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

public final class SkillTreeScreenScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final Class<?> TREE = SkillTreeScreen.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final int[] GUI_SCALES = new int[]{1, 2, 3, 4, 0};
   private int frames;
   @Nullable
   private Runnable nextFrameCapture;
   private int framesAt;
   private int uploadsAt;
   private boolean actionBarSeen;
   private int savedWidth;
   private int savedHeight;
   private int savedGuiScale;
   private int[] sheetDrawn = new int[3];
   private int pointsAtAsk;
   private String askedNode = "";
   private int writtenAtAsk;
   private double[] unlockAt;
   private final List<int[]> scaleProbes = new ArrayList<>();

   @Override
   public String description() {
      return "first_hover".equals(System.getProperty("blockclover.qa.variant"))
         ? "Skill tree screen, first hover frame for available, locked and owned Luck skills"
         : "Skill tree screen (E-menu sheet alignment, ask/confirm guard flow on a live server, 1440p capture sets, zoom, fixture books, HUD notices, Battle Bar)";
   }

   @Override
   public long timeoutSeconds() {
      return 360L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      HageQa.allPages(script);
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         this.frames++;
         if (this.nextFrameCapture != null) {
            Runnable capture = this.nextFrameCapture;
            this.nextFrameCapture = null;
            capture.run();
         }

         Minecraft mc = Minecraft.getInstance();
         if (mc.player != null) {
            this.actionBarSeen = this.actionBarSeen | UiPortScenario.actionBar(mc);
         }
      });
      int[] clear = new int[]{0};
      script.waitFor("screens_clear", ANY, 0.2F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         clear[0] = mc.gui.screen() == null ? clear[0] + 1 : 0;
         return clear[0] >= 10;
      });
      if ("first_hover".equals(System.getProperty("blockclover.qa.variant"))) {
         this.firstHover(script);
      } else if ("descriptions".equals(System.getProperty("blockclover.qa.variant"))) {
         this.descriptionCards(script);
      } else {
         script.command("peaceful", GAME, 0.1F, "difficulty peaceful");
         script.command("clear_mobs", GAME, 0.1F, "kill @e[type=!minecraft:player]");
         script.command("stage", GAME, 0.1F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 0");
         script.command("noon", GAME, 0.1F, "time set noon");
         script.command("survival", GAME, 0.1F, "gamemode survival @a");
         script.command("clear_inv", GAME, 0.1F, "clear @a");
         script.command("skills_on", GAME, 0.1F, "clover skill on");
         script.action("bind_books_and_oath", GAME, 0.2F, (mc, s) -> HageQa.onServer(mc, p -> {
            HageQa.pastChurch(p, 5);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("noelle"));
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
            p.setData(CloverSkills.SKILL_SAVE, SkillSave.EMPTY);
            CloverSkills.syncOwner(p, List.of(), "");
            return null;
         }));
         script.command("level_6", GAME, 0.2F, "clover stats level @a 6");
         script.action("reset_magna_skills", GAME, 0.2F, (mc, s) -> runSkillCommand(mc, "clover skill reset"));
         script.command("mana_fill", GAME, 0.2F, "clover stats mana @a fill");
         script.waitFor(
            "live_skills_synced",
            GAME,
            0.2F,
            12.0F,
            mc -> ClientSkills.enabled()
               && "magna".equals(ClientSkills.equippedBook())
               && ClientSkills.pointsUnspent() >= 6
               && SkillTreeBackend.ownedBooks(mc.player).contains("noelle")
         );
         script.action("open_e_menu", GAME, 0.1F, (mc, s) -> ClientAudit.Script.tapKey(mc, 69));
         script.waitFor("sheet_open", SHEET, 0.1F, 5.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen);
         this.captureAfterFrames(script, "01_emenu_status_pip", SHEET, 3);
         script.action("click_grimoire_tab", SHEET, 0.0F, (mc, s) -> ((CloverStatSheetScreen)mc.gui.screen()).setTab("grimoire"));
         script.waitFor(
            "grimoire_tab_has_skill_tree_button",
            SHEET,
            0.0F,
            5.0F,
            mc -> mc.gui.screen() instanceof CloverStatSheetScreen sheet && sheet.paintedRegions().stream().anyMatch(r -> r.id().equals("act.skill_tree"))
         );
         this.captureAfterFrames(script, "02_emenu_grimoire_entry", SHEET, 3);
         script.action("click_skill_tree_button", SHEET, 0.0F, (mc, s) -> this.clickSkillTreeButton(mc));
         script.waitFor(
            "tree_screen_opened",
            TREE,
            0.0F,
            5.0F,
            mc -> mc.gui.screen() instanceof SkillTreeScreen st && "magna".equals(st.openBookId()) && !st.regions().isEmpty()
         );
         script.action("tree_idle_mark", TREE, 0.0F, (mc, s) -> {
            this.framesAt = this.frames;
            this.uploadsAt = CloverUiTexture.totalUploads();
         });
         script.waitFor("tree_idle_40_frames", TREE, 0.0F, 15.0F, mc -> this.frames - this.framesAt >= 40);
         script.check("tree_zero_idle_uploads", TREE, 0.0F, mc -> CloverUiTexture.totalUploads() == this.uploadsAt);
         script.action("tree_sheet_matches_emenu", TREE, 0.0F, (mc, s) -> this.sameSheet(mc, s, "live"));
         script.action("hover_hot_stitch", TREE, 0.0F, (mc, s) -> {
            SkillTreeScreen st = tree(mc);
            st.setPausedClock(true);
            point(st, "node.hot_stitch");
         });
         this.afterFrames(script, "hover_preview", TREE, 2);
         script.check(
            "hover_previews_the_card_pointer_transparent", TREE, 0.0F, mc -> mc.gui.screen() instanceof SkillTreeScreen st && previewOnly(st, "hot_stitch")
         );
         String[] under = new String[]{null};
         script.action(
            "point_through_preview",
            TREE,
            0.0F,
            (mc, s) -> {
               SkillTreeScreen st = tree(mc);
               int[] b = st.cardBox();

               for (SkillTreeScreen.Region r : st.regions()) {
                  int cx = r.x() + r.w() / 2;
                  int cy = r.y() + r.h() / 2;
                  if (b != null
                     && r.id().startsWith("node.")
                     && !r.id().equals("node.hot_stitch")
                     && cx >= b[0]
                     && cy >= b[1]
                     && cx < b[0] + b[2]
                     && cy < b[1] + b[3]) {
                     under[0] = r.id().substring(5);
                     break;
                  }
               }

               if (under[0] != null) {
                  point(st, "node." + under[0]);
               }
            }
         );
         this.afterFrames(script, "point_through_preview_painted", TREE, 2);
         script.action(
            "preview_never_blocks",
            TREE,
            0.0F,
            (mc, s) -> HageQa.result(
               s,
               "preview_never_blocks_a_skill_under_it",
               under[0] == null || previewOnly(tree(mc), under[0]),
               "under=" + under[0] + " preview=" + tree(mc).previewNode()
            )
         );
         this.askByClick(script, "hot_stitch");
         script.action(
            "click_asks_at_node",
            TREE,
            0.0F,
            (mc, s) -> {
               SkillTreeScreen st = tree(mc);
               HageQa.result(
                  s,
                  "click_selects_and_asks_nothing_spent",
                  "hot_stitch".equals(st.focusedNode())
                     && "hot_stitch".equals(st.selectedNode())
                     && st.askOpen()
                     && askInsideSheet(st)
                     && ClientSkills.own().nodes().isEmpty()
                     && ClientSkills.pointsUnspent() == this.pointsAtAsk
                     && !st.awaitingServer(),
                  "focus=" + st.focusedNode() + " ask=" + st.askOpen() + " owned=" + ClientSkills.own().nodes() + " regions=" + askRegions(st)
               );
            }
         );
         this.captureAfterFrames(script, "03_question_at_node", TREE, 2);
         this.guardedYes(script, "unlock", mc -> !ClientSkills.own().active("hot_stitch") && ClientSkills.pointsUnspent() == this.pointsAtAsk);
         script.waitFor("unlock_reached_server", TREE, 0.0F, 8.0F, mc -> ClientSkills.own().active("hot_stitch") && !tree(mc).awaitingServer());
         this.afterFrames(script, "unlock_settle", TREE, 3);
         script.action(
            "unlock_spent_exactly_once",
            TREE,
            0.0F,
            (mc, s) -> {
               int serverCount = HageQa.onServer(mc, p -> CloverSkills.of(p).nodes().size());
               HageQa.result(
                  s,
                  "yes_spent_exactly_one_point",
                  ClientSkills.pointsUnspent() == this.pointsAtAsk - 1 && ClientSkills.own().nodes().size() == 1 && serverCount == 1,
                  "unspent " + this.pointsAtAsk + "->" + ClientSkills.pointsUnspent() + " owned=" + ClientSkills.own().nodes() + " server=" + serverCount
               );
               List<String> ids = CloverSounds.UI_ACTIONS.getOrDefault("tree_unlock", List.of());
               boolean registered = !ids.isEmpty() && ids.stream().allMatch(id -> BuiltInRegistries.SOUND_EVENT.getValue(BlockClover.id(id)) != null);
               HageQa.result(
                  s,
                  "unlock_plays_tree_unlock",
                  "tree_unlock".equals(tree(mc).lastUnlockSound()) && registered,
                  "sound=" + tree(mc).lastUnlockSound() + " events=" + ids
               );
            }
         );
         script.action(
            "read_click_owned",
            TREE,
            0.0F,
            (mc, s) -> {
               SkillTreeScreen st = tree(mc);
               clickRegion(st, "node.hot_stitch");
               HageQa.result(
                  s,
                  "read_click_opens_card_without_asking",
                  "hot_stitch".equals(st.selectedNode()) && !st.askOpen(),
                  "sel=" + st.selectedNode() + " ask=" + st.askOpen()
               );
            }
         );
         this.afterFrames(script, "read_card_painted", TREE, 2);
         String[] peek = new String[]{""};
         script.action("read_peek_other", TREE, 0.0F, (mc, s) -> {
            peek[0] = openNode(tree(mc), "hot_stitch", null);
            point(tree(mc), "node." + peek[0]);
         });
         this.afterFrames(script, "read_peek_painted", TREE, 2);
         script.action(
            "read_card_held",
            TREE,
            0.0F,
            (mc, s) -> {
               SkillTreeScreen st = tree(mc);
               HageQa.result(
                  s,
                  "read_card_held_while_hovering_another",
                  "hot_stitch".equals(st.focusedNode()) && st.cardBox() != null && peek[0].equals(st.tipNode()),
                  "card=" + st.focusedNode() + " name line=" + st.tipNode() + " hovered " + peek[0]
               );

               for (String part : List.of("card.action", "card.close")) {
                  point(st, part);
                  HageQa.result(s, "read_card_kept_on_" + part, "hot_stitch".equals(st.focusedNode()), "card=" + st.focusedNode());
               }
            }
         );
         String[] locked = new String[]{""};
         script.action(
            "locked_click",
            TREE,
            0.0F,
            (mc, s) -> {
               SkillTreeScreen st = tree(mc);
               locked[0] = openNode(st, "hot_stitch", "locked");
               clickRegion(st, "node." + locked[0]);
               HageQa.result(
                  s,
                  "locked_click_says_why_without_asking",
                  locked[0].equals(st.selectedNode()) && !st.askOpen() && st.noticeText() != null,
                  "node=" + locked[0] + " notice=" + st.noticeText()
               );
            }
         );
         this.afterFrames(script, "locked_card_painted", TREE, 2);
         script.action("compare_back_to_first", TREE, 0.0F, (mc, s) -> {
            SkillTreeScreen st = tree(mc);
            HageQa.result(s, "compare_second_card", locked[0].equals(st.focusedNode()) && st.cardBox() != null, "card=" + st.focusedNode());
            clickRegion(st, "node.hot_stitch");
            HageQa.result(s, "compare_first_again", "hot_stitch".equals(st.focusedNode()) && !st.askOpen(), "card=" + st.focusedNode());
         });
         this.afterFrames(script, "compare_painted", TREE, 2);
         script.action("back_out_clear", TREE, 0.0F, (mc, s) -> tree(mc).select(null));
         this.afterFrames(script, "back_out_clear_painted", TREE, 2);
         boolean[] asked = new boolean[]{false};
         script.action("back_out_ask", TREE, 0.0F, (mc, s) -> {
            SkillTreeScreen st = tree(mc);
            clickRegion(st, "node." + openNode(st, "", "available"));
            asked[0] = st.askOpen() && !st.askReady();
         });
         this.afterFrames(script, "back_out_question_painted", TREE, 2);
         script.action(
            "back_out",
            TREE,
            0.0F,
            (mc, s) -> {
               SkillTreeScreen st = tree(mc);
               double[] empty = st.emptyGuiPoint();
               if (empty == null) {
                  throw new IllegalStateException("No empty tree space");
               } else {
                  MouseButtonEvent ev = new MouseButtonEvent(empty[0], empty[1], new MouseButtonInfo(0, 0));
                  st.mouseMoved(empty[0], empty[1]);
                  st.mouseClicked(ev, false);
                  st.mouseReleased(ev);
                  HageQa.result(
                     s,
                     "back_out_one_click_in_the_pause",
                     asked[0] && !st.askOpen() && st.selectedNode() == null && st.focusedNode() == null,
                     "asked=" + asked[0] + " ask=" + st.askOpen() + " sel=" + st.selectedNode()
                  );
                  st.select("hot_stitch");
               }
            }
         );
         script.action(
            "arrows_enter_esc",
            TREE,
            0.0F,
            (mc, s) -> {
               SkillTreeScreen st = tree(mc);
               key(st, 262);
               HageQa.result(s, "arrow_right_to_child", "hot_count".equals(st.focusedNode()), "focused=" + st.focusedNode());
               key(st, 263);
               HageQa.result(s, "arrow_left_to_parent", "hot_stitch".equals(st.focusedNode()), "focused=" + st.focusedNode());
               key(st, 262);
               key(st, 257);
               HageQa.result(s, "enter_asks", st.askOpen() && !ClientSkills.own().active("hot_count"), "ask=" + st.askOpen());
               key(st, 256);
               HageQa.result(
                  s,
                  "esc_answers_no",
                  !st.askOpen() && !st.awaitingServer() && "hot_count".equals(st.focusedNode()) && !ClientSkills.own().active("hot_count"),
                  "ask=" + st.askOpen() + " focus=" + st.focusedNode()
               );
               key(st, 257);
            }
         );
         this.afterFrames(script, "ask_for_no_button", TREE, 2);
         script.action("no_button_answers_no", TREE, 0.0F, (mc, s) -> {
            SkillTreeScreen st = tree(mc);
            clickRegion(st, "ask.no");
            HageQa.result(s, "no_answers_no", !st.askOpen() && !st.awaitingServer() && !ClientSkills.own().active("hot_count"), "ask=" + st.askOpen());
            key(st, 257);
         });
         this.afterFrames(script, "ask_for_click_away", TREE, 2);
         serverGap(script, "enter_yes");
         script.action(
            "click_away_answers_no",
            TREE,
            0.0F,
            (mc, s) -> {
               SkillTreeScreen st = tree(mc);
               advance(st, 10);
               clickRegion(st, "back");
               HageQa.result(
                  s,
                  "click_away_answers_no",
                  mc.gui.screen() == st
                     && !st.askOpen()
                     && !st.awaitingServer()
                     && "hot_count".equals(st.focusedNode())
                     && !ClientSkills.own().active("hot_count"),
                  "ask=" + st.askOpen() + " focus=" + st.focusedNode()
               );
               key(st, 257);
               key(st, 257);
               HageQa.result(s, "enter_answers_yes_unguarded", !st.askOpen() && st.awaitingServer(), "awaiting=" + st.awaitingServer());
            }
         );
         script.waitFor("enter_yes_reached_server", TREE, 0.0F, 8.0F, mc -> ClientSkills.own().active("hot_count") && !tree(mc).awaitingServer());
         script.action("focus_loose_laces", TREE, 0.0F, (mc, s) -> tree(mc).select("loose_laces"));
         this.afterFrames(script, "card_for_loose_laces", TREE, 2);
         serverGap(script, "card_button");
         script.action("card_button_asks", TREE, 0.0F, (mc, s) -> {
            SkillTreeScreen st = tree(mc);
            this.unlockAt = st.regionGuiCentre("card.action");
            clickRegion(st, "card.action");
            HageQa.result(s, "card_button_asks", st.askOpen() && !ClientSkills.own().active("loose_laces"), "ask=" + st.askOpen());
         });
         this.afterFrames(script, "card_button_double_click_gap", TREE, 2);
         script.action(
            "card_button_double_click",
            TREE,
            0.0F,
            (mc, s) -> {
               SkillTreeScreen st = tree(mc);
               MouseButtonEvent ev = new MouseButtonEvent(this.unlockAt[0], this.unlockAt[1], new MouseButtonInfo(0, 0));
               st.mouseMoved(this.unlockAt[0], this.unlockAt[1]);
               st.mouseClicked(ev, true);
               st.mouseReleased(ev);
               HageQa.result(
                  s,
                  "double_click_on_unlock_keeps_question",
                  st.askOpen() && !st.askReady() && !st.awaitingServer() && !ClientSkills.own().active("loose_laces"),
                  "ask=" + st.askOpen() + " ready=" + st.askReady()
               );
               key(st, 257);
            }
         );
         script.waitFor("loose_laces_owned", TREE, 0.0F, 8.0F, mc -> ClientSkills.own().active("loose_laces") && !tree(mc).awaitingServer());
         this.buyNow(script, "cinder_step");
         this.buyNow(script, "cold_cuff");
         this.buyNow(script, "outer_seam");
         script.action("focus_wind_in_the_furnace", TREE, 0.0F, (mc, s) -> tree(mc).select("wind_in_the_furnace"));
         this.afterFrames(script, "wind_in_the_furnace_shown", TREE, 2);
         script.action(
            "no_points_says_why",
            TREE,
            0.0F,
            (mc, s) -> {
               SkillTreeScreen st = tree(mc);
               clickRegion(st, "node.wind_in_the_furnace");
               HageQa.result(
                  s,
                  "no_points_refused_without_asking",
                  ClientSkills.pointsUnspent() == 0 && !st.askOpen() && st.noticeText() != null && st.noticeText().toLowerCase().contains("point"),
                  "unspent=" + ClientSkills.pointsUnspent() + " ask=" + st.askOpen() + " notice=" + st.noticeText()
               );
            }
         );
         script.command("level_10_before_july", TREE, 0.0F, "clover stats level @a 10");
         script.waitFor("level_10_synced", TREE, 0.0F, 6.0F, mc -> ClientSkills.pointsTotal() >= 10 && !ClientSkills.milestones().contains("july"));
         script.action("focus_packed_inferno", TREE, 0.0F, (mc, s) -> tree(mc).select("packed_inferno"));
         this.afterFrames(script, "packed_inferno_shown", TREE, 2);
         script.action(
            "locked_says_why",
            TREE,
            0.0F,
            (mc, s) -> {
               SkillTreeScreen st = tree(mc);
               clickRegion(st, "node.packed_inferno");
               HageQa.result(
                  s,
                  "locked_story_gate_refused_without_asking",
                  !st.askOpen() && !ClientSkills.own().active("packed_inferno") && st.noticeText() != null && !st.noticeText().isEmpty(),
                  "ask=" + st.askOpen() + " notice=" + st.noticeText()
               );
            }
         );
         this.captureAfterFrames(script, "04_locked_story_gate", TREE, 3);
         script.action("unlock_july_milestone", TREE, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
            QuestQa.complete(p, "prelude/jul_wolves");
            CloverSkills.syncOwner(p, List.of(), "");
            return null;
         }));
         script.waitFor("july_milestone_synced", TREE, 0.0F, 6.0F, mc -> ClientSkills.milestones().contains("july"));
         this.buyNow(script, "long_fly");
         this.buyNow(script, "dugout_slide");
         script.check("lv10_swap_replaced_twin", TREE, 0.0F, mc -> ClientSkills.own().active("dugout_slide") && !ClientSkills.own().active("long_fly"));
         script.action("click_owned_dugout_slide", TREE, 0.0F, (mc, s) -> {
            SkillTreeScreen st = tree(mc);
            st.select("dugout_slide");
         });
         this.afterFrames(script, "dugout_slide_shown", TREE, 2);
         script.action("owned_click_selects_only", TREE, 0.0F, (mc, s) -> {
            SkillTreeScreen st = tree(mc);
            clickRegion(st, "node.dugout_slide");
            HageQa.result(s, "owned_click_selects_without_asking", "dugout_slide".equals(st.selectedNode()) && !st.askOpen(), "ask=" + st.askOpen());
         });
         this.afterFrames(script, "dugout_slide_card", TREE, 2);
         serverGap(script, "refund");
         script.action("refund_asks", TREE, 0.0F, (mc, s) -> {
            SkillTreeScreen st = tree(mc);
            clickRegion(st, "card.action");
            HageQa.result(s, "one_refund_asks", st.askOpen() && ClientSkills.own().active("dugout_slide"), "ask=" + st.askOpen());
            key(st, 257);
         });
         script.waitFor("single_refund_confirmed", TREE, 0.0F, 8.0F, mc -> !ClientSkills.own().active("dugout_slide") && !tree(mc).awaitingServer());
         serverGap(script, "reset");
         script.action("erase_all_button_asks", TREE, 0.0F, (mc, s) -> {
            SkillTreeScreen st = tree(mc);
            st.select(null);
            clickRegion(st, "eraseAll");
            HageQa.result(s, "refund_all_button_asks", st.askOpen() && !ClientSkills.own().nodes().isEmpty(), "ask=" + st.askOpen());
            key(st, 256);
            key(st, 82);
         });
         this.afterFrames(script, "reset_question_painted", TREE, 2);
         this.captureAfterFrames(script, "05_reset_question", TREE, 1);
         this.guardedYes(script, "reset", mc -> !ClientSkills.own().nodes().isEmpty());
         script.waitFor("full_refund_confirmed", TREE, 0.0F, 8.0F, mc -> ClientSkills.own().nodes().isEmpty() && !tree(mc).awaitingServer());
         this.buyNow(script, "hot_stitch");
         this.buyNow(script, "loose_laces");
         this.buyNow(script, "cinder_step");
         script.action("enter_real_combat", TREE, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
            p.hurtServer(p.level(), p.damageSources().generic(), 1.0F);
            p.setHealth(p.getMaxHealth());
            return null;
         }));
         script.waitFor("in_combat_synced", TREE, 0.0F, 6.0F, mc -> ClientSkills.inCombat());
         script.action(
            "combat_refund_and_reset_refused",
            TREE,
            0.0F,
            (mc, s) -> {
               SkillTreeScreen st = tree(mc);
               st.select("hot_stitch");
               key(st, 257);
               HageQa.result(
                  s,
                  "combat_refuses_refund",
                  !st.askOpen() && ClientSkills.own().active("hot_stitch") && st.noticeText() != null && st.noticeText().toLowerCase().contains("fight"),
                  "ask=" + st.askOpen() + " notice=" + st.noticeText()
               );
               key(st, 82);
               HageQa.result(
                  s,
                  "combat_refuses_reset",
                  !st.askOpen() && st.noticeText() != null && st.noticeText().toLowerCase().contains("fight"),
                  "ask=" + st.askOpen() + " notice=" + st.noticeText()
               );
            }
         );
         this.captureAfterFrames(script, "06_in_combat_refusal", TREE, 3);
         this.buyNow(script, "cold_cuff");
         int[] noelleFrames = new int[]{0};
         script.action("switch_to_readonly_noelle", TREE, 0.0F, (mc, s) -> {
            SkillTreeScreen st = tree(mc);
            clickRegion(st, "book.noelle");
            HageQa.result(s, "switched_to_noelle", "noelle".equals(st.openBookId()), "book=" + st.openBookId());
            noelleFrames[0] = this.frames + 2;
         });
         script.waitFor("noelle_regions_rendered", TREE, 0.0F, 5.0F, mc -> this.frames >= noelleFrames[0]);
         script.action(
            "readonly_click_refused",
            TREE,
            0.0F,
            (mc, s) -> {
               SkillTreeScreen st = tree(mc);
               String firstNoelle = st.regions().stream().filter(r -> r.id().startsWith("node.")).map(r -> r.id().substring(5)).findFirst().orElse("");
               clickRegion(st, "node." + firstNoelle);
               HageQa.result(
                  s,
                  "readonly_refuses_without_asking",
                  !st.askOpen() && st.noticeText() != null && st.noticeText().toLowerCase().contains("equip"),
                  "node=" + firstNoelle + " ask=" + st.askOpen() + " notice=" + st.noticeText()
               );
               clickRegion(st, "book.magna");
               HageQa.result(s, "back_to_magna", "magna".equals(st.openBookId()), "book=" + st.openBookId());
            }
         );
         serverGap(script, "stale");
         script.action("trigger_stale_revision_error", TREE, 0.0F, (mc, s) -> ClientSkills.request(Set.of("hot_stitch"), 0));
         script.waitFor(
            "stale_revision_error_shown",
            TREE,
            0.0F,
            5.0F,
            mc -> mc.gui.screen() instanceof SkillTreeScreen st && st.noticeText() != null && !st.noticeText().isEmpty()
         );
         script.action("log_stale_notice", TREE, 0.0F, (mc, s) -> s.log("stale revision footer notice: " + tree(mc).noticeText()));
         script.action(
            "esc_cascade_test",
            TREE,
            0.0F,
            (mc, s) -> {
               SkillTreeScreen st = tree(mc);
               st.setPausedClock(false);
               st.select("outer_seam");
               key(st, 257);
               HageQa.result(s, "esc_cascade_asks", st.askOpen(), "ask=" + st.askOpen() + " notice=" + st.noticeText());
               key(st, 256);
               HageQa.result(
                  s,
                  "esc_1_answers_no",
                  !st.askOpen() && "outer_seam".equals(st.focusedNode()) && !ClientSkills.own().active("outer_seam"),
                  "focus=" + st.focusedNode()
               );
               key(st, 256);
               HageQa.result(s, "esc_2_closes_card", st.focusedNode() == null && mc.gui.screen() instanceof SkillTreeScreen, "focus=" + st.focusedNode());
               key(st, 256);
            }
         );
         script.waitFor(
            "esc_3_returns_to_grimoire_tab", SHEET, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen sh && "grimoire".equals(sh.tab())
         );
         script.action("save_window", SHEET, 0.0F, (mc, s) -> {
            this.savedWidth = mc.getWindow().getScreenWidth();
            this.savedHeight = mc.getWindow().getScreenHeight();
            this.savedGuiScale = (Integer)mc.options.guiScale().get();
            CloverTexelFrame.setQaMonitorHeight(1440);
         });
         this.sizeSet(script, "2560x1369", 2560, 1369);
         this.sizeSet(script, "2560x1440", 2560, 1440);
         script.action("install_lab_mid_fixture_and_reopen", ANY, 0.0F, (mc, s) -> {
            CloverTexelFrame.clearQaMonitorHeight();
            SkillTreeBackend.setFixture(buildMidFixture("magna"));
            SkillTreeScreen.openDirect("magna");
         });
         script.waitFor("fixture_tree_ready", TREE, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof SkillTreeScreen);
         script.action("resize_720p", TREE, 0.0F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720));
         script.waitFor("at_720p", TREE, 0.0F, 5.0F, mc -> mc.getWindow().getWidth() == 1280 && mc.getWindow().getHeight() == 720);
         this.captureAfterFrames(script, "1280_book_magna", TREE, 3);
         script.action("resize_1080p", TREE, 0.0F, (mc, s) -> GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080));
         script.waitFor("at_1080p", TREE, 0.0F, 5.0F, mc -> mc.getWindow().getWidth() == 1920 && mc.getWindow().getHeight() == 1080);

         for (int gs : GUI_SCALES) {
            String tag = gs == 0 ? "auto" : String.valueOf(gs);
            int[] waitF = new int[]{0};
            script.action("set_gs_" + tag, TREE, 0.0F, (mc, s) -> {
               mc.options.guiScale().set(gs);
               waitF[0] = this.frames + 2;
            });
            script.waitFor("wait_gs_" + tag, TREE, 0.0F, 5.0F, mc -> this.frames >= waitF[0]);
            script.action("probe_gs_" + tag, TREE, 0.0F, (mc, s) -> {
               int[] d = tree(mc).drawn();
               this.scaleProbes.add(d);
               s.log("SkillTreeScreen GUI scale " + tag + " (actual " + mc.getWindow().getGuiScale() + "): drawn=" + Arrays.toString(d));
            });
         }

         script.check(
            "gui_scale_invariant_1080p",
            TREE,
            0.0F,
            mc -> this.scaleProbes.size() == GUI_SCALES.length
               && this.scaleProbes.stream().allMatch(p -> Arrays.equals(p, this.scaleProbes.getFirst()))
               && this.scaleProbes.getFirst()[2] == CloverTexelFrame.menu(mc.getWindow()).t()
         );
         script.action("restore_gs_after_probe", TREE, 0.0F, (mc, s) -> mc.options.guiScale().set(this.savedGuiScale));

         for (String bookId : SkillTreeData.TREE_BOOKS) {
            script.action("show_1080_" + bookId, TREE, 0.0F, (mc, s) -> {
               SkillTreeBackend.setFixture(buildMidFixture(bookId));
               tree(mc).openBook(bookId);
            });
            this.captureAfterFrames(script, "1080_book_" + bookId, TREE, 2);
         }

         script.action("show_1080_card_yuno_crescent", TREE, 0.0F, (mc, s) -> {
            SkillTreeBackend.setFixture(buildMidFixture("yuno"));
            SkillTreeScreen st = tree(mc);
            st.openBook("yuno");
            st.select("a_single_feather");
         });
         this.captureAfterFrames(script, "1080_card_yuno_crescent", TREE, 2);
         int[] waitColours = new int[]{0};
         script.action("resize_colours_2560x1369", TREE, 0.0F, (mc, s) -> {
            CloverTexelFrame.setQaMonitorHeight(1440);
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 2560, 1369);
            waitColours[0] = this.frames + 4;
         });
         script.waitFor(
            "at_colours_2560x1369",
            TREE,
            0.0F,
            5.0F,
            mc -> this.frames >= waitColours[0] && mc.getWindow().getWidth() == 2560 && mc.getWindow().getHeight() == 1369
         );

         for (String bookId : List.of("asta", "sekke")) {
            script.action("colours_open_" + bookId, TREE, 0.0F, (mc, s) -> {
               SkillTreeBackend.setFixture(buildMidFixture(bookId));
               tree(mc).openBook(bookId);
            });
            this.afterFrames(script, "colours_painted_" + bookId, TREE, 2);
            script.action("colours_card_" + bookId, TREE, 0.0F, (mc, s) -> {
               SkillTreeScreen st = tree(mc);
               st.select(openNode(st, "", "available"));
            });
            this.captureAfterFrames(script, "colours_" + bookId + "_card_2560x1369", TREE, 2);
         }

         int[] wait4k = new int[]{0};
         script.action("resize_4k", TREE, 0.0F, (mc, s) -> {
            CloverTexelFrame.setQaMonitorHeight(2160);
            SkillTreeBackend.setFixture(buildMidFixture("magna"));
            tree(mc).openBook("magna");
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 3840, 2126);
            wait4k[0] = this.frames + 4;
         });
         script.waitFor("wait_4k_resize", TREE, 0.0F, 5.0F, mc -> this.frames >= wait4k[0]);
         script.action(
            "sheet_4k_math",
            TREE,
            0.0F,
            (mc, s) -> {
               Window w = mc.getWindow();
               CloverTexelFrame f = CloverTexelFrame.menu(w);
               int t = f.t();
               int[] d = tree(mc).drawn();
               HageQa.result(
                  s,
                  "sheet_4k_math",
                  w.getWidth() == 3840 && w.getHeight() == 2126 && t == 4 && d[2] == t && d[0] == f.centreX(840) && d[1] == f.centreY(472),
                  "window=" + w.getWidth() + "x" + w.getHeight() + " frame.t=" + t + " drawn=" + Arrays.toString(d)
               );
            }
         );
         this.captureAfterFrames(script, "4k_book_magna", TREE, 2);
         script.action("restore_window_and_clear_fixture", TREE, 0.0F, (mc, s) -> {
            CloverTexelFrame.clearQaMonitorHeight();
            SkillTreeBackend.setFixture(null);
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight);
            mc.options.guiScale().set(this.savedGuiScale);
            mc.gui.setScreen(null);
         });
         script.waitFor("back_in_world", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null && mc.getWindow().getScreenWidth() == this.savedWidth);
         script.waitFor("hud_notice_active", GAME, 0.0F, 4.0F, mc -> SkillTreeNotices.activeNotice() != null);
         script.capture("hud_notice_move_learned", GAME, 0.3F);
         script.action("enter_battle_magna", GAME, 0.1F, (mc, s) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
         script.waitFor(
            "battle_magna_open",
            GAME,
            0.0F,
            5.0F,
            mc -> BattleMode.on()
               && BattleMode.bar() != null
               && BattleMode.bar().slots().size() == 9
               && "magna_cinder_step".equals(BattleMode.bar().slots().get(5).icon())
         );
         script.action("wheel_magna_flamedash", GAME, 0.0F, (mc, s) -> {
            for (int k = 0; k < 7 && BattleMode.qaSelectedSlot(mc.player) != 5; k++) {
               UiPortScenario.scroll(mc, -1.0);
            }
         });
         script.waitFor(
            "magna_flamedash_selected",
            GAME,
            0.0F,
            4.0F,
            mc -> "magna_cinder_step".equals(BattleMode.qaSelectedMove(mc.player)) && BattleMode.qaSelectedSlot(mc.player) == 5
         );
         script.capture("bar_magna_flamedash", GAME, 0.55F);
         rebindCheck(script, "magna_slot6", 5, 86, "V");
         script.action("refund_magna_skills", GAME, 0.0F, (mc, s) -> runSkillCommand(mc, "clover skill reset"));
         script.waitFor(
            "magna_selection_repaired_after_refund",
            GAME,
            0.0F,
            5.0F,
            mc -> BattleMode.qaSelectedSlot(mc.player) != 5
               && !"magna_cinder_step".equals(BattleMode.qaSelectedMove(mc.player))
               && BattleMode.bar() != null
               && !BattleMode.bar().slots().get(5).move()
         );
         script.action("bind_asta_and_learn_hilt", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("asta"));
            runServerSkillCommand(p, "clover skill reset");
            runServerSkillCommand(p, "clover skill learn braced_wrists");
            runServerSkillCommand(p, "clover skill learn hilt_check");
            return null;
         }));
         script.waitFor(
            "asta_bar_with_hilt_bash_away",
            GAME,
            0.0F,
            8.0F,
            mc -> BattleMode.bar() != null
               && "asta".equals(BattleMode.bar().look().id())
               && !BattleMode.bar().slots().get(3).move()
               && "asta_hilt_check".equals(BattleMode.bar().slots().get(4).icon())
               && BattleMode.bar().slots().get(4).unlock().away()
         );
         script.action("asta_press_key5_sheathed", GAME, 0.0F, (mc, s) -> KeyMapping.click(BattleMode.slotKey(4).getKey()));
         script.waitFor(
            "asta_draw_first_tag", GAME, 0.0F, 4.0F, mc -> BattleMode.bar() != null && BattleMode.bar().tag() != null && BattleMode.bar().tag().at() == 4
         );
         script.action("asta_draw_sword", GAME, 0.0F, (mc, s) -> KeyMapping.click(BattleMode.slotKey(0).getKey()));
         script.waitFor("asta_hilt_bash_ready_after_draw", GAME, 0.0F, 6.0F, mc -> BattleMode.bar() != null && !BattleMode.bar().slots().get(4).unlock().away());
         script.action("asta_wheel_to_hilt_bash", GAME, 0.0F, (mc, s) -> {
            for (int k = 0; k < 9 && BattleMode.qaSelectedSlot(mc.player) != 4; k++) {
               UiPortScenario.scroll(mc, -1.0);
            }
         });
         script.waitFor(
            "asta_wheel_hit_slot4",
            GAME,
            0.0F,
            4.0F,
            mc -> BattleMode.qaSelectedSlot(mc.player) == 4 && "asta_hilt_check".equals(BattleMode.qaSelectedMove(mc.player))
         );
         script.capture("bar_asta_hiltbash", GAME, 0.55F);
         rebindCheck(script, "asta_slot5", 4, 74, "J");
         script.action("bind_heath_and_learn_rime", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("heath"));
            runServerSkillCommand(p, "clover skill reset");
            runServerSkillCommand(p, "clover skill learn rime_dial");
            return null;
         }));
         script.waitFor(
            "heath_bar_has_rime_ward",
            GAME,
            0.0F,
            8.0F,
            mc -> BattleMode.bar() != null && "heath".equals(BattleMode.bar().look().id()) && "heath_rime_dial".equals(BattleMode.bar().slots().get(6).icon())
         );
         script.action("heath_wheel_to_rime_ward", GAME, 0.0F, (mc, s) -> {
            for (int k = 0; k < 9 && BattleMode.qaSelectedSlot(mc.player) != 6; k++) {
               UiPortScenario.scroll(mc, -1.0);
            }
         });
         script.waitFor(
            "heath_wheel_hit_slot6",
            GAME,
            0.0F,
            4.0F,
            mc -> BattleMode.qaSelectedSlot(mc.player) == 6 && "heath_rime_dial".equals(BattleMode.qaSelectedMove(mc.player))
         );
         script.capture("bar_heath_rimeward", GAME, 0.55F);
         rebindCheck(script, "heath_slot7", 6, 78, "N");
         script.action("bind_revchi_and_learn_ransom", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("revchi"));
            runServerSkillCommand(p, "clover skill reset");
            runServerSkillCommand(p, "clover skill learn loose_end");
            return null;
         }));
         script.waitFor(
            "revchi_bar_has_ransom",
            GAME,
            0.0F,
            8.0F,
            mc -> BattleMode.bar() != null
               && "revchi".equals(BattleMode.bar().look().id())
               && "revchi_loose_end".equals(BattleMode.bar().slots().get(2).icon())
         );
         script.action("select_revchi_ransom", GAME, 0.0F, (mc, s) -> {
            for (int k = 0; k < 9 && BattleMode.qaSelectedSlot(mc.player) != 2; k++) {
               UiPortScenario.scroll(mc, -1.0);
            }
         });
         script.waitFor(
            "revchi_ransom_selected",
            GAME,
            0.0F,
            4.0F,
            mc -> BattleMode.qaSelectedSlot(mc.player) == 2 && "revchi_loose_end".equals(BattleMode.qaSelectedMove(mc.player))
         );
         script.capture("bar_revchi_ransom", GAME, 0.55F);
         rebindCheck(script, "revchi_slot3", 2, 77, "M");
         script.action("swap_back_to_magna", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
            return null;
         }));
         script.waitFor(
            "book_swap_repairs_selection",
            GAME,
            0.0F,
            8.0F,
            mc -> BattleMode.bar() != null && "magna".equals(BattleMode.bar().look().id()) && !"revchi_loose_end".equals(BattleMode.qaSelectedMove(mc.player))
         );
         script.check("no_action_bar_or_vanilla_title", GAME, 0.0F, mc -> !this.actionBarSeen);
         script.command("skills_default", GAME, 0.1F, "clover skill default");
         script.command("creative", GAME, 0.1F, "gamemode creative @a");
         script.command("normal", GAME, 0.1F, "difficulty normal");
         script.done(GAME, 0.2F);
      }
   }

   private void sizeSet(ClientAudit.Script script, String tag, int w, int h) {
      int[] start = new int[]{0};
      script.action(tag + "_open_emenu", ANY, 0.0F, (mc, s) -> {
         SkillTreeBackend.setFixture(null);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h);
         CloverStatSheetScreen.openGrimoireQuiet();
         start[0] = this.frames;
      });
      script.waitFor(
         tag + "_emenu_ready",
         SHEET,
         0.0F,
         8.0F,
         mc -> mc.gui.screen() instanceof CloverStatSheetScreen sheet
            && "grimoire".equals(sheet.tab())
            && sheet.paintedRegions().stream().anyMatch(r -> r.id().equals("act.skill_tree"))
            && (mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h || this.frames - start[0] > 60)
      );
      script.action(
         tag + "_window_size",
         SHEET,
         0.0F,
         (mc, s) -> HageQa.result(
            s,
            tag + "_window_size",
            mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h,
            "asked " + w + "x" + h + " got " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight()
         )
      );
      this.captureAfterFrames(script, tag + "_01_emenu_grimoire", SHEET, 3);
      script.action(tag + "_click_skill_tree", SHEET, 0.0F, (mc, s) -> this.clickSkillTreeButton(mc));
      script.waitFor(tag + "_tree_open", TREE, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof SkillTreeScreen st && !st.regions().isEmpty());
      this.captureAfterFrames(script, tag + "_02_skill_tree", TREE, 3);
      script.action(tag + "_tree_matches_emenu", TREE, 0.0F, (mc, s) -> this.sameSheet(mc, s, tag));
      script.action(tag + "_fixture_magna", TREE, 0.0F, (mc, s) -> {
         SkillTreeBackend.setFixture(buildMidFixture("magna"));
         SkillTreeScreen st = tree(mc);
         st.setPausedClock(true);
         st.openBook("magna");
         st.select("packed_inferno");
      });
      this.afterFrames(script, tag + "_warmup_shown", TREE, 2);
      script.action(tag + "_hover_preview", TREE, 0.0F, (mc, s) -> {
         SkillTreeScreen st = tree(mc);
         st.select(null);
         point(st, "node.packed_inferno");
      });
      this.captureAfterFrames(script, tag + "_02b_hover_preview", TREE, 2);
      int[][] previewBox = new int[][]{null};
      script.action(
         tag + "_hover_preview_check",
         TREE,
         0.0F,
         (mc, s) -> {
            SkillTreeScreen st = tree(mc);
            previewBox[0] = st.cardBox();
            HageQa.result(
               s,
               tag + "_hover_previews_card",
               previewOnly(st, "packed_inferno"),
               "preview=" + st.previewNode() + " focus=" + st.focusedNode() + " name line=" + st.tipNode() + " regions=" + askRegions(st)
            );
         }
      );
      script.action(tag + "_locked_click", TREE, 0.0F, (mc, s) -> {
         SkillTreeScreen st = tree(mc);
         clickRegion(st, "node.packed_inferno");
         HageQa.result(s, tag + "_locked_says_why", !st.askOpen() && st.noticeText() != null, "notice=" + st.noticeText());
      });
      this.captureAfterFrames(script, tag + "_03_locked_reason", TREE, 2);
      script.action(
         tag + "_click_keeps_preview_place",
         TREE,
         0.0F,
         (mc, s) -> HageQa.result(
            s,
            tag + "_click_fixes_preview_in_place",
            previewBox[0] != null
               && Arrays.equals(previewBox[0], tree(mc).cardBox())
               && tree(mc).previewNode() == null
               && region(tree(mc), "card.close") != null,
            "preview=" + Arrays.toString(previewBox[0]) + " card=" + Arrays.toString(tree(mc).cardBox())
         )
      );
      String[] peek = new String[]{""};
      script.action(tag + "_hover_other", TREE, 0.0F, (mc, s) -> {
         peek[0] = openNode(tree(mc), "packed_inferno", null);
         point(tree(mc), "node." + peek[0]);
      });
      this.captureAfterFrames(script, tag + "_03b_card_held_hover", TREE, 2);
      script.action(
         tag + "_card_held_check",
         TREE,
         0.0F,
         (mc, s) -> HageQa.result(
            s,
            tag + "_card_held_with_name_line",
            "packed_inferno".equals(tree(mc).focusedNode()) && peek[0].equals(tree(mc).tipNode()),
            "card=" + tree(mc).focusedNode() + " name line=" + tree(mc).tipNode()
         )
      );
      script.action(tag + "_node_question", TREE, 0.0F, (mc, s) -> {
         SkillTreeScreen st = tree(mc);
         st.select(null);
         clickRegion(st, "node." + firstAskable(st));
      });
      this.afterFrames(script, tag + "_node_question_painted", TREE, 2);
      script.action(
         tag + "_node_question_check",
         TREE,
         0.0F,
         (mc, s) -> HageQa.result(s, tag + "_question_at_node", tree(mc).askOpen() && askInsideSheet(tree(mc)), "regions=" + askRegions(tree(mc)))
      );
      this.captureAfterFrames(script, tag + "_04_question_yes_dim", TREE, 1);
      script.action(tag + "_yes_bright", TREE, 0.0F, (mc, s) -> {
         SkillTreeScreen st = tree(mc);
         advance(st, 10);
         HageQa.result(s, tag + "_yes_ready_after_pause", st.askOpen() && st.askReady(), "ready=" + st.askReady());
      });
      this.captureAfterFrames(script, tag + "_04b_question_yes_bright", TREE, 1);
      script.action(tag + "_double_click_first", TREE, 0.0F, (mc, s) -> {
         SkillTreeScreen st = tree(mc);
         key(st, 256);
         this.askedNode = firstAskable(st);
         this.writtenAtAsk = st.written().size();
         clickRegion(st, "node." + this.askedNode);
      });
      this.afterFrames(script, tag + "_double_click_gap", TREE, 2);
      script.action(
         tag + "_double_click_second",
         TREE,
         0.0F,
         (mc, s) -> {
            SkillTreeScreen st = tree(mc);
            clickRegion(st, "node." + this.askedNode);
            HageQa.result(
               s,
               tag + "_double_click_keeps_question",
               st.askOpen() && !st.askReady() && st.written().size() == this.writtenAtAsk,
               "ask=" + st.askOpen() + " ready=" + st.askReady() + " written=" + st.written().size()
            );
         }
      );
      this.captureAfterFrames(script, tag + "_04c_after_double_click", TREE, 1);
      script.action(tag + "_reset_question", TREE, 0.0F, (mc, s) -> {
         SkillTreeScreen st = tree(mc);
         key(st, 256);
         st.select(null);
         key(st, 82);
      });
      this.afterFrames(script, tag + "_reset_question_painted", TREE, 2);
      script.action(
         tag + "_reset_question_check",
         TREE,
         0.0F,
         (mc, s) -> HageQa.result(s, tag + "_reset_asks", tree(mc).askOpen() && askInsideSheet(tree(mc)), "regions=" + askRegions(tree(mc)))
      );
      this.captureAfterFrames(script, tag + "_05_reset_question", TREE, 1);
      script.action(tag + "_large_tree", TREE, 0.0F, (mc, s) -> {
         SkillTreeScreen st = tree(mc);
         key(st, 256);
         SkillTreeBackend.setFixture(buildMidFixture("luck"));
         st.openBook("luck");
      });
      this.afterFrames(script, tag + "_luck_painted", TREE, 2);
      script.action(tag + "_zoom_and_pan", TREE, 0.0F, (mc, s) -> {
         SkillTreeScreen st = tree(mc);
         clickRegion(st, "zoom");
         HageQa.result(s, tag + "_zoom_button_x2", st.zoom() == 2, "zoom=" + st.zoom());
         st.setView(2, 120, 4);
      });
      this.captureAfterFrames(script, tag + "_06_zoom2_panned", TREE, 2);
      script.action(tag + "_zoom2_question", TREE, 0.0F, (mc, s) -> {
         SkillTreeScreen st = tree(mc);
         clickRegion(st, "node." + edgeAskable(st));
      });
      this.afterFrames(script, tag + "_zoom2_question_painted", TREE, 2);
      script.action(
         tag + "_zoom2_question_check",
         TREE,
         0.0F,
         (mc, s) -> HageQa.result(
            s, tag + "_zoom2_question_inside_sheet", tree(mc).zoom() == 2 && tree(mc).askOpen() && askInsideSheet(tree(mc)), "regions=" + askRegions(tree(mc))
         )
      );
      this.captureAfterFrames(script, tag + "_07_zoom2_question", TREE, 1);
      script.action(tag + "_unzoom", TREE, 0.0F, (mc, s) -> {
         SkillTreeScreen st = tree(mc);
         key(st, 256);
         st.setView(1, 0, 0);
         st.setPausedClock(false);
      });
   }

   private void sameSheet(Minecraft mc, ClientAudit.Script s, String tag) {
      int[] d = tree(mc).drawn();
      int t = CloverTexelFrame.menu(mc.getWindow()).t();
      HageQa.result(
         s,
         tag + "_tree_sheet_matches_emenu",
         Arrays.equals(d, this.sheetDrawn) && d[2] == t && Arrays.equals(tree(mc).sheetTexels(), new int[]{840, 472}),
         "window="
            + mc.getWindow().getWidth()
            + "x"
            + mc.getWindow().getHeight()
            + " emenu="
            + Arrays.toString(this.sheetDrawn)
            + " tree="
            + Arrays.toString(d)
            + " frame.t="
            + t
            + " monitorH="
            + CloverTexelFrame.monitorHeight(mc.getWindow())
      );
   }

   private void clickSkillTreeButton(Minecraft mc) {
      CloverStatSheetScreen sheet = (CloverStatSheetScreen)mc.gui.screen();
      StatSheetLayout.Region btn = sheet.paintedRegions().stream().filter(r -> r.id().equals("act.skill_tree")).findFirst().orElseThrow();
      this.sheetDrawn = sheet.drawn();
      double gs = mc.getWindow().getGuiScale();
      double gx = (this.sheetDrawn[0] + (btn.x() + btn.w() / 2.0) * this.sheetDrawn[2]) / gs;
      double gy = (this.sheetDrawn[1] + (btn.y() + btn.h() / 2.0) * this.sheetDrawn[2]) / gs;
      MouseButtonEvent down = new MouseButtonEvent(gx, gy, new MouseButtonInfo(0, 0));
      sheet.mouseClicked(down, false);
      sheet.mouseReleased(down);
   }

   private void askByClick(ClientAudit.Script script, String id) {
      script.action("reveal_" + id, TREE, 0.0F, (mc, s) -> {
         SkillTreeScreen st = tree(mc);
         st.setPausedClock(true);
         this.pointsAtAsk = ClientSkills.pointsUnspent();
         if (!st.regions().stream().anyMatch(r -> r.id().equals("node." + id))) {
            st.select(id);
         }
      });
      this.afterFrames(script, "revealed_" + id, TREE, 2);
      script.action("click_" + id, TREE, 0.0F, (mc, s) -> clickRegion(tree(mc), "node." + id));
      this.afterFrames(script, "asked_" + id, TREE, 2);
   }

   private void guardedYes(ClientAudit.Script script, String tag, Predicate<Minecraft> unchanged) {
      script.action(
         tag + "_guarded_yes",
         TREE,
         0.0F,
         (mc, s) -> {
            SkillTreeScreen st = tree(mc);
            int sentBefore = SkillTreeBackend.confirmsSent();
            HageQa.result(
               s,
               tag + "_question_open",
               st.askOpen() && !st.askReady() && askInsideSheet(st) && unchanged.test(mc),
               "ask=" + st.askOpen() + " regions=" + askRegions(st)
            );
            clickRegion(st, "ask.yes");
            HageQa.result(
               s,
               tag + "_double_click_guarded",
               st.askOpen() && !st.awaitingServer() && unchanged.test(mc),
               "ask=" + st.askOpen() + " awaiting=" + st.awaitingServer()
            );
            advance(st, 4);
            clickRegion(st, "ask.yes");
            advance(st, 7);
            HageQa.result(s, tag + "_early_yes_restarts_pause", st.askOpen() && !st.askReady() && unchanged.test(mc), "ready=" + st.askReady());
            advance(st, 1);
            HageQa.result(s, tag + "_ready_after_pause", st.askReady(), "ready=" + st.askReady());
            clickRegion(st, "ask.yes");
            st.yes();
            int sent = SkillTreeBackend.confirmsSent() - sentBefore;
            HageQa.result(
               s,
               tag + "_yes_sends_once",
               !st.askOpen() && st.awaitingServer() && sent == 1,
               "ask=" + st.askOpen() + " awaiting=" + st.awaitingServer() + " sent=" + sent
            );
         }
      );
   }

   private void buyNow(ClientAudit.Script script, String id) {
      serverGap(script, "buy_" + id);
      script.action("buy_" + id, TREE, 0.0F, (mc, s) -> {
         SkillTreeScreen st = tree(mc);
         st.ask(id);
         HageQa.result(s, "asks_for_" + id, st.askOpen(), "notice=" + st.noticeText());
         st.answerYesForQa();
      });
      script.waitFor("owns_" + id, TREE, 0.0F, 8.0F, mc -> ClientSkills.own().active(id) && !tree(mc).awaitingServer());
   }

   private static void serverGap(ClientAudit.Script script, String name) {
      long[] start = new long[]{Long.MIN_VALUE};
      script.waitFor("gap_" + name, TREE, 0.0F, 5.0F, mc -> {
         long now = mc.level.getGameTime();
         if (start[0] == Long.MIN_VALUE) {
            start[0] = now;
         }

         return now - start[0] >= 7L;
      });
   }

   private static String firstAskable(SkillTreeScreen st) {
      for (SkillTreeScreen.Region r : st.regions()) {
         String id = r.id().startsWith("node.") ? r.id().substring(5) : null;
         if (id != null && !st.written().contains(id)) {
            st.ask(id);
            if (st.askOpen()) {
               key(st, 256);
               return id;
            }
         }
      }

      throw new IllegalStateException("No visible node to ask for in " + st.openBookId());
   }

   private static String edgeAskable(SkillTreeScreen st) {
      SkillTreeScreen.Region best = null;

      for (SkillTreeScreen.Region r : st.regions()) {
         String id = r.id().startsWith("node.") ? r.id().substring(5) : null;
         if (id != null && !st.written().contains(id) && (best == null || r.y() + r.h() > best.y() + best.h())) {
            st.ask(id);
            if (st.askOpen()) {
               key(st, 256);
               best = r;
            }
         }
      }

      if (best == null) {
         throw new IllegalStateException("No visible node to ask for in " + st.openBookId());
      } else {
         return best.id().substring(5);
      }
   }

   @Nullable
   private static SkillTreeScreen.Region region(SkillTreeScreen st, String id) {
      for (SkillTreeScreen.Region r : st.regions()) {
         if (r.id().equals(id)) {
            return r;
         }
      }

      return null;
   }

   private static boolean askInsideSheet(SkillTreeScreen st) {
      int[] sheet = st.sheetTexels();

      for (String id : List.of("ask", "ask.yes", "ask.no")) {
         SkillTreeScreen.Region r = region(st, id);
         if (r == null || r.x() < 0 || r.y() < 0 || r.x() + r.w() > sheet[0] || r.y() + r.h() > sheet[1]) {
            return false;
         }
      }

      return true;
   }

   private static String askRegions(SkillTreeScreen st) {
      return st.regions().stream().filter(r -> r.id().startsWith("ask")).toList().toString();
   }

   private static SkillTreeScreen tree(Minecraft mc) {
      return (SkillTreeScreen)mc.gui.screen();
   }

   private static void key(SkillTreeScreen st, int key) {
      st.keyPressed(new KeyEvent(key, 0, 0));
   }

   private static void advance(SkillTreeScreen st, int steps) {
      for (int i = 0; i < steps; i++) {
         st.advanceClockForQa(0.1);
      }
   }

   private static void runSkillCommand(Minecraft mc, String baseCommand) throws Exception {
      HageQa.onServer(mc, p -> {
         runServerSkillCommand(p, baseCommand);
         return null;
      });
   }

   private static void runServerSkillCommand(ServerPlayer player, String baseCommand) {
      MinecraftServer server = player.level().getServer();
      String full = baseCommand + " " + player.getScoreboardName();
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), full);
   }

   private void afterFrames(ClientAudit.Script script, String name, Class<?> screen, int waitFrames) {
      int[] target = new int[]{0};
      script.action("mark_" + name, screen, 0.0F, (mc, s) -> target[0] = this.frames + waitFrames);
      script.waitFor("render_" + name, screen, 0.0F, 5.0F, mc -> this.frames >= target[0]);
   }

   private void firstHover(ClientAudit.Script script) {
      record Sample(String id, String state) {
      }

      script.action(
         "open_luck",
         GAME,
         0.0F,
         (mc, s) -> {
            this.savedWidth = mc.getWindow().getScreenWidth();
            this.savedHeight = mc.getWindow().getScreenHeight();
            CloverTexelFrame.setQaMonitorHeight(1080);
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
            SkillTreeBackend.setFixture(
               new SkillTreeBackend.Fixture("luck", List.of("luck"), 3, Set.of("church_hearth"), Map.of("luck", List.of("bright_sole")), false, true)
            );
            SkillTreeScreen.openDirect("luck");
         }
      );
      script.waitFor(
         "luck_ready",
         TREE,
         0.0F,
         8.0F,
         mc -> mc.getWindow().getWidth() == 1920 && mc.getWindow().getHeight() == 1080 && tree(mc).regionGuiCentre("node.skipping_spark") != null
      );

      for (Sample sample : List.of(new Sample("skipping_spark", "available"), new Sample("far_conductor", "locked"), new Sample("bright_sole", "written"))) {
         script.action(
            "hover_" + sample.id(),
            TREE,
            0.0F,
            (mc, s) -> {
               SkillTreeScreen st = tree(mc);
               int before = this.frames;
               point(st, "node." + sample.id());
               this.nextFrameCapture = () -> {
                  s.captureFrame(mc, "first_hover_" + sample.id());
                  HageQa.result(
                     s,
                     "first_frame_" + sample.id(),
                     this.frames == before + 1
                        && previewOnly(st, sample.id())
                        && sample.state().equals(st.stateOf(sample.id()))
                        && st.written().equals(List.of("bright_sole")),
                     "frame " + before + " -> " + this.frames + ", preview=" + st.previewNode() + ", state=" + st.stateOf(sample.id())
                  );
               };
            }
         );
         script.waitFor("captured_" + sample.id(), TREE, 0.0F, 5.0F, mc -> this.nextFrameCapture == null);
      }

      script.action("click_spark", TREE, 0.0F, (mc, s) -> clickRegion(tree(mc), "node.skipping_spark"));
      script.check(
         "asks_before_spending", TREE, 0.0F, mc -> tree(mc).askOpen() && tree(mc).written().equals(List.of("bright_sole")) && !tree(mc).awaitingServer()
      );
      this.closeFixtureCards(script);
   }

   private void descriptionCards(ClientAudit.Script script) {
      record Example(String book, String node) {
      }

      script.action("open_description_cards", GAME, 0.0F, (mc, s) -> {
         this.savedWidth = mc.getWindow().getScreenWidth();
         this.savedHeight = mc.getWindow().getScreenHeight();
         CloverTexelFrame.setQaMonitorHeight(1080);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
         SkillTreeBackend.setFixture(buildMidFixture("magna"));
         SkillTreeScreen.openDirect("magna");
      });
      script.waitFor("description_screen_ready", TREE, 0.0F, 8.0F, mc -> mc.getWindow().getWidth() == 1920 && mc.getWindow().getHeight() == 1080);

      for (Example item : List.of(new Example("magna", "hot_stitch"), new Example("mimosa", "walk_beside_me"), new Example("asta", "hilt_check"))) {
         script.action("read_" + item.node(), TREE, 0.0F, (mc, s) -> {
            SkillTreeBackend.setFixture(buildMidFixture(item.book()));
            SkillTreeScreen screen = tree(mc);
            screen.openBook(item.book());
            screen.select(item.node());
         });
         script.waitFor(
            "card_" + item.node(),
            TREE,
            0.0F,
            5.0F,
            mc -> item.book().equals(tree(mc).openBookId()) && item.node().equals(tree(mc).focusedNode()) && tree(mc).cardBox() != null
         );
         this.captureAfterFrames(script, "detail_" + item.book(), TREE, 3);
      }

      this.closeFixtureCards(script);
   }

   private void closeFixtureCards(ClientAudit.Script script) {
      script.action("close_fixture_cards", TREE, 0.0F, (mc, s) -> {
         SkillTreeBackend.setFixture(null);
         CloverTexelFrame.clearQaMonitorHeight();
         mc.gui.setScreen(null);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.savedWidth, this.savedHeight);
      });
      script.waitFor("fixture_cards_closed", GAME, 0.0F, 5.0F, mc -> mc.gui.screen() == null);
   }

   private void captureAfterFrames(ClientAudit.Script script, String name, Class<?> screen, int waitFrames) {
      this.afterFrames(script, name, screen, waitFrames);
      script.capture(name, screen, 0.0F);
   }

   private static void rebindCheck(ClientAudit.Script script, String tag, int slotIndex, int glfwKey, String expectedCap) {
      script.action("rebind_" + tag, GAME, 0.0F, (mc, s) -> {
         BattleMode.slotKey(slotIndex).setKey(Type.KEYSYM.getOrCreate(glfwKey));
         KeyMapping.resetMapping();
      });
      script.waitFor("keycap_" + tag, GAME, 0.0F, 4.0F, mc -> BattleMode.bar() != null && expectedCap.equals(BattleMode.bar().slots().get(slotIndex).key()));
      script.action("restore_" + tag, GAME, 0.0F, (mc, s) -> {
         BattleMode.slotKey(slotIndex).setKey(BattleMode.slotKey(slotIndex).getDefaultKey());
         KeyMapping.resetMapping();
      });
   }

   private static void point(SkillTreeScreen st, String id) {
      double[] pt = st.regionGuiCentre(id);
      if (pt == null) {
         throw new IllegalStateException("Missing SkillTreeScreen region: " + id);
      } else {
         st.mouseMoved(pt[0], pt[1]);
      }
   }

   private static boolean previewOnly(SkillTreeScreen st, String id) {
      return id.equals(st.previewNode())
         && st.cardBox() != null
         && st.focusedNode() == null
         && st.selectedNode() == null
         && !st.askOpen()
         && st.tipNode() == null
         && st.regions().stream().noneMatch(r -> r.id().startsWith("card") || r.id().equals("body"));
   }

   private static String openNode(SkillTreeScreen st, String not, @Nullable String state) {
      List<SkillTreeScreen.Region> all = st.regions();

      for (SkillTreeScreen.Region r : all) {
         if (r.id().startsWith("node.") && !r.id().equals("node." + not)) {
            String id = r.id().substring(5);
            int cx = r.x() + r.w() / 2;
            int cy = r.y() + r.h() / 2;
            boolean covered = all.stream()
               .anyMatch(o -> (o.id().startsWith("card") || o.id().equals("body") || o.id().startsWith("ask")) && o.contains(cx, cy));
            if (!covered && (state == null || state.equals(st.stateOf(id)))) {
               return id;
            }
         }
      }

      throw new IllegalStateException("No uncovered " + state + " skill in " + st.openBookId());
   }

   static void clickRegion(SkillTreeScreen st, String id) {
      double[] pt = st.regionGuiCentre(id);
      if (pt == null) {
         throw new IllegalStateException("Missing SkillTreeScreen region: " + id);
      } else {
         st.mouseMoved(pt[0], pt[1]);
         MouseButtonEvent ev = new MouseButtonEvent(pt[0], pt[1], new MouseButtonInfo(0, 0));
         st.mouseClicked(ev, false);
         st.mouseReleased(ev);
      }
   }

   private static SkillTreeBackend.Fixture buildMidFixture(String bookId) {
      SkillTreeText text = new SkillTreeText(SkillTreeBackend.lang());
      Map<String, SkillTreeData.Tree> all = SkillTreeData.loadAll(text, SkillTreeBackend::moveName, SkillTreeBackend.dodgeName());
      SkillTreeData.Tree tr = all.get(bookId);
      SkillTreeRules rules = new SkillTreeRules(tr);
      Set<String> ms = Set.of("church_hearth", "first_lesson", "oath");
      SkillTreeRules.PlayerView empty = new SkillTreeRules.PlayerView(6, ms, List.of(), false, true);
      List<String> written = List.of();

      for (String id : tr.builds().getFirst().order()) {
         if (written.size() < 4) {
            written = rules.toggle(empty, written, id).draft();
         }
      }

      List<String> owned = new ArrayList<>();
      owned.add(bookId);

      for (String extra : List.of("magna", "noelle", "asta")) {
         if (!owned.contains(extra) && owned.size() < 3) {
            owned.add(extra);
         }
      }

      Map<String, List<String>> writtenMap = new LinkedHashMap<>();
      writtenMap.put(bookId, written);
      return new SkillTreeBackend.Fixture(bookId, owned, 6, ms, writtenMap, false, true);
   }
}
