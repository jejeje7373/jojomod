package com.blockclover.worldevent;

import com.blockclover.BlockClover;
import com.blockclover.combat.Combat;
import com.blockclover.combat.Strike;
import com.blockclover.combat.Tells;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.loot.RewardChests;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.loot.WorldEventRewardAudit;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.reward.ScrollRewards;
import com.blockclover.stats.CloverStats;
import com.blockclover.worldgen.HageWorld;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;

public final class WitchRaidPairAudit {
   private static final Path DIR = Path.of(System.getenv("CLOVER_QA_COORD_DIR"));
   private static final Map<String, String> SPELLS = Map.of(
      "event_ash_volley",
      "witch_ash_volley",
      "event_thread_snap",
      "witch_thread_snare",
      "event_cinder_rake",
      "witch_cinder_rake",
      "event_curse_bloom",
      "witch_curse_bloom"
   );
   private static final List<String> MOUNTED = List.of("witch_ash_volley", "witch_thread_snare", "witch_cinder_rake");
   private static final Map<String, Object> observations = new LinkedHashMap<>();
   private static final List<String> issues = new ArrayList<>();
   private static final Map<String, Integer> casts = new TreeMap<>();
   private static final Map<String, Integer> tellsOnPlayers = new TreeMap<>();
   private static final Map<String, Map<String, Integer>> hits = new TreeMap<>();
   private static final Map<UUID, String> lastSpell = new HashMap<>();
   private static final Map<UUID, Long> lastSpellAt = new HashMap<>();
   private static final Map<UUID, Long> birth = new HashMap<>();
   private static final Set<UUID> cursed = new HashSet<>();
   private static final Set<UUID> landed = new HashSet<>();
   private static final List<Map<String, Object>> killLog = new ArrayList<>();
   private static WorldEvents.Rally rally;
   private static int step;
   private static int started;
   private static int phaseAt;
   private static int lastKill;
   private static int kills;
   private static int playerDeaths;
   private static int maxLive;
   private static int secondsLeft = Integer.MAX_VALUE;
   private static long battleStart;
   private static final List<EventSite> SITES = EventSite.load();
   private static final EventSite VILLAGE = post("church_bend");
   private static final EventSite FIELD = post("west_furrows");
   private static final EventSite FINAL = post("east_meadow");
   private static final Map<String, Integer> splitKills = new TreeMap<>();
   private static final Map<String, Integer> splitHits = new TreeMap<>();
   private static final Map<String, Double> sweeps = new TreeMap<>();
   private static boolean finished;
   private static boolean regrouped;
   private static int transfers;
   private static int fullTicks;
   private static int maxOverhead;
   private static final List<Long> denseTicks = new ArrayList<>();
   private static long preTick;
   private static int groundCase;
   private static WorldEvents.Rally ground;
   private static final Set<UUID> groundDefeats = new HashSet<>();
   private static int groundStart;
   private static int groundAttempts;
   private static final Map<String, List<Long>> groundTicks = new LinkedHashMap<>();
   private static final List<List<String>> GROUND = List.of(
      List.of("hold_point", "church_bend", "west_lane"),
      List.of("herd_break", "north_fields", "south_common"),
      List.of("road_relief", "west_track", "east_meadow")
   );

   private static EventSite post(String id) {
      return SITES.stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
   }

   private WitchRaidPairAudit() {
   }

