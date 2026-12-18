package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.Combat;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.Spars;
import com.blockclover.stats.CloverStats;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;

final class YunoSparFallCheck {
   private static final String QUEST = "prelude/aug_spar";
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private UUID rivalId;
   private int windHitTick;
   private Difficulty originalDifficulty;
   private final Consumer<Post> contact = this::onContact;
   private String windMove = "";

   private void onContact(Post event) {
      if (event.getEntity() instanceof ServerPlayer player
         && event.getSource().getEntity() instanceof Mob rival
         && Spars.rival(player) == rival
         && !(event.getHealthDamage() <= 0.0F)
         && event.getSource().is(Combat.MOVE)) {
         String move = Combat.resolvingMove();
         if (move != null && move.startsWith("yuno_")) {
            this.windMove = move;
         }
      }
   }

   void close() {
      NeoForge.EVENT_BUS.unregister(this.contact);
   }

   void build(ClientAudit.Script script) {
      NeoForge.EVENT_BUS.addListener(Post.class, this.contact);
      script.action(
         "enter_august_yuno_ring",
         ANY,
         0.3F,
         (mc, log) -> {
            HageQa.teleport(mc, 24.5, 74.0, -9.5, -90.0F, 0.0F, GameType.SURVIVAL);
            HageQa.onServer(
               mc,
               player -> {
                  this.originalDifficulty = player.level().getDifficulty();
                  player.level().getServer().setDifficulty(Difficulty.NORMAL, true);
                  QuestQa.reset(player);
                  QuestQa.month(player, "august");
                  QuestQa.start(player, "prelude/aug_spar");

                  for (int i = 0; i < 3; i++) {
                     QuestQa.step(player, "prelude/aug_spar");
                  }

                  QuestQa.goTo(player, "square");
                  CloverStats.setLevel(player, 8);
                  player.setHealth(player.getMaxHealth());
                  QuestData.Step step = QuestService.currentStep(player, "prelude/aug_spar");
                  HageQa.result(
                     log,
                     "august_s4_entered",
                     step != null && "s4".equals(step.id),
                     "step=" + (step == null ? null : step.id) + " position=" + player.position()
                  );
                  return null;
               }
            );
         }
      );
      script.waitFor(
         "natural_yuno_wind_credit_then_fall",
         ANY,
         0.0F,
         60.0F,
         mc -> YunoYardSparScenario.serverBool(
            mc,
            player -> {
               Mob rival = Spars.rival(player);
               DamageSource hit = player.getLastDamageSource();
               if (rival != null
                  && !this.windMove.isEmpty()
                  && hit != null
                  && hit.is(Combat.MOVE)
                  && hit.getEntity() == rival
                  && player.getKillCredit() == rival
                  && player.getLastHurtByMob() == rival
                  && Spars.activeWindRival(rival, player)) {
                  this.rivalId = rival.getUUID();
                  this.windHitTick = player.getLastHurtByMobTimestamp();
                  float before = player.getHealth();
                  DamageSource fall = player.damageSources().fall();
                  boolean landed = player.causeFallDamage(100.0, 1.0F, fall);
                  QuestData.Step step = QuestService.currentStep(player, "prelude/aug_spar");
                  QuestState state = QuestService.state(player);
                  QuestState.Progress progress = state == null ? null : state.quests.get("prelude/aug_spar");
                  HageQa.result(
                     script,
                     "active_yuno_fall_kills_and_resets",
                     landed
                        && fall.getEntity() == null
                        && player.isDeadOrDying()
                        && Combat.claimOf(rival).over()
                        && step != null
                        && "s3".equals(step.id)
                        && progress != null
                        && progress.count == 0,
                     "tick="
                        + player.level().getGameTime()
                        + " move="
                        + this.windMove
                        + " windSource="
                        + hit.type().msgId()
                        + " rival="
                        + this.rivalId
                        + " fallSource="
                        + fall.type().msgId()
                        + " sourceEntity="
                        + fall.getEntity()
                        + " killCredit="
                        + this.rivalId
                        + " lastHurtByMob="
                        + this.rivalId
                        + " mobHitTick="
                        + this.windHitTick
                        + " hp="
                        + before
                        + "->"
                        + player.getHealth()
                        + " yielded="
                        + Combat.claimOf(rival).over()
                        + " step="
                        + (step == null ? null : step.id)
                        + " count="
                        + (progress == null ? null : progress.count)
                  );
                  return true;
               } else {
                  return false;
               }
            }
         )
      );
      script.waitFor("respawned", ANY, 0.2F, 20.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else {
            if (mc.gui.screen() instanceof DeathScreen) {
               mc.player.respawn();
            }

            return mc.player.isAlive() && mc.gui.screen() == null && YunoYardSparScenario.serverBool(mc, player -> player.isAlive());
         }
      });
      script.waitFor("ordinary_fall_back_at_talk", ANY, 0.0F, 12.0F, mc -> YunoYardSparScenario.serverBool(mc, player -> {
         if (!Spars.hasActive(player) && player.invulnerableTime <= 0 && player.tickCount >= 80 && !(player.getHealth() < 10.0F)) {
            this.checkOrdinaryFall(script, player, "after_respawn", "s3");
            QuestQa.step(player, "prelude/aug_spar");
            player.setHealth(player.getMaxHealth());
            QuestQa.goTo(player, "square");
            return true;
         } else {
            return false;
         }
      }));
      script.waitFor(
         "same_yuno_restarts_bout",
         ANY,
         0.0F,
         16.0F,
         mc -> YunoYardSparScenario.serverBool(
            mc,
            player -> {
               Mob rival = Spars.rival(player);
               if (rival == null) {
                  return false;
               } else {
                  QuestData.Step step = QuestService.currentStep(player, "prelude/aug_spar");
                  QuestState state = QuestService.state(player);
                  QuestState.Progress progress = state == null ? null : state.quests.get("prelude/aug_spar");
                  boolean retry = rival.getUUID().equals(this.rivalId)
                     && Spars.hasActive(player)
                     && !Combat.claimOf(rival).over()
                     && step != null
                     && "s4".equals(step.id)
                     && progress != null
                     && progress.count == 0;
                  HageQa.result(
                     script,
                     "august_loss_retries_without_winning_credit",
                     retry,
                     "tick="
                        + player.level().getGameTime()
                        + " rival="
                        + rival.getUUID()
                        + " hp="
                        + player.getHealth()
                        + " questCount="
                        + (progress == null ? null : progress.count)
                  );
                  this.checkOrdinaryFall(script, player, "on_rematch_before_first_hit", "s4");
                  return true;
               }
            }
         )
      );
      script.action("leave_august_ring", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, player -> {
         player.level().getServer().setDifficulty(this.originalDifficulty, true);
         player.setGameMode(GameType.CREATIVE);
         return player.teleportTo(player.level().getServer().overworld(), 0.5, -60.0, 0.5, Set.of(), 0.0F, 0.0F, true);
      }));
      script.done(ANY, 0.3F);
   }

   private void checkOrdinaryFall(ClientAudit.Script script, ServerPlayer player, String period, String expectedStep) {
      boolean noLiveCredit = !(player.getKillCredit() instanceof Mob rival && Spars.activeWindRival(rival, player));
      player.setHealth(6.5F);
      boolean landed = player.causeFallDamage(9.0, 1.0F, player.damageSources().fall());
      QuestData.Step step = QuestService.currentStep(player, "prelude/aug_spar");
      HageQa.result(
         script,
         "ordinary_fall_" + period,
         noLiveCredit && landed && player.isAlive() && player.getHealth() == 0.5F && step != null && expectedStep.equals(step.id),
         "tick="
            + player.level().getGameTime()
            + " noLiveCredit="
            + noLiveCredit
            + " killCredit="
            + player.getKillCredit()
            + " hp=6.5->"
            + player.getHealth()
            + " step="
            + (step == null ? null : step.id)
      );
   }
}
