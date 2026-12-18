package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.combat.Combat;
import com.blockclover.combat.Strike;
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
import com.blockclover.quest.people.SparStandIn;
import com.blockclover.quest.site.HageFieldEncounters;
import com.blockclover.quest.site.Spars;
import com.blockclover.worldgen.HageWorld;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class YunoYardSparScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final String QUEST = "prelude/jul_yuno_practice";
   private static final Vec3 YARD_SPOT = new Vec3(115.5, 73.0, 52.5);
   private static final Vec3 SQUARE_SPOT = new Vec3(24.5, 74.0, -10.5);
   private Difficulty savedDifficulty = Difficulty.NORMAL;
   private Vec3 storyYunoPos = Vec3.ZERO;
   private UUID freshFighterId;
   private UUID migratedFighterId;
   private int pendingToken = -1;
   private long freshXpBefore;
   private YunoSparFallCheck fallCheck;

   @Override
   public void cleanup(Minecraft mc) {
      if (this.fallCheck != null) {
         this.fallCheck.close();
      }
   }

   @Override
   public String description() {
      return "Yuno July spar meets and fights at the training yard with 1 HP knockdown, SparStandIn return talk, and Schema 10->11 migration";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      if ("august_wind_fall".equals(System.getProperty("blockclover.qa.variant"))) {
         this.fallCheck = new YunoSparFallCheck();
         this.fallCheck.build(s);
      } else {
         s.action("stage_fresh_july", ANY, 0.4F, (mc, log) -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            HageQa.teleport(mc, SQUARE_SPOT.x, SQUARE_SPOT.y, SQUARE_SPOT.z, -90.0F, 6.0F, GameType.SURVIVAL);
            HageQa.onServer(mc, player -> {
               this.savedDifficulty = player.level().getDifficulty();
               player.level().getServer().setDifficulty(Difficulty.NORMAL, true);
               QuestQa.reset(player);
               QuestQa.month(player, "july");
               QuestQa.complete(player, "prelude/jul_wolves");
               QuestQa.start(player, "prelude/jul_yuno_practice");
               return null;
            });
            ClientPacketDistributor.sendToServer(new QuestActionPayload(1, "prelude/jul_yuno_practice"), new CustomPacketPayload[0]);
         });
         s.command("hage_noon", ANY, 0.3F, "execute in blockclover:hage run time set 6000");
         s.command("hage_clear", ANY, 0.2F, "execute in blockclover:hage run weather clear");
         s.command("hage_freeze_time", ANY, 0.2F, "gamerule advance_time false");
         s.waitFor("fresh_waypoint_synced_to_yard", ANY, 0.2F, 20.0F, mc -> {
            QuestWaypointPayload wp = QuestClientModel.waypoint();
            return wp.shown() && horizontal(new Vec3(wp.x(), wp.y(), wp.z()), YARD_SPOT) <= 12.0;
         });
         s.action("fresh_waypoint_points_to_yard", ANY, 0.1F, (mc, log) -> {
            QuestWaypointPayload wp = QuestClientModel.waypoint();
            Vec3 pos = new Vec3(wp.x(), wp.y(), wp.z());
            double toYard = horizontal(pos, YARD_SPOT);
            double toSquare = horizontal(pos, SQUARE_SPOT);
            String stepInfo = serverStr(mc, player -> {
               QuestData.Step st = QuestService.currentStep(player, "prelude/jul_yuno_practice");
               return st == null ? "null" : st.id + "@" + st.place;
            });
            boolean ok = wp.shown() && "offer@yard".equals(stepInfo) && toYard <= 12.0 && toSquare >= 80.0;
            HageQa.result(log, "fresh_waypoint_to_yard", ok, "step=" + stepInfo + " npc=" + wp.npc() + " toYard=" + fmt(toYard) + " toSquare=" + fmt(toSquare));
         });
         s.action(
            "travel_to_yard_for_yuno", ANY, 0.3F, (mc, log) -> HageQa.teleport(mc, YARD_SPOT.x + 3.5, YARD_SPOT.y, YARD_SPOT.z, 90.0F, 6.0F, GameType.SURVIVAL)
         );
         s.waitFor("yard_settled", ANY, 0.4F, 90.0F, HageQa.settled(YARD_SPOT.x + 3.5, YARD_SPOT.z, 3));
         s.waitFor("fresh_story_yuno_waiting_at_yard", ANY, 0.4F, 40.0F, mc -> serverBool(mc, player -> {
            CloverPerson yuno = findStoryYuno(player, YARD_SPOT, 14.0);
            if (yuno != null) {
               this.storyYunoPos = yuno.position();
               return true;
            } else {
               return false;
            }
         }));
         s.capture("yuno_yard_waiting", ANY, 0.4F);
         s.action("fresh_open_offer_at_yard", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, player -> {
            CloverPerson yuno = findStoryYuno(player, YARD_SPOT, 14.0);
            boolean opened = yuno != null && QuestService.openDialogue(player, "yuno", yuno, "yard");
            QuestState st = QuestService.state(player);
            this.pendingToken = opened && st != null && st.session != null ? st.session.token : -1;
            HageQa.result(log, "fresh_offer_opened_at_yard", opened && this.pendingToken >= 0, "opened=" + opened + " token=" + this.pendingToken);
            return null;
         }));
         s.action("fresh_reply_accept_offer", ANY, 0.1F, (mc, log) -> {
            if (this.pendingToken >= 0) {
               ClientPacketDistributor.sendToServer(new QuestReplyPayload(this.pendingToken, 0), new CustomPacketPayload[0]);
            }
         });
         s.waitFor("fresh_advanced_to_fight", ANY, 0.1F, 15.0F, mc -> serverBool(mc, player -> {
            QuestData.Step step = QuestService.currentStep(player, "prelude/jul_yuno_practice");
            return step != null && "fight".equals(step.id) && "yard".equals(step.place);
         }));
         s.waitFor("fresh_wind_spar_starts_on_spot", ANY, 0.2F, 40.0F, mc -> serverBool(mc, player -> {
            Mob foe = HageFieldEncounters.activeFoe(player, "wind_spar");
            if (foe != null && foe.isAlive()) {
               this.freshFighterId = foe.getUUID();
               return true;
            } else {
               return false;
            }
         }));
         s.action(
            "fresh_verify_on_spot_handoff_and_1hp_knockdown",
            ANY,
            0.2F,
            (mc, log) -> HageQa.onServer(
               mc,
               player -> {
                  Mob yuno = HageFieldEncounters.activeFoe(player, "wind_spar");
                  double handoffGap = yuno == null ? 999.0 : horizontal(yuno.position(), this.storyYunoPos);
                  HageQa.result(
                     log, "fresh_on_spot_handoff", yuno != null && handoffGap <= 10.0, "handoffGap=" + fmt(handoffGap) + " storyPos=" + this.storyYunoPos
                  );
                  double yield = Spars.yieldFraction(yuno);
                  Combat.strike(player, yuno, Strike.hand(yuno.getMaxHealth() * 0.5F, 0, 0.0));
                  boolean keepsFighting = yuno.isAlive() && !hasField(player, "wind_spar") && !Combat.claimOf(yuno).over();
                  HageQa.result(
                     log,
                     "fresh_no_early_end_at_half_hp",
                     keepsFighting && yield == 0.0,
                     "yield=" + yield + " hp=" + yuno.getHealth() + "/" + yuno.getMaxHealth()
                  );
                  Combat.strike(player, yuno, Strike.hand(500.0, 0, 0.0));
                  HageQa.result(
                     log,
                     "fresh_clamped_at_1_hp",
                     yuno.isAlive() && Math.abs(yuno.getHealth() - 1.0F) < 0.05F && Combat.claimOf(yuno).over(),
                     "hp=" + yuno.getHealth() + " over=" + Combat.claimOf(yuno).over()
                  );
                  return null;
               }
            )
         );
         s.waitFor(
            "fresh_wind_spar_credited_and_stand_in_ready",
            ANY,
            0.1F,
            20.0F,
            mc -> serverBool(mc, player -> hasField(player, "wind_spar") && SparStandIn.standing(player, "yuno") != null)
         );
         s.capture("yuno_yard_stand_in", ANY, 0.4F);
         s.action(
            "fresh_verify_stand_in_and_open_return_talk",
            ANY,
            0.2F,
            (mc, log) -> HageQa.onServer(
               mc,
               player -> {
                  CloverPerson standing = SparStandIn.standing(player, "yuno");
                  QuestData.Step step = QuestService.currentStep(player, "prelude/jul_yuno_practice");
                  boolean sameEntity = standing != null && standing.getUUID().equals(this.freshFighterId);
                  boolean peacefulInPlace = standing != null
                     && standing.isAlive()
                     && standing.brain() == null
                     && "yuno".equals(standing.npcId())
                     && horizontal(standing.position(), YARD_SPOT) <= 24.0;
                  HageQa.result(
                     log,
                     "fresh_spar_stand_in_in_place",
                     sameEntity && peacefulInPlace && step != null && "return".equals(step.id) && "yard".equals(step.place),
                     "sameEntity=" + sameEntity + " peaceful=" + peacefulInPlace
                  );
                  this.freshXpBefore = QuestService.state(player).xpEarned;
                  boolean opened = standing != null && QuestService.openDialogue(player, "yuno", standing, "yard");
                  QuestState st = QuestService.state(player);
                  this.pendingToken = opened && st != null && st.session != null ? st.session.token : -1;
                  HageQa.result(
                     log, "fresh_return_talk_opened_on_stand_in", opened && this.pendingToken >= 0, "opened=" + opened + " token=" + this.pendingToken
                  );
                  return null;
               }
            )
         );
         s.action("fresh_reply_finish_return", ANY, 0.1F, (mc, log) -> {
            if (this.pendingToken >= 0) {
               ClientPacketDistributor.sendToServer(new QuestReplyPayload(this.pendingToken, 0), new CustomPacketPayload[0]);
            }
         });
         s.waitFor(
            "fresh_quest_done", ANY, 0.1F, 15.0F, mc -> serverBool(mc, player -> QuestRules.isDone(QuestService.state(player), "prelude/jul_yuno_practice"))
         );
         s.action("fresh_verify_paid_once", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, player -> {
            long xpAfter = QuestService.state(player).xpEarned;
            HageQa.result(log, "fresh_return_talk_completes_quest", xpAfter > this.freshXpBefore, "xp=" + this.freshXpBefore + "->" + xpAfter);
            return null;
         }));
         s.action(
            "load_migrated_schema10_ring_save",
            ANY,
            0.4F,
            (mc, log) -> {
               HageQa.teleport(mc, SQUARE_SPOT.x, SQUARE_SPOT.y, SQUARE_SPOT.z, 0.0F, 6.0F, GameType.SURVIVAL);
               HageQa.onServer(
                  mc,
                  player -> {
                     QuestData data = QuestLoader.data();
                     int july = data.month("july");
                     String legacySave = "{\n  \"schema\": 10,\n  \"started\": true,\n  \"month\": %d,\n  \"day\": 5,\n  \"monthStartDay\": 4,\n  \"monthStart\": {\"level\": 1, \"xpEarned\": 0, \"day\": 4, \"minutes\": 0},\n  \"hour\": 12,\n  \"place\": \"square\",\n  \"level\": 7,\n  \"xpEarned\": 1200,\n  \"tracked\": \"prelude/jul_yuno_practice\",\n  \"quests\": {\n    \"prelude/m6\": {\"status\":\"done\",\"step\":4,\"count\":0,\"stepDay\":1,\"completions\":1},\n    \"prelude/m4\": {\"status\":\"done\",\"step\":10,\"count\":0,\"stepDay\":1,\"completions\":1},\n    \"prelude/jul_wolves\": {\"status\":\"done\",\"step\":7,\"count\":0,\"stepDay\":5,\"completions\":1},\n    \"prelude/jul_yuno_practice\": {\"status\":\"active\",\"step\":0,\"count\":0,\"stepDay\":5,\"opened\":true,\"completions\":0}\n  },\n  \"flags\": {\n    \"grimoire.received\": true,\n    \"prelude.m6.done\": true,\n    \"prelude.m4.done\": true,\n    \"prelude.jul_wolves.done\": true\n  }\n}\n"
                        .formatted(july);
                     QuestQa.load(player, legacySave);
                     return null;
                  }
               );
            }
         );
         s.waitFor("migrated_waypoint_synced_to_yard", ANY, 0.2F, 20.0F, mc -> {
            QuestWaypointPayload wp = QuestClientModel.waypoint();
            return wp.shown() && horizontal(new Vec3(wp.x(), wp.y(), wp.z()), YARD_SPOT) <= 12.0;
         });
         s.action("migrated_verify_schema_and_yard_waypoint", ANY, 0.2F, (mc, log) -> {
            QuestWaypointPayload wp = QuestClientModel.waypoint();
            Vec3 pos = new Vec3(wp.x(), wp.y(), wp.z());
            double toYard = horizontal(pos, YARD_SPOT);
            double toSquare = horizontal(pos, SQUARE_SPOT);
            boolean serverOk = serverBool(mc, player -> {
               QuestState state = QuestService.state(player);
               QuestData.Step step = QuestService.currentStep(player, "prelude/jul_yuno_practice");
               boolean noYunoInSquare = findStoryYuno(player, SQUARE_SPOT, 14.0) == null;
               return state != null && state.schema == 11 && step != null && "offer".equals(step.id) && "yard".equals(step.place) && noYunoInSquare;
            });
            boolean ok = serverOk && wp.shown() && toYard <= 12.0 && toSquare >= 80.0;
            HageQa.result(log, "migrated_save_points_to_yard_not_ring", ok, "serverOk=" + serverOk + " toYard=" + fmt(toYard) + " toSquare=" + fmt(toSquare));
         });
         s.action(
            "migrated_travel_to_yard", ANY, 0.3F, (mc, log) -> HageQa.teleport(mc, YARD_SPOT.x + 3.5, YARD_SPOT.y, YARD_SPOT.z, 90.0F, 6.0F, GameType.SURVIVAL)
         );
         s.waitFor("migrated_story_yuno_waiting_at_yard", ANY, 0.4F, 40.0F, mc -> serverBool(mc, player -> findStoryYuno(player, YARD_SPOT, 14.0) != null));
         s.capture("yuno_migrated_yard_waiting", ANY, 0.4F);
         s.action("migrated_open_offer_at_yard", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, player -> {
            CloverPerson yuno = findStoryYuno(player, YARD_SPOT, 14.0);
            boolean opened = yuno != null && QuestService.openDialogue(player, "yuno", yuno, "yard");
            QuestState st = QuestService.state(player);
            this.pendingToken = opened && st != null && st.session != null ? st.session.token : -1;
            HageQa.result(log, "migrated_offer_opened_at_yard", opened && this.pendingToken >= 0, "opened=" + opened + " token=" + this.pendingToken);
            return null;
         }));
         s.action("migrated_reply_accept_offer", ANY, 0.1F, (mc, log) -> {
            if (this.pendingToken >= 0) {
               ClientPacketDistributor.sendToServer(new QuestReplyPayload(this.pendingToken, 0), new CustomPacketPayload[0]);
            }
         });
         s.waitFor("migrated_wind_spar_starts", ANY, 0.2F, 40.0F, mc -> serverBool(mc, player -> {
            Mob foe = HageFieldEncounters.activeFoe(player, "wind_spar");
            if (foe != null && foe.isAlive()) {
               this.migratedFighterId = foe.getUUID();
               return true;
            } else {
               return false;
            }
         }));
         s.action(
            "migrated_knockdown_to_1_hp",
            ANY,
            0.2F,
            (mc, log) -> HageQa.onServer(
               mc,
               player -> {
                  Mob yuno = HageFieldEncounters.activeFoe(player, "wind_spar");
                  Combat.strike(player, yuno, Strike.hand(500.0, 0, 0.0));
                  HageQa.result(
                     log,
                     "migrated_clamped_at_1_hp",
                     yuno != null && yuno.isAlive() && Math.abs(yuno.getHealth() - 1.0F) < 0.05F && Combat.claimOf(yuno).over(),
                     "hp=" + (yuno == null ? -1.0F : yuno.getHealth())
                  );
                  return null;
               }
            )
         );
         s.waitFor(
            "migrated_stand_in_ready",
            ANY,
            0.1F,
            20.0F,
            mc -> serverBool(mc, player -> hasField(player, "wind_spar") && SparStandIn.standing(player, "yuno") != null)
         );
         s.action("migrated_open_return_talk", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, player -> {
            CloverPerson standing = SparStandIn.standing(player, "yuno");
            boolean same = standing != null && standing.getUUID().equals(this.migratedFighterId);
            boolean opened = standing != null && QuestService.openDialogue(player, "yuno", standing, "yard");
            QuestState st = QuestService.state(player);
            this.pendingToken = opened && st != null && st.session != null ? st.session.token : -1;
            HageQa.result(log, "migrated_stand_in_talk_opened", same && opened && this.pendingToken >= 0, "sameEntity=" + same + " opened=" + opened);
            return null;
         }));
         s.action("migrated_reply_finish", ANY, 0.1F, (mc, log) -> {
            if (this.pendingToken >= 0) {
               ClientPacketDistributor.sendToServer(new QuestReplyPayload(this.pendingToken, 0), new CustomPacketPayload[0]);
            }
         });
         s.waitFor(
            "migrated_quest_done", ANY, 0.1F, 15.0F, mc -> serverBool(mc, player -> QuestRules.isDone(QuestService.state(player), "prelude/jul_yuno_practice"))
         );
         s.action(
            "migrated_verify_done",
            ANY,
            0.1F,
            (mc, log) -> HageQa.onServer(
               mc,
               player -> {
                  HageQa.result(
                     log, "migrated_save_completes_without_soft_lock", QuestRules.isDone(QuestService.state(player), "prelude/jul_yuno_practice"), "done=true"
                  );
                  return null;
               }
            )
         );
         s.action("restore", ANY, 0.4F, (mc, log) -> HageQa.onServer(mc, player -> {
            player.level().getServer().setDifficulty(this.savedDifficulty, true);
            player.setGameMode(GameType.CREATIVE);
            return player.teleportTo(player.level().getServer().overworld(), 0.5, -60.0, 0.5, Set.of(), 0.0F, 0.0F, true);
         }));
         s.done(ANY, 1.0F);
      }
   }

   private static CloverPerson findStoryYuno(ServerPlayer player, Vec3 near, double radius) {
      if (player.level().dimension() != HageWorld.LEVEL) {
         return null;
      } else {
         List<CloverPerson> list = player.level()
            .getEntitiesOfClass(
               CloverPerson.class,
               new AABB(near.x - radius, near.y - 6.0, near.z - radius, near.x + radius, near.y + 6.0, near.z + radius),
               p -> "yuno".equals(p.npcId()) && !p.isInvisible() && p.isAlive() && p.brain() == null
            );
         return list.isEmpty() ? null : list.getFirst();
      }
   }

   private static boolean hasField(ServerPlayer player, String deed) {
      QuestState state = QuestService.state(player);
      return state != null && Boolean.TRUE.equals(state.flags.get("hage.field." + deed));
   }

   static boolean serverBool(Minecraft mc, Function<ServerPlayer, Boolean> check) {
      try {
         return Boolean.TRUE.equals(HageQa.onServer(mc, check));
      } catch (Exception var3) {
         return false;
      }
   }

   private static String serverStr(Minecraft mc, Function<ServerPlayer, String> fn) {
      try {
         return HageQa.onServer(mc, fn);
      } catch (Exception var3) {
         return "error:" + var3.getMessage();
      }
   }

   private static double horizontal(Vec3 a, Vec3 b) {
      return Math.hypot(a.x - b.x, a.z - b.z);
   }

   private static String fmt(double v) {
      return String.format("%.2f", v);
   }
}