   public static void register() {
      NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> {
         MinecraftServer srv = e.getServer();

         for (ServerLevel level : List.of(srv.overworld(), Objects.requireNonNull(srv.getLevel(HageWorld.LEVEL)))) {
            level.getGameRules().set(GameRules.SPAWN_MOBS, false, srv);
            level.getGameRules().set(GameRules.IMMEDIATE_RESPAWN, true, srv);
         }

         signal("server_ready.txt");
         started = srv.getTickCount();
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, Pre.class, e -> preTick = System.nanoTime());
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Post.class, e -> {
         if (!finished) {
            if (step == 3 && !regrouped && WorldEvents.auditActorCount() >= 8) {
               denseTicks.add(System.nanoTime() - preTick);
            }

            if (step == 6 && ground != null && ground.battle != null && WorldEvents.auditActorCount() >= 8) {
               groundTicks.computeIfAbsent(ground.kind, k -> new ArrayList<>()).add(System.nanoTime() - preTick);
            }

            try {
               tick(e.getServer());
            } catch (Exception var2) {
               BlockClover.LOGGER.error("Witch raid pair QA failed in step {}", step, var2);
               issues.add(var2.toString());
               finish(e.getServer());
            }
         }
      });
      Tells.observe((caster, shape, startTick, ticks, moveId) -> {
         String spell = SPELLS.get(moveId);
         if (spell != null && rally != null && rally.battle != null) {
            casts.merge(spell, 1, Integer::sum);
            lastSpell.put(caster.getUUID(), spell);
            lastSpellAt.put(caster.getUUID(), caster.level().getGameTime());
            if (spell.equals("witch_curse_bloom")) {
               cursed.add(caster.getUUID());
            }

            for (ServerPlayer p : rally.nearby) {
               if (shape.hits(p.getBoundingBox())) {
                  tellsOnPlayers.merge(spell, 1, Integer::sum);
                  break;
               }
            }

            if (!has("cast_" + spell)) {
               signal("cast_" + spell);
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, e -> {
         if (rally != null && e.getEntity() instanceof ServerPlayer player && !(e.getHealthDamage() <= 0.0F)) {
            if (e.getSource().getEntity() instanceof CloverPerson witch && witch.npcId().equals("event_witch")) {
               long at = lastSpellAt.getOrDefault(witch.getUUID(), -1000L);
               String spell = witch.level().getGameTime() - at <= 40L ? lastSpell.get(witch.getUUID()) : "on_foot_melee";
               if (!regrouped && !spell.equals("on_foot_melee")) {
                  require(witch.distanceToSqr(player) < 2304.0, "no cross-village spell damage");
                  splitHits.merge(role(player), 1, Integer::sum);
               }

               hits.computeIfAbsent(spell, k -> new TreeMap<>()).merge(role(player), 1, Integer::sum);
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(LivingDeathEvent.class, e -> {
         if (rally != null && e.getEntity() instanceof ServerPlayer p && rally.battle != null) {
            playerDeaths++;
            issues.add("player " + role(p) + " died during the raid (" + e.getSource().getMsgId() + ")");
         }
      });
   }

   private static void tick(MinecraftServer server) {
      int now = server.getTickCount();
      if (now - started <= 19200 && (step <= 0 || now - phaseAt <= 10800)) {
         ServerPlayer a = server.getPlayerList().getPlayerByName("CloverQaA");
         ServerPlayer b = server.getPlayerList().getPlayerByName("CloverQaB");
         if (step == 7 && has("done_A") && has("done_B")) {
            finish(server);
         } else if (step > 0 && a == null && b == null) {
            throw new IllegalStateException("both clients left in step " + step);
         } else if (a != null) {
            ServerLevel level = server.getLevel(HageWorld.LEVEL);
            switch (step) {
               case 0:
                  if (!has("launch_b.txt")) {
                     place(a, level, -2);
                     signal("launch_b.txt");
                  }

                  if (b == null || b.tickCount < 40 || !a.isAlive() || !b.isAlive()) {
                     return;
                  }

                  place(a, level, -2);
                  place(b, level, 2);
                  signal("base");
                  next(now);
                  break;
               case 1:
                  if (!has("base_A") || !has("base_B")) {
                     return;
                  }

                  rally = WorldEvents.startRegional(level, "witch_raid", System.currentTimeMillis(), 180);
                  rally.encounterId = new UUID(0L, 879L);
                  observations.put("formation_seed", rally.encounterId.hashCode());
                  place(a, level, -2);
                  place(b, level, 2);
                  require(rally.groups.size() >= 8, "regional muster marks");
                  observations.put("muster_markers", rally.groups.size());
                  signal("join");
                  next(now);
                  break;
               case 2:
                  if (b == null || rally.battle == null || rally.battle.actors().isEmpty()) {
                     return;
                  }

                  if (rally.battle.actors().stream().noneMatch(m -> m.distanceToSqr(a) < 1444.0)
                     || rally.battle.actors().stream().noneMatch(m -> m.distanceToSqr(b) < 1444.0)) {
                     return;
                  }

                  require(a.distanceToSqr(b) > 102400.0, "clients actually at distant posts");
                  require(
                     rally.sent.get(a.getUUID()).site().equals(VILLAGE.id()) && rally.sent.get(b.getUUID()).site().equals(FIELD.id()),
                     "each client guided to its own post"
                  );
                  require(
                     rally.sent.get(a.getUUID()).groups().size() >= 2 && rally.sent.get(a.getUUID()).groups().equals(rally.sent.get(b.getUUID()).groups()),
                     "same route network"
                  );
                  observations.put(
                     "posts",
                     Map.of("A", VILLAGE.id(), "B", FIELD.id(), "distance", a.distanceTo(b), "markers", rally.groups.size(), "ticking", rally.ready.size())
                  );
                  require(rally.enlisted.containsAll(List.of(a.getUUID(), b.getUUID())) && rally.nearby.size() == 2, "both clients enlisted at separate sites");
                  battleStart = level.getGameTime();
                  require(battleStart >= rally.musterUntil && battleStart < rally.musterUntil + 2400L, "the battle began inside the muster and arrival window");
                  observations.put(
                     "arrival",
                     Map.of("tick", now, "phase", rally.phase(), "enlisted", rally.enlisted.size(), "ticks_after_muster", battleStart - rally.musterUntil)
                  );
                  signal("arrival");
                  next(now);
                  break;
               case 3:
                  fight(server, level, a, b, now);
                  break;
               case 4:
                  if (b == null) {
                     return;
                  }

                  RewardChestEntity crateA = RewardChests.standing(a);
                  RewardChestEntity crateB = RewardChests.standing(b);
                  if (!observations.containsKey("crate_a")) {
                     if (crateA == null || crateB == null || !a.isWithinEntityInteractionRange(crateA, 1.0) || !b.isWithinEntityInteractionRange(crateB, 1.0)) {
                        return;
                     }

                     require(crateA != crateB, "two separate crates");
                     if (!has("crate")) {
                        signal("crate");
                     }

                     if (!has("crate_A") || !has("crate_B")) {
                        return;
                     }

                     for (ServerPlayer p : List.of(a, b)) {
                        long pending = RoadTrinkets.of(p).chests().values().stream().filter(c -> c.eventLevel() > 0).count();
                        require(pending == 1L, "exactly one raid reward for " + role(p) + " (pending " + pending + ")");
                     }

                     for (ServerPlayer p : List.of(a, b)) {
                        ServerPlayer other = p == a ? b : a;
                        RelicState before = RelicService.get(p);
                        RelicState observer = RelicService.get(other);
                        observations.put(p == a ? "crate_a" : "crate_b", WorldEventRewardAudit.check(server, p, other));
                        RelicState after = RelicService.get(p);
                        List<String> gained = ScrollRewards.inGameIds().stream().filter(id -> after.count(id) != before.count(id)).toList();
                        require(
                           gained.size() == 1
                              && after.count(gained.getFirst()) == before.count(gained.getFirst()) + 1
                              && ScrollRewards.state(p).pending().isEmpty()
                              && observer.equals(RelicService.get(other)),
                           "one private RELICS credit with a full inventory for " + role(p)
                        );
                        observations.put("scroll_" + role(p), gained.getFirst());
                     }

                     signal("opened");
                  }

                  if (!has("receipt_A") || !has("receipt_B")) {
                     return;
                  }

                  next(now);
                  break;
               case 5:
                  if (rally != null && rally.battle != null) {
                     return;
                  }

                  ArrayList<Entity> left = new ArrayList<>();

                  for (EventSite site : rally.sites) {
                     Vec3 center = site.center();
                     left.addAll(
                        level.getEntitiesOfClass(
                           Entity.class,
                           new AABB(center, center).inflate(64.0),
                           e -> e.entityTags().contains("blockclover.world_event")
                              || e instanceof DrillProp
                              || e instanceof CloverPerson p && p.npcId().equals("event_witch")
                        )
                     );
                  }

                  if (!left.isEmpty() && now - phaseAt < 200) {
                     return;
                  }

                  require(left.isEmpty(), "no witches or props left after the raid: " + left);
                  observations.put("server_cleanup", Map.of("leftover_entities", 0, "battle_closed", true));
                  signal("cleanup");
                  next(now);
                  break;
               case 6:
                  if (!has("cleanup_A") || !has("cleanup_B")) {
                     return;
                  }

                  if (b == null || !groundChecks(level, a, b)) {
                     return;
                  }

                  signal("done");
                  next(now);
               case 7:
                  break;
               default:
                  throw new IllegalStateException("Unknown step " + step);
            }
         }
      } else {
         throw new IllegalStateException("Timed out in step " + step + (rally == null ? "" : " (" + rally.phase() + ")"));
      }
   }

   private static boolean groundChecks(ServerLevel level, ServerPlayer a, ServerPlayer b) {
      if (groundCase == GROUND.size()) {
         return true;
      } else {
         List<String> test = GROUND.get(groundCase);
         String kind = test.getFirst();
         if (ground == null) {
            WorldEvents.clearAuditRally();
            groundDefeats.clear();
            groundAttempts = 0;
            List<ServerPlayer> pair = List.of(a, b);

            for (int i = 0; i < pair.size(); i++) {
               EventSite at = post(test.get(i + 1));
               pair.get(i).teleportTo(level, at.x() - 1.5, at.y() + 0.1, at.z() + 2.5, Set.of(), 35.0F, 4.0F, true);
            }

            ground = WorldEvents.startRegional(level, kind, System.currentTimeMillis(), 60);
            WorldEvents.enlist(a);
            WorldEvents.enlist(b);
            return false;
         } else {
            a.setHealth(a.getMaxHealth());
            b.setHealth(b.getMaxHealth());
            EventBattle battle = ground.battle;
            if (battle != null && ground.nearby.size() == 2) {
               if (kind.equals("road_relief") && observations.containsKey(kind)) {
                  for (Mob enemy : battle.actors()) {
                     ServerPlayer by = enemy.distanceToSqr(a) < enemy.distanceToSqr(b) ? a : b;
                     enemy.invulnerableTime = 0;
                     enemy.hurtServer(level, level.damageSources().playerAttack(by), enemy.getMaxHealth() * 8.0F);
                  }

                  if (battle.view().phase().equals("salvage") && battle.objectives().size() >= 2) {
                     if (!has("sacks_live")) {
                        require(battle.markers().size() == 3, "three road stops");
                        require(
                           battle.objectives()
                              .stream()
                              .allMatch(p -> p.eventMark() == EventPropMark.GRAIN_SACK && !p.isCustomNameVisible() && !p.hasCustomName()),
                           "authored sack icon only"
                        );
                        observations.put("salvage", Map.of("stops", 3, "loaded_sacks", battle.objectives().size()));
                        signal("sacks_live");
                     }

                     if (has("sacks_A") && has("sacks_B")) {
                        WorldEvents.clearAuditRally();
                        return true;
                     } else {
                        return false;
                     }
                  } else {
                     return false;
                  }
               } else {
                  List<Mob> actors = battle.actors();
                  require(actors.size() <= EventBattleRules.liveCap(2), kind + " shared cap");
                  List<Mob> groupA = actors.stream().filter(m -> m.distanceToSqr(a) < 1024.0).toList();
                  List<Mob> groupB = actors.stream().filter(m -> m.distanceToSqr(b) < 1024.0).toList();
                  if (!groupA.isEmpty() && !groupB.isEmpty()) {
                     require(a.distanceToSqr(b) > 40000.0, kind + " separate posts");
                     if (kind.equals("hold_point")) {
                        require(
                           battle.objectives().size() >= 2
                              && battle.objectives()
                                 .stream()
                                 .allMatch(p -> p.eventMark() == EventPropMark.FIELD_MAP && !p.isCustomNameVisible() && !p.hasCustomName()),
                           "Field Map icons at both village posts"
                        );
                     }

                     if (!has(kind + "_live")) {
                        if (groupA.size() < 4 || groupB.size() < 4) {
                           return false;
                        }

                        require(battle.view().goal() == 8, kind + " opening wave for two separate solo defenders");

                        for (List<Mob> group : List.of(groupA, groupB)) {
                           signal(
                              kind + "_enemy_" + (group == groupA ? "A" : "B"),
                              group.stream().map(m -> Integer.toString(m.getId())).collect(Collectors.joining(","))
                           );
                        }

                        observations.put(kind + "_opening", Map.of("A", groupA.size(), "B", groupB.size(), "goal", battle.view().goal()));
                        signal(kind + "_live");
                     }

                     if (!has(kind + "_A") || !has(kind + "_B")) {
                        return false;
                     } else if (level.getGameTime() % 5L != 0L) {
                        return false;
                     } else {
                        if (groundAttempts++ == 0) {
                           groundStart = battle.view().progress();
                        }

                        for (Mob mob : List.of(groupA.getFirst(), groupB.getFirst())) {
                           ServerPlayer by = mob == groupA.getFirst() ? a : b;
                           if (!groundDefeats.contains(by.getUUID())) {
                              int before = battle.view().progress();
                              mob.invulnerableTime = 0;
                              mob.hurtServer(level, level.damageSources().playerAttack(by), mob.getMaxHealth() * 8.0F);
                              int delta = battle.view().progress() - before;
                              require(
                                 delta == (mob.isAlive() ? 0 : 1),
                                 kind + " progress after " + role(by) + " struck " + mob.getId() + " alive=" + mob.isAlive() + " delta=" + delta
                              );
                              if (!mob.isAlive()) {
                                 groundDefeats.add(by.getUUID());
                              }
                           }
                        }

                        if (groundDefeats.size() < 2) {
                           require(groundAttempts < 24, kind + " could not finish both local enemies " + groundDefeats);
                           return false;
                        } else {
                           require(battle.view().progress() == groundStart + 2, kind + " shared progress");
                           require(battle.contributors().containsAll(List.of(a.getUUID(), b.getUUID())), kind + " credit at both groups");
                           List<Long> ticks = groundTicks.get(kind);
                           ticks.sort(Long::compareTo);
                           observations.put(
                              kind,
                              Map.of(
                                 "sites",
                                 ground.sites.size(),
                                 "A",
                                 test.get(1),
                                 "B",
                                 test.get(2),
                                 "distance",
                                 a.distanceTo(b),
                                 "shared_progress",
                                 battle.view().progress(),
                                 "eight_live_ticks",
                                 ticks.size(),
                                 "server_tick_p95_ms",
                                 ticks.get((int)Math.ceil(0.95 * ticks.size()) - 1).longValue() / 1000000.0,
                                 "contributors",
                                 battle.contributors().size(),
                                 "strike_rounds",
                                 groundAttempts
                              )
                           );
                           if (kind.equals("road_relief")) {
                              return false;
                           } else {
                              WorldEvents.clearAuditRally();
                              ground = null;
                              groundCase++;
                              return groundCase == GROUND.size();
                           }
                        }
                     }
                  } else {
                     return false;
                  }
               }
            } else {
               return false;
            }
         }
      }
   }

   private static void fight(MinecraftServer server, ServerLevel level, ServerPlayer a, ServerPlayer b, int now) {
      if (b != null) {
         EventBattle battle = rally.battle;
         if (battle == null) {
            require(rally.won, "the raid was won");
            require(rally.helped.size() == 2 && rally.helped.containsAll(List.of(a.getUUID(), b.getUUID())), "both players, and only they, earned the victory");
            require(secondsLeft > 0, "the raid was won with time on its clock (" + secondsLeft + " s left)");
            report();
            next(now);
         } else {
            if (!regrouped && battle.view().wave() == 3) {
               require(splitKills.size() == 2 && splitHits.size() == 2, "both posts contributed kills and received spells");
               require(sweeps.size() == 2 && sweeps.values().stream().allMatch(d -> d >= 22.0), "village and field sweeps");
               require(fullTicks > 0 && maxOverhead == 2 && transfers > 0, "four active riders at each post plus two patrols");
               denseTicks.sort(Long::compareTo);
               observations.put(
                  "density",
                  Map.of(
                     "four_per_post_plus_two_overhead_ticks",
                     fullTicks,
                     "peak_overhead",
                     maxOverhead,
                     "sample_ticks_with_eight_or_more",
                     denseTicks.size(),
                     "server_tick_p50_ms",
                     percentile(0.5),
                     "server_tick_p95_ms",
                     percentile(0.95),
                     "server_tick_max_ms",
                     percentile(1.0)
                  )
               );
               observations.put(
                  "split_waves",
                  Map.of("kills", splitKills, "hits", splitHits, "sweep_blocks", sweeps, "clock", battle.view().secondsLeft(), "transit_ticks", transfers)
               );
               regrouped = true;
               place(a, level, -2);
               place(b, level, 2);
               signal("regroup");
            }

            for (ServerPlayer p : List.of(a, b)) {
               Vec3 center = (regrouped ? FINAL : (p == a ? VILLAGE : FIELD)).center();
               boolean returnToMap = !regrouped
                  && now - Math.max(phaseAt, lastKill) > 200
                  && now % 100 == 0
                  && p.position().subtract(center).horizontalDistanceSqr() > 16.0;
               if (p.isAlive() && (returnToMap || p.distanceToSqr(center) > 225.0)) {
                  place(p, level, p == a ? -2 : 2);
               }

               if (p.isAlive()) {
                  p.setHealth(p.getMaxHealth());
               }
            }

            long time = level.getGameTime();
            List<Mob> actors = battle.actors();
            if (now - Math.max(lastKill, phaseAt) > 1800) {
               observations.put(
                  "stalled",
                  actors.stream()
                     .map(
                        m -> {
                           String location = m.getId() + " at " + m.position();
                           return m instanceof CloverPerson px && px.brain() instanceof WitchRaiderBrain f
                              ? location
                                 + " lane="
                                 + px.witchLane()
                                 + " age="
                                 + px.witchFlightAge(time)
                                 + " grounded="
                                 + f.grounded()
                                 + " overhead="
                                 + f.overhead()
                                 + " casting="
                                 + f.casting()
                              : location;
                        }
                     )
                     .toList()
               );
               throw new IllegalStateException("No raid progress for 90 seconds in " + battle.view());
            } else {
               int live = actors.size();
               if (!regrouped) {
                  int village = 0;
                  int field = 0;
                  int patrols = 0;

                  for (Mob actor : actors) {
                     if (actor instanceof CloverPerson p && p.brain() instanceof WitchRaiderBrain brain) {
                        if (brain.overhead()) {
                           patrols++;
                        } else if (!brain.grounded()) {
                           if (p.distanceToSqr(VILLAGE.center()) < 1444.0) {
                              village++;
                           }

                           if (p.distanceToSqr(FIELD.center()) < 1444.0) {
                              field++;
                           }
                        }
                     }
                  }

                  maxOverhead = Math.max(maxOverhead, patrols);
                  if (village >= 4 && field >= 4 && patrols == 2) {
                     fullTicks++;
                  }
               }

               maxLive = Math.max(maxLive, live);
               require(live <= 10, "live raiders within the cap: " + live);
               int left = battle.view().secondsLeft();
               require(left <= secondsLeft, "the raid clock only counts down (" + secondsLeft + " -> " + left + ")");
               secondsLeft = left;
               boolean fast = fastMode();

               for (Mob mob : actors) {
                  birth.putIfAbsent(mob.getUUID(), time);
                  if (mob instanceof CloverPerson witch && witch.brain() instanceof WitchRaiderBrain flight) {
                     if (flight.grounded()) {
                        landed.add(witch.getUUID());
                     }

                     ServerPlayer by = witch.distanceToSqr(a) <= witch.distanceToSqr(b) ? a : b;
                     if (flight.inTransit()) {
                        transfers++;
                     }

                     if (!flight.overhead()) {
                        if (!regrouped && !flight.grounded() && !flight.inTransit()) {
                           Vec3 base = by == a ? VILLAGE.center() : FIELD.center();
                           double distance = witch.position().subtract(base).horizontalDistance();
                           if (distance <= 38.0) {
                              sweeps.merge(role(by), distance, Math::max);
                           }
                        }

                        if (!(witch.distanceToSqr(by) > 900.0) && !flight.inTransit() && !flight.casting() && now - lastKill >= 10) {
                           double age = witch.witchFlightAge(time);
                           boolean threadLane = witch.witchLane() % 2 != 0;
                           boolean localBloom = has("seen_witch_curse_bloom_" + role(by));
                           boolean ready = fast
                              ? time - birth.get(witch.getUUID()) >= 40L
                              : (
                                 threadLane
                                    ? flight.grounded() && (cursed.contains(witch.getUUID()) || age >= (localBloom ? 340 : 520))
                                    : age >= (has("seen_witch_cinder_rake_" + role(by)) ? 199 : 400)
                              );
                           if (ready
                              && (regrouped || threadLane || !(sweeps.getOrDefault(role(by), 0.0) < 22.0))
                              && (
                                 regrouped
                                    || threadLane
                                    || (has("split_" + role(by)) || battle.view().wave() <= 1 && !(age < 460.0))
                                       && (by != a || transfers != 0 || !(age < 220.0))
                              )) {
                              float before = witch.getHealth();
                              boolean landedBlow = Combat.strike(
                                 by, witch, new Strike(witch.getMaxHealth() * 8.0F, 0, 0.0, Strike.Kind.MOVE, 0.0, by.position())
                              );
                              if (witch.isAlive()) {
                                 witch.invulnerableTime = 0;
                                 witch.hurtServer(level, level.damageSources().playerAttack(by), witch.getMaxHealth() * 8.0F);
                              }

                              killLog.add(
                                 Map.of(
                                    "by",
                                    role(by),
                                    "wave",
                                    battle.view().wave(),
                                    "lane",
                                    witch.witchLane(),
                                    "grounded",
                                    flight.grounded(),
                                    "flight_age",
                                    Math.round(age),
                                    "strike_path",
                                    landedBlow,
                                    "health_before",
                                    before,
                                    "dead",
                                    !witch.isAlive()
                                 )
                              );
                              if (!regrouped && !witch.isAlive()) {
                                 splitKills.merge(role(by), 1, Integer::sum);
                              }

                              kills++;
                              lastKill = now;
                              break;
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static double percentile(double fraction) {
      return denseTicks.get((int)Math.ceil(fraction * denseTicks.size()) - 1).longValue() / 1000000.0;
   }

   private static boolean fastMode() {
      if (has("casts_captured_A") && has("casts_captured_B")) {
         for (String spell : MOUNTED) {
            if (!has("seen_" + spell + "_A") || !has("seen_" + spell + "_B")) {
               return false;
            }
         }

         return has("seen_witch_curse_bloom_A") && has("seen_witch_curse_bloom_B");
      } else {
         return false;
      }
   }

   private static void report() {
      LinkedHashMap<String, Object> spells = new LinkedHashMap<>();

      for (String spell : SPELLS.values().stream().sorted().toList()) {
         spells.put(
            spell,
            Map.of("casts", casts.getOrDefault(spell, 0), "tells_on_players", tellsOnPlayers.getOrDefault(spell, 0), "hits", hits.getOrDefault(spell, Map.of()))
         );
      }

      observations.put(
         "raid",
         Map.of(
            "won",
            rally.won,
            "contributors",
            rally.helped.size(),
            "kills",
            kills,
            "witches_landed",
            landed.size(),
            "witches_cursed",
            cursed.size(),
            "max_live",
            maxLive,
            "player_deaths",
            playerDeaths,
            "live_cap",
            10,
            "seconds_left_at_win",
            secondsLeft
         )
      );
      observations.put("spells", spells);
      observations.put("melee_hits", hits.getOrDefault("on_foot_melee", Map.of()));
      observations.put("kills", killLog);

      for (String spell : MOUNTED) {
         require(casts.getOrDefault(spell, 0) > 0, spell + " cast from the broom");
         require(tellsOnPlayers.getOrDefault(spell, 0) > 0, spell + " telegraph covered a player");
         require(!hits.getOrDefault(spell, Map.of()).isEmpty(), spell + " hit a player");
      }

      if (!landed.isEmpty()) {
         require(casts.getOrDefault("witch_curse_bloom", 0) > 0, "a landed witch cast Curse Bloom");
         require(!hits.getOrDefault("witch_curse_bloom", Map.of()).isEmpty(), "Curse Bloom hit a player");
      }

      HashSet<String> both = new HashSet<>();
      hits.values().forEach(m -> both.addAll(m.keySet()));
      require(both.containsAll(List.of("A", "B")), "witch spells hit both players");
      require(playerDeaths == 0, "no player died");
      require(maxLive >= 1 && maxLive <= 10, "live raiders stayed within the cap");
   }

   private static String role(ServerPlayer p) {
      return p.getScoreboardName().equals("CloverQaA") ? "A" : "B";
   }

   private static void place(ServerPlayer p, ServerLevel level, int offset) {
      p.setGameMode(GameType.SURVIVAL);
      CloverStats.setRace(p, "human", "commoner");
      CloverStats.setLevel(p, 6);
      p.setHealth(p.getMaxHealth());
      EventSite site = regrouped ? FINAL : (offset < 0 ? VILLAGE : FIELD);
      if (!regrouped) {
         p.teleportTo(level, site.x() - 1.5, site.y() + 0.2, site.z() + 2.5, Set.of(), offset < 0 ? 45.0F : -85.0F, 2.0F, true);
      } else {
         p.teleportTo(level, site.x() + (offset > 0 ? 11.5 : -1.5), site.y() + 0.2, site.z() + (offset > 0 ? -5.5 : 2.5), Set.of(), 180.0F, 0.0F, true);
      }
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
      signal(file, "ok");
   }

   private static void signal(String file, String value) {
      try {
         Files.writeString(DIR.resolve(file), value);
      } catch (IOException var3) {
         throw new IllegalStateException(var3);
      }
   }

   private static void finish(MinecraftServer server) {
      finished = true;
      if (!observations.containsKey("spells") && rally != null) {
         try {
            report();
         } catch (RuntimeException var8) {
            issues.add("partial: " + var8.getMessage());
         }
      }

      observations.put("dedicated", server.isDedicatedServer());
      observations.put("failures", issues);
      observations.put("status", issues.isEmpty() ? "passed" : "failed");

      try {
         Files.writeString(Path.of(System.getProperty("blockclover.serverAuditOutput")), new GsonBuilder().setPrettyPrinting().create().toJson(observations));
      } catch (IOException var6) {
         throw new IllegalStateException(var6);
      } finally {
         server.halt(false);
      }
   }
}
