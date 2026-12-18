package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.magic.ClientLuckSound;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.magic.unlock.UnlockMomentQueue;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.MovePicks;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.DrillRules;
import com.blockclover.quest.site.Drills;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerMana;
import com.blockclover.stats.PlayerStats;
import com.mojang.authlib.GameProfile;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class LuckYardTargetsScenario implements ClientQaScenario {
   private static final String M4 = "prelude/m4";
   private static final String APR_WATER = "prelude/apr_water";
   private static final String MAY_MARK = "prelude/may_mark";
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final DrillProp.Kind TARGET = DrillProp.Kind.TARGET;
   private static final DrillProp.Kind SWING = DrillProp.Kind.SWING;
   private String zeroStory;
   private String savedStory;
   private CloverPlayerGrimoire savedBooks;
   private ItemStack savedHand;
   private PlayerStats savedStats;
   private PlayerMana savedMana;
   private UnlockMarks savedMarks;
   private MovePicks savedPicks;
   private GameType savedMode;
   private ServerLevel savedLevel;
   private Vec3 savedPos;
   private float yaw;
   private float pitch;
   private CameraType oldView;
   private boolean oldBattle;
   private final EnumMap<SoundSource, Double> volumes = new EnumMap<>(SoundSource.class);

   @Override
   public String description() {
      return "Luck Hage training yard quests (m4 cast_targets/mana_rest, apr_water cast_range completion, may_mark moving_target) with real unlocks, crosshair, exclusions, and per-player credit";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("enter_world", ClientAudit.AnyScreen.class, 0.2F, 60.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.level != null && mc.player != null && mc.gui.screen() == null;
      });
      s.command("daylight_in_yard", GAME, 0.0F, "execute in blockclover:hage run time set noon");
      s.command("clear_weather_in_yard", GAME, 0.0F, "execute in blockclover:hage run weather clear");
      s.action("save_and_enter_yard", GAME, 0.3F, (mc, log) -> {
         this.oldView = mc.options.getCameraType();
         this.oldBattle = BattleMode.on();

         for (SoundSource bus : List.of(SoundSource.MASTER, SoundSource.PLAYERS)) {
            OptionInstance<Double> knob = mc.options.getSoundSourceOptionInstance(bus);
            this.volumes.put(bus, (Double)knob.get());
            knob.set(bus == SoundSource.MASTER ? 1.0E-6 : 1.0);
         }

         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            this.savedLevel = p.level();
            this.savedPos = p.position();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.savedMode = p.gameMode.getGameModeForPlayer();
            this.savedStory = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.savedBooks = CloverPlayerGrimoire.of(p);
            this.savedHand = p.getMainHandItem().copy();
            this.savedStats = CloverStats.stats(p);
            this.savedMana = (PlayerMana)p.getData(CloverAttachments.PLAYER_MANA);
            this.savedMarks = (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS);
            this.savedPicks = (MovePicks)p.getData(CloverAttachments.MOVE_PICKS);
            Vec3 pos = SiteGround.anchor("yard", "cast_stand").add(5.0, 0.0, 0.0);
            p.setGameMode(GameType.SURVIVAL);
            p.teleportTo(HageQa.hage(p), pos.x, pos.y, pos.z, Set.of(), -90.0F, 0.0F, true);
            return null;
         });
      });
      s.action(
         "stage_m4_luck_lv3",
         GAME,
         0.2F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestQa.reset(p);
               p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
               p.removeData(CloverAttachments.BOUND_GRIMOIRES);
               p.removeData(CloverAttachments.UNLOCK_MARKS);
               CloverPlayerGrimoire.bind(p, CloverGrimoires.book("luck"));
               QuestQa.complete(p, "prelude/m6");
               QuestService.state(p).flags.put("grimoire.received", true);
               QuestService.state(p).flags.put("grimoire.book.luck", true);
               CloverStats.setLevel(p, 3);
               CloverMana.fill(p);
               CloverPages.refresh(p);
               QuestQa.start(p, "prelude/m4");

               for (int ix = 0; ix < 3; ix++) {
                  QuestQa.step(p, "prelude/m4");
               }

               QuestData.Step step = QuestRules.currentStep(QuestLoader.data(), QuestService.state(p), "prelude/m4");
               boolean unlocksOk = CloverPages.unlocked(p, "luck_thunder_god_boots")
                  && !CloverPages.unlocked(p, "luck_thunder_god_gloves")
                  && !CloverPages.unlocked(p, "luck_lightning_blitz")
                  && !CloverPages.unlocked(p, "luck_mana_sense_flicker")
                  && !CloverPages.unlocked(p, "luck_thunderclap_crumbling_orb");
               HageQa.result(
                  log,
                  "m4_real_unlocks_boots_only",
                  unlocksOk,
                  "boots="
                     + CloverPages.unlocked(p, "luck_thunder_god_boots")
                     + " gloves="
                     + CloverPages.unlocked(p, "luck_thunder_god_gloves")
                     + " blitz="
                     + CloverPages.unlocked(p, "luck_lightning_blitz")
                     + " orb="
                     + CloverPages.unlocked(p, "luck_thunderclap_crumbling_orb")
               );
               HageQa.result(log, "m4_actual_cast_targets_step", step != null && "cast_targets".equals(step.drill), String.valueOf(step));
               this.zeroStory = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
               return null;
            }
         )
      );
      s.action("track_m4", GAME, 0.1F, (mc, log) -> QuestClientModel.track("prelude/m4"));
      HageQa.drawBook(s, "luck_book", "luck");
      s.waitFor("yard_props_ready", GAME, 0.0F, 18.0F, mc -> prop(mc, TARGET, 4) != null && prop(mc, SWING, 2) != null);
      s.action("check_yard_blocks", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         int fixed = 0;
         int hay = 0;
         int chain = 0;

         for (int ixx = 1; ixx <= 5; ixx++) {
            BlockPos at = BlockPos.containing(SiteGround.anchor("yard", "cast_" + ixx));
            if (p.level().getBlockState(at).is(Blocks.TARGET)) {
               fixed++;
            }

            if (p.level().getBlockState(at.above()).is(Blocks.HAY_BLOCK)) {
               hay++;
            }
         }

         for (int ix = 1; ix <= 3; ix++) {
            BlockPos atx = BlockPos.containing(SiteGround.anchor("yard", "swing_" + ix));
            if (p.level().getBlockState(atx.above()).is(Blocks.IRON_CHAIN)) {
               chain++;
            }
         }

         HageQa.result(log, "yard_blocks_present", fixed == 5 && hay == 3 && chain == 3, fixed + " fixed, " + hay + " hay-backed, " + chain + " swinging");
         return null;
      }));
      row(s, "m4_initial_zero", "Distinct targets hit 0/5", true);
      standNear(s, "bare_fist_stand", TARGET, 0, 1.8);
      aimAtProp(s, "bare_fist_aim", TARGET, 0);
      long[] waitTick = new long[]{0L};
      s.action("bare_fist_click", GAME, 0.0F, (mc, log) -> {
         waitTick[0] = mc.level.getGameTime();
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      s.waitFor("bare_fist_wait", GAME, 0.0F, 4.0F, mc -> mc.level.getGameTime() - waitTick[0] >= 16L);
      s.action(
         "bare_fist_excluded",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               int c = count(p, "cast_targets");
               HageQa.result(
                  log,
                  "bare_fists_do_not_credit_luck",
                  c == 0 && QuestUiQa.trackerCounterLines().contains("Distinct targets hit 0/5"),
                  "count=" + c + " lines=" + QuestUiQa.trackerCounterLines()
               );
               return null;
            }
         )
      );
      s.action("equip_boots_page1", GAME, 0.0F, (mc, log) -> HageQa.castPage(mc, 0));
      s.waitFor("boots_equipped", GAME, 0.0F, 6.0F, mc -> CloverLuckStatus.of(mc.player).boots());
      double[] hayStand = new double[]{Double.NaN, Double.NaN};
      s.action("stand_for_hay_miss", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         Vec3 c3 = SiteGround.anchor("yard", "cast_3");
         Vec3 c4 = SiteGround.anchor("yard", "cast_4");
         double midZ = (c3.z + c4.z) * 0.5;
         double y = SiteGround.anchor("yard", "cast_stand").y;
         hayStand[0] = c3.x - 2.6;
         hayStand[1] = midZ;
         p.teleportTo(p.level(), hayStand[0], y, hayStand[1], Set.of(), -90.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         return null;
      }));
      s.waitFor(
         "stand_for_hay_miss_arrived",
         GAME,
         0.0F,
         5.0F,
         mc -> Double.isFinite(hayStand[0]) && Math.hypot(mc.player.getX() - hayStand[0], mc.player.getZ() - hayStand[1]) < 0.35
      );
      int[] missSteady = new int[]{0};
      s.waitFor(
         "aim_empty_hay",
         GAME,
         0.0F,
         10.0F,
         mc -> {
            DrillProp p3 = prop(mc, TARGET, 2);
            DrillProp p4 = prop(mc, TARGET, 3);
            if (p3 != null && p4 != null && CloverLuckStatus.of(mc.player).meleeStep() < 0) {
               Vec3 emptyHay = new Vec3(
                  p3.getBoundingBox().minX + 0.04,
                  p4.getBoundingBox().getCenter().y,
                  (p3.getBoundingBox().getCenter().z + p4.getBoundingBox().getCenter().z) * 0.5
               );
               ShoulderAimScenario.aimAt(mc, emptyHay, missSteady);
               return missSteady[0] >= 6;
            } else {
               return false;
            }
         }
      );
      s.action("click_empty_hay", GAME, 0.0F, (mc, log) -> {
         ClientLuckSound.clearMeleeTelemetry(mc.player.getId());
         waitTick[0] = mc.level.getGameTime();
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      s.waitFor("wait_empty_hay_miss", GAME, 0.0F, 4.0F, mc -> mc.level.getGameTime() - waitTick[0] >= 18L);
      s.action(
         "empty_hay_miss_excluded",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               int id = mc.player.getId();
               Map<Integer, Integer> spotsx = QuestService.state(p).drillHits.getOrDefault("cast_targets", Map.of());
               int c = count(p, "cast_targets");
               HageQa.result(
                  log,
                  "empty_hay_miss_no_credit_or_hit_sfx",
                  c == 0 && ClientLuckSound.meleeHitCount(id) == 0 && ClientLuckSound.meleeHitDecoded(id) == 0,
                  "count="
                     + c
                     + " spots="
                     + spotsx
                     + " hitCount="
                     + ClientLuckSound.meleeHitCount(id)
                     + " decoded="
                     + ClientLuckSound.meleeHitDecoded(id)
                     + " pos="
                     + p.position()
               );
               return null;
            }
         )
      );
      strikeProp(s, "m4_hay_cast3", TARGET, 2, true);
      row(s, "m4_first_hay_counts", "Distinct targets hit 1/5", true);
      s.action(
         "second_player_independence",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               FakePlayer peer = new FakePlayer(p.level(), new GameProfile(UUID.randomUUID(), "YardNeighbor"));
               peer.setPos(p.position());
               QuestQa.load(peer, this.zeroStory);
               DrillProp board = Drills.props(p, TARGET).stream().filter(q -> q.spot() == 2).findFirst().orElseThrow();
               boolean clean = count(peer, "cast_targets") == 0;
               QuestTargets.onMagicMeleeContact(peer, board);
               HageQa.result(
                  log,
                  "per_player_yard_credit_independent",
                  clean && count(peer, "cast_targets") == 1 && count(p, "cast_targets") == 1,
                  "owner=" + count(p, "cast_targets") + " peer=" + count(peer, "cast_targets")
               );
               return null;
            }
         )
      );
      strikeProp(s, "m4_repeat_cast3", TARGET, 2, false);
      s.waitFor(
         "m4_repeat_hint_shown",
         GAME,
         0.0F,
         6.0F,
         mc -> QuestUiQa.drillHintShown().contains("different fixed target") && QuestUiQa.trackerCounterLines().contains("Distinct targets hit 1/5")
      );
      int[] expected = new int[]{2, 3, 4, 5};
      int[] spots = new int[]{0, 1, 3, 4};

      for (int i = 0; i < spots.length; i++) {
         strikeProp(s, "m4_fixed_" + spots[i], TARGET, spots[i], false);
         row(s, "m4_fixed_count_" + expected[i], "Distinct targets hit " + expected[i] + "/5", expected[i] == 5);
      }

      row(s, "m4_advanced_to_mana_rest", "Target hits 0/8", true);
      strikeProp(s, "m4_swing_hit1", SWING, 0, true);
      row(s, "m4_swing_counts_1", "Target hits 1/8", true);
      strikeProp(s, "m4_swing_hit2", SWING, 1, false);
      row(s, "m4_swing_counts_2", "Target hits 2/8", false);
      s.action(
         "stage_apr_water_lv4",
         GAME,
         0.2F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestQa.complete(p, "prelude/m4");
               QuestQa.month(p, "april");
               CloverStats.setLevel(p, 4);
               CloverMana.fill(p);
               CloverPages.refresh(p);
               QuestQa.start(p, "prelude/apr_water");
               QuestQa.step(p, "prelude/apr_water");
               QuestData.Step step = QuestRules.currentStep(QuestLoader.data(), QuestService.state(p), "prelude/apr_water");
               boolean unlocksOk = CloverPages.unlocked(p, "luck_thunder_god_boots")
                  && CloverPages.unlocked(p, "luck_thunder_god_gloves")
                  && !CloverPages.unlocked(p, "luck_lightning_blitz")
                  && !CloverPages.unlocked(p, "luck_mana_sense_flicker")
                  && !CloverPages.unlocked(p, "luck_thunderclap_crumbling_orb");
               HageQa.result(
                  log,
                  "apr_water_real_unlocks_boots_and_gloves",
                  unlocksOk,
                  "boots="
                     + CloverPages.unlocked(p, "luck_thunder_god_boots")
                     + " gloves="
                     + CloverPages.unlocked(p, "luck_thunder_god_gloves")
                     + " blitz="
                     + CloverPages.unlocked(p, "luck_lightning_blitz")
                     + " orb="
                     + CloverPages.unlocked(p, "luck_thunderclap_crumbling_orb")
               );
               HageQa.result(log, "apr_water_actual_cast_range_step", step != null && "cast_range".equals(step.drill), String.valueOf(step));
               return null;
            }
         )
      );
      s.action("track_apr_water", GAME, 0.1F, (mc, log) -> QuestClientModel.track("prelude/apr_water"));
      s.waitFor(
         "gloves_unlock_moment_finished",
         GAME,
         0.4F,
         20.0F,
         mc -> !UnlockMoment.active() && UnlockMomentQueue.queue().isEmpty() && CloverTaskCamera.state()[0] <= 0.001
      );
      row(s, "apr_round1_zero", "Distinct targets hit 0/5", true);
      s.action("stand_far_for_cast_range_miss", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         Vec3 stand = SiteGround.anchor("yard", "cast_stand");
         p.teleportTo(p.level(), stand.x, stand.y, stand.z, Set.of(), -90.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         CloverMana.fill(p);
         return null;
      }));
      aimAtProp(s, "far_miss_aim", TARGET, 2);
      s.action("far_miss_click", GAME, 0.0F, (mc, log) -> {
         ClientLuckSound.clearMeleeTelemetry(mc.player.getId());
         waitTick[0] = mc.level.getGameTime();
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      s.waitFor("far_miss_wait", GAME, 0.0F, 4.0F, mc -> mc.level.getGameTime() - waitTick[0] >= 18L);
      s.action(
         "far_miss_excluded",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               int id = mc.player.getId();
               HageQa.result(
                  log,
                  "cast_range_out_of_reach_miss_excluded",
                  count(p, "cast_range") == 0 && ClientLuckSound.meleeHitCount(id) == 0,
                  "count=" + count(p, "cast_range") + " hitCount=" + ClientLuckSound.meleeHitCount(id)
               );
               return null;
            }
         )
      );

      for (int i = 0; i < 5; i++) {
         strikeProp(s, "apr_r1_spot_" + i, TARGET, i, false);
         if (i < 4) {
            row(s, "apr_r1_count_" + (i + 1), "Distinct targets hit " + (i + 1) + "/5", i == 2);
         }
      }

      row(s, "apr_round2_started", "Round 2/3", true);
      s.action("switch_to_gloves_for_round2", GAME, 0.1F, (mc, log) -> {
         if (CloverLuckStatus.of(mc.player).boots()) {
            HageQa.castPage(mc, 0);
         }
      });
      s.waitFor("boots_off_for_r2", GAME, 0.0F, 6.0F, mc -> !CloverLuckStatus.of(mc.player).boots());
      s.action("equip_gloves_page2", GAME, 0.0F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            return null;
         });
         HageQa.castPage(mc, 1);
      });
      s.waitFor("gloves_on_for_r2", GAME, 0.0F, 6.0F, mc -> CloverLuckStatus.of(mc.player).gloves());

      for (int ix = 0; ix < 5; ix++) {
         strikeProp(s, "apr_r2_spot_" + ix, TARGET, ix, false);
         if (ix < 4) {
            row(s, "apr_r2_count_" + (ix + 1), "Distinct targets hit " + (ix + 1) + "/5", false);
         }
      }

      row(s, "apr_round3_started", "Round 3/3", false);
      s.waitFor("boots_cd_for_r3", GAME, 0.0F, 10.0F, mc -> CloverLuckKit.cooldownLeft(mc.player, "luck_thunder_god_boots", 0.0F) <= 0.0F);
      s.action("equip_full_charge_for_r3", GAME, 0.0F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            CloverMana.fill(p);
            return null;
         });
         KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey());
      });
      s.waitFor("full_charge_on_for_r3", GAME, 0.0F, 6.0F, mc -> CloverLuckStatus.of(mc.player).fullCharge());

      for (int ixx = 0; ixx < 5; ixx++) {
         strikeProp(s, "apr_r3_spot_" + ixx, TARGET, ixx, false);
      }

      s.waitFor("apr_water_completed_on_server", GAME, 0.0F, 8.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         try {
            return HageQa.onServer(mc, p -> QuestRules.isDone(QuestService.state(p), "prelude/apr_water"));
         } catch (Exception var3x) {
            return false;
         }
      });
      s.action("apr_water_complete_report", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         boolean done = QuestRules.isDone(QuestService.state(p), "prelude/apr_water");
         HageQa.result(log, "apr_water_cast_range_completed", done, "done=" + done);
         return null;
      }));
      s.capture("apr_water_completed", GAME, 0.1F);
      s.action("stage_may_mark_lv6", GAME, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestQa.month(p, "may");
         CloverStats.setLevel(p, 6);
         CloverMana.fill(p);
         CloverPages.refresh(p);
         QuestQa.start(p, "prelude/may_mark");
         QuestQa.step(p, "prelude/may_mark");
         QuestData.Step step = QuestRules.currentStep(QuestLoader.data(), QuestService.state(p), "prelude/may_mark");
         HageQa.result(log, "may_mark_actual_moving_target_step", step != null && "moving_target".equals(step.drill), String.valueOf(step));
         return null;
      }));
      s.action("track_may_mark", GAME, 0.1F, (mc, log) -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         QuestClientModel.track("prelude/may_mark");
      });
      row(s, "may_round1_zero", "Distinct swinging targets hit 0/3", false);

      for (int ixx = 0; ixx < 3; ixx++) {
         strikeProp(s, "may_r1_swing_" + ixx, SWING, ixx, ixx == 0);
         if (ixx < 2) {
            row(s, "may_r1_count_" + (ixx + 1), "Distinct swinging targets hit " + (ixx + 1) + "/3", ixx == 0);
         }
      }

      row(s, "may_round2_started", "Round 2/3", true);
      s.action("restore_qa_player", GAME, 0.0F, (mc, log) -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         if (BattleMode.on() != this.oldBattle) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         mc.options.setCameraType(this.oldView);
         this.volumes.forEach((bus, value) -> mc.options.getSoundSourceOptionInstance(bus).set(value));
         HageQa.onServer(mc, p -> {
            p.teleportTo(this.savedLevel, this.savedPos.x, this.savedPos.y, this.savedPos.z, Set.of(), this.yaw, this.pitch, true);
            QuestQa.load(p, this.savedStory);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
            p.setItemInHand(InteractionHand.MAIN_HAND, this.savedHand);
            CloverStats.set(p, this.savedStats);
            p.setData(CloverAttachments.PLAYER_MANA, this.savedMana);
            p.setData(CloverAttachments.UNLOCK_MARKS, this.savedMarks);
            p.setData(CloverAttachments.MOVE_PICKS, this.savedPicks);
            p.setGameMode(this.savedMode);
            CloverPages.refresh(p);
            return null;
         });
      });
      s.done(ClientAudit.AnyScreen.class, 0.2F);
   }

   private static int count(ServerPlayer p, String drill) {
      return DrillRules.total(QuestService.state(p).drillHits.getOrDefault(drill, Map.of()));
   }

   private static DrillProp prop(Minecraft mc, DrillProp.Kind kind, int index) {
      for (Entity entity : mc.level.entitiesForRendering()) {
         if (entity instanceof DrillProp prop && prop.kind() == kind && prop.spot() == index) {
            return prop;
         }
      }

      return null;
   }

   private static void row(ClientAudit.Script s, String label, String text, boolean capture) {
      s.waitFor(label, GAME, 0.0F, 8.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return QuestUiQa.trackerShown() && QuestUiQa.trackerCounterLines().contains(text);
      });
      s.action(label + "_log", GAME, 0.0F, (mc, log) -> log.log("top-right " + QuestUiQa.trackerCounterLines()));
      if (capture) {
         s.capture(label + "_tracker", GAME, 0.1F);
      }
   }

   private static void standNear(ClientAudit.Script s, String label, DrillProp.Kind kind, int index, double westOffset) {
      double[] dest = new double[]{Double.NaN, Double.NaN};
      s.action(label, GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         CloverMana.fill(p);
         DrillProp target = Drills.props(p, kind).stream().filter(q -> q.spot() == index).findFirst().orElseThrow();
         AABB box = target.getBoundingBox();
         double x = kind == TARGET ? box.minX - westOffset : box.getCenter().x - westOffset;
         double z = kind == SWING ? target.getZ() : box.getCenter().z;
         double y = SiteGround.anchor("yard", "cast_stand").y;
         dest[0] = x;
         dest[1] = z;
         p.teleportTo(p.level(), x, y, z, Set.of(), -90.0F, 0.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
         return null;
      }));
      s.waitFor(
         label + "_arrived", GAME, 0.0F, 5.0F, mc -> Double.isFinite(dest[0]) && Math.hypot(mc.player.getX() - dest[0], mc.player.getZ() - dest[1]) < 0.35
      );
   }

   private static void aimAtProp(ClientAudit.Script s, String label, DrillProp.Kind kind, int index) {
      int[] steady = new int[]{0};
      int[] onTarget = new int[]{0};
      s.waitFor(label, GAME, 0.0F, 12.0F, mc -> {
         DrillProp target = prop(mc, kind, index);
         if (target != null && mc.player.onGround() && CloverLuckStatus.of(mc.player).meleeStep() < 0) {
            if (target.sinceHit() >= 0L && target.sinceHit() < 12L) {
               return false;
            } else {
               AABB box = target.getBoundingBox();
               if (kind == SWING) {
                  ShoulderAimScenario.aimAt(mc, box.getCenter(), steady);
                  boolean picked = mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == target;
                  onTarget[0] = picked ? onTarget[0] + 1 : 0;
                  return onTarget[0] >= 3;
               } else {
                  Vec3 face = new Vec3(box.minX + 0.04, box.getCenter().y, box.getCenter().z);
                  ShoulderAimScenario.aimAt(mc, face, steady);
                  boolean picked = mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == target;
                  onTarget[0] = picked ? onTarget[0] + 1 : 0;
                  return steady[0] >= 6 || onTarget[0] >= 4;
               }
            }
         } else {
            return false;
         }
      });
   }

   private static void strikeProp(ClientAudit.Script s, String label, DrillProp.Kind kind, int index, boolean checkHitSfx) {
      standNear(s, label + "_stand", kind, index, kind == SWING ? 1.85 : 1.95);
      aimAtProp(s, label + "_aim", kind, index);
      long[] t0 = new long[]{0L};
      s.action(label + "_click", GAME, 0.0F, (mc, log) -> {
         if (checkHitSfx) {
            ClientLuckSound.clearMeleeTelemetry(mc.player.getId());
         }

         t0[0] = mc.level.getGameTime();
         KeyMapping.click(mc.options.keyAttack.getKey());
      });
      int[] track = new int[]{0};
      s.waitFor(label + "_contact", GAME, 0.0F, 5.0F, mc -> {
         if (kind == SWING) {
            DrillProp target = prop(mc, kind, index);
            if (target != null) {
               ShoulderAimScenario.aimAt(mc, target.getBoundingBox().getCenter(), track);
            }
         }

         return mc.level.getGameTime() - t0[0] >= 16L && CloverLuckStatus.of(mc.player).meleeStep() < 0;
      });
      if (checkHitSfx) {
         s.action(
            label + "_sfx",
            GAME,
            0.0F,
            (mc, log) -> {
               int id = mc.player.getId();
               HageQa.result(
                  log,
                  label + "_melee_contact_sfx",
                  ClientLuckSound.meleeHitCount(id) == 1 && ClientLuckSound.meleeHitDecoded(id) >= 2,
                  "count="
                     + ClientLuckSound.meleeHitCount(id)
                     + " decoded="
                     + ClientLuckSound.meleeHitDecoded(id)
                     + " sounds="
                     + ClientLuckSound.meleeHitSounds(id)
               );
            }
         );
      }
   }
}
