package com.blockclover.quest.site;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverDefaultDodge;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterEvents;
import com.blockclover.combat.FighterKits;
import com.blockclover.encounter.FightGroups;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.people.PeopleDirector;
import com.blockclover.quest.people.SparStandIn;
import com.blockclover.skill.CloverSkills;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class Spars {
   private static final String PREFIX = "spar_";
   private static final double ENTER = 14.0;
   private static final double LEAVE = 28.0;
   private static final int REST_TICKS = 80;
   private static final int RETRY_TICKS = 600;
   private static final Map<UUID, Spars.Bout> BOUTS = new HashMap<>();
   private static final Map<UUID, Spars.TrialFloor> TRIAL_FLOORS = new HashMap<>();

   private Spars() {
   }

   static void tick(ServerPlayer player) {
      ServerLevel level = player.level();
      long now = level.getGameTime();
      QuestData data = QuestLoader.data();
      QuestState state = QuestService.state(player);
      if (data != null && state != null) {
         QuestData.Quest quest = null;
         QuestData.Step step = null;
         Vec3 ring = null;

         for (QuestData.Quest candidate : QuestRules.activeQuests(data, state)) {
            QuestData.Step current = QuestRules.currentStep(data, state, candidate.id);
            if (current != null && "drill".equals(current.type) && current.drill.startsWith("spar_")) {
               Vec3 site = SiteGround.place(level, current.place);
               if (site != null && site.distanceToSqr(player.position()) <= 784.0) {
                  quest = candidate;
                  step = current;
                  ring = site;
                  break;
               }
            }
         }

         Spars.TrialFloor previous = TRIAL_FLOORS.get(player.getUUID());
         if (step != null && "spar_passing_knight".equals(step.drill) && ring != null) {
            if (previous == null || previous.shared() != null || previous.level() != level || !previous.center().equals(ring)) {
               TRIAL_FLOORS.put(player.getUUID(), new Spars.TrialFloor(level, ring, null));
            }
         } else if (previous != null && (previous.shared() == null || !previous.contains(player))) {
            TRIAL_FLOORS.remove(player.getUUID());
         }

         Spars.Bout b = BOUTS.get(player.getUUID());
         if (quest != null && ring != null) {
            String questId = quest.id;
            String stepId = step.id;
            if (PartyEncounterSites.hostedByPeer(player, fighting(b), (id, actor) -> {
               Spars.Bout peer = BOUTS.get(id);
               return fighting(peer) && peer.rival == actor && peer.quest.equals(questId) && peer.step.equals(stepId);
            })) {
               if (b != null) {
                  end(player);
               }

               return;
            }
         }

         if (b != null && b.over) {
            if (b.handedOff) {
               BOUTS.remove(player.getUUID());
               b = null;
            } else if (quest != null && b.quest.equals(quest.id) && b.step.equals(step.id) && b.rival != null && !b.rival.isRemoved() && b.rival.isAlive()) {
               if (now < b.next || state.session != null) {
                  return;
               }

               String kit = "spar_asta_may".equals(b.drill) ? "hage_may_asta" : (step.fighterKits.isEmpty() ? b.npc : step.fighterKits.getFirst());
               int opponentLevel = step.levels != null && !step.levels.isEmpty() ? step.levels.getFirst() : CloverStats.stats(player).level();
               if (b.trialStart != null) {
                  Vec3 start = SiteGround.nearReachable(level, b.trialStart, 4, b.rival.getDimensions(b.rival.getPose()), ring, player.position());
                  if (start == null) {
                     b.next = now + 80L;
                     return;
                  }

                  b.rival.teleportTo(start.x, start.y, start.z);
               }

               if (FighterKits.attach(b.rival, kit, opponentLevel, player.getUUID(), "", null, false)) {
                  b.over = false;
                  prepareBout(b, player, ring);
                  return;
               }

               end(player);
               b = null;
            } else {
               end(player);
               b = null;
            }
         }

         if (b != null
            && !b.over
            && (quest == null || !b.quest.equals(quest.id) || !b.step.equals(step.id) || b.rival != null && (b.rival.isRemoved() || !b.rival.isAlive()))) {
            if (fighting(b) && PartyEncounterSites.helperPresent(player.getUUID(), List.of(b.rival))) {
               return;
            }

            end(player);
            b = null;
         }

         if (fighting(b)) {
            rememberHelpers(b, player);
         }

         if (quest != null && step != null && ring != null) {
            if (b == null && ring.distanceToSqr(player.position()) <= 196.0) {
               BOUTS.put(player.getUUID(), b = new Spars.Bout(quest.id, step, now + 80L));
            }

            if (b != null && b.rival == null && now >= b.next && state.session == null) {
               Vec3 corner = SiteGround.anchor(step.place, "rival");
               String kitx = "spar_asta_may".equals(b.drill) ? "hage_may_asta" : (step.fighterKits.isEmpty() ? b.npc : step.fighterKits.getFirst());
               boolean trial = "spar_passing_knight".equals(b.drill);
               Vec3 intended = corner == null ? ring.add(4.0, 0.0, 0.0) : corner;
               Vec3 trialSpot = ring.distanceToSqr(player.position()) < 4.0 ? ring.add(player.getX() < ring.x ? 2.0 : -2.0, 0.0, 0.0) : ring;
               Vec3 at = trial
                  ? SiteGround.nearReachable(level, trialSpot, 4, FighterKits.dimensions(kitx), ring, player.position())
                  : SiteGround.near(level, intended);
               int opponentLevelx = step.levels != null && !step.levels.isEmpty() ? step.levels.getFirst() : CloverStats.stats(player).level();
               CloverPerson reused = at == null ? null : SparStandIn.claimForRematch(player, b.npc, at, 16.0);
               if (trial && reused != null) {
                  reused.teleportTo(at.x, at.y, at.z);
               }

               if (reused != null && FighterKits.attach(reused, kitx, opponentLevelx, player.getUUID(), "", null, false)) {
                  reused.setHomeTo(BlockPos.containing(reused.position()), 16);
                  b.rival = reused;
               } else {
                  b.rival = at == null ? null : Encounters.spawn(player, kitx, opponentLevelx, at, player.position(), b.npc);
               }

               if (b.rival == null) {
                  b.next = now + 600L;
               } else {
                  if (step.yieldHealth > 0.0 || step.opponentName != null) {
                     if (trial) {
                        b.trialStart = at;
                     }

                     String name = step.opponentName != null ? step.opponentName : "blockclover.prelude.npc." + b.npc;
                     b.rival.setCustomName(Component.translatable(name));
                  }

                  prepareBout(b, player, ring);
               }
            }
         }
      }
   }

   private static boolean fighting(@Nullable Spars.Bout bout) {
      return bout != null && !bout.over && bout.rival != null && PartyEncounterSites.live(bout.rival);
   }

   private static void prepareBout(Spars.Bout bout, ServerPlayer owner, Vec3 ring) {
      bout.startedAt = owner.level().getGameTime();
      if (bout.rival != null && "spar_yuno".equals(bout.drill)) {
         FighterKits.setHome(bout.rival, ring);
      }

      bout.previousHealth = (float)SparRules.captureBeforeSpar(bout.previousHealth, owner.getHealth());
      bout.previousMana = SparRules.captureBeforeSpar(bout.previousMana, currentMana(owner));
      if (bout.rival != null) {
         for (ServerPlayer member : FightGroups.participants(bout.rival)) {
            if (member != owner) {
               shareTrialFloor(bout, member);
               UUID id = member.getUUID();
               bout.helperHealth.compute(id, (k, prev) -> (float)SparRules.captureBeforeSpar(prev == null ? -1.0 : prev.floatValue(), member.getHealth()));
               bout.helperMana.compute(id, (k, prev) -> SparRules.captureBeforeSpar(prev == null ? -1.0 : prev, currentMana(member)));
            }
         }
      }

      refreshParticipant(owner);
      if (bout.rival != null) {
         for (ServerPlayer memberx : FightGroups.participants(bout.rival)) {
            if (memberx != owner) {
               refreshParticipant(memberx);
            }
         }
      }
   }

   private static void refreshParticipant(ServerPlayer participant) {
      participant.setHealth(participant.getMaxHealth());
      CloverMana.fillFresh(participant);
      clearActiveModes(participant);
      clearSpellCooldowns(participant);
   }

   private static void clearActiveModes(ServerPlayer participant) {
      CloverLuckCombat.clearEquipment(participant);
      CloverMarsCombat.clearModes(participant);
      CloverModeService.forceStop(participant);
   }

   private static void clearSpellCooldowns(ServerPlayer player) {
      CloverCastService.clearReady(player);
      CloverLuckCombat.clearCooldowns(player);
      CloverHeathCombat.clearCooldowns(player);
      CloverMarsCombat.clearCooldowns(player);
      CloverDefaultDodge.clearCooldown(player);
      CloverGrimoires.Book equipped = CloverPlayerGrimoire.equipped(player);
      CloverGrimoires.Book owned = CloverPlayerGrimoire.owned(player);
      clearBookCooldowns(player, equipped);
      if (owned != equipped) {
         clearBookCooldowns(player, owned);
      }

      ItemStack stack = CloverPlayerGrimoire.stack(player);
      if (!stack.isEmpty()) {
         player.getCooldowns().removeCooldown(player.getCooldowns().getCooldownGroup(stack));
      }
   }

   private static void clearBookCooldowns(ServerPlayer player, @Nullable CloverGrimoires.Book book) {
      if (book != null) {
         for (CloverGrimoires.Move move : book.moves()) {
            clearMoveCooldown(player, move.id());
         }

         if (book.mode() != null) {
            clearMoveCooldown(player, book.mode());
         }
      }
   }

   private static void clearMoveCooldown(ServerPlayer player, String moveId) {
      if (CloverSkills.cooldownLeft(player, moveId) <= 0) {
         player.getCooldowns().removeCooldown(BlockClover.id(moveId));
      }
   }

   private static double currentMana(ServerPlayer player) {
      double current = CloverMana.current(player);
      return current < 0.0 ? CloverMana.max(player) : current;
   }

   private static void restoreResources(ServerPlayer player, float previousHealth, double previousMana, boolean settled) {
      clearActiveModes(player);
      if (player.isAlive()) {
         player.setHealth(SparRules.healthOnEnd(previousHealth, player.getHealth(), player.getMaxHealth(), settled));
         CloverMana.restore(player, SparRules.manaOnEnd(previousMana, currentMana(player), CloverMana.max(player), settled));
      }
   }

   private static void rememberHelpers(Spars.Bout bout, ServerPlayer owner) {
      if (bout.rival != null) {
         for (ServerPlayer member : FightGroups.participants(bout.rival)) {
            if (member != owner) {
               shareTrialFloor(bout, member);
               bout.helperHealth.putIfAbsent(member.getUUID(), member.getHealth());
               bout.helperMana.putIfAbsent(member.getUUID(), currentMana(member));
            }
         }
      }
   }

   private static void shareTrialFloor(Spars.Bout bout, ServerPlayer helper) {
      if (bout.trialStart != null) {
         Spars.TrialFloor previous = TRIAL_FLOORS.get(helper.getUUID());
         if (previous == null || !previous.contains(helper)) {
            TRIAL_FLOORS.put(helper.getUUID(), new Spars.TrialFloor(helper.level(), bout.trialStart, bout));
         }
      }
   }

   static void won(ServerLevel level, Mob fighter, @Nullable UUID owner, @Nullable UUID killer) {
      Spars.Bout b = owner == null ? null : BOUTS.get(owner);
      ServerPlayer player = b != null && b.rival == fighter && !b.over ? level.getServer().getPlayerList().getPlayer(owner) : null;
      if (b != null && b.rival == fighter && !b.over) {
         List<ServerPlayer> present = FighterEvents.defeatParticipants(fighter);
         FighterKits.yieldFight(fighter);
         rest(player != null && present.contains(player) ? player : null, b, present);
         QuestData.Drill def = def(b.drill);
         boolean playerWon = PartyEncounterSites.creditedBlow(present, killer);
         if (def != null && playerWon) {
            for (ServerPlayer member : present) {
               QuestService.targetedEvent(member, "drill", b.drill, b.quest, b.step, def.place);
               breather(member, b);
            }
         }

         ServerPlayer recipient = player != null && present.contains(player) ? player : (present.isEmpty() ? null : present.getFirst());
         if (recipient != null && FighterEvents.sparSettled(recipient, fighter, b.npc, b.quest, b.step, playerWon)) {
            b.handedOff = true;
         } else if (player == null && owner != null) {
            BOUTS.remove(owner, b);
            if (recipient != null) {
               PeopleDirector.handBack(recipient, fighter);
            } else {
               fighter.discard();
            }
         }
      }
   }

   @Nullable
   private static QuestData.Drill def(@Nullable String drill) {
      QuestData data = QuestLoader.data();
      return data != null && drill != null ? data.drill(drill) : null;
   }

   static void lost(ServerPlayer player, Mob fighter) {
      UUID owner = Combat.claimOf(fighter).owner();
      Spars.Bout b = BOUTS.get(owner);
      if (b != null && b.rival == fighter && !b.over) {
         List<ServerPlayer> present = FighterEvents.defeatParticipants(fighter);
         FighterKits.yieldFight(fighter);
         ServerPlayer host = player.getUUID().equals(owner) && present.contains(player) ? player : null;
         rest(host, b, present);
         if (b.trialStart != null) {
            int sideOffset = 1 - present.size();

            for (ServerPlayer member : present) {
               if (member.isAlive()) {
                  Vec3 checkpoint = SiteGround.nearReachable(
                     member.level(), b.trialStart.add(12.0, 0.0, sideOffset), 4, member.getDimensions(member.getPose()), b.trialStart, member.position()
                  );
                  if (checkpoint != null) {
                     member.teleportTo(checkpoint.x, checkpoint.y, checkpoint.z);
                  }

                  sideOffset += 2;
               }
            }
         }

         if (host != null && FighterEvents.sparSettled(host, fighter, b.npc, b.quest, b.step, false)) {
            b.handedOff = true;
         }

         for (ServerPlayer memberx : present) {
            QuestService.sparRetry(memberx, b.quest, b.step);
         }
      }
   }

   private static void breather(ServerPlayer member, Spars.Bout b) {
      QuestData.Step now = QuestService.currentStep(member, b.quest);
      QuestState state = QuestService.state(member);
      QuestState.Progress progress = state == null ? null : state.quests.get(b.quest);
      if (now != null && progress != null && b.step.equals(now.id)) {
         int won = progress.count;
         if (SparRules.end(true, false, now.of() - won) == SparRules.End.BREATHER) {
            refreshParticipant(member);
            if (member.connection != null) {
               PacketDistributor.sendToPlayer(
                  member,
                  new QuestNoticesPayload(
                     List.of(
                        new QuestState.Notice(
                           "spar_breather", "blockclover.spar.breather", b.quest, b.step, null, "blockclover.prelude.npc." + b.npc, now.of(), won
                        )
                     )
                  ),
                  new CustomPacketPayload[0]
               );
            }
         }
      }
   }

   private static void rest(@Nullable ServerPlayer player, Spars.Bout b, List<ServerPlayer> present) {
      b.over = true;
      b.next = b.rival.level().getGameTime() + 80L;
      Set<UUID> restoredPresent = new HashSet<>();

      for (ServerPlayer member : present) {
         if (member != player) {
            UUID id = member.getUUID();
            Float enteredHp = b.helperHealth.get(id);
            Double enteredMana = b.helperMana.get(id);
            if (enteredHp != null || enteredMana != null) {
               restoreResources(member, enteredHp == null ? -1.0F : enteredHp, enteredMana == null ? -1.0 : enteredMana, true);
               restoredPresent.add(id);
            }
         }
      }

      if (b.rival != null && b.rival.level() instanceof ServerLevel level) {
         PlayerList playerList = level.getServer().getPlayerList();
         Set<UUID> recorded = new HashSet<>(b.helperHealth.keySet());
         recorded.addAll(b.helperMana.keySet());

         for (UUID id : recorded) {
            if (!restoredPresent.contains(id)) {
               ServerPlayer absent = playerList.getPlayer(id);
               if (absent != null) {
                  restoreResources(absent, b.helperHealth.getOrDefault(id, -1.0F), b.helperMana.getOrDefault(id, -1.0), false);
               }

               b.helperHealth.remove(id);
               b.helperMana.remove(id);
            }
         }
      }

      if (b.rival != null && !b.rival.isRemoved()) {
         if (b.rival instanceof CloverFighter cf) {
            cf.setBrain(null);
         }

         b.rival.getNavigation().stop();
         b.rival.setDeltaMovement(Vec3.ZERO);
         b.rival.setHealth(b.rival.getMaxHealth());
      }

      if (player != null) {
         restoreResources(player, b.previousHealth, b.previousMana, true);
      }
   }

   static void depart(ServerPlayer player) {
      TRIAL_FLOORS.remove(player.getUUID());
      UUID owner = player.getUUID();
      Spars.Bout b = BOUTS.get(owner);
      if (fighting(b) && PartyEncounterSites.retain(b, player, List.of(b.rival), () -> {
         if (BOUTS.remove(owner, b) && !b.handedOff) {
            b.rival.discard();
         }
      })) {
         restoreResources(player, b.previousHealth, b.previousMana, false);
      } else {
         end(player);
      }
   }

   static void end(ServerPlayer player) {
      Spars.Bout b = BOUTS.remove(player.getUUID());
      if (b != null && b.rival != null) {
         if (!b.over) {
            restoreResources(player, b.previousHealth, b.previousMana, false);
            if (b.rival.level() instanceof ServerLevel level) {
               PlayerList playerList = level.getServer().getPlayerList();
               Set<UUID> recorded = new HashSet<>(b.helperHealth.keySet());
               recorded.addAll(b.helperMana.keySet());

               for (UUID id : recorded) {
                  ServerPlayer helper = playerList.getPlayer(id);
                  if (helper != null && helper != player) {
                     restoreResources(helper, b.helperHealth.getOrDefault(id, -1.0F), b.helperMana.getOrDefault(id, -1.0), false);
                  }
               }
            }
         }

         b.helperHealth.clear();
         b.helperMana.clear();
         if (!b.handedOff) {
            PeopleDirector.handBack(player, b.rival);
         }
      }
   }

   static void stop() {
      BOUTS.clear();
      TRIAL_FLOORS.clear();
   }

   public static boolean trialExcludes(ServerPlayer player, Mob mob) {
      Spars.TrialFloor floor = TRIAL_FLOORS.get(player.getUUID());
      if (floor == null || !floor.contains(player)) {
         return false;
      } else {
         return !Combat.claimOf(mob).present() && !(mob instanceof Enemy) ? false : !"hage_trial_knight".equals(Combat.kitOf(mob));
      }
   }

   static boolean standsIn(UUID player, String npc) {
      Spars.Bout b = BOUTS.get(player);
      return b != null && b.rival != null && b.npc.equals(npc);
   }

   public static double yieldFraction(Mob fighter) {
      return 0.0;
   }

   public static boolean hasActive(ServerPlayer player) {
      Spars.Bout b = BOUTS.get(player.getUUID());
      return b != null && !b.over;
   }

   public static boolean activeWindRival(Mob rival, ServerPlayer participant) {
      Spars.Bout bout = BOUTS.get(Combat.claimOf(rival).owner());
      return bout != null
         && !bout.over
         && bout.rival == rival
         && "spar_yuno".equals(bout.drill)
         && participant.getLastHurtByMob() == rival
         && participant.tickCount - participant.getLastHurtByMobTimestamp() <= participant.level().getGameTime() - bout.startedAt
         && (FightGroups.roster(rival).contains(participant.getUUID()) || FightGroups.participants(rival).contains(participant));
   }

   @Nullable
   public static Mob rival(ServerPlayer player) {
      Spars.Bout b = BOUTS.get(player.getUUID());
      return b != null && !b.over ? b.rival : null;
   }

   private static final class Bout {
      final String quest;
      final String step;
      final String drill;
      final String npc;
      final double yieldFraction;
      @Nullable
      Mob rival;
      @Nullable
      Vec3 trialStart;
      final Map<UUID, Float> helperHealth = new HashMap<>();
      final Map<UUID, Double> helperMana = new HashMap<>();
      boolean over;
      boolean handedOff;
      float previousHealth = -1.0F;
      double previousMana = -1.0;
      long startedAt;
      long next;

      Bout(String quest, QuestData.Step step, long next) {
         this.quest = quest;
         this.step = step.id;
         this.drill = step.drill;
         this.yieldFraction = step.yieldHealth;
         String var5 = this.drill;

         this.npc = switch (var5) {
            case "spar_asta_may" -> "asta";
            case "spar_passing_knight" -> "knight";
            default -> this.drill.substring("spar_".length());
         };
         this.next = next;
      }
   }

   private record TrialFloor(ServerLevel level, Vec3 center, @Nullable Spars.Bout shared) {
      boolean contains(ServerPlayer player) {
         if (player.level() != this.level || this.center.distanceToSqr(player.position()) > 784.0) {
            return false;
         } else {
            return this.shared == null
               ? true
               : this.shared.rival != null
                  && !this.shared.rival.isRemoved()
                  && !this.shared.handedOff
                  && Spars.BOUTS.get(Combat.claimOf(this.shared.rival).owner()) == this.shared;
         }
      }
   }
}
