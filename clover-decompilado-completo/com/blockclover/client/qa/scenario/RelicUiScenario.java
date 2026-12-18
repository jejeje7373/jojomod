package com.blockclover.client.qa.scenario;

import com.blockclover.client.loot.LootRevealScreen;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.relic.RelicKeys;
import com.blockclover.client.relic.RelicView;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.paint.StatSheetLayout;
import com.blockclover.client.ui.relic.RelicChoiceScreen;
import com.blockclover.client.ui.reveal.GrimoireRevealPaint;
import com.blockclover.client.ui.reveal.GrimoireRevealScreen;
import com.blockclover.client.ui.roll.GrimoireRollPaint;
import com.blockclover.client.ui.roll.GrimoireRollScreen;
import com.blockclover.client.ui.roll.RaceStatusRollScreen;
import com.blockclover.client.ui.skilltree.SkillTreeBackend;
import com.blockclover.client.ui.skilltree.SkillTreeScreen;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.loot.RewardChests;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.loot.TrinketLoot;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.GrimoireRevealPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.relic.LegacyRelicItem;
import com.blockclover.relic.RelicMigration;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.Slot;
import com.blockclover.relic.reward.ScrollRewardPools;
import com.blockclover.relic.reward.ScrollRewardRules;
import com.blockclover.relic.reward.ScrollRewardState;
import com.blockclover.relic.reward.ScrollRewards;
import com.blockclover.skill.CloverSkills;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.LevelRules;
import com.blockclover.stats.StatTutorial;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class RelicUiScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> SHEET = CloverStatSheetScreen.class;
   private static final Class<?> TREE = SkillTreeScreen.class;
   private static final String TOME = "tome_reversal";
   private static final String SCROLL = "scroll_judgment_pillars";
   private final boolean fitCheck = "menu_fit".equals(System.getProperty("blockclover.qa.variant"));
   private int sentBefore;
   private int width;
   private int height;
   private int scale;

   @Override
   public String description() {
      return this.fitCheck
         ? "Live E resize through 3x, grimoire reveal and both reroll panels at menu zoom"
         : "E menu, level 10 Stage unlock, skill tree, RELICS and V/C cooldowns at 854×480, 1920×1080 and 2560×1440";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   private static boolean has(CloverStatSheetScreen sheet, String id) {
      return sheet.paintedRegions().stream().anyMatch(r -> id.equals(r.id()));
   }

   private static void page(ClientAudit.Script s, String name, String tab, String control) {
      s.waitFor(name, ANY, 0.0F, 5.0F, mc -> mc.gui.screen() instanceof CloverStatSheetScreen sheet && tab.equals(sheet.tab()) && has(sheet, control));
   }

   private static void click(Minecraft mc, int[] drawn, double x, double y) {
      Screen screen = mc.gui.screen();
      double gui = mc.getWindow().getGuiScale();
      MouseButtonEvent event = new MouseButtonEvent((drawn[0] + x * drawn[2]) / gui, (drawn[1] + y * drawn[2]) / gui, new MouseButtonInfo(0, 0));
      screen.mouseClicked(event, false);
      screen.mouseReleased(event);
   }

   private static void click(ClientAudit.Script s, String name, String id) {
      s.action(name, SHEET, 0.0F, (mc, audit) -> {
         CloverStatSheetScreen sheet = (CloverStatSheetScreen)mc.gui.screen();
         StatSheetLayout.Region r = sheet.paintedRegions().stream().filter(region -> id.equals(region.id())).findFirst().orElseThrow();
         click(mc, sheet.drawn(), r.x() + r.w() / 2.0, r.y() + r.h() / 2.0);
      });
   }

   private static void capture(ClientAudit.Script s, String name, Class<?> screen) {
      s.action(
         name + "_bounds",
         screen,
         0.1F,
         (mc, audit) -> {
            int[] d = mc.gui.screen() instanceof SkillTreeScreen tree ? tree.drawn() : ((CloverStatSheetScreen)mc.gui.screen()).drawn();
            CloverTexelFrame f = CloverTexelFrame.menu(mc.getWindow());
            int w = 840;
            int h = 472;
            int right = f.width() - d[0] - w * d[2];
            int bottom = f.height() - d[1] - h * d[2];
            HageQa.result(
               audit,
               name + "_centred_and_whole",
               d[2] == f.t()
                  && d[2] == Math.min(f.width() / w, f.height() / h)
                  && d[0] >= 0
                  && d[1] >= 0
                  && right >= 0
                  && bottom >= 0
                  && Math.abs(right - d[0]) <= 1
                  && Math.abs(bottom - d[1]) <= 1,
               f.width() + "x" + f.height() + " GUI " + f.guiScale() + " texel " + d[2] + " margins L,T,R,B " + d[0] + "," + d[1] + "," + right + "," + bottom
            );
         }
      );
      s.capture(name, screen, 0.15F);
   }

   private void size(ClientAudit.Script s, String name, int w, int h, int gui) {
      s.action(name + "_viewport", ANY, 0.0F, (mc, audit) -> {
         if (h == 1440) {
            CloverTexelFrame.setQaMonitorHeight(1440);
         }

         GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h);
         mc.options.guiScale().set(gui);
      });
      s.waitFor(
         name + "_viewport_ready",
         ANY,
         0.0F,
         8.0F,
         mc -> mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h && mc.getWindow().getGuiScale() == gui
      );
   }

   private static void status(ClientAudit.Script s, String tag, int level) {
      s.action(tag + "_press_e", GAME, 0.0F, (mc, audit) -> ClientAudit.Script.tapKey(mc, mc.options.keyInventory));
      page(s, tag + "_status_open", "status", "tab.relics");
      s.check(tag + "_stage_visibility", SHEET, 0.0F, mc -> {
         CloverStatSheetScreen sheet = (CloverStatSheetScreen)mc.gui.screen();
         return CloverStats.stats(mc.player).level() == level && has(sheet, "tab.stages") == level >= 10 && has(sheet, "stage") == level >= 10;
      });
      capture(s, tag + "_status", SHEET);
   }

   private static void beforeGate(ClientAudit.Script s, String tag) {
      status(s, tag, 9);
      s.action(tag + "_press_medallion", SHEET, 0.0F, (mc, audit) -> {
         CloverStatSheetScreen sheet = (CloverStatSheetScreen)mc.gui.screen();
         click(mc, sheet.drawn(), 46.0, 72.0);
         HageQa.result(audit, tag + "_no_stage_shortcut", "status".equals(sheet.tab()), sheet.tab());
      });
      s.key(tag + "_third_page", SHEET, 0.0F, 51);
      page(s, tag + "_third_is_grimoire", "grimoire", "act.skill_tree");
      s.key(tag + "_close", SHEET, 0.0F, 256);
   }

   private static void afterGate(ClientAudit.Script s, String tag, String stageControl) {
      status(s, tag, 10);
      if (stageControl.equals("3")) {
         s.key(tag + "_third_page", SHEET, 0.0F, 51);
      } else {
         click(s, tag + "_open_stages", stageControl);
      }

      page(s, tag + "_stages_open", "stages", "stagenode.9");
      capture(s, tag + "_stages", SHEET);
      click(s, tag + "_grimoire", "tab.grimoire");
      page(s, tag + "_grimoire_open", "grimoire", "act.skill_tree");
      click(s, tag + "_open_tree", "act.skill_tree");
      s.waitFor(
         tag + "_tree_open",
         ANY,
         0.0F,
         6.0F,
         mc -> mc.gui.screen() instanceof SkillTreeScreen tree
            && "magna".equals(tree.openBookId())
            && tree.regions().stream().anyMatch(r -> r.id().startsWith("node."))
      );
      capture(s, tag + "_skill_tree", TREE);
      s.action(tag + "_click_zoom", TREE, 0.0F, (mc, audit) -> {
         SkillTreeScreen tree = (SkillTreeScreen)mc.gui.screen();
         SkillTreeScreen.Region r = tree.regions().stream().filter(region -> "zoom".equals(region.id())).findFirst().orElseThrow();
         click(mc, tree.drawn(), r.x() + r.w() / 2.0, r.y() + r.h() / 2.0);
      });
      s.check(tag + "_zoom_changed", TREE, 0.0F, mc -> ((SkillTreeScreen)mc.gui.screen()).zoom() > 1);
      s.key(tag + "_back", TREE, 0.0F, 256);
      page(s, tag + "_back_on_grimoire", "grimoire", "act.skill_tree");
      click(s, tag + "_open_relics", "tab.relics");
      page(s, tag + "_relics_open", "relics", "relic.tome.tome_reversal");
      capture(s, tag + "_relics_tab", SHEET);
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ANY, 0.0F, 60.0F, mc -> mc.player != null && mc.player.tickCount >= 20);
      s.action("leave_door", ANY, 0.0F, (mc, audit) -> {
         if (mc.gui.screen() instanceof RelicChoiceScreen || mc.gui.screen() instanceof QuestMonthScreen) {
            mc.gui.screen().onClose();
         }
      });
      s.command("flat_clearing", GAME, 0.0F, "execute in minecraft:overworld run tp @a 16.5 -60 16.5 0 0");
      s.command("skills_on", GAME, 0.1F, "clover skill on");
      s.check("switch_on", GAME, 0.0F, mc -> RelicSwitch.onHere());
      s.action("fresh_player", GAME, 0.0F, (mc, audit) -> {
         this.width = mc.getWindow().getScreenWidth();
         this.height = mc.getWindow().getScreenHeight();
         this.scale = (Integer)mc.options.guiScale().get();
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.SURVIVAL);
            CloverStats.rollIfNeeded(p);
            p.getInventory().clearContent();
            RelicService.set(p, RelicState.EMPTY.grantTome("tome_reversal").equip(Slot.TOME, ""));
            StatTutorial.reset(p, 2);
            CloverStats.setLevel(p, 9);
            CloverStats.setGate(p, 10, false);
            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
            CloverSkills.syncOwner(p, List.of(), "");
            return null;
         });
      });
      if (!this.fitCheck) {
         this.missionCrate(s);
      }

      s.waitFor(
         "client_has_relics",
         GAME,
         0.2F,
         10.0F,
         mc -> RelicClientState.tier("tome_reversal") == 1
            && RelicClientState.scrollCount("scroll_judgment_pillars") == (this.fitCheck ? 0 : 1)
            && !"tome_reversal".equals(RelicClientState.equippedTome())
            && !"scroll_judgment_pillars".equals(RelicClientState.equippedScroll())
      );
      s.waitFor(
         "level_and_book_synced",
         GAME,
         0.0F,
         8.0F,
         mc -> CloverStats.rollDone(mc.player)
            && CloverStats.stats(mc.player).level() == 9
            && SkillTreeBackend.isAvailable(mc.player)
            && "magna".equals(SkillTreeBackend.equippedBook(mc.player))
      );
      if (this.fitCheck) {
         this.menuFit(s);
      } else {
         s.action(
            "scroll_default",
            GAME,
            0.0F,
            (mc, audit) -> {
               KeyMapping scroll = RelicKeys.SCROLL;
               List<String> other = Arrays.stream(mc.options.keyMappings)
                  .filter(key -> key != scroll && key.getName().startsWith("key.blockclover.") && key.getDefaultKey().equals(scroll.getDefaultKey()))
                  .<String>map(KeyMapping::getName)
                  .toList();
               HageQa.result(
                  audit,
                  "scroll_default",
                  scroll.getDefaultKey().getValue() == 67 && scroll.isDefault() && other.isEmpty(),
                  "scroll=" + scroll.getKey() + ", save toolbar=" + mc.options.keySaveHotbarActivator.getKey() + ", other mod defaults on C=" + other
               );
            }
         );
         this.size(s, "small_before", 854, 480, 2);
         beforeGate(s, "small_before");
         this.size(s, "big", 1920, 1080, 3);
         beforeGate(s, "big_before");
         s.check("no_early_notice", GAME, 0.0F, mc -> !QuestHud.hasLiveToastKind("stages_unlocked"));
         s.action(
            "earn_level_10",
            GAME,
            0.0F,
            (mc, audit) -> HageQa.result(
               audit, "level_earned", HageQa.onServer(mc, p -> CloverStats.addXp(p, LevelRules.xpToNext(CloverStats.table(), 9))) == 1, "one level from XP"
            )
         );
         s.waitForTicks(
            "first_stage_notice", GAME, 0.0F, 200, 15.0F, mc -> CloverStats.stats(mc.player).level() == 10 && QuestHud.hasLiveToastKind("stages_unlocked")
         );
         s.capture("big_stages_unlocked", GAME, 0.5F);
         afterGate(s, "big", "tab.stages");
         click(s, "equip_tome", "relic.act");
         s.waitFor("tome_synced", SHEET, 0.0F, 5.0F, mc -> "tome_reversal".equals(RelicClientState.equippedTome()));
         click(s, "choose_scroll_slot", "relic.slot.scroll");
         page(s, "scroll_list_ready", "relics", "relic.scroll.scroll_judgment_pillars");
         click(s, "equip_scroll", "relic.act");
         s.waitFor(
            "equip_synced",
            ANY,
            0.0F,
            5.0F,
            mc -> "tome_reversal".equals(RelicClientState.equippedTome()) && "scroll_judgment_pillars".equals(RelicClientState.equippedScroll())
         );
         s.action("server_agrees", ANY, 0.1F, (mc, audit) -> HageQa.result(audit, "server_agrees", HageQa.onServer(mc, p -> {
            RelicState st = RelicService.get(p);
            return "tome_reversal".equals(st.equipped(Slot.TOME)) && "scroll_judgment_pillars".equals(st.equipped(Slot.SCROLL));
         }), "server's equipped tome and scroll"));
         click(s, "choose_tome_slot", "relic.slot.tome");
         page(s, "tome_list_ready", "relics", "relic.tome.tome_reversal");
         s.capture("big_relics_equipped", SHEET, 0.3F);
         s.key("show_scrolls", SHEET, 0.0F, 32);
         page(s, "big_scrolls_visible", "relics", "relic.scroll.scroll_judgment_pillars");
         s.capture("big_relics_scrolls", SHEET, 4.5F);
         click(s, "equipment_before_cast", "tab.equipment");
         page(s, "gear_ready", "equipment", "gear.view.collection");
         s.action("equipment_c", SHEET, 0.0F, (mc, audit) -> {
            this.sentBefore = RelicKeys.sent();
            ClientAudit.Script.tapKey(mc, 67);
         });
         s.check(
            "c_opens_collection_without_casting",
            SHEET,
            0.2F,
            mc -> RelicKeys.sent() == this.sentBefore && "collection".equals(((CloverStatSheetScreen)mc.gui.screen()).equipmentView())
         );
         s.key("close_sheet", SHEET, 0.0F, 256);
         s.waitFor("closed", ANY, 0.0F, 3.0F, mc -> mc.gui.screen() == null);
         s.capture("big_slab_ready", GAME, 0.4F);
         s.command("creative_toolbar", GAME, 0.0F, "gamemode creative @a");
         s.waitFor("creative_ready", GAME, 0.0F, 5.0F, mc -> mc.player.hasInfiniteMaterials());
         s.action("hold_c", GAME, 0.0F, (mc, audit) -> {
            this.sentBefore = RelicKeys.sent();
            ClientAudit.Script.keyEvent(mc, 67, true);
         });
         s.action("toolbar_number", GAME, 0.15F, (mc, audit) -> ClientAudit.Script.tapKey(mc, mc.options.keyHotbarSlots[0]));
         s.action("release_c", GAME, 0.15F, (mc, audit) -> ClientAudit.Script.keyEvent(mc, 67, false));
         s.check(
            "creative_toolbar_no_cast",
            GAME,
            0.25F,
            mc -> RelicKeys.sent() == this.sentBefore
               && RelicClientState.scrollCount("scroll_judgment_pillars") == 1
               && mc.options.keySaveHotbarActivator.isDefault()
         );
         s.command("back_to_survival", GAME, 0.0F, "gamemode survival @a");
         s.waitFor("survival_ready", GAME, 0.0F, 5.0F, mc -> !mc.player.hasInfiniteMaterials());
         s.action("tap_v", GAME, 0.1F, (mc, audit) -> {
            this.sentBefore = RelicKeys.sent();
            ClientAudit.Script.tapKey(mc, RelicKeys.TOME);
         });
         s.waitForTicks("v_sent", GAME, 0.0F, 40, 5.0F, mc -> RelicKeys.sent() == this.sentBefore + 1);
         s.waitForTicks("tome_cooling", GAME, 0.0F, 160, 10.0F, mc -> RelicClientState.cooldownLeft(Slot.TOME) > 0L);
         s.waitForTicks("tome_cast_over", GAME, 0.0F, 400, 25.0F, mc -> RelicClientState.castingSlotKey() == null);
         s.action("tap_c", GAME, 0.3F, (mc, audit) -> {
            this.sentBefore = RelicKeys.sent();
            ClientAudit.Script.tapKey(mc, 67);
         });
         s.waitForTicks("c_sent_once", GAME, 0.0F, 40, 5.0F, mc -> RelicKeys.sent() == this.sentBefore + 1);
         s.waitForTicks("scroll_cooling", GAME, 0.0F, 160, 5.0F, mc -> RelicClientState.cooldownLeft(Slot.SCROLL) > 0L);
         s.action(
            "spent_only_stored_copy",
            GAME,
            0.0F,
            (mc, audit) -> HageQa.result(
               audit,
               "released_one_scroll",
               RelicClientState.scrollCount("scroll_judgment_pillars") == 0
                  && RelicClientState.seenScrolls().contains("scroll_judgment_pillars")
                  && HageQa.onServer(mc, p -> RelicService.get(p).count("scroll_judgment_pillars") == 0 && noRelics(p.getInventory())),
               "Pillars of Judgment 1 -> 0, still discovered, no physical item"
            )
         );
         s.check("slab_shows_cooldowns", GAME, 0.5F, mc -> {
            RelicView v = RelicView.current(null, false);
            return v.any() && v.tomeLeft() > 0.0 && v.scrollLeft() > 0.0;
         });
         s.capture("big_slab_cooldown", GAME, 0.1F);
         migrateOldSave(s);
         this.size(s, "small", 854, 480, 2);
         s.capture("small_slab_cooldown", GAME, 0.4F);
         afterGate(s, "small", "stage");
         s.key("show_scrolls_small", SHEET, 0.0F, 32);
         page(s, "small_scrolls_visible", "relics", "relic.scroll.scroll_judgment_pillars");
         s.capture("small_relics_scrolls", SHEET, 0.2F);
         s.key("close_small", SHEET, 0.0F, 256);
         this.size(s, "large", 2560, 1440, 4);
         afterGate(s, "large", "3");
         s.key("large_scrolls", SHEET, 0.0F, 32);
         page(s, "large_scrolls_visible", "relics", "relic.scroll.scroll_judgment_pillars");
         s.capture("large_relics_scrolls", SHEET, 0.2F);
         s.key("close_large", SHEET, 0.0F, 256);
         s.action("open_relics", GAME, 0.0F, (mc, audit) -> CloverStatSheetScreen.openRelics());
         page(s, "relics_tab_open", "relics", "relic.tome.tome_reversal");
         s.key("close_shortcut", SHEET, 0.0F, 256);
         s.action("restore", GAME, 0.0F, (mc, audit) -> this.cleanup(mc));
         s.done(ANY, 0.5F);
      }
   }

   private static boolean noRelics(Inventory inventory) {
      for (int i = 0; i < inventory.getContainerSize(); i++) {
         if (inventory.getItem(i).getItem() instanceof LegacyRelicItem) {
            return false;
         }
      }

      return true;
   }

   private void missionCrate(ClientAudit.Script s) {
      this.size(s, "crate", 1920, 1080, 3);
      s.action("award_mission_crate", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         for (int i = 0; i < 36; i++) {
            p.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
         }

         p.setData(CloverAttachments.ROAD_TRINKETS, RoadTrinkets.Collection.EMPTY);
         ScrollRewards.set(p, ScrollRewardState.EMPTY.withMisses(ScrollRewards.inGame().crate().guaranteeAfter() - 1));
         return TrinketLoot.awardChest(p, "prelude/apr_water").orElseThrow();
      }));
      s.waitFor("real_crate_present", GAME, 0.0F, 12.0F, mc -> {
         for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof RewardChestEntity chest && !chest.isOpen() && chest.distanceToSqr(mc.player) < 20.0) {
               return true;
            }
         }

         return false;
      });
      s.capture("mission_crate", GAME, 1.2F);
      s.action(
         "open_full_inventory",
         GAME,
         1.3F,
         (mc, audit) -> HageQa.result(
            audit,
            "crate_to_store",
            HageQa.onServer(
               mc,
               p -> {
                  ScrollRewardRules.Table table = ScrollRewards.inGame();
                  RewardChestEntity chest = RewardChests.standing(p);
                  if (chest != null && p.getInventory().getFreeSlot() == -1) {
                     for (int seed = 0; seed < 256; seed++) {
                        p.getRandom().setSeed(seed);
                        p.getRandom().nextInt();
                        SplittableRandom rng = new SplittableRandom(p.getRandom().nextLong());
                        if ("scroll_judgment_pillars"
                           .equals(ScrollRewardPools.rollCrate(table, ScrollRewards.state(p).crateMisses(), false, Map.of(), rng).scroll())) {
                           p.getRandom().setSeed(seed);
                           chest.interact(p, InteractionHand.MAIN_HAND, chest.position());
                           break;
                        }
                     }

                     return chest.isOpen()
                        && RelicService.get(p).count("scroll_judgment_pillars") == 1
                        && ScrollRewards.state(p).pending().isEmpty()
                        && p.getInventory().countItem(Items.STONE) == 2304
                        && noRelics(p.getInventory());
                  } else {
                     return false;
                  }
               }
            ),
            "mission crate added one Pillars of Judgment to RELICS, all 36 stacks unchanged"
         )
      );
      s.waitFor(
         "reveal_and_store_synced",
         ANY,
         0.0F,
         12.0F,
         mc -> LootRevealScreen.current() != null
            && LootRevealScreen.current().showing()
            && RelicClientState.scrollCount("scroll_judgment_pillars") == 1
            && noRelics(mc.player.getInventory())
      );
      s.capture("crate_scroll_reveal", ANY, 0.8F);
      s.action("close_crate", ANY, 0.9F, (mc, audit) -> LootRevealScreen.current().onClose());
      s.waitFor("stored_receipt", GAME, 0.0F, 8.0F, mc -> QuestHud.hasLiveToastKind("relic_stored"));
      s.capture("crate_scroll_notice", GAME, 0.2F);
      s.action("empty_test_slots", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         p.getInventory().clearContent();
         return null;
      }));
   }

   private static ItemStack legacy(ServerPlayer player, String id, int count) {
      JsonObject old = new JsonObject();
      old.addProperty("id", "blockclover:" + id);
      old.addProperty("count", count);
      return (ItemStack)ItemStack.CODEC.parse(player.registryAccess().createSerializationContext(JsonOps.INSTANCE), old).getOrThrow();
   }

   private static void migrateOldSave(ClientAudit.Script s) {
      s.action(
         "load_old_items",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.result(
            audit,
            "legacy_converted_once",
            HageQa.onServer(
               mc,
               p -> {
                  PlayerEnderChestContainer ender = p.getEnderChestInventory();
                  ItemStack saved = ender.removeItemNoUpdate(26);

                  try {
                     p.getInventory().setItem(11, legacy(p, "scroll_judgment_pillars", 3));
                     p.getInventory().setItem(12, legacy(p, "tome_reversal", 1));
                     ender.setItem(26, legacy(p, "scroll_judgment_pillars", 6));
                     RelicMigration.inventory(p);
                     RelicMigration.inventory(p);
                     RelicState state = RelicService.get(p);
                     if (!noRelics(p.getInventory())
                        || !ender.getItem(26).isEmpty()
                        || state.count("scroll_judgment_pillars") != 9
                        || state.count("tome_reversal") != 2
                        || state.ownedTomes().get("tome_reversal") != 1) {
                        return false;
                     } else {
                        SimpleContainer chest = new SimpleContainer(27);
                        chest.setItem(0, legacy(p, "scroll_judgment_pillars", 2));
                        chest.setItem(1, legacy(p, "tome_binding", 1));
                        chest.setItem(2, new ItemStack(Items.STONE, 7));
                        SimpleMenuProvider provider = new SimpleMenuProvider((i, inv, owner) -> ChestMenu.threeRows(i, inv, chest), Component.empty());

                        for (int n = 0; n < 2; n++) {
                           if (p.openMenu(provider).isEmpty()) {
                              return false;
                           }

                           p.closeContainer();
                        }

                        return chest.getItem(0).isEmpty()
                           && chest.getItem(1).isEmpty()
                           && chest.getItem(2).getCount() == 7
                           && RelicService.get(p).count("scroll_judgment_pillars") == 11
                           && RelicService.get(p).count("tome_binding") == 1;
                     }
                  } finally {
                     ender.setItem(26, saved);
                  }
               }
            ),
            "inventory 3 + ender 6 + twice-opened chest 2 = 11, both tome copies preserved at tier I, ordinary stack untouched"
         )
      );
      s.waitFor(
         "client_migrated_counts",
         GAME,
         0.0F,
         8.0F,
         mc -> RelicClientState.scrollCount() == 11
            && noRelics(mc.player.getInventory())
            && RelicClientState.state().count("tome_reversal") == 2
            && RelicClientState.tier("tome_binding") == 1
      );
   }

   private void menuFit(ClientAudit.Script s) {
      s.action("monitor_1440", GAME, 0.0F, (mc, audit) -> CloverTexelFrame.setQaMonitorHeight(1440));
      this.size(s, "window", 2000, 1090, 3);
      status(s, "window", 9);
      this.size(s, "below", 2520, 1415, 4);
      capture(s, "below_status", SHEET);
      this.size(s, "threshold", 2520, 1416, 4);
      capture(s, "threshold_status", SHEET);
      click(s, "trade_pointer", "tab.trade");
      s.waitFor("trade_active", SHEET, 0.0F, 4.0F, mc -> "trade".equals(((CloverStatSheetScreen)mc.gui.screen()).tab()));
      capture(s, "threshold_trade", SHEET);
      s.key("close_sheet", SHEET, 0.0F, 256);
      this.size(s, "borderless", 2560, 1439, 4);
      s.action("tower_payload", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         PacketDistributor.sendToPlayer(p, GrimoireRevealPayload.forPlayer(p, "yuno", 0.25), new CustomPacketPayload[0]);
         return null;
      }));
      s.waitFor("book_shown", ANY, 0.0F, 15.0F, mc -> GrimoireRevealScreen.allShown());
      s.check("reveal_3x", GrimoireRevealScreen.class, 0.0F, mc -> Arrays.equals(GrimoireRevealScreen.grid(), new int[]{854, 480}));
      s.capture("borderless_reveal", GrimoireRevealScreen.class, 0.3F);
      s.action("reveal_continue", GrimoireRevealScreen.class, 0.0F, (mc, audit) -> {
         int[] b = GrimoireRevealPaint.layout(854, 480, GrimoireRevealScreen.shown()).button();
         click(mc, new int[]{0, 0, 3}, b[0] + b[2] / 2.0, b[1] + b[3] / 2.0);
      });
      s.waitFor("reveal_closed", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() == null && !GrimoireRevealScreen.due());
      s.action("race_result", GAME, 0.0F, (mc, audit) -> {
         RaceStatusRollScreen.asked("human", "commoner");
         HageQa.result(audit, "race_result_accepted", RaceStatusRollScreen.rolled(false, "elf", "noble", null, ""), "elf");
      });
      s.waitFor("race_button", ANY, 0.0F, 20.0F, mc -> RaceStatusRollScreen.button() != null);
      s.capture("borderless_race", RaceStatusRollScreen.class, 0.5F);
      s.action("race_continue", RaceStatusRollScreen.class, 0.0F, (mc, audit) -> {
         GrimoireRollPaint.Region b = RaceStatusRollScreen.button();
         click(mc, new int[]{0, 0, 3}, b.x() + b.w() / 2.0, b.y() + b.h() / 2.0);
      });
      s.waitFor("race_closed", ANY, 0.0F, 5.0F, mc -> mc.gui.screen() == null && !RaceStatusRollScreen.showing());
      s.action("monitor_4k", GAME, 0.0F, (mc, audit) -> CloverTexelFrame.setQaMonitorHeight(2160));
      this.size(s, "uhd", 3840, 2126, 5);
      status(s, "uhd", 9);
      s.key("close_uhd", SHEET, 0.0F, 256);
      s.action("grimoire_offer", GAME, 0.0F, (mc, audit) -> GrimoireRollScreen.offer("yuno"));
      s.waitFor("offer_ready", ANY, 0.0F, 8.0F, mc -> GrimoireRollScreen.regionPoint("roll.accept") != null);
      s.capture("uhd_grimoire", GrimoireRollScreen.class, 0.4F);
      s.action("grimoire_accept", GrimoireRollScreen.class, 0.0F, (mc, audit) -> {
         double[] point = GrimoireRollScreen.regionPoint("roll.accept");
         mc.gui.screen().mouseClicked(new MouseButtonEvent(point[0], point[1], new MouseButtonInfo(0, 0)), false);
      });
      s.waitFor("offer_confirmation", ANY, 0.0F, 5.0F, mc -> "accept".equals(GrimoireRollScreen.confirming()));
      s.action("restore", GrimoireRollScreen.class, 0.0F, (mc, audit) -> {
         GrimoireRollScreen.qaForget();
         mc.gui.setScreen(null);
         this.cleanup(mc);
      });
      s.done(ANY, 0.5F);
   }

   @Override
   public void cleanup(Minecraft mc) {
      if (this.width != 0) {
         CloverTexelFrame.clearQaMonitorHeight();
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.width, this.height);
         mc.options.guiScale().set(this.scale);
         this.width = 0;
      }
   }
}
