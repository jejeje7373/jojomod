package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.HageFieldEncounters;
import com.blockclover.quest.site.PreludePickups;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.worldgen.HageWorld;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class WalledLaneSpawnScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Vec3 LANE_CENTER = new Vec3(147.5, 107.0, -200.0);
   private static final double LANE_MIN_X = 118.0;
   private static final double LANE_MAX_X = 177.0;
   private static final double LANE_MIN_Z = -206.0;
   private static final double LANE_MAX_Z = -193.0;

   @Override
   public String description() {
      return "Walled Lane Watch interior spawns across repeated approaches plus global prelude encounter foot-reachability guard";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("ready", ANY, 0.2F, 20.0F, mc -> mc.level != null && mc.player != null);
      s.command("day", ANY, 0.1F, "time set 6000");
      s.command("clear", ANY, 0.1F, "weather clear");
      s.action("stage_lane_west", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.setGameMode(GameType.SURVIVAL);
         HageQa.pastChurch(p, 8);
         QuestQa.month(p, "august");
         return null;
      }));
      HageQa.putAwayReveal(s, "lane_init");
      s.action("goto_lane_west", ANY, 0.2F, (mc, log) -> HageQa.teleport(mc, 124.5, 107.0, -199.5, -90.0F, 6.0F, GameType.SURVIVAL));
      s.waitFor(
         "lane_chunks_ready",
         ANY,
         0.3F,
         40.0F,
         mc -> mc.level != null
            && mc.level.dimension() == HageWorld.LEVEL
            && HageQa.missingChunks(mc, mc.player.chunkPosition().x(), mc.player.chunkPosition().z(), 3) == 0
      );
      s.action(
         "verify_lane_wall_blocks_reachability",
         ANY,
         0.2F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel level = p.level();
               Vec3 behindSouth = new Vec3(147.5, 107.0, -190.5);
               Vec3 behindNorth = new Vec3(147.5, 107.0, -209.5);
               boolean southBlocked = !SiteGround.reachableOnFoot(level, LANE_CENTER, behindSouth);
               boolean northBlocked = !SiteGround.reachableOnFoot(level, LANE_CENTER, behindNorth);
               Vec3 jumpSouth = SiteGround.nearReachable(level, new Vec3(147.5, 107.0, -191.5), 3, null, LANE_CENTER, LANE_CENTER);
               Vec3 jumpNorth = SiteGround.nearReachable(level, new Vec3(147.5, 107.0, -208.5), 3, null, LANE_CENTER, LANE_CENTER);
               boolean southNoJump = jumpSouth == null || inLane(jumpSouth);
               boolean northNoJump = jumpNorth == null || inLane(jumpNorth);
               boolean ok = southBlocked && northBlocked && southNoJump && northNoJump;
               HageQa.result(
                  log,
                  "lane_walls_block_behind_wall_spawns",
                  ok,
                  "southBlocked=" + southBlocked + " northBlocked=" + northBlocked + " jumpSouth=" + fmt(jumpSouth) + " jumpNorth=" + fmt(jumpNorth)
               );
               return null;
            }
         )
      );
      laneSpawnPass(s, "west_mouth", 124.5, 107.0, -199.5, -90.0F, true);
      laneSpawnPass(s, "lane_center", 147.5, 107.0, -199.5, -90.0F, false);
      laneSpawnPass(s, "east_gate", 170.5, 107.0, -199.5, 90.0F, true);
      laneSpawnPass(s, "west_south_verge", 132.5, 107.0, -196.5, -80.0F, false);
      s.action("stage_outside_south_wall", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         Encounters.qaClear(p);
         QuestQa.month(p, "august");
         QuestQa.start(p, "prelude/aug_lane_watch");
         QuestQa.step(p, "prelude/aug_lane_watch");
         p.teleportTo(HageQa.hage(p), 147.5, 107.0, -188.5, Set.of(), 180.0F, 5.0F, true);
         return null;
      }));
      s.waitFor("wait_outside_wall_ticks", ANY, 1.5F, 5.0F, mc -> true);
      s.action("verify_no_spawn_while_behind_wall", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         int count = Encounters.foes(p).size();
         HageQa.result(log, "outside_wall_holds_spawn_until_reachable", count == 0, "foesOutsideWall=" + count);
         return null;
      }));
      laneSpawnPass(s, "reenter_after_outside_wall", 126.5, 107.0, -200.0, -90.0F, false);
      s.action("stage_sunken_crypt_entrance", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.setHealth(p.getMaxHealth());
         Encounters.qaClear(p);
         QuestQa.month(p, "august");
         QuestQa.start(p, "prelude/aug_skull_crypt");
         QuestQa.step(p, "prelude/aug_skull_crypt");
         QuestQa.step(p, "prelude/aug_skull_crypt");
         p.teleportTo(HageQa.hage(p), -465.5, 55.0, 26.5, Set.of(), 0.0F, 12.0F, true);
         return null;
      }));
      s.waitFor(
         "crypt_guards_chunks_and_spawn",
         ANY,
         0.3F,
         50.0F,
         mc -> serverBool(
            mc, p -> HageQa.missingChunks(mc, mc.player.chunkPosition().x(), mc.player.chunkPosition().z(), 3) == 0 && Encounters.foes(p).size() >= 2
         )
      );
      s.action(
         "verify_crypt_stairs_and_guards",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel level = p.level();
               Vec3 entrance = new Vec3(-465.5, 55.0, 26.5);
               Vec3 stairBottom = new Vec3(-465.5, 39.0, 44.5);
               Vec3 bossSpot = new Vec3(-467.5, 39.0, 54.5);
               Vec3 relicStand = new Vec3(-463.5, 39.0, 54.5);
               boolean stairsDown = SiteGround.reachableOnFoot(level, entrance, stairBottom)
                  && SiteGround.reachableOnFoot(level, entrance, bossSpot)
                  && SiteGround.reachableOnFoot(level, entrance, relicStand);
               List<Mob> foes = Encounters.foes(p);
               boolean guardsOk = foes.size() == 2;
               StringBuilder detail = new StringBuilder("stairsDown=" + stairsDown + " count=" + foes.size());

               for (int i = 0; i < foes.size(); i++) {
                  Vec3 fp = foes.get(i).position();
                  boolean inCrypt = inCryptFloor(fp) && fp.z <= 52.5;
                  boolean reach = SiteGround.reachableOnFoot(level, entrance, fp);
                  boolean free = level.noCollision(foes.get(i).getBoundingBox().deflate(0.05));
                  guardsOk &= inCrypt && reach && free;
                  detail.append(" g")
                     .append(i)
                     .append("=")
                     .append(fmt(fp))
                     .append("[in=")
                     .append(inCrypt)
                     .append(",r=")
                     .append(reach)
                     .append(",free=")
                     .append(free)
                     .append("]");
               }

               HageQa.result(log, "sunken_crypt_guards_on_room_floor", stairsDown && guardsOk, detail.toString());
               p.teleportTo(level, -465.5, 39.0, 47.5, Set.of(), 0.0F, 6.0F, true);
               return null;
            }
         )
      );
      s.capture("sunken_crypt_guards", ANY, 0.35F);
      s.action("stage_sunken_crypt_warden", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.setHealth(p.getMaxHealth());
         Encounters.qaClear(p);
         QuestQa.step(p, "prelude/aug_skull_crypt");
         p.teleportTo(HageQa.hage(p), -465.5, 39.0, 50.5, Set.of(), 0.0F, 4.0F, true);
         return null;
      }));
      s.waitFor("crypt_warden_spawned", ANY, 0.2F, 40.0F, mc -> serverBool(mc, p -> !Encounters.foes(p).isEmpty()));
      s.capture("sunken_crypt_warden", ANY, 0.25F);
      s.action("verify_crypt_warden_and_relic", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         ServerLevel level = p.level();
         List<Mob> foes = Encounters.foes(p);
         Vec3 pg = SiteGround.groundOf(level, p.position());
         boolean wardenOk = foes.size() == 1 && pg != null;
         String detail = "count=" + foes.size();
         if (!foes.isEmpty()) {
            Vec3 fp = foes.getFirst().position();
            boolean inRoom = inCryptFloor(fp) && fp.z >= 52.0;
            boolean reach = pg != null && SiteGround.reachableOnFoot(level, pg, fp);
            boolean free = level.noCollision(foes.getFirst().getBoundingBox().deflate(0.05));
            wardenOk &= inRoom && reach && free;
            detail = detail + " warden=" + fmt(fp) + "[inRoom=" + inRoom + ",r=" + reach + ",free=" + free + "]";
         }

         HageQa.result(log, "sunken_crypt_warden_in_end_chamber", wardenOk, detail);
         Encounters.qaClear(p);
         QuestQa.step(p, "prelude/aug_skull_crypt");
         return null;
      }));
      s.waitFor("crypt_relic_tick", ANY, 0.6F, 5.0F, mc -> true);
      s.action("verify_crypt_relic_placed_block", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         boolean noFallbackPouch = PreludePickups.activeProp(p, "crypt_relic") == null;
         HageQa.result(log, "sunken_crypt_relic_block_direct_interact", noFallbackPouch, "fallbackPouch=" + !noFallbackPouch);
         return null;
      }));
      s.action("stage_echoes_ambush", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.setHealth(p.getMaxHealth());
         Encounters.qaClear(p);
         QuestQa.month(p, "june");
         QuestQa.start(p, "prelude/jun_whisper");
         p.teleportTo(HageQa.hage(p), -435.5, 55.0, -18.5, Set.of(), 180.0F, 5.0F, true);
         return null;
      }));
      s.waitFor(
         "echoes_ambush_spawned",
         ANY,
         0.3F,
         45.0F,
         mc -> serverBool(
            mc, p -> HageQa.missingChunks(mc, mc.player.chunkPosition().x(), mc.player.chunkPosition().z(), 2) == 0 && Encounters.foes(p).size() >= 2
         )
      );
      s.action("verify_echoes_ambush_and_stage_cache", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         ServerLevel level = p.level();
         Vec3 pg = SiteGround.groundOf(level, p.position());
         List<Mob> foes = Encounters.foes(p);
         boolean ok = foes.size() == 2 && pg != null;
         StringBuilder detail = new StringBuilder("count=" + foes.size());

         for (int i = 0; i < foes.size(); i++) {
            Vec3 fp = foes.get(i).position();
            boolean r = pg != null && SiteGround.reachableOnFoot(level, pg, fp);
            boolean free = level.noCollision(foes.get(i).getBoundingBox().deflate(0.05));
            ok &= r && free && Math.abs(fp.y - 55.0) <= 1.5;
            detail.append(" b").append(i).append("=").append(fmt(fp)).append("[r=").append(r).append(",free=").append(free).append("]");
         }

         HageQa.result(log, "echoes_ambush_spawns_clear_and_reachable", ok, detail.toString());
         Encounters.qaClear(p);
         QuestQa.step(p, "prelude/jun_whisper");
         p.teleportTo(level, -451.5, 55.0, 32.5, Set.of(), 0.0F, 8.0F, true);
         return null;
      }));
      s.waitFor("echoes_cache_tick", ANY, 0.6F, 5.0F, mc -> true);
      s.action(
         "verify_echoes_clue_cache_block",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               boolean noFallbackPouch = PreludePickups.activeProp(p, "skull_clue_notes") == null;
               boolean inReach = PreludePickups.withinReach(p, "skull_clue_notes");
               HageQa.result(
                  log, "echoes_clue_cache_block_direct_interact", noFallbackPouch && inReach, "noFallbackPouch=" + noFallbackPouch + " inReach=" + inReach
               );
               return null;
            }
         )
      );
      encounterReachPass(s, "hill_camp_north", "june", "prelude/jun_tower_road", 2, -85.5, 79.0, -165.5, 2);
      encounterReachPass(s, "hill_stronghold_yard", "august", "prelude/aug_stronghold", 2, -185.5, 90.0, 242.5, 2);
      encounterReachPass(s, "rib_captain_arena", "july", "prelude/jul_wolves", 4, -731.5, 55.0, 11.5, 1);
      encounterReachPass(s, "farmstead_wolves", "may", "prelude/may_west_fence", 1, -176.5, 72.0, 17.5, 2);
      s.action("stage_field_runner", ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         Encounters.qaClear(p);
         QuestQa.month(p, "may");
         QuestQa.start(p, "prelude/may_mark");
         QuestQa.step(p, "prelude/may_mark");
         p.teleportTo(HageQa.hage(p), 39.5, 78.0, -74.5, Set.of(), 90.0F, 5.0F, true);
         return null;
      }));
      s.waitFor("runner_chunks_and_spawn", ANY, 0.3F, 45.0F, mc -> serverBool(mc, p -> {
         Mob foe = HageFieldEncounters.activeFoe(p, "runner");
         return foe != null && foe.isAlive();
      }));
      s.action("verify_field_runner_reachable", ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         Mob foe = HageFieldEncounters.activeFoe(p, "runner");
         Vec3 pg = SiteGround.groundOf(p.level(), p.position());
         boolean ok = foe != null && pg != null && SiteGround.reachableOnFoot(p.level(), pg, foe.position());
         HageQa.result(log, "field_encounter_runner_reachable", ok, "foe=" + (foe == null ? "null" : fmt(foe.position())));
         return null;
      }));
      s.done(ANY, 0.2F);
   }

   private static void laneSpawnPass(ClientAudit.Script s, String tag, double x, double y, double z, float yaw, boolean capture) {
      s.action("lane_start_" + tag, ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.setHealth(p.getMaxHealth());
         Encounters.qaClear(p);
         QuestQa.month(p, "august");
         QuestQa.start(p, "prelude/aug_lane_watch");
         QuestQa.step(p, "prelude/aug_lane_watch");
         p.teleportTo(HageQa.hage(p), x, y, z, Set.of(), yaw, 6.0F, true);
         return null;
      }));
      s.waitFor("lane_spawned_" + tag, ANY, 0.2F, 40.0F, mc -> serverBool(mc, p -> Encounters.foes(p).size() >= 2));
      if (capture) {
         s.capture("walled_lane_" + tag, ANY, 0.2F);
      }

      s.action(
         "lane_verify_" + tag,
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               List<Mob> foes = Encounters.foes(p);
               ServerLevel level = p.level();
               Vec3 pg = SiteGround.groundOf(level, p.position());
               boolean allInside = foes.size() == 2 && pg != null;
               StringBuilder detail = new StringBuilder("count=" + foes.size());

               for (int i = 0; i < foes.size(); i++) {
                  Vec3 fp = foes.get(i).position();
                  boolean inside = inLane(fp);
                  boolean reachPlayer = pg != null && SiteGround.reachableOnFoot(level, pg, fp);
                  boolean reachCenter = SiteGround.reachableOnFoot(level, LANE_CENTER, fp);
                  allInside &= inside && reachPlayer && reachCenter;
                  detail.append(" foe")
                     .append(i)
                     .append("=")
                     .append(fmt(fp))
                     .append("[in=")
                     .append(inside)
                     .append(",rp=")
                     .append(reachPlayer)
                     .append(",rc=")
                     .append(reachCenter)
                     .append("]");
               }

               HageQa.result(log, "lane_watch_inside_walls_" + tag, allInside, detail.toString());
               return null;
            }
         )
      );
   }

   private static void encounterReachPass(ClientAudit.Script s, String tag, String month, String quest, int steps, double x, double y, double z, int minFoes) {
      s.action("enc_start_" + tag, ANY, 0.2F, (mc, log) -> HageQa.onServer(mc, p -> {
         p.setHealth(p.getMaxHealth());
         Encounters.qaClear(p);
         QuestQa.month(p, month);
         QuestQa.start(p, quest);

         for (int i = 0; i < steps; i++) {
            QuestQa.step(p, quest);
         }

         p.teleportTo(HageQa.hage(p), x, y, z, Set.of(), 0.0F, 6.0F, true);
         return null;
      }));
      s.waitFor(
         "enc_spawned_" + tag,
         ANY,
         0.3F,
         50.0F,
         mc -> serverBool(
            mc, p -> HageQa.missingChunks(mc, mc.player.chunkPosition().x(), mc.player.chunkPosition().z(), 2) == 0 && Encounters.foes(p).size() >= minFoes
         )
      );
      s.action("enc_verify_" + tag, ANY, 0.1F, (mc, log) -> HageQa.onServer(mc, p -> {
         List<Mob> foes = Encounters.foes(p);
         ServerLevel level = p.level();
         Vec3 pg = SiteGround.groundOf(level, p.position());
         boolean ok = foes.size() >= minFoes && pg != null;
         StringBuilder detail = new StringBuilder("count=" + foes.size());

         for (int i = 0; i < foes.size(); i++) {
            Vec3 fp = foes.get(i).position();
            boolean reachPlayer = pg != null && SiteGround.reachableOnFoot(level, pg, fp);
            ok &= reachPlayer;
            detail.append(" foe").append(i).append("=").append(fmt(fp)).append("[rp=").append(reachPlayer).append("]");
         }

         HageQa.result(log, "encounter_reachable_" + tag, ok, detail.toString());
         return null;
      }));
   }

   private static boolean inLane(Vec3 p) {
      return p.x >= 118.0 && p.x <= 177.0 && p.z >= -206.0 && p.z <= -193.0 && Math.abs(p.y - 107.0) <= 1.5;
   }

   private static boolean inCryptFloor(Vec3 p) {
      return p.x >= -475.5 && p.x <= -456.5 && p.z >= 43.5 && p.z <= 57.5 && Math.abs(p.y - 39.0) <= 1.0;
   }

   private static boolean serverBool(Minecraft mc, Function<ServerPlayer, Boolean> fn) {
      try {
         return Boolean.TRUE.equals(HageQa.onServer(mc, fn));
      } catch (Exception var3) {
         return false;
      }
   }

   private static String fmt(Vec3 v) {
      return v == null ? "null" : String.format(Locale.ROOT, "(%.1f,%.1f,%.1f)", v.x, v.y, v.z);
   }
}
