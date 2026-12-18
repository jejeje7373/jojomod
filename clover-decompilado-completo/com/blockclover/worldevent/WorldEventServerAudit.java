package com.blockclover.worldevent;

import com.blockclover.BlockClover;
import com.blockclover.combat.Combat;
import com.blockclover.combat.GreatswordContacts;
import com.blockclover.combat.Strike;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.loot.RewardChests;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.loot.WorldEventRewardAudit;
import com.blockclover.magic.CloverCastService;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.stats.CloverStats;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;

public final class WorldEventServerAudit {
   private static final Path DIR = Path.of(System.getenv("CLOVER_QA_COORD_DIR"));
   private static final Map<String, Object> observations = new LinkedHashMap<>();
   private static final List<String> issues = new ArrayList<>();
   private static final String[] CASES = new String[]{"hold_point", "witch_raid", "hold_point", "witch_raid"};
   private static WorldEvents.Rally rally;
   private static UUID helper;
   private static long occurrence;
   private static int round;
   private static int step;
   private static int started;
   private static int phaseAt;
   private static int frames;
   private static boolean finished;
   private static boolean offlineRoundStarted;
   private static boolean helperDeparted;
   private static int boundaryStep;
   private static BlockPos canopy;
   private static BlockState oldCanopy;

   private WorldEventServerAudit() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         MinecraftServer srv = e.getServer();
         srv.overworld().getGameRules().set(GameRules.SPAWN_MOBS, false, srv);
         srv.overworld().getGameRules().set(GameRules.IMMEDIATE_RESPAWN, true, srv);
         ServerLevel hage = srv.getLevel(HageWorld.LEVEL);
         if (hage != null) {
            hage.getGameRules().set(GameRules.SPAWN_MOBS, false, srv);
            hage.getGameRules().set(GameRules.IMMEDIATE_RESPAWN, true, srv);
         }

