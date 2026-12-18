package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.relic.RelicKeys;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.cutscene.SceneCamera;
import com.blockclover.cutscene.SceneMarker;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.StoryClock;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.relic.RelicRules;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.Slot;
import com.blockclover.relic.net.RelicCastPayload;
import com.blockclover.stats.CloverStats;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class RelicCombatCastScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final String SCENE = "skull_reveal";
   private static final String QUEST = "prelude/m4";
   private static final String SCROLL = "scroll_judgment_pillars";
   private static final String TOME = "tome_binding";
   private Mob foe;
   private boolean waiting = true;
   private Difficulty difficulty;
   private GameType mode;
   private float health;
   private long combatUntil;
   private SceneMarker marker;
   private CloverPlayerGrimoire books;
   private RelicState relics;
   private StoryClock clock;
   private String story;
   private boolean battle;

   @Override
   public String description() {
      return "C and V during a mission fight with a finished or combat-deferred scene";
   }

   @Override
   public long timeoutSeconds() {
      return 100L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ClientAudit.AnyScreen.class, 0.0F, 60.0F, mc -> mc.player != null && mc.gui.screen() == null && mc.player.tickCount >= 65);
      s.action(
         "live_scene",
         GAME,
         0.0F,
         (mc, a) -> {
            this.battle = BattleMode.on();
            HageQa.onServer(
               mc,
               p -> {
                  this.mode = p.gameMode();
                  this.difficulty = p.level().getDifficulty();
                  this.health = p.getHealth();
                  this.combatUntil = (Long)p.getData(CloverAttachments.STAT_COMBAT_UNTIL);
                  this.marker = (SceneMarker)p.getData(CloverAttachments.SCENE_MARKER);
                  this.books = CloverPlayerGrimoire.of(p);
                  this.relics = RelicService.get(p);
                  this.clock = (StoryClock)p.getData(CloverQuests.STORY_CLOCK);
                  this.story = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
                  p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
                  p.setGameMode(GameType.SURVIVAL);
                  p.setHealth(p.getMaxHealth());
                  p.setData(CloverAttachments.STAT_COMBAT_UNTIL, 0L);
                  RelicService.set(
                     p,
                     RelicState.EMPTY
                        .grant("scroll_judgment_pillars", 2)
                        .equip(Slot.SCROLL, "scroll_judgment_pillars")
                        .grantTome("tome_binding")
                        .equip(Slot.TOME, "tome_binding")
                  );
                  HageQa.result(a, "scene_started", SceneCamera.start(p, "skull_reveal", true, true, "") && CloverTaskLock.sceneActive(p), "skull_reveal");
                  return null;
               }
            );
         }
      );

      for (Slot slot : List.of(Slot.SCROLL, Slot.TOME)) {
         s.action(
            "request_in_scene_" + slot,
            GAME,
            0.0F,
            (mc, a) -> ClientPacketDistributor.sendToServer(new RelicCastPayload(slot.ordinal()), new CustomPacketPayload[0])
         );
         refusal(s, slot, "CUTSCENE", "blockclover.relic.refused.cutscene");
      }

      s.action(
         "skip_and_start_mission",
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               HageQa.result(
                  a,
                  "scene_no_cost",
                  RelicService.get(p).count("scroll_judgment_pillars") == 2 && CloverCastService.casting(p) == null && SceneCamera.skip(p),
                  "skull_reveal"
               );
               p.setData(CloverAttachments.BOUND_GRIMOIRES, new CloverPlayerGrimoire(List.of("magna")));
               QuestQa.reset(p);
               QuestQa.month(p, "may");
               HageQa.result(a, "mission_started", QuestQa.start(p, "prelude/m4") && QuestService.currentStep(p, "prelude/m4") != null, "prelude/m4");
               this.foe = (Mob)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
               this.foe.setNoAi(true);
               this.foe.snapTo(p.getX(), p.getY(), p.getZ() - 2.0, 0.0F, 0.0F);
               p.level().addFreshEntity(this.foe);
               this.foe.setTarget(p);
               return null;
            }
         )
      );
      s.waitFor(
         "equipped",
         GAME,
         0.0F,
         6.0F,
         mc -> CloverPlayerGrimoire.is(mc.player, "magna")
            && "scroll_judgment_pillars".equals(RelicClientState.equippedScroll())
            && "tome_binding".equals(RelicClientState.equippedTome())
      );
      s.action("battle_mode", GAME, 0.0F, (mc, a) -> {
         if (!BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      s.waitFor("battle_book_drawn", GAME, 0.0F, 5.0F, mc -> BattleMode.on() && BattleMode.bookDrawn(mc.player));
      this.cast(s, Slot.SCROLL, "scroll_judgment_pillars", false);
      s.action("repeat_C", GAME, 0.0F, (mc, a) -> ClientAudit.Script.tapKey(mc, RelicKeys.SCROLL));
      refusal(s, Slot.SCROLL, "COOLDOWN", "blockclover.relic.refused.cooldown");
      this.cast(s, Slot.TOME, "tome_binding", true);
      s.action(
         "check_spend_and_restore",
         GAME,
         0.0F,
         (mc, a) -> {
            HageQa.result(
               a, "only_one_scroll_spent", HageQa.onServer(mc, p -> RelicService.get(p).count("scroll_judgment_pillars")) == 1, "scroll_judgment_pillars"
            );
            this.cleanup(mc);
         }
      );
      s.done(GAME, 0.2F);
   }

   @Override
   public void cleanup(Minecraft mc) {
      if (this.story != null && mc.getSingleplayerServer() != null) {
         try {
            HageQa.onServer(mc, p -> {
               this.waiting = false;
               SceneCamera.end(p, SceneCamera.Reason.COMMAND);
               if (this.foe != null) {
                  this.foe.discard();
               }

               if (CloverCastService.casting(p) != null) {
                  CloverCastService.cancel(p);
               }

               p.setData(CloverAttachments.SCENE_MARKER, this.marker);
               p.setData(CloverAttachments.STAT_COMBAT_UNTIL, this.combatUntil);
               p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
               QuestQa.load(p, this.story);
               p.setData(CloverQuests.STORY_CLOCK, this.clock);
               RelicService.set(p, this.relics);
               p.setHealth(this.health);
               p.setGameMode(this.mode);
               p.level().getServer().setDifficulty(this.difficulty, true);
               return null;
            });
            this.story = null;
            if (BattleMode.on() != this.battle) {
               ClientAudit.Script.tapKey(mc, BattleMode.KEY);
            }
         } catch (Exception var3) {
            throw new IllegalStateException("Could not restore the relic combat fixture", var3);
         }
      }
   }

   private void cast(ClientAudit.Script s, Slot slot, String id, boolean pending) {
      s.action(
         "fight_" + slot,
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               p.invulnerableTime = 0;
               HageQa.result(
                  a,
                  "hostile_hit_" + slot,
                  p.hurtServer(p.level(), p.damageSources().mobAttack(this.foe), 2.0F) && CloverStats.recentCombat(p),
                  this.foe.getStringUUID()
               );
               if (pending) {
                  SceneCamera.start(p, "skull_reveal", true, true, "", player -> this.waiting);
               }

               return null;
            }
         )
      );
      s.action(
         "key_" + slot,
         GAME,
         0.25F,
         (mc, a) -> {
            HageQa.onServer(
               mc,
               p -> {
                  SceneMarker saved = (SceneMarker)p.getData(CloverAttachments.SCENE_MARKER);
                  RelicRules.Facts old = new RelicRules.Facts(
                     p.isAlive(), p.isSpectator(), !saved.isNone(), false, null, p.level().getServer().overworld().getGameTime(), RelicService.get(p), true
                  );
                  HageQa.result(
                     a,
                     "repro_old_gate_" + slot,
                     RelicRules.canStart(slot, old).orElse(null) == RelicRules.Refusal.CUTSCENE
                        && saved.finished() != pending
                        && SceneCamera.pending(p) == pending
                        && !CloverTaskLock.sceneActive(p)
                        && CloverStats.recentCombat(p)
                        && QuestService.currentStep(p, "prelude/m4") != null,
                     "prelude/m4 " + saved + " pending=" + pending
                  );
                  return null;
               }
            );
            HageQa.result(a, "battle_on_" + slot, BattleMode.on(), id);
            ClientAudit.Script.tapKey(mc, slot == Slot.SCROLL ? RelicKeys.SCROLL : RelicKeys.TOME);
         }
      );
      s.waitFor("started_" + slot, GAME, 0.0F, 4.0F, mc -> {
         RelicClientState.Casting cast = RelicClientState.casting();
         return cast != null && cast.slot() == slot && cast.relicId().equals(id);
      });
      s.action(
         "server_cast_" + slot,
         GAME,
         0.0F,
         (mc, a) -> HageQa.onServer(
            mc,
            p -> {
               CloverCastService.Running cast = CloverCastService.casting(p);
               HageQa.result(
                  a,
                  "live_cast_" + slot,
                  cast != null
                     && cast.slot() == slot
                     && cast.moveId().equals(id)
                     && CloverStats.recentCombat(p)
                     && QuestService.currentStep(p, "prelude/m4") != null
                     && SceneCamera.pending(p) == pending,
                  String.valueOf(cast)
               );
               if (pending) {
                  this.waiting = false;
               }

               return null;
            }
         )
      );
      s.waitFor(
         "released_" + slot, GAME, 0.0F, 8.0F, mc -> RelicClientState.cooldownLeft(slot) > 0L && RelicClientState.scrollCount("scroll_judgment_pillars") == 1
      );
      s.waitFor("ended_" + slot, GAME, 0.0F, 15.0F, mc -> RelicClientState.casting() == null);
   }

   private static void refusal(ClientAudit.Script s, Slot slot, String code, String key) {
      s.waitFor(slot + "_" + code, GAME, 0.0F, 4.0F, mc -> {
         RelicClientState.Refusal r = RelicClientState.lastRefusal("cast");
         return r != null && r.scope().equals(slot.name()) && r.code().equals(code) && r.langKey().equals(key);
      });
   }
}
