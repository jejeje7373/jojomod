package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.Combat;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.Spars;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.PrimaryLevelData;
import net.minecraft.world.phys.Vec3;

public final class SparRetryRefillScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final float PRE_SPAR_HP = 40.0F;
   private static final double PRE_SPAR_MANA = 30.0;

   @Override
   public String description() {
      return "Spar bout start and retry refill health, mana, exhaustion and spell cooldowns without granting free pre-spar refills";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      boolean[] provokedLoss = new boolean[]{false};
      Mob[] bout1Rival = new Mob[]{null};
      float[] preSparHp = new float[]{40.0F};
      double[] preSparMana = new double[]{30.0};
      double[] preBout2Mana = new double[]{30.0};
      script.waitFor("alive", ANY, 0.0F, 30.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else {
            if (mc.gui.screen() instanceof DeathScreen) {
               mc.player.respawn();
            } else if (mc.gui.screen() instanceof QuestMonthScreen && mc.player.tickCount % 40 == 0) {
               ClientAudit.Script.press(mc, 257);
            }

            return mc.player.isAlive() && mc.gui.screen() == null;
         }
      });
      script.action(
         "stage_partial_pre_spar",
         ANY,
         1.0F,
         (mc, s) -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);

            for (String c : List.of(
               "gamerule spawn_mobs false",
               "gamerule advance_time false",
               "weather clear",
               "difficulty normal",
               "clear @a",
               "clover stats race @a human commoner",
               "clover stats grimoire @a none",
               "clover stats resetpoints @a"
            )) {
               ClientAudit.Script.runCommand(mc, c);
            }

            HageQa.personalHour(mc, 10);
            HageQa.onServer(mc, p -> {
               ((PrimaryLevelData)p.level().getServer().getWorldData()).setAllowCommands(false);
               if (!QuestQa.reset(p)) {
                  throw new IllegalStateException("Cannot reset quest save");
               } else {
                  CloverGrimoires.Book luck = CloverGrimoires.book("luck");
                  CloverPlayerGrimoire.bind(p, luck);
                  p.getInventory().setSelectedSlot(0);
                  p.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(luck));
                  CloverCeremony.qaRestore(p, new CeremonyProgress(1, true, 3, true));
                  CloverStats.setLevel(p, 9);
                  QuestQa.month(p, "september");
                  QuestQa.start(p, "prelude/sep_final_trial");
                  QuestQa.step(p, "prelude/sep_final_trial");
                  QuestQa.step(p, "prelude/sep_final_trial");
                  QuestData.Step step = QuestService.currentStep(p, "prelude/sep_final_trial");
                  if (step != null && "bout".equals(step.id)) {
                     CloverPages.refresh(p);
                     CloverLuckCombat.resetForQa(p);
                     p.setGameMode(GameType.SURVIVAL);
                     p.getFoodData().setFoodLevel(20);
                     p.setHealth(Math.min(p.getMaxHealth(), 40.0F));
                     CloverMana.set(p, 30.0);
                     p.getCooldowns().addCooldown(BlockClover.id("luck_thunder_god_boots"), 240);
                     QuestQa.goTo(p, "skull");
                     return null;
                  } else {
                     throw new IllegalStateException("Expected prelude/sep_final_trial/bout, got " + step);
                  }
               }
            });
         }
      );
      script.waitFor("bout1_starts", ANY, 0.2F, 30.0F, mc -> server(mc, p -> {
         if (Spars.rival(p) != null) {
            return true;
         } else {
            if (p.getHealth() > 40.0F) {
               p.setHealth(40.0F);
            }

            if (CloverMana.current(p) > 30.0) {
               CloverMana.set(p, 30.0);
            }

            preSparHp[0] = p.getHealth();
            preSparMana[0] = CloverMana.current(p);
            return false;
         }
      }));
      script.action(
         "check_bout1_refill_and_provoke_loss",
         ANY,
         0.1F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               double maxMana = CloverMana.max(p);
               double curMana = CloverMana.current(p);
               float maxHp = p.getMaxHealth();
               float curHp = p.getHealth();
               boolean exhausted = CloverMana.of(p).exhausted();
               boolean bootsCd = CloverLuckKit.cooldownLeft(p, "luck_thunder_god_boots", 0.0F) > 0.0F;
               HageQa.result(
                  s,
                  "bout1_start_refill",
                  curHp >= maxHp - 0.1F && curMana >= maxMana - 0.5 && !exhausted && !bootsCd,
                  String.format(Locale.ROOT, "hp=%.1f/%.1f mana=%.1f/%.1f exhausted=%s bootsCd=%s", curHp, maxHp, curMana, maxMana, exhausted, bootsCd)
               );
               boolean equip = CloverLuckCombat.cast(p, "luck_thunder_god_boots");
               boolean shed = CloverLuckCombat.cast(p, "luck_thunder_god_boots");
               boolean blockedByCd = !CloverLuckCombat.cast(p, "luck_thunder_god_boots");
               boolean bootsOnCd = CloverLuckKit.cooldownLeft(p, "luck_thunder_god_boots", 0.0F) > 0.0F;
               CloverMana.drain(p, maxMana + 20.0);
               boolean nowExhausted = CloverMana.of(p).exhausted();
               HageQa.result(
                  s,
                  "bout1_exhausted_and_cooldown_active",
                  equip && shed && blockedByCd && bootsOnCd && nowExhausted && CloverMana.current(p) <= 0.01,
                  String.format(
                     Locale.ROOT,
                     "equip=%s shed=%s blockedByCd=%s bootsOnCd=%s exhausted=%s mana=%.2f",
                     equip,
                     shed,
                     blockedByCd,
                     bootsOnCd,
                     nowExhausted,
                     CloverMana.current(p)
                  )
               );
               Mob rival = Spars.rival(p);
               bout1Rival[0] = rival;
               if (rival != null) {
                  Vec3 near = rival.position().add(1.2, 0.0, 0.0);
                  p.teleportTo(near.x, rival.getY(), near.z);
                  p.setHealth(2.0F);
                  provokedLoss[0] = true;
               }

               return null;
            }
         )
      );
      script.waitFor("bout1_lost_by_death", ANY, 0.2F, 40.0F, mc -> server(mc, p -> {
         Mob rival = Spars.rival(p);
         if (!p.isDeadOrDying() && rival != null) {
            if (provokedLoss[0] && p.getHealth() > 2.0F) {
               p.setHealth(2.0F);
            }

            if (p.distanceTo(rival) > 2.2) {
               p.teleportTo(rival.getX() + 1.0, rival.getY(), rival.getZ());
            }

            return false;
         } else {
            return true;
         }
      }));
      script.action(
         "check_loss_kills_and_resets_to_talk",
         ANY,
         0.1F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               QuestData.Step step = QuestService.currentStep(p, "prelude/sep_final_trial");
               QuestState state = QuestService.state(p);
               QuestState.Progress progress = state == null ? null : state.quests.get("prelude/sep_final_trial");
               Mob rival = bout1Rival[0];
               boolean yielded = rival != null && Combat.claimOf(rival).over();
               HageQa.result(
                  s,
                  "bout1_loss_kills_and_resets_to_meet",
                  p.isDeadOrDying() && step != null && "meet".equals(step.id) && progress != null && progress.count == 0 && yielded && !Spars.hasActive(p),
                  String.format(
                     Locale.ROOT,
                     "dead=%s hp=%.1f step=%s count=%s rivalYielded=%s active=%s",
                     p.isDeadOrDying(),
                     p.getHealth(),
                     step == null ? null : step.id,
                     progress == null ? null : progress.count,
                     yielded,
                     Spars.hasActive(p)
                  )
               );
               return null;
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

            return mc.player.isAlive() && mc.gui.screen() == null && server(mc, p -> p.isAlive());
         }
      });
      script.action("restage_retry_from_talk", ANY, 0.5F, (mc, s) -> HageQa.onServer(mc, p -> {
         QuestQa.step(p, "prelude/sep_final_trial");
         p.setHealth(Math.min(p.getMaxHealth(), 40.0F));
         CloverMana.set(p, 30.0);
         if (CloverLuckKit.cooldownLeft(p, "luck_thunder_god_boots", 0.0F) <= 0.0F) {
            CloverLuckCombat.cast(p, "luck_thunder_god_boots");
            CloverLuckCombat.cast(p, "luck_thunder_god_boots");
         }

         CloverMana.drain(p, CloverMana.max(p) + 20.0);
         QuestQa.goTo(p, "skull");
         return null;
      }));
      script.waitFor("bout2_retry_starts", ANY, 0.2F, 30.0F, mc -> server(mc, p -> {
         if (Spars.rival(p) != null) {
            return true;
         } else {
            if (p.getHealth() > 40.0F) {
               p.setHealth(40.0F);
            }

            preBout2Mana[0] = CloverMana.current(p);
            return false;
         }
      }));
      script.action(
         "check_bout2_retry_refill_and_abort",
         ANY,
         0.1F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               double maxMana = CloverMana.max(p);
               double curMana = CloverMana.current(p);
               float maxHp = p.getMaxHealth();
               float curHp = p.getHealth();
               boolean exhausted = CloverMana.of(p).exhausted();
               boolean bootsCd = CloverLuckKit.cooldownLeft(p, "luck_thunder_god_boots", 0.0F) > 0.0F;
               boolean recastBoots = CloverLuckCombat.cast(p, "luck_thunder_god_boots");
               HageQa.result(
                  s,
                  "bout2_retry_refill_and_cooldown_cleared",
                  curHp >= maxHp - 0.1F && curMana >= maxMana - 0.5 && !exhausted && !bootsCd && recastBoots,
                  String.format(
                     Locale.ROOT,
                     "hp=%.1f/%.1f mana=%.1f/%.1f exhausted=%s bootsCd=%s recastBoots=%s",
                     curHp,
                     maxHp,
                     curMana,
                     maxMana,
                     exhausted,
                     bootsCd,
                     recastBoots
                  )
               );
               Vec3 away = p.position().add(42.0, 0.0, 0.0);
               p.teleportTo(away.x, away.y, away.z);
               return null;
            }
         )
      );
      script.waitFor("bout2_aborted", ANY, 0.2F, 20.0F, mc -> server(mc, p -> !Spars.hasActive(p)));
      script.action(
         "check_abort_caps_resources",
         ANY,
         0.2F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               float hp = p.getHealth();
               double mana = CloverMana.current(p);
               double expectedManaCap = Math.min(preSparMana[0], preBout2Mana[0]);
               HageQa.result(
                  s,
                  "abort_never_exceeds_pre_spar_resources",
                  hp <= preSparHp[0] + 0.5F && mana <= expectedManaCap + 2.0 && mana < CloverMana.max(p) * 0.5,
                  String.format(Locale.ROOT, "hp=%.1f (cap<=%.1f) mana=%.2f (cap<=%.2f, max=%.1f)", hp, preSparHp[0], mana, expectedManaCap, CloverMana.max(p))
               );
               QuestQa.goTo(p, "skull");
               return null;
            }
         )
      );
      script.waitFor("bout3_reengaged_for_handback", ANY, 0.2F, 20.0F, mc -> server(mc, p -> Spars.rival(p) != null));
      script.action("trigger_handback_to_verdict", ANY, 0.2F, (mc, s) -> HageQa.onServer(mc, p -> {
         Mob rival = Spars.rival(p);
         if (rival != null) {
            rival.teleportTo(rival.getX() + 8.5, rival.getY(), rival.getZ());
            p.lookAt(Anchor.EYES, rival.getEyePosition());
         }

         QuestQa.step(p, "prelude/sep_final_trial");
         return null;
      }));
      script.waitFor("verdict_knight_settled", ANY, 1.2F, 15.0F, mc -> server(mc, p -> {
         if (Spars.hasActive(p)) {
            return false;
         } else {
            int knights = 0;

            for (Entity e : p.level().getAllEntities()) {
               if (e instanceof CloverPerson c && "knight".equals(c.npcId()) && c.isSilent() && c.broadcastToPlayer(p)) {
                  knights++;
               }
            }

            return knights == 1;
         }
      }));
      script.action("check_verdict_knight_never_duplicated", ANY, 0.2F, (mc, s) -> {
         int onServer = HageQa.onServer(mc, p -> {
            int n = 0;

            for (Entity ex : p.level().getAllEntities()) {
               if (ex instanceof CloverPerson cx && "knight".equals(cx.npcId()) && cx.isSilent() && cx.broadcastToPlayer(p)) {
                  n++;
               }
            }

            return n;
         });
         int drawn = 0;

         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof CloverPerson c && "knight".equals(c.npcId()) && c.isSilent()) {
               drawn++;
            }
         }

         HageQa.result(s, "verdict_knight_once_after_handback", onServer == 1 && drawn == 1, onServer + " on the server, " + drawn + " drawn");
      });
      script.action("cleanup", ANY, 0.3F, (mc, s) -> HageQa.onServer(mc, p -> {
         ((PrimaryLevelData)p.level().getServer().getWorldData()).setAllowCommands(true);
         p.setGameMode(GameType.CREATIVE);
         return p.teleportTo(p.level().getServer().overworld(), 0.5, -60.0, 0.5, Set.of(), 0.0F, 0.0F, true);
      }));
      script.done(ANY, 1.0F);
   }

   private static boolean server(Minecraft mc, Function<ServerPlayer, Boolean> check) {
      try {
         return HageQa.onServer(mc, check);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }
}