         signal("server_ready.txt");
         started = srv.getTickCount();
      });
      NeoForge.EVENT_BUS.addListener(Post.class, e -> {
         if (!finished) {
            try {
               tick(e.getServer());
            } catch (Exception var2) {
               BlockClover.LOGGER.error("Hage public event QA failed in round {} step {}", new Object[]{round, step, var2});
               issues.add(var2.toString());
               finish(e.getServer());
            }
         }
      });
   }

   private static void tick(MinecraftServer server) {
      int now = server.getTickCount();
      if (now - started <= 15600 && (step <= 0 || now - phaseAt <= 3600)) {
         if (step == 7) {
            if (has("done_A") && has("done_B")) {
               finish(server);
            }
         } else {
            ServerPlayer a = server.getPlayerList().getPlayerByName("CloverQaA");
            ServerPlayer b = server.getPlayerList().getPlayerByName("CloverQaB");
            if (a != null) {
               ServerLevel level = server.getLevel(HageWorld.LEVEL);
               switch (step) {
                  case 0:
                     if (!has("launch_b.txt")) {
                        place(a, level, -2);
                        signal("launch_b.txt");
                     }

                     if (a.isAlive() && a.getHealth() < a.getMaxHealth()) {
                        a.setHealth(a.getMaxHealth());
                     }

                     if (b == null || b.tickCount < 40 || !a.isAlive() || !b.isAlive()) {
                        return;
                     }

                     helper = b.getUUID();
                     place(a, level, -2);
                     place(b, level, 2);
                     checkCalendar(server);
                     signal("base");
                     next(now);
                     break;
                  case 1:
                     if (!has("base_A") || !has("base_B")) {
                        return;
                     }

                     checkReservation(level);
                     startCase(server, a, b);
                     next(now);
                     break;
                  case 2:
                     if (rally.battle == null || rally.battle.actors().isEmpty()) {
                        return;
                     }

                     require(rally.nearby.size() == 2, "two enrolled locals reached " + round);

                     for (Mob actor : rally.battle.actors()) {
                        require(!actor.shouldBeSaved(), "event fighter is transient on crash");
                     }

                     for (DrillProp prop : rally.battle.objectives()) {
                        require(!prop.shouldBeSaved(), "event prop is transient on crash");
                     }

                     observations.put("transient_cleanup_verified", true);
                     signal("scene_" + round);
                     frames = 0;
                     next(now);
                     break;
                  case 3:
                     if (b == null) {
                        return;
                     }

                     if (has("scene_" + round + "_A") && has("scene_" + round + "_B")) {
                        EventBattle battle = rally.battle;
                        if (battle != null) {
                           if (round == 0 && !boundary(a, b, battle)) {
                              return;
                           }

                           if (round == 1 && !observations.containsKey("airborne_spell_gate") && !airborne(a, battle)) {
                              a.setHealth(a.getMaxHealth());
                              b.setHealth(b.getMaxHealth());
                              return;
                           }

                           if (round < 2) {
                              for (Mob enemy : battle.actors()) {
                                 enemy.invulnerableTime = 0;
                                 enemy.hurtServer(level, level.damageSources().playerAttack(a), enemy.getMaxHealth() * 8.0F);
                              }

                              a.setHealth(a.getMaxHealth());
                              b.setHealth(b.getMaxHealth());
                           } else if (round == 2) {
                              for (int i = 0; i < 120; i++) {
                                 battle.tick(List.of());
                              }
                           } else if (round == 3) {
                              if (b.isAlive() && b.distanceToSqr(rally.site.center()) > 225.0) {
                                 place(b, level, 2);
                              }

                              if (a.isAlive() && a.distanceToSqr(rally.site.center()) > 225.0) {
                                 place(a, level, -2);
                              }

                              if (!battle.actors().isEmpty()) {
                                 Mob witch = battle.actors().getFirst();
                                 int deaths = battle.view().deaths();
                                 if (deaths == 0
                                    && !observations.containsKey("suicide_ignored")
                                    && b.isAlive()
                                    && b.distanceToSqr(rally.site.center()) <= 225.0
                                    && !battle.inRecentCombat(b.getUUID())) {
                                    b.hurtServer(level, level.damageSources().genericKill(), Float.MAX_VALUE);
                                    require(battle.view().deaths() == 0, "self-inflicted death ignored");
                                    observations.put("suicide_ignored", true);
                                 } else if (now % 28 == 0) {
                                    if (deaths < 2 && b.isAlive() && b.distanceToSqr(rally.site.center()) <= 225.0) {
                                       b.invulnerableTime = 0;
                                       b.hurtServer(level, level.damageSources().mobAttack(witch), 1000000.0F);
                                    } else if (deaths == 2
                                       && !observations.containsKey("single_player_death_cap")
                                       && b.isAlive()
                                       && b.distanceToSqr(rally.site.center()) <= 225.0) {
                                       b.invulnerableTime = 0;
                                       b.hurtServer(level, level.damageSources().mobAttack(witch), 1000000.0F);
                                       require(!battle.view().finished() && battle.view().deaths() == 2, "single player capped at 2 raid deaths");
                                       observations.put("single_player_death_cap", true);
                                    } else if (deaths == 2
                                       && observations.containsKey("single_player_death_cap")
                                       && a.isAlive()
                                       && a.distanceToSqr(rally.site.center()) <= 225.0) {
                                       a.invulnerableTime = 0;
                                       a.hurtServer(level, level.damageSources().mobAttack(witch), 1000000.0F);
                                    }
                                 }
                              }
                           }

                           frames++;
                           return;
                        }

                        require(rally.won == round < 2, "case " + round + " expected win=" + (round < 2));
                        observations.put(
                           "case_" + round, Map.of("event", rally.kind, "won", rally.won, "actor_ticks", frames, "contributors", rally.helped.size())
                        );
                        if (round < 2) {
                           require(rally.helped.equals(Set.of(a.getUUID())), "only the contributor earned credit");
                           next(now);
                        } else {
                           advance(server, a, b, now);
                        }
                        break;
                     }

                     if (now % 10 == 0) {
                        a.setHealth(a.getMaxHealth());
                        b.setHealth(b.getMaxHealth());
                     }

                     return;
                  case 4:
                     if (b == null) {
                        return;
                     }

                     if (!observations.containsKey("crate_" + round)) {
                        RewardChestEntity standing = RewardChests.standing(a);
                        if (standing == null || !a.isWithinEntityInteractionRange(standing, 1.0)) {
                           return;
                        }

                        if (!has("crate_" + round)) {
                           signal("crate_" + round);
                        }

                        if (!has("crate_" + round + "_A") || !has("crate_" + round + "_B")) {
                           return;
                        }

                        observations.put("crate_" + round, WorldEventRewardAudit.check(server, a, b));
                        require(RoadTrinkets.of(b).chests().isEmpty(), "idle helper received no crate");
                        signal("opened_" + round);
                     }

                     if (!has("receipt_" + round + "_A")) {
                        return;
                     }

                     advance(server, a, b, now);
                     break;
                  case 5:
                     if (!offlineRoundStarted) {
                        if (b != null && b.isAlive()) {
                           rally = WorldEvents.auditRally(server, "witch_raid", ++occurrence);
                           place(a, level, -2);
                           place(b, level, 2);
                           require(WorldEvents.enlist(a) == 1 && WorldEvents.enlist(b) == 1, "offline-delivery volunteers joined");
                           offlineRoundStarted = true;
                           return;
                        }

                        return;
                     }

                     if (!helperDeparted) {
                        if (b != null && rally.battle != null && !rally.battle.actors().isEmpty()) {
                           Mob first = rally.battle.actors().getFirst();
                           first.hurtServer(level, level.damageSources().playerAttack(b), first.getMaxHealth() * 8.0F);
                           if (!rally.battle.contributors().contains(helper)) {
                              return;
                           }

                           b.connection.disconnect(Component.literal("Reconnect check"));
                           helperDeparted = true;
                           return;
                        }

                        return;
                     }

                     if (b != null) {
                        return;
                     }

                     if (rally.battle != null) {
                        for (Mob enemy : rally.battle.actors()) {
                           enemy.invulnerableTime = 0;
                           enemy.hurtServer(level, level.damageSources().playerAttack(a), enemy.getMaxHealth() * 8.0F);
                        }

                        a.setHealth(a.getMaxHealth());
                     } else if (rally.won) {
                        require(rally.helped.equals(Set.of(a.getUUID(), helper)), "offline contributor earned the victory");
                        WorldEventRewardAudit.awardWhileOffline(server, occurrence, helper);
                        observations.put("helper_disconnected_before_victory", true);
                        signal("reconnect");
                        next(now);
                     }
                     break;
                  case 6:
                     if (b == null || b.tickCount < 30 || !b.isAlive()) {
                        return;
                     }

                     if (!observations.containsKey("offline_delivery")) {
                        RewardChestEntity standingx = RewardChests.standing(b);
                        if (standingx == null || !b.isWithinEntityInteractionRange(standingx, 1.0)) {
                           return;
                        }

                        String expectedToken = Long.toString(occurrence);
                        require(expectedToken.equals(RoadTrinkets.of(b).oldestChest()), "offline award redelivered on reconnect");
                        if (!has("offline_crate")) {
                           signal("offline_crate");
                        }

                        if (!has("offline_crate_B")) {
                           return;
                        }

                        observations.put("offline_delivery", WorldEventRewardAudit.check(server, b, a));
                        signal("opened_offline");
                     }

                     if (!has("receipt_offline_B")) {
                        return;
                     }

                     signal("done");
                     next(now);
                     break;
                  default:
                     throw new IllegalStateException("Unknown step " + step);
               }
            }
         }
      } else {
         throw new IllegalStateException(
            "Timed out in case " + round + " step " + step + (rally == null ? "" : " (" + rally.phase() + ", volunteers " + rally.nearby.size() + ")")
         );
      }
   }

   private static boolean airborne(ServerPlayer helper, EventBattle battle) {
      for (Mob actor : battle.actors()) {
         if (actor instanceof CloverPerson witch
            && witch.brain() instanceof WitchRaiderBrain flight
            && flight.casting()
            && !flight.launched()
            && !witch.onGround()) {
            require(Combat.canHarm(helper, witch), "spell damage can target the mounted fighter");
            require(GreatswordContacts.enemy(helper, witch), "the sword's sweep can target the mounted fighter");
            require(CloverCastService.cancel(witch) && !flight.casting(), "the shared cast interrupt clears the witch tell");
            float before = witch.getHealth();
            require(
               Combat.strike(helper, witch, new Strike(2.0F, 0, 0.0, Strike.Kind.MOVE, 0.0, helper.position())),
               "attributed spell strike landed on the mounted fighter"
            );
            require(before > witch.getHealth() && battle.contributors().contains(helper.getUUID()), "airborne health loss credited the helper");
            observations.put(
               "airborne_spell_gate", Map.of("health_lost", before - witch.getHealth(), "sword_eligible", true, "cast_interrupted", true, "credited", true)
            );
            return true;
         }
      }

      return false;
   }

   private static void checkCalendar(MinecraftServer server) {
      long hour = 3600000L;
      EventCalendar clock = new EventCalendar(0L, "", 0);
      clock.start(hour + 100L, 60);
      WorldEvents.pollCalendar(server, clock, 2L * hour - 1L, 60, 2, true);
      require(WorldEvents.auditKind().isEmpty(), "early rally");
      WorldEvents.pollCalendar(server, clock, 2L * hour, 60, 2, false);
      WorldEvents.pollCalendar(server, clock, 2L * hour + 1L, 60, 2, true);
      require(WorldEvents.auditKind().isEmpty(), "disabled slot replayed");
      WorldEvents.pollCalendar(server, clock, 3L * hour, 60, 3, true);
      require(WorldEvents.auditKind().isEmpty(), "rally below minimum population");
      WorldEvents.pollCalendar(server, clock, 4L * hour, 60, 2, true);
      String first = WorldEvents.auditKind();
      require(!first.isEmpty(), "no rally on hourly boundary");
      WorldEvents.clearAuditRally();
      WorldEvents.pollCalendar(server, clock, 4L * hour + 1L, 60, 2, true);
      require(WorldEvents.auditKind().isEmpty(), "same hour announced twice");
      WorldEvents.pollCalendar(server, clock, 5L * hour, 60, 2, true);
      String next = WorldEvents.auditKind();
      require(!next.isEmpty() && !first.equals(next), "immediate repeat");
      observations.put("calendar", List.of(first, next));
      WorldEvents.clearAuditRally();
   }

   // $VF: Could not verify finally blocks. A semaphore variable has been added to preserve control flow.
   // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
   private static void checkReservation(ServerLevel level) {
      EventSite site = EventSite.load().getFirst();
      BlockPos base = BlockPos.containing(site.center()).offset(5, 4, 0);
      BlockPos[] spots = new BlockPos[]{base, base.east(2), base.south(2), base.offset(2, 0, 2)};
      BlockState[] saved = new BlockState[spots.length];

      for (int i = 0; i < spots.length; i++) {
         require(level.isLoaded(spots[i]) && level.isEmptyBlock(spots[i]), "construction test site loaded and clear");
         saved[i] = level.getBlockState(spots[i]);
      }

      require(!site.reserved(level), "unclaimed rally field available");
      boolean var9 = false /* VF: Semaphore variable */;

      try {
         var9 = true;
         level.setBlockAndUpdate(spots[0], Blocks.OAK_SIGN.defaultBlockState());
         require(!site.reserved(level), "single sign cannot block a public site");
         level.setBlockAndUpdate(spots[0], Blocks.CHEST.defaultBlockState());
         require(!site.reserved(level), "single chest cannot block a public site");

         for (int i = 1; i < spots.length; i++) {
            level.setBlockAndUpdate(spots[i], Blocks.CHEST.defaultBlockState());
         }

         require(site.reserved(level), "settled build protects the site");
         var9 = false;
      } finally {
         if (var9) {
            for (int i = 0; i < spots.length; i++) {
               level.setBlockAndUpdate(spots[i], saved[i]);
            }
         }
      }

      for (int i = 0; i < spots.length; i++) {
         level.setBlockAndUpdate(spots[i], saved[i]);
      }

      require(!site.reserved(level), "removing the construction releases the field");
      observations.put(
         "construction_checked", Map.of("single_sign_blocked", false, "single_chest_blocked", false, "settlement_threshold_blocked", true, "released", true)
      );
   }

   private static boolean boundary(ServerPlayer a, ServerPlayer b, EventBattle battle) {
      Vec3 center = rally.site.center();
      ServerLevel level = rally.level;
      a.setHealth(a.getMaxHealth());
      b.setHealth(b.getMaxHealth());
      if (boundaryStep == 0) {
         int x = rally.site.x() + 7;
         int z = rally.site.z();
         int y = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);
         canopy = new BlockPos(x, y + 3, z);
         oldCanopy = level.getBlockState(canopy);
         level.setBlockAndUpdate(canopy, (BlockState)Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));

         try {
            Files.writeString(DIR.resolve("boundary_floor"), Integer.toString(y));
         } catch (IOException var10) {
            throw new IllegalStateException(var10);
         }

         for (Mob mob : battle.actors()) {
            mob.setNoAi(true);
            mob.snapTo(center.add(18.0, 0.0, -18.0), 0.0F, 0.0F);
         }

         a.teleportTo(level, center.x + 12.0, center.y + 0.2, center.z + 7.0, Set.of(), 0.0F, 0.0F, true);
         b.teleportTo(level, center.x - 1.0, center.y + 0.2, center.z, Set.of(), 0.0F, 0.0F, true);
         signal("boundary_gold");
         boundaryStep++;
      } else if (boundaryStep == 1) {
         for (Mob mob : battle.actors()) {
            if (!mob.isNoAi()) {
               mob.setNoAi(true);
               mob.snapTo(center.add(18.0, 0.0, -18.0), 0.0F, 0.0F);
            }
         }

         if (has("boundary_gold_A") && has("boundary_gold_B") && !rally.enlisted.contains(b.getUUID())) {
            for (Mob mobx : battle.actors()) {
               mobx.setNoAi(false);
            }

            b.teleportTo(level, center.x + 12.0, center.y + 0.2, center.z + 8.0, Set.of(), 0.0F, 0.0F, true);
            boundaryStep++;
         }
      } else if (boundaryStep == 2) {
         if (battle.view().breach() < 7) {
            for (Mob mobx : battle.actors()) {
               mobx.snapTo(center, 0.0F, 0.0F);
            }
         }

         if (battle.view().breach() >= 5 && !has("boundary_copper")) {
            signal("boundary_copper");
         }

         if (has("boundary_copper_A") && has("boundary_copper_B") && rally.enlisted.contains(b.getUUID())) {
            if (oldCanopy != null) {
               level.setBlockAndUpdate(canopy, oldCanopy);
            }

            place(a, level, -2);
            place(b, level, 2);
            observations.put(
               "point_boundary",
               Map.of("gold", "joined", "copper", "joined at breach >= 5", "bystander", "left before breach", "sampled_canopy", canopy.toShortString())
            );
            boundaryStep++;
         }
      }

      return boundaryStep == 3;
   }

   private static void startCase(MinecraftServer server, ServerPlayer a, ServerPlayer b) {
      if (occurrence == 0L) {
         occurrence = System.currentTimeMillis();
      }

      rally = WorldEvents.auditRally(server, CASES[round], ++occurrence);
      place(a, rally.level, -2);
      place(b, rally.level, 2);
      signal("join_" + round);
   }

   private static void advance(MinecraftServer server, ServerPlayer a, ServerPlayer b, int now) {
      if (++round < CASES.length) {
         startCase(server, a, b);
         step = 2;
      } else {
         step = 5;
      }

      phaseAt = now;
   }

   private static void place(ServerPlayer p, ServerLevel level, int offset) {
      p.setGameMode(GameType.SURVIVAL);
      CloverStats.setRace(p, "human", "commoner");
      CloverStats.setLevel(p, 6);
      p.setHealth(p.getMaxHealth());
      EventSite site = EventSite.load().getFirst();
      p.teleportTo(level, site.x() + (offset > 0 ? 11.5 : -1.5), site.y() + 0.2, site.z() + (offset > 0 ? -5.5 : 2.5), Set.of(), 180.0F, 0.0F, true);
   }

   private static void require(boolean good, String label) {
      if (!good) {
         throw new IllegalStateException(label);
      }
   }

   private static void next(int now) {
      step++;
      phaseAt = now;
   }

   private static boolean has(String file) {
      return Files.exists(DIR.resolve(file));
   }

   private static void signal(String file) {
      try {
         Files.writeString(DIR.resolve(file), "ok");
      } catch (IOException var2) {
         throw new IllegalStateException(var2);
      }
   }

   private static void finish(MinecraftServer server) {
      finished = true;
      observations.put("dedicated", server.isDedicatedServer());
      observations.put("failures", issues);
      observations.put("status", issues.isEmpty() ? "passed" : "failed");

      try {
         Files.writeString(Path.of(System.getProperty("blockclover.serverAuditOutput")), new GsonBuilder().setPrettyPrinting().create().toJson(observations));
      } catch (IOException var5) {
         throw new IllegalStateException(var5);
      } finally {
         server.halt(false);
      }
   }
}
