package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.MovePicks;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestDialoguePayload;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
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
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class MayFangRoundsScenario implements ClientQaScenario {
   private static final String QUEST = "prelude/may_mark";
   private static final String DRILL = "moving_target";
   private static final String FANG = "heath_heavenly_ice_fang";
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private MayFangRoundsScenario.Saved saved;
   private boolean battle;
   private CameraType camera;
   private FakePlayer neighbor;
   private Vec3 stand;

   @Override
   public String description() {
      return "Nash and Recca at the May yard through three complete rounds of Heavenly Ice Fang with independent owner credit";
   }

   @Override
   public long timeoutSeconds() {
      return 320L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("join_survival_world", ANY, 0.0F, 35.0F, mc -> {
         if (mc.gui.screen() instanceof DeathScreen && mc.player != null) {
            mc.player.respawn();
         }

         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.player != null && mc.player.isAlive() && mc.gui.screen() == null;
      });
      s.action(
         "level_six_heath_after_april",
         GAME,
         0.0F,
         (mc, log) -> {
            this.battle = BattleMode.on();
            this.camera = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            if (this.battle) {
               KeyMapping.click(BattleMode.KEY.getKey());
            }

            HageQa.onServer(
               mc,
               p -> {
                  this.saved = new MayFangRoundsScenario.Saved(
                     p.level(),
                     p.position(),
                     p.getYRot(),
                     p.getXRot(),
                     p.gameMode.getGameModeForPlayer(),
                     (QuestSave)p.getData(CloverQuests.QUEST_SAVE),
                     CloverStats.stats(p),
                     (PlayerMana)p.getData(CloverAttachments.PLAYER_MANA),
                     p.getMainHandItem().copy(),
                     p.getOffhandItem().copy(),
                     CloverPlayerGrimoire.of(p),
                     (MovePicks)p.getData(CloverAttachments.MOVE_PICKS),
                     (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS),
                     p.getHealth()
                  );
                  p.setGameMode(GameType.SURVIVAL);
                  p.teleportTo(HageQa.hage(p), 116.5, 73.0, 47.5, Set.of(), -90.0F, 0.0F, true);
                  p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                  p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                  QuestQa.load(p, "{}");
                  QuestQa.month(p, "may");
                  p.removeData(CloverAttachments.BOUND_GRIMOIRES);
                  p.removeData(CloverAttachments.UNLOCK_MARKS);
                  CloverStats.setLevel(p, 6);
                  CloverMana.fill(p);
                  QuestState state = QuestService.state(p);
                  state.flags.put("grimoire.received", true);
                  state.flags.put("grimoire.book.heath", true);
                  CloverPlayerGrimoire.bind(p, CloverGrimoires.book("heath"));
                  CloverPages.refresh(p);
                  HageQa.result(
                     log,
                     "may_real_starter",
                     CloverPages.unlocked(p, "heath_heavenly_ice_fang") && QuestRules.isDone(state, "prelude/apr_water"),
                     "level " + CloverStats.stats(p).level() + " after April, Fang available=" + CloverPages.unlocked(p, "heath_heavenly_ice_fang")
                  );
                  return null;
               }
            );
         }
      );
      s.command("may_daylight", ANY, 0.0F, "execute in blockclover:hage run time set noon");
      int[] steady = new int[]{0};
      s.waitFor(
         "nash_in_crosshair",
         ANY,
         0.0F,
         40.0F,
         mc -> {
            if (mc.gui.screen() instanceof QuestMonthScreen month) {
               month.onClose();
            }

            for (Entity e : mc.level.entitiesForRendering()) {
               if (e instanceof CloverPerson person
                  && person.npcId().equals("nash")
                  && !person.faded()
                  && !person.isInvisible()
                  && person.distanceTo(mc.player) < 6.0F) {
                  ShoulderAimScenario.aimAt(mc, person.getEyePosition().add(0.0, -0.35, 0.0), steady);
                  return mc.hitResult instanceof EntityHitResult hit && hit.getEntity() == person;
               }
            }

            return false;
         }
      );
      s.action("use_nash", GAME, 0.1F, (mc, log) -> KeyMapping.click(mc.options.keyUse.getKey()));
      dialogue(s, "nash", "n1");
      dialogue(s, "recca", "n2");
      s.action("track_accepted_lesson", GAME, 0.1F, (mc, log) -> QuestClientModel.track("prelude/may_mark"));
      HageQa.drawBook(s, "draw_heath", "heath");
      counter(s, "initial", 1, 0, true);
      s.action(
         "neighbor_starts_same_lesson",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               this.neighbor = new FakePlayer(p.level(), new GameProfile(UUID.randomUUID(), "MayNeighbor"));
               this.neighbor.setPos(p.position());
               QuestQa.load(this.neighbor, ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString());
               HageQa.result(
                  log,
                  "independent_start",
                  count(this.neighbor) == 0 && round(this.neighbor) == 1 && round(p) == 1,
                  "both owner saves are on the May drill, first round, zero marks"
               );
               return null;
            }
         )
      );

      for (int round = 1; round <= 3; round++) {
         for (int spot = 0; spot < 3; spot++) {
            this.fire(s, round, spot, false);
            if (round == 1 && spot == 0) {
               s.action(
                  "separate_owners_on_shared_disc",
                  GAME,
                  0.0F,
                  (mc, log) -> HageQa.onServer(
                     mc,
                     p -> {
                        DrillProp target = Drills.props(p, DrillProp.Kind.SWING).stream().filter(prop -> prop.spot() == 0).findFirst().orElseThrow();
                        int peerBefore = count(this.neighbor);
                        this.neighbor.setPos(p.position());
                        QuestTargets.onSpellContact(this.neighbor, target);
                        HageQa.result(
                           log,
                           "independent_shared_face",
                           peerBefore == 0 && count(this.neighbor) == 1 && count(p) == 1,
                           "same entity " + target.getId() + ", player=1; separate server player's marks " + peerBefore + " -> " + count(this.neighbor)
                        );
                        return null;
                     }
                  )
               );
               this.fire(s, round, spot, true);
            }
         }
      }

      s.waitFor(
         "month_rest_guide",
         GAME,
         0.0F,
         18.0F,
         mc -> QuestClientModel.view() != null && QuestClientModel.view().mainRest() != null && QuestUiQa.trackerShown() && !QuestUiQa.trackerLines().isEmpty()
      );
      s.action(
         "read_may_continuation",
         GAME,
         0.0F,
         (mc, log) -> {
            String lines = QuestUiQa.trackerLines().toString();
            HageQa.onServer(
               mc,
               p -> {
                  QuestState.Progress done = QuestService.state(p).quests.get("prelude/may_mark");
                  HageQa.result(
                     log,
                     "accepted_to_complete_once",
                     done.status.equals("done") && done.completions == 1 && count(p) == 0 && round(this.neighbor) == 1 && count(this.neighbor) == 1,
                     "May completions="
                        + done.completions
                        + ", neighbor round="
                        + round(this.neighbor)
                        + " marks="
                        + count(this.neighbor)
                        + "; next HUD "
                        + lines
                  );
                  return null;
               }
            );
         }
      );
      s.capture("may_complete_next_guide", GAME, 0.2F);
      s.action("restore_survival_save", GAME, 0.0F, (mc, log) -> {
         mc.options.setCameraType(this.camera);
         if (BattleMode.on() != this.battle) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.saved.book);
            p.setData(CloverAttachments.MOVE_PICKS, this.saved.picks);
            p.setData(CloverAttachments.UNLOCK_MARKS, this.saved.marks);
            p.setData(CloverAttachments.PLAYER_MANA, this.saved.mana);
            CloverStats.set(p, this.saved.stats);
            p.setItemInHand(InteractionHand.MAIN_HAND, this.saved.hand);
            p.setItemInHand(InteractionHand.OFF_HAND, this.saved.offhand);
            p.setData(CloverQuests.QUEST_SAVE, this.saved.quest);
            QuestQa.load(p, null);
            CloverPages.refresh(p);
            p.setGameMode(this.saved.mode);
            p.setHealth(this.saved.health);
            return p.teleportTo(this.saved.level, this.saved.pos.x, this.saved.pos.y, this.saved.pos.z, Set.of(), this.saved.yaw, this.saved.pitch, true);
         });
      });
      s.done(ANY, 0.1F);
   }

   private static void dialogue(ClientAudit.Script s, String who, String node) {
      s.waitFor(who + "_ordinary_dialogue", ANY, 0.0F, 12.0F, mc -> {
         QuestDialoguePayload box = QuestClientModel.dialogue();
         return box != null && box.speaker().equals(who) && box.text().endsWith("may_nash." + node) && !box.replies().isEmpty();
      });
      s.action(who + "_continue", ANY, 0.15F, (mc, log) -> QuestClientModel.reply(QuestClientModel.dialogue().replies().getFirst().index()));
   }

   private static int count(ServerPlayer p) {
      return DrillRules.total(QuestService.state(p).drillHits.getOrDefault("moving_target", Map.of()));
   }

   private static int round(ServerPlayer p) {
      return 1 + QuestService.state(p).quests.get("prelude/may_mark").count;
   }

   private static DrillProp face(Minecraft mc, int spot) {
      for (Entity entity : mc.level.entitiesForRendering()) {
         if (entity instanceof DrillProp prop && prop.kind() == DrillProp.Kind.SWING && prop.spot() == spot) {
            return prop;
         }
      }

      return null;
   }

   private static void counter(ClientAudit.Script s, String name, int round, int count, boolean capture) {
      s.waitFor(
         name + "_rendered_counter",
         GAME,
         0.0F,
         12.0F,
         mc -> QuestUiQa.trackerShown()
            && QuestUiQa.trackerCounterLines().contains("Distinct swinging targets hit " + count + "/3")
            && QuestUiQa.trackerCounterLines().contains("Round " + round + "/3")
      );
      if (capture) {
         s.capture(name + "_hud", GAME, 0.05F);
      }
   }

   private void fire(ClientAudit.Script s, int round, int spot, boolean repeat) {
      String id = "round_" + round + "_face_" + spot + (repeat ? "_repeat" : "");
      s.action(id + "_firing_lane", GAME, 0.0F, (mc, log) -> HageQa.onServer(mc, p -> {
         DrillProp target = Drills.props(p, DrillProp.Kind.SWING).stream().filter(prop -> prop.spot() == spot).findFirst().orElseThrow();
         this.stand = new Vec3(target.getX() - 8.0, SiteGround.anchor("yard", "cast_stand").y, target.getZ());
         p.teleportTo(p.level(), this.stand.x, this.stand.y, this.stand.z, Set.of(), -90.0F, 0.0F, true);
         return null;
      }));
      int[] steady = new int[]{0};
      int[] aligned = new int[]{0};
      long[] lastPress = new long[]{-100L};
      long[] press = new long[]{-1L};
      int phase = (int)Math.round(2.0 - spot * 64.0 / 3.0);
      s.waitFor(
         id + "_page_and_impact",
         GAME,
         0.0F,
         24.0F,
         mc -> {
            DrillProp target = face(mc, spot);
            if (target != null && !(mc.player.position().distanceTo(this.stand) > 0.6)) {
               long now = mc.level.getGameTime();
               if (press[0] >= 0L
                  && target.sinceHit() >= 0L
                  && now - target.sinceHit() >= press[0] + CloverHeathKit.page("heath_heavenly_ice_fang").beat("impact")) {
                  return true;
               } else {
                  AABB box = target.getBoundingBox();
                  ShoulderAimScenario.aimAt(mc, new Vec3(box.minX, box.getCenter().y, box.getCenter().z), steady);
                  aligned[0]++;
                  if (aligned[0] > 14
                     && now - lastPress[0] > 32L
                     && Math.floorMod(now - phase, 64) <= 2
                     && CloverHeathKit.cooldownLeft(mc.player, "heath_heavenly_ice_fang", 0.0F) <= 0.0F
                     && BattleMode.bookDrawn(mc.player)) {
                     HageQa.castPage(mc, "heath_heavenly_ice_fang");
                     lastPress[0] = now;
                     if (press[0] < 0L) {
                        press[0] = now;
                     }
                  }

                  return false;
               }
            } else {
               return false;
            }
         }
      );
      s.action(
         id + "_server_credit",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestState.Progress progress = QuestService.state(p).quests.get("prelude/may_mark");
               boolean complete = round == 3 && spot == 2;
               int expectedCount = (spot + 1) % 3;
               int expectedRound = spot == 2 ? round + 1 : round;
               boolean correct = count(p) == expectedCount
                  && (complete ? progress.completions == 1 && progress.status.equals("done") : round(p) == expectedRound);
               DrillProp target = Drills.props(p, DrillProp.Kind.SWING).stream().filter(prop -> prop.spot() == spot).findFirst().orElseThrow();
               HageQa.result(
                  log,
                  id,
                  correct,
                  "page input="
                     + lastPress[0]
                     + " contact="
                     + (p.level().getGameTime() - target.sinceHit())
                     + " disc="
                     + target.getId()
                     + " spot="
                     + spot
                     + " owner spots="
                     + QuestService.state(p).drillHits.getOrDefault("moving_target", Map.of())
                     + " completed rounds="
                     + progress.count
                     + " completion="
                     + progress.completions
                     + " neighbor marks="
                     + count(this.neighbor)
               );
               return null;
            }
         )
      );
      if (repeat) {
         s.waitFor(id + "_repeat_explanation", GAME, 0.0F, 5.0F, mc -> QuestUiQa.drillHintShown().contains("different swinging target"));
         s.capture(id + "_explanation", GAME, 0.05F);
      }

      if (round < 3 || spot < 2) {
         counter(s, id, spot == 2 ? round + 1 : round, (spot + 1) % 3, spot == 2 || round == 1 && !repeat);
      }
   }

   private record Saved(
      ServerLevel level,
      Vec3 pos,
      float yaw,
      float pitch,
      GameType mode,
      QuestSave quest,
      PlayerStats stats,
      PlayerMana mana,
      ItemStack hand,
      ItemStack offhand,
      CloverPlayerGrimoire book,
      MovePicks picks,
      UnlockMarks marks,
      float health
   ) {
   }
}
