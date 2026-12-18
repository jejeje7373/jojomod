package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterClaim;
import com.blockclover.combat.Strike;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestActionPayload;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestReplyPayload;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestWaypointPayload;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.Errands;
import com.blockclover.quest.site.PreludePickups;
import com.blockclover.quest.site.SiteGround;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class StrongholdAssaultScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String QUEST = "prelude/aug_stronghold";
   private static final Vec3 YARD_SPOT = new Vec3(115.5, 73.0, 52.5);
   private static final Vec3 FORT_GATE = new Vec3(-185.5, 90.0, 242.5);
   private static final Vec3 FORT_YARD = new Vec3(-185.5, 90.0, 248.5);
   private static final Vec3 FORT_BOSS_DOOR = new Vec3(-185.5, 90.0, 259.5);
   private static final Vec3 FORT_LOOT_STAND = new Vec3(-187.5, 91.0, 265.5);
   private static final BlockPos FORT_LOOT_BLOCK = new BlockPos(-188, 91, 266);
   private Difficulty savedDifficulty = Difficulty.NORMAL;
   private int pendingToken = -1;

   @Override
   public String description() {
      return "Hill Stronghold 7-step multi-stage assault: gatehouse, courtyard, Garrick Calder Phase 2 boss hall, war chest, and Nash major reward chest";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.action("stage_august_stronghold", ANY, 0.4F, (mc, log) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.teleport(mc, YARD_SPOT.x + 2.5, YARD_SPOT.y, YARD_SPOT.z, 90.0F, 6.0F, GameType.SURVIVAL);
         HageQa.onServer(mc, p -> {
            this.savedDifficulty = p.level().getDifficulty();
            p.level().getServer().setDifficulty(Difficulty.NORMAL, true);
            Encounters.qaClear(p);
            QuestQa.reset(p);
            QuestQa.month(p, "august");
            QuestQa.complete(p, "prelude/jul_wolves");
            QuestQa.start(p, "prelude/aug_stronghold");
            p.setHealth(p.getMaxHealth());
            return null;
         });
         ClientPacketDistributor.sendToServer(new QuestActionPayload(1, "prelude/aug_stronghold"), new CustomPacketPayload[0]);
      });
      s.command("hage_noon", ANY, 0.3F, "execute in blockclover:hage run time set 6000");
      s.command("hage_clear", ANY, 0.2F, "execute in blockclover:hage run weather clear");
      s.command("hage_freeze_time", ANY, 0.2F, "gamerule advance_time false");
      s.waitFor("yard_settled", ANY, 0.4F, 90.0F, HageQa.settled(YARD_SPOT.x + 2.5, YARD_SPOT.z, 3));
      s.waitFor("nash_waiting_at_yard", ANY, 0.3F, 40.0F, mc -> serverBool(mc, p -> findNpc(p, "nash", 24.0) != null));
      s.action("open_offer_with_nash", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         CloverPerson nash = findNpc(p, "nash", 24.0);
         boolean opened = nash != null && QuestService.openDialogue(p, "nash", nash, "yard");
         QuestState st = QuestService.state(p);
         this.pendingToken = opened && st != null && st.session != null ? st.session.token : -1;
         HageQa.result(log, "offer_opened_with_nash", opened && this.pendingToken >= 0, "opened=" + opened + " token=" + this.pendingToken);
         return null;
      }));
      s.action("accept_stronghold_offer", ANY, 0.1F, (mc, log) -> {
         if (this.pendingToken >= 0) {
            ClientPacketDistributor.sendToServer(new QuestReplyPayload(this.pendingToken, 0), new CustomPacketPayload[0]);
         }
      });
      s.waitFor("advanced_to_approach", ANY, 0.1F, 20.0F, mc -> serverBool(mc, p -> stepIs(p, "approach")));
      s.waitFor("approach_waypoint_synced", ANY, 0.2F, 20.0F, mc -> {
         QuestWaypointPayload wp = QuestClientModel.waypoint();
         return wp.shown() && horizontal(new Vec3(wp.x(), wp.y(), wp.z()), FORT_GATE) <= 6.0;
      });
      s.action(
         "verify_approach_waypoint",
         ANY,
         0.1F,
         (mc, log) -> {
            QuestWaypointPayload wp = QuestClientModel.waypoint();
            double dist = horizontal(new Vec3(wp.x(), wp.y(), wp.z()), FORT_GATE);
            HageQa.result(
               log,
               "approach_waypoint_points_to_gate",
               wp.shown() && dist <= 6.0,
               "shown=" + wp.shown() + " wp=" + fmt(new Vec3(wp.x(), wp.y(), wp.z())) + " dist=" + String.format("%.2f", dist)
            );
         }
      );
      s.action("travel_to_stronghold_gate", ANY, 0.3F, (mc, log) -> {
         HageQa.teleport(mc, FORT_GATE.x, FORT_GATE.y, FORT_GATE.z, 0.0F, 6.0F, GameType.SURVIVAL);
         HageQa.onServer(mc, p -> {
            p.setHealth(p.getMaxHealth());
            return null;
         });
      });
      s.waitFor("stronghold_chunks_settled", ANY, 0.4F, 90.0F, HageQa.settled(FORT_GATE.x, FORT_GATE.z, 3));
      s.waitFor("approach_auto_advances_to_gate", ANY, 0.2F, 30.0F, mc -> serverBool(mc, p -> stepIs(p, "gate")));
      s.waitFor("gate_three_defenders_spawned", ANY, 0.2F, 40.0F, mc -> serverBool(mc, p -> Encounters.foes(p).size() == 3));
      s.capture("stronghold_gate", ANY, 0.3F);
      s.action(
         "verify_and_clear_gate_defenders",
         ANY,
         0.2F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               List<Mob> foes = Encounters.foes(p);
               List<String> kits = sortedKits(foes);
               String expectedGroup = "prelude/aug_stronghold/gate";
               boolean kitsOk = kits.equals(List.of("bandit", "bandit", "hage_camp_ember"));
               boolean groupsOk = foes.size() == 3 && foes.stream().allMatch(m -> expectedGroup.equals(groupOf(m)));
               boolean reachOk = allInsideAndReachable(p, foes);
               HageQa.result(
                  log,
                  "gate_defenders_kits_group_and_reach",
                  kitsOk && groupsOk && reachOk,
                  "kits=" + kits + " groupsOk=" + groupsOk + " reachOk=" + reachOk + " pos=" + posSummary(foes)
               );
               p.setHealth(p.getMaxHealth());

               for (Mob foe : foes) {
                  Combat.strike(p, foe, Strike.hand(500.0, 0, 0.0));
               }

               return null;
            }
         )
      );
      s.waitFor("advanced_to_yard_wave", ANY, 0.2F, 30.0F, mc -> serverBool(mc, p -> stepIs(p, "yard")));
      s.action("advance_into_courtyard", ANY, 0.2F, (mc, log) -> {
         HageQa.teleport(mc, FORT_YARD.x, FORT_YARD.y, FORT_YARD.z, 0.0F, 6.0F, GameType.SURVIVAL);
         HageQa.onServer(mc, p -> {
            p.setHealth(p.getMaxHealth());
            return null;
         });
      });
      s.waitFor("yard_four_defenders_spawned", ANY, 0.2F, 50.0F, mc -> serverBool(mc, p -> Encounters.foes(p).size() == 4));
      s.capture("stronghold_yard", ANY, 0.3F);
      s.action(
         "verify_and_clear_yard_defenders",
         ANY,
         0.2F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               List<Mob> foes = Encounters.foes(p);
               List<String> kits = sortedKits(foes);
               String expectedGroup = "prelude/aug_stronghold/yard";
               boolean kitsOk = kits.equals(List.of("bandit", "bandit", "hage_camp_ember", "hage_camp_gale"));
               boolean groupsOk = foes.size() == 4 && foes.stream().allMatch(m -> expectedGroup.equals(groupOf(m)));
               boolean reachOk = allInsideAndReachable(p, foes);
               HageQa.result(
                  log,
                  "yard_defenders_kits_group_and_reach",
                  kitsOk && groupsOk && reachOk,
                  "kits=" + kits + " groupsOk=" + groupsOk + " reachOk=" + reachOk + " pos=" + posSummary(foes)
               );
               p.setHealth(p.getMaxHealth());

               for (Mob foe : foes) {
                  Combat.strike(p, foe, Strike.hand(500.0, 0, 0.0));
               }

               return null;
            }
         )
      );
      s.waitFor("advanced_to_boss_hall", ANY, 0.2F, 30.0F, mc -> serverBool(mc, p -> stepIs(p, "boss")));
      s.action("enter_boss_hall", ANY, 0.2F, (mc, log) -> {
         HageQa.teleport(mc, FORT_BOSS_DOOR.x, FORT_BOSS_DOOR.y, FORT_BOSS_DOOR.z, 0.0F, 4.0F, GameType.SURVIVAL);
         HageQa.onServer(mc, p -> {
            p.setHealth(p.getMaxHealth());
            return null;
         });
      });
      s.waitFor(
         "boss_and_lieutenants_spawned", ANY, 0.2F, 50.0F, mc -> serverBool(mc, p -> Encounters.foes(p).size() == 1 && Encounters.helpers(p).size() == 2)
      );
      s.capture("stronghold_boss_hall", ANY, 0.3F);
      s.action(
         "verify_boss_hall_and_push_phase2",
         ANY,
         0.2F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               List<Mob> foes = Encounters.foes(p);
               List<Mob> helpers = Encounters.helpers(p);
               Mob boss = foes.isEmpty() ? null : foes.getFirst();
               String expectedGroup = "prelude/aug_stronghold/boss";
               String bossKit = boss == null ? "" : Combat.claimOf(boss).kit();
               String bossName = boss != null && boss.getCustomName() != null ? boss.getCustomName().getString() : "";
               List<String> helperKits = sortedKits(helpers);
               List<Mob> all = new ArrayList<>();
               all.addAll(foes);
               all.addAll(helpers);
               boolean groupsOk = all.size() == 3 && all.stream().allMatch(m -> expectedGroup.equals(groupOf(m)));
               boolean reachOk = allInsideAndReachable(p, all);
               boolean rosterOk = "hage_stronghold_boss".equals(bossKit)
                  && bossName.contains("Garrick Calder")
                  && helperKits.equals(List.of("hage_camp_ember", "hage_camp_gale"));
               HageQa.result(
                  log,
                  "boss_hall_roster_group_and_reach",
                  rosterOk && groupsOk && reachOk,
                  "bossKit="
                     + bossKit
                     + " name="
                     + bossName
                     + " helpers="
                     + helperKits
                     + " groupsOk="
                     + groupsOk
                     + " reachOk="
                     + reachOk
                     + " pos="
                     + posSummary(all)
               );
               if (boss != null && boss.isAlive()) {
                  p.setHealth(p.getMaxHealth());
                  Combat.strike(p, boss, Strike.hand(boss.getMaxHealth() * 0.58F, 0, 0.0));
               }

               return null;
            }
         )
      );
      s.waitFor("boss_enters_inferno_phase2", ANY, 0.15F, 30.0F, mc -> serverBool(mc, p -> {
         List<Mob> foes = Encounters.foes(p);
         if (foes.isEmpty()) {
            return false;
         } else {
            Mob boss = foes.getFirst();
            return boss instanceof CloverFighter f && f.brain() instanceof McBrain brain && brain.kit().view().phases().contains("inferno");
         }
      }));
      s.action(
         "verify_phase2_and_defeat_boss",
         ANY,
         0.2F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               List<Mob> foes = Encounters.foes(p);
               Mob boss = foes.isEmpty() ? null : foes.getFirst();
               Set<String> phases = boss instanceof CloverFighter f && f.brain() instanceof McBrain brain ? brain.kit().view().phases() : Set.of();
               boolean inferno = phases.contains("inferno");
               HageQa.result(
                  log,
                  "boss_phase2_inferno_triggered",
                  inferno,
                  "phases=" + phases + " hp=" + (boss == null ? "null" : String.format("%.1f/%.1f", boss.getHealth(), boss.getMaxHealth()))
               );
               p.setHealth(p.getMaxHealth());
               if (boss != null && boss.isAlive()) {
                  Combat.strike(p, boss, Strike.hand(800.0, 0, 0.0));
               }

               return null;
            }
         )
      );
      s.waitFor(
         "advanced_to_aftermath_and_helpers_cleared", ANY, 0.2F, 30.0F, mc -> serverBool(mc, p -> stepIs(p, "aftermath") && Encounters.helpers(p).isEmpty())
      );
      s.action("approach_war_chest", ANY, 0.2F, (mc, log) -> {
         HageQa.teleport(mc, FORT_LOOT_STAND.x, FORT_LOOT_STAND.y, FORT_LOOT_STAND.z, 25.0F, 24.0F, GameType.SURVIVAL);
         HageQa.onServer(mc, p -> {
            p.setHealth(p.getMaxHealth());
            return null;
         });
      });
      s.waitFor("aftermath_pickup_tick", ANY, 0.4F, 10.0F, mc -> true);
      s.action("verify_and_right_click_war_chest", ANY, 0.2F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            boolean directBlock = PreludePickups.activeProp(p, "stronghold_orders") == null;
            boolean inReach = PreludePickups.withinReach(p, "stronghold_orders");
            HageQa.result(log, "war_chest_direct_block_recognized", directBlock && inReach, "directBlock=" + directBlock + " inReach=" + inReach);
            return null;
         });
         if (mc.gameMode != null && mc.player != null) {
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(FORT_LOOT_BLOCK), Direction.NORTH, FORT_LOOT_BLOCK, false);
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, hit);
         }
      });
      s.waitFor("recovered_orders_and_advanced_to_report", ANY, 0.2F, 25.0F, mc -> serverBool(mc, p -> stepIs(p, "report")));
      s.action("verify_stronghold_orders_in_hand", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         QuestData data = QuestLoader.data();
         QuestState st = QuestService.state(p);
         int held = data != null && st != null ? Errands.held(p, data, st).getOrDefault("stronghold_orders", 0) : 0;
         HageQa.result(log, "stronghold_orders_recovered", held >= 1, "held=" + held);
         return null;
      }));
      s.action(
         "return_to_nash_at_yard", ANY, 0.3F, (mc, log) -> HageQa.teleport(mc, YARD_SPOT.x + 2.5, YARD_SPOT.y, YARD_SPOT.z, 90.0F, 6.0F, GameType.SURVIVAL)
      );
      s.waitFor("yard_return_settled", ANY, 0.4F, 90.0F, HageQa.settled(YARD_SPOT.x + 2.5, YARD_SPOT.z, 3));
      s.waitFor("nash_ready_for_report", ANY, 0.3F, 40.0F, mc -> serverBool(mc, p -> findNpc(p, "nash", 24.0) != null));
      s.action("open_report_with_nash", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         CloverPerson nash = findNpc(p, "nash", 24.0);
         boolean opened = nash != null && QuestService.openDialogue(p, "nash", nash, "yard");
         QuestState st = QuestService.state(p);
         this.pendingToken = opened && st != null && st.session != null ? st.session.token : -1;
         HageQa.result(log, "report_opened_with_nash", opened && this.pendingToken >= 0, "opened=" + opened + " token=" + this.pendingToken);
         return null;
      }));
      s.action("submit_report_to_nash", ANY, 0.1F, (mc, log) -> {
         if (this.pendingToken >= 0) {
            ClientPacketDistributor.sendToServer(new QuestReplyPayload(this.pendingToken, 0), new CustomPacketPayload[0]);
         }
      });
      s.waitFor("stronghold_quest_completed", ANY, 0.2F, 25.0F, mc -> serverBool(mc, p -> {
         QuestState st = QuestService.state(p);
         return st != null && QuestRules.isDone(st, "prelude/aug_stronghold");
      }));
      s.action(
         "verify_completion_orders_taken_and_major_chest",
         ANY,
         0.2F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               QuestData data = QuestLoader.data();
               QuestState st = QuestService.state(p);
               int remaining = data != null && st != null ? Errands.held(p, data, st).getOrDefault("stronghold_orders", 0) : -1;
               RoadTrinkets.Collection bag = RoadTrinkets.of(p);
               RoadTrinkets.PendingChest majorChest = bag.chests()
                  .values()
                  .stream()
                  .filter(c -> "prelude/aug_stronghold".equals(c.quest()))
                  .findFirst()
                  .orElse(null);
               boolean chestOk = majorChest != null && "major".equals(majorChest.pool()) && "hill_captains_signet".equals(majorChest.keepsake());
               HageQa.result(
                  log, "completion_consumes_orders_and_awards_major_chest", remaining == 0 && chestOk, "remainingOrders=" + remaining + " chest=" + majorChest
               );
               p.level().getServer().setDifficulty(this.savedDifficulty, true);
               return null;
            }
         )
      );
      s.done(ANY, 0.2F);
   }

   private static boolean stepIs(ServerPlayer p, String stepId) {
      QuestData.Step st = QuestService.currentStep(p, "prelude/aug_stronghold");
      return st != null && stepId.equals(st.id);
   }

   private static CloverPerson findNpc(ServerPlayer p, String id, double radius) {
      AABB box = p.getBoundingBox().inflate(radius, 8.0, radius);
      List<CloverPerson> people = p.level().getEntitiesOfClass(CloverPerson.class, box, n -> n.isAlive() && id.equals(n.npcId()));
      return people.isEmpty() ? null : people.getFirst();
   }

   private static List<String> sortedKits(List<Mob> mobs) {
      List<String> out = new ArrayList<>();

      for (Mob m : mobs) {
         out.add(Combat.claimOf(m).kit());
      }

      Collections.sort(out);
      return out;
   }

   private static String groupOf(Mob mob) {
      FighterClaim claim = Combat.claimOf(mob);
      if (!claim.groupId().isEmpty()) {
         return claim.groupId();
      } else {
         return mob instanceof CloverFighter f && f.brain() instanceof McBrain brain ? brain.kit().groupId() : "";
      }
   }

   private static boolean allInsideAndReachable(ServerPlayer p, List<Mob> mobs) {
      Vec3 pg = SiteGround.groundOf(p.level(), p.position());
      if (pg != null && !mobs.isEmpty()) {
         for (Mob m : mobs) {
            Vec3 at = m.position();
            boolean inside = at.x >= -201.5 && at.x <= -168.5 && at.y >= 89.5 && at.y <= 92.5 && at.z >= 240.5 && at.z <= 268.0;
            if (!inside || !SiteGround.reachableOnFoot(p.level(), pg, at)) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private static String posSummary(List<Mob> mobs) {
      StringBuilder sb = new StringBuilder("[");

      for (int i = 0; i < mobs.size(); i++) {
         if (i > 0) {
            sb.append(", ");
         }

         Mob m = mobs.get(i);
         sb.append(Combat.claimOf(m).kit()).append("@").append(fmt(m.position()));
      }

      return sb.append("]").toString();
   }

   private static boolean serverBool(Minecraft mc, Function<ServerPlayer, Boolean> fn) {
      try {
         return Boolean.TRUE.equals(HageQa.onServer(mc, fn::apply));
      } catch (Exception var3) {
         return false;
      }
   }

   private static double horizontal(Vec3 a, Vec3 b) {
      return Math.hypot(a.x - b.x, a.z - b.z);
   }

   private static String fmt(Vec3 v) {
      return String.format("(%.1f,%.1f,%.1f)", v.x, v.y, v.z);
   }
}
