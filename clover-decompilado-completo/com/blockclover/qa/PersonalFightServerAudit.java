package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterEvents;
import com.blockclover.combat.Strike;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.encounter.FightCueOrigin;
import com.blockclover.encounter.FightGroups;
import com.blockclover.encounter.FightWireAudit;
import com.blockclover.encounter.LocatorPolicyAudit;
import com.blockclover.encounter.LocatorPolicyBench;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.GhostLookPayload;
import com.blockclover.party.Parties;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.site.Encounters;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.quest.site.Spars;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.stats.XpAwards;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;

final class PersonalFightServerAudit {
   private static final Path DIR = Path.of(System.getenv("CLOVER_QA_COORD_DIR"));
   private static final String ROAD = "journey/forest_kin";
   private static final String BOSS = "prelude/m7";
   private static final String TRIAL = "prelude/sep_final_trial";
   private static final Map<String, Boolean> CHECKS = new LinkedHashMap<>();
   private static final Map<String, List<Integer>> HISTORY = new LinkedHashMap<>();
   private static final Map<String, Long> BEFORE = new LinkedHashMap<>();
   private static final List<String> CUE_TYPES = List.of("cast_start", "sound", "level_particles");
   private static final long START = System.nanoTime();
   private static final List<String> ROLES = List.of("A", "B", "C", "D");
   private static final List<Mob> CAST = new ArrayList<>();
   private static final FightMergeProbe MERGE = new FightMergeProbe();
   private static int phase;
   private static int since;
   private static Mob recoveringBoss;
   private static Mob otherDepartingBoss;
   private static Mob finishingBoss;
   private static boolean landedFinisher;
   private static boolean stagedRewardLevels;
   private static long[] rewardBefore;
   private static Vec3 recoveringAt;
   private static boolean sawDisconnect;
   private static int arenaArrival = -1;
   private static int gateStage;
   private static Vec3 gateCenter;
   private static boolean finished;

   private PersonalFightServerAudit() {
   }

   static void register() {
      if (Boolean.parseBoolean(System.getenv("CLOVER_QA_FINAL_KNIGHT_PARTY"))) {
         FinalKnightPartyAudit.register();
      } else if (Boolean.parseBoolean(System.getenv("CLOVER_QA_SPAR_PARTY_DEATH"))) {
         SparPartyDeathAudit.register();
      } else {
         NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, e -> signal("ready", "1"));
         NeoForge.EVENT_BUS
            .addListener(
               EventPriority.LOWEST,
               LivingDeathEvent.class,
               e -> {
                  if (e.getEntity() == finishingBoss && finishingBoss != null) {
                     List<String> eligible = FightGroups.participants(finishingBoss).stream().<String>map(Player::getPlainTextName).toList();
                     BlockClover.LOGGER
                        .info(
                           "Native Revchi death: credited attacker {}, owner {}, participants {}, spot {}",
                           new Object[]{Combat.creditOf(e.getSource().getEntity()), Combat.claimOf(finishingBoss).owner(), eligible, finishingBoss.position()}
                        );
                  }
               }
            );
         NeoForge.EVENT_BUS.addListener(Post.class, e -> {
            if (!finished && e.getServer().getTickCount() % 5 == 0) {
               try {
                  if (Files.isRegularFile(DIR.resolve("stop-requested"))) {
                     throw new IllegalStateException("QA launcher requested a diagnostic shutdown in phase " + phase);
                  }

                  if (System.nanoTime() - START > 900000000000L) {
                     throw new IllegalStateException("Timeout in phase " + phase);
                  }

                  tick(e.getServer());
               } catch (RuntimeException var2) {
                  var2.printStackTrace();
                  CHECKS.put(var2.toString(), false);
                  finish(e.getServer());
               }
            }
         });
      }
   }

   private static void tick(MinecraftServer server) {
      List<ServerPlayer> players = ROLES.stream().map(r -> server.getPlayerList().getPlayerByName("FightQa" + r)).toList();
      if (server.getTickCount() % 200 == 0) {
         List<String> positions = players.stream()
            .map(px -> px == null ? "offline" : px.getPlainTextName() + " " + px.blockPosition().toShortString() + " foes=" + Encounters.foes(px).size())
            .toList();
         BlockClover.LOGGER.info("Personal fight QA phase {}: {}", phase, positions);
      }

      if (phase == 16) {
         if (players.stream().allMatch(px -> px == null)) {
            finish(server);
         }
      } else {
         if (phase == 11 && players.get(2) == null && !sawDisconnect) {
            sawDisconnect = true;
            signal("reconnect", "1");
         }

         if (!players.contains(null)) {
            ServerPlayer a = players.get(0);
            ServerPlayer b = players.get(1);
            ServerPlayer c = players.get(2);
            int now = server.getTickCount();
            if (phase > 0 && now - since > 4200) {
               throw new IllegalStateException("Timeout in phase " + phase);
            } else {
               switch (phase) {
                  case 0:
                     players.forEach(px -> {
                        CloverStats.setRace(px, List.of("human", "elf", "dwarf", "witch").get(players.indexOf(px)), "commoner");
                        CloverStats.setLevel(px, 5);
                        px.setGameMode(GameType.SURVIVAL);
                        px.setInvulnerable(true);
                        px.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
                     });
                     List<String> styles = List.of("back_braid", "tied_back", "low_bun", "spiky");
                     List<String> outfits = List.of("hage_field_blue", "hage_field_russet", "hage_field_sage", "hage_madder_tunic");

                     for (int i = 0; i < players.size(); i++) {
                        CloverAppearances.set(players.get(i), CloverAppearanceRules.defaults().with("hairStyle", styles.get(i)).with("outfit", outfits.get(i)));
                     }

                     check("four_distinct_worn_shapes", players.stream().map(GhostLookPayload::of).map(GhostLookPayload::look).distinct().count() == 4L);
                     check("native_worn_shapes_include_dwarf_scale", GhostLookPayload.of(players.get(2)).raceScale() < 1.0F);
                     signal("members", String.join("\n", players.stream().map(px -> px.getUUID().toString()).toList()));
                     FightWireAudit.begin();
                     break;
                  case 1:
                     if (!Parties.together(a, b)) {
                        return;
                     }

                     check("invite_accepted", true);
                     stage(players, "journey/forest_kin", 1, "road_forest_ambush");
                     break;
                  case 2:
                     if (now - since < 80) {
                        return;
                     }

                     if (!actors(players, "road_wolf", 3)) {
                        if (now - since > 600 && CAST.size() > 6) {
                           throw new IllegalStateException("Duplicate party road pack: " + CAST.size() + " wolves for three groups");
                        }

                        return;
                     }

                     publish(players, "road");
                     break;
                  case 3:
                     if (!acked("road")) {
                        return;
                     }

                     checkWire(players, "road", false);
                     Mob wolf = CAST.stream().filter(m -> allowed(a, m)).findFirst().orElseThrow();
                     check("stranger_cannot_hit_road", !Combat.strike(c, wolf, Strike.hand(8.0, 1, 0.0)));
                     check("member_lands_road_blow", Combat.strike(b, wolf, Strike.hand(5000.0, 1, 0.0)));
                     break;
                  case 4:
                     if (now - since < 8) {
                        return;
                     }

                     int aBits = QuestService.state(a).quests.get("journey/forest_kin").roadBits;
                     int bBits = QuestService.state(b).quests.get("journey/forest_kin").roadBits;
                     check("party_shared_slot_credit", aBits != 0 && aBits == bBits);
                     check(
                        "two_strangers_own_slots",
                        QuestService.state(c).quests.get("journey/forest_kin").roadBits == 0
                           && QuestService.state(players.get(3)).quests.get("journey/forest_kin").roadBits == 0
                     );
                     stage(players, "prelude/m7", 2, "lane");
                     break;
                  case 5:
                     if (now - since < 80 || !actors(players, "chain_bandit", 3)) {
                        return;
                     }

                     if (arenaArrival < 0) {
                        if (gateStage == 0) {
                           Mob own = CAST.stream().filter(m -> FightGroups.ownedBy(m, a) || FightGroups.ownedBy(m, b)).findFirst().orElseThrow();
                           gateCenter = FightGroups.arenaCenter(own).orElseThrow();
                           moveToGate(a, 55);
                           signal("gate_outside", "1");
                           gateStage++;
                           return;
                        }

                        if (gateStage == 1) {
                           if (!Files.exists(DIR.resolve("gate_clearA.ack"))) {
                              return;
                           }

                           moveToGate(a, 33);
                           signal("gate_approach", "1");
                           gateStage++;
                           return;
                        }

                        if (!Files.exists(DIR.resolve("gateA.ack"))) {
                           return;
                        }

                        Vec3 center = CAST.getFirst().position();

                        for (int i = 0; i < players.size(); i++) {
                           place(players.get(i), center, i);
                        }

                        arenaArrival = now;
                        return;
                     }

                     if (now - arenaArrival < 10 || !arenaViewsReady(players)) {
                        return;
                     }

                     publish(players, "boss");
                     break;
                  case 6:
                     if (!acked("boss")) {
                        return;
                     }

                     if (!stagedRewardLevels) {
                        CloverStats.setLevel(a, 1);
                        CloverStats.setLevel(b, 1);
                        stagedRewardLevels = true;
                     }

                     Mob original = CAST.stream().filter(m -> expectedActor(players, a, m)).findFirst().orElseThrow();
                     if (!XpAwards.earnedEncounter(a, original)) {
                        if (original.getHealth() < original.getMaxHealth() * 0.5) {
                           throw new IllegalStateException("Original member did not qualify after contributing half the boss health");
                        }

                        original.setInvulnerable(false);

                        try {
                           Combat.strike(a, original, Strike.hand(Math.max(1.0, original.getMaxHealth() * 0.04), 0, 0.0));
                        } finally {
                           original.setInvulnerable(true);
                        }

                        return;
                     }

                     check("original_member_earned_contribution_before_kick", true);
                     checkWire(players, "boss", true);
                     MERGE.begin(players, CAST);
                     signal("kick", "1");
                     break;
                  case 7:
                     if (Parties.together(a, b) || !actors(players, "chain_bandit", 3) || !arenaViewsReady(players)) {
                        return;
                     }

                     Mob original = CAST.stream().filter(m -> expectedActor(players, a, m)).findFirst().orElseThrow();
                     check("kicked_member_retains_old_boss", FightGroups.participants(original).contains(b) && allowed(b, original));
                     publish(players, "split");
                     break;
                  case 8:
                     if (!acked("split")) {
                        return;
                     }

                     checkWire(players, "split", true);
                     signal("regroup", "1");
                     break;
                  case 9:
                     if (Parties.together(a, b)
                        || !Parties.together(c, (Entity)players.get(3))
                        || !actors(players, "chain_bandit", 3)
                        || !arenaViewsReady(players)) {
                        return;
                     }

                     MERGE.finish(players, CAST, PersonalFightServerAudit::check);
                     publish(players, "teams");
                     break;
                  case 10:
                     if (!acked("teams")) {
                        return;
                     }

                     ServerPlayer d = players.get(3);
                     if (finishingBoss == null) {
                        recoveringBoss = CAST.stream().filter(m -> allowed(c, m)).findFirst().orElseThrow();
                        otherDepartingBoss = CAST.stream().filter(m -> expectedActor(players, d, m)).findFirst().orElseThrow();
                        check(
                           "late_members_cannot_enter_existing_copy",
                           recoveringBoss != otherDepartingBoss
                              && !Combat.strike(d, recoveringBoss, Strike.hand(8.0, 1, 0.0))
                              && !Combat.strike(c, otherDepartingBoss, Strike.hand(8.0, 1, 0.0))
                        );
                        checkWire(players, "teams", true);
                        rewardBefore = players.stream().mapToLong(PersonalFightServerAudit::progress).toArray();
                        recoveringAt = recoveringBoss.position();
                        finishingBoss = CAST.stream().filter(m -> allowed(a, m)).findFirst().orElseThrow();
                        finishingBoss.setInvulnerable(false);
                        check("stranger_cannot_land_boss_blow", !Combat.strike(c, finishingBoss, Strike.hand(8.0, 1, 0.0)));
                     }

                     if (finishingBoss.isAlive() && !finishingBoss.isRemoved()) {
                        float before = finishingBoss.getHealth();
                        landedFinisher = landedFinisher | Combat.strike(b, finishingBoss, Strike.hand(10000.0, 1, 0.0));
                        BlockClover.LOGGER
                           .info(
                              "Native party hit on Revchi {}: HP {} -> {}, party {}, journal steps {} and {}",
                              new Object[]{
                                 finishingBoss.getId(),
                                 before,
                                 finishingBoss.getHealth(),
                                 FightGroups.participants(finishingBoss).size(),
                                 QuestService.currentStep(a, "prelude/m7").id,
                                 QuestService.currentStep(b, "prelude/m7").id
                              }
                           );
                        return;
                     }

                     check("party_member_lands_boss_blow", landedFinisher);
                     check("party_boss_defeated_before_departure", finishingBoss.isDeadOrDying());
                     check("original_contributor_received_xp", progress(a) > rewardBefore[0]);
                     check("kicked_contributor_received_xp", progress(b) > rewardBefore[1]);
                     check("late_group_gained_no_xp", progress(c) == rewardBefore[2] && progress(d) == rewardBefore[3]);
                     signal("depart", "1");
                     d.setInvulnerable(false);
                     d.kill(d.level());
                     break;
                  case 11:
                     ServerPlayer dx = players.get(3);
                     if (!sawDisconnect || !Files.exists(DIR.resolve("rejoinedC")) || !Files.exists(DIR.resolve("respawnedD")) || !dx.isAlive()) {
                        return;
                     }

                     check("departed_fights_released", recoveringBoss.isRemoved() && otherDepartingBoss.isRemoved());
                     check("boss_credit_for_both_members", !atBossStep(a) && !atBossStep(b));
                     signal("reinvite", "1");
                     check("strangers_retained_their_journals", atBossStep(c) && atBossStep(dx));

                     for (int i = 2; i < 4; i++) {
                        ServerPlayer p = players.get(i);
                        p.setInvulnerable(true);
                        QuestQa.goTo(p, "lane");
                        place(p, recoveringAt, i);
                     }
                     break;
                  case 12:
                     if (now - since < 60 || !Parties.together(a, b) || !actors(players, "chain_bandit", 1)) {
                        return;
                     }

                     Mob replacement = CAST.getFirst();
                     if (!FightGroups.ownedBy(replacement, c) && !FightGroups.ownedBy(replacement, players.get(3))) {
                        return;
                     }

                     if (!allowed(c, replacement) || !allowed(players.get(3), replacement)) {
                        place(c, replacement.position(), 2);
                        place(players.get(3), replacement.position(), 3);
                        return;
                     }

                     check(
                        "rejoin_rebuilt_one_boss",
                        replacement.getId() != recoveringBoss.getId()
                           && replacement.getId() != otherDepartingBoss.getId()
                           && !allowed(a, replacement)
                           && FightGroups.participants(replacement).containsAll(List.of(c, players.get(3)))
                     );

                     for (Mob m : CAST) {
                        m.discard();
                     }

                     stage(List.of(a, b), "prelude/sep_final_trial", 2, "skull");
                     break;
                  case 13:
                     Mob knight = Spars.rival(a);
                     if (knight == null) {
                        knight = Spars.rival(b);
                     }

                     if (knight == null) {
                        return;
                     }

                     check("next_spar_captures_rejoined_roster", FightGroups.roster(knight).equals(Set.of(a.getUUID(), b.getUUID())));
                     Vec3 outside = knight.position().add(34.0, 0.0, 0.0);
                     Vec3 ground = SiteGround.near(b.level(), outside, 3);
                     if (ground == null) {
                        ground = outside;
                     }

                     b.teleportTo(b.level(), ground.x, ground.y, ground.z, Set.of(), 90.0F, 0.0F, true);
                     place(a, knight.position(), 0);
                     check(
                        "final_knight_member_within_48_outside_barrier",
                        b.distanceToSqr(knight) < 2304.0 && !FightGroups.participants(knight).contains(b) && FightGroups.participants(knight).contains(a)
                     );
                     check("final_knight_actual_spar_blow", Combat.strike(a, knight, Strike.hand(10000.0, 1, 0.0)));
                     break;
                  case 14:
                     if (now - since < 12) {
                        return;
                     }

                     Mob rival = Spars.rival(a);
                     List<ServerPlayer> credited = rival == null ? List.of() : FighterEvents.defeatParticipants(rival);
                     check("final_knight_quest_advances_inside", credited.contains(a) && !credited.contains(b));
                     check("final_knight_yield_excludes_member_outside", "bout".equals(QuestService.currentStep(b, "prelude/sep_final_trial").id));

                     for (ServerPlayer p : players) {
                        QuestQa.reset(p);
                        p.teleportTo(server.overworld(), 1.5 + players.indexOf(p), -60.0, 2.5, Set.of(), 0.0F, 0.0F, true);
                     }

                     signal("exit", String.join("\n", players.stream().map(px -> Integer.toString(px.getId())).toList()));
                     break;
                  case 15:
                     if (!acked("exit")) {
                        return;
                     }

                     FightPacketProbe.overlap(a, PersonalFightServerAudit::check);
                     signal("done", "1");
                     break;
                  default:
                     throw new IllegalStateException("Unknown phase " + phase);
               }

               phase++;
               since = now;
               BlockClover.LOGGER.info("Personal fight QA advanced to phase {}", phase);
            }
         }
      }
   }

   private static long progress(ServerPlayer player) {
      PlayerStats stats = CloverStats.stats(player);
      return ((long)stats.level() << 32) + stats.xp();
   }

   private static boolean atBossStep(ServerPlayer player) {
      QuestData.Step step = QuestService.currentStep(player, "prelude/m7");
      return step != null && step.id.equals("s2");
   }

   static boolean originalMembers(List<ServerPlayer> players, ServerPlayer viewer, ServerPlayer subject) {
      return viewer == subject || players.indexOf(viewer) < 2 && players.indexOf(subject) < 2;
   }

   static boolean expectedActor(List<ServerPlayer> players, ServerPlayer viewer, Mob npc) {
      UUID owner = Combat.claimOf(npc).owner();
      return players.stream().anyMatch(p -> p.getUUID().equals(owner) && originalMembers(players, viewer, p));
   }

   private static boolean arenaViewsReady(List<ServerPlayer> players) {
      for (ServerPlayer viewer : players) {
         for (ServerPlayer subject : players) {
            if (FightGroups.shouldGhost(viewer, subject) == originalMembers(players, viewer, subject)) {
               return false;
            }
         }
      }

      return true;
   }

   static void stage(List<ServerPlayer> players, String quest, int step, String site) {
      for (ServerPlayer p : players) {
         QuestQa.reset(p);
         if (!QuestQa.start(p, quest)) {
            throw new IllegalStateException("Missing " + quest);
         }

         QuestState state = QuestService.state(p);
         state.quests.get(quest).step = step;
         state.quests.get(quest).entryLevel = 10;
         state.flags.put("prelude.m7.ambush_watched", true);
         QuestService.saveSiteState(p);
         if (!QuestQa.goTo(p, site)) {
            throw new IllegalStateException("Missing " + site);
         }

         place(p, p.position(), players.indexOf(p));
      }
   }

   private static void moveToGate(ServerPlayer p, int distance) {
      Vec3 at = gateCenter.add(-distance, 0.0, 0.0);
      Vec3 feet = SiteGround.near(p.level(), at, 3);
      if (feet == null) {
         throw new IllegalStateException("No ground on Tower Lane for the gate approach at " + at);
      } else {
         float yaw = (float)Math.toDegrees(Math.atan2(feet.x - gateCenter.x, gateCenter.z - feet.z));
         p.teleportTo(p.level(), feet.x, feet.y, feet.z, Set.of(), yaw, -1.0F, true);
         p.setDeltaMovement(Vec3.ZERO);
      }
   }

   static void place(ServerPlayer p, Vec3 center, int index) {
      boolean lane = Math.abs(center.x - 150.0) < 24.0 && Math.abs(center.z + 200.5) < 12.0;
      if (lane) {
         center = new Vec3(148.5, center.y, -200.5);
      }
      double x = switch (index) {
         case 0 -> -6.0;
         case 1 -> 6.0;
         case 2 -> 4.0;
         default -> -4.0;
      };

      double z = switch (index) {
         case 0 -> 0.0;
         case 1 -> 0.8;
         case 2 -> -1.1;
         default -> 1.4;
      };
      Vec3 offset = new Vec3(center.x + x, center.y, (lane ? -200.5 : center.z) + z);
      Vec3 ground = SiteGround.near(p.level(), offset, 2);
      if (ground == null) {
         ground = center;
      }

      float yaw = (float)Math.toDegrees(Math.atan2(ground.x - center.x, center.z - ground.z));
      p.teleportTo(p.level(), ground.x, ground.y, ground.z, Set.of(), yaw, 4.0F, true);
      p.setDeltaMovement(Vec3.ZERO);
   }

   private static boolean actors(List<ServerPlayer> players, String kit, int groups) {
      CAST.clear();
      int owners = 0;

      for (ServerPlayer p : players) {
         List<Mob> foes = Encounters.foes(p).stream().filter(m -> !m.isRemoved() && m.isAlive() && kit.equals(Combat.kitOf(m))).toList();
         if (!foes.isEmpty()) {
            owners++;
            CAST.addAll(foes);
            if (kit.equals("chain_bandit")) {
               for (Mob boss : foes) {
                  boss.setInvulnerable(true);
                  Encounters.companions(p.getUUID(), boss).forEach(ally -> ally.setInvulnerable(true));
               }
            }
         }
      }

      return owners == groups && CAST.size() == groups * ("road_wolf".equals(kit) ? 2 : 1);
   }

   private static boolean allowed(ServerPlayer player, Mob npc) {
      return FightGroups.canInteract(player, npc);
   }

   private static void publish(List<ServerPlayer> players, String label) {
      if (!label.equals("road")) {
         for (int i = 0; i < players.size(); i++) {
            place(players.get(i), CAST.getFirst().position(), i);
         }
      }

      if (label.equals("boss")) {
         ServerPlayer guest = players.get(1);
         Mob boss = CAST.stream().filter(npc -> allowed(guest, npc)).findFirst().orElseThrow();
         FightPacketProbe.crossing(guest, boss, PersonalFightServerAudit::check);
      }

      FightPacketProbe.run(players, label, PersonalFightServerAudit::check);
      HISTORY.put(label, CAST.stream().<Integer>map(Entity::getId).toList());

      for (Mob npc : CAST) {
         Tells.show(npc, new TellShape(TellShape.Kind.CIRCLE, npc.position(), 0.0F, 0.0, 2.0, 0.0), 60);
      }

      if (!label.equals("road")) {
         for (ServerPlayer caster : players) {
            for (ServerPlayer viewer : players) {
               for (String kind : CUE_TYPES) {
                  BEFORE.put(cueKey(kind, viewer, caster), FightWireAudit.count(viewer, kind, caster.getId(), true));
               }
            }

            Vec3 at = caster.position();
            ServerLevel level = caster.level();
            CastStartPayload cast = new CastStartPayload(
               caster.getId(), "mage_ember_bolt", level.getGameTime(), at, caster.getYRot(), 0.0F, at.add(0.0, 0.0, 4.0), at.y, 72
            );

            for (ServerPlayer viewer : players) {
               PacketDistributor.sendToPlayer(viewer, cast, new CustomPacketPayload[0]);
            }

            FightCueOrigin.run(caster, () -> {
               FightCueOrigin.sound(level, caster, at, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85F, 1.0F);
               level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 1.0, at.z, 3, 0.1, 0.1, 0.1, 0.01);
            });
         }
      }

      for (int i = 0; i < players.size(); i++) {
         ServerPlayer viewer = players.get(i);
         List<String> manifest = new ArrayList<>();

         for (Mob npc : CAST) {
            manifest.add(npc.getId() + " " + (expectedActor(players, viewer, npc) ? "body" : "hidden"));
         }

         for (ServerPlayer p : players) {
            GhostLookPayload header = GhostLookPayload.of(p);
            manifest.add(
               p.getId() + " " + (!label.equals("road") && !originalMembers(players, viewer, p) ? "ghost " + header.look() + " " + header.raceScale() : "body")
            );
         }

         signal(label + ROLES.get(i), String.join("\n", manifest));
      }
   }

   private static void checkWire(List<ServerPlayer> players, String label, boolean ghost) {
      for (int i = 0; i < players.size(); i++) {
         ServerPlayer viewer = players.get(i);

         for (Mob npc : CAST) {
            boolean visible = expectedActor(players, viewer, npc);

            for (String kind : List.of("add_entity", "tell")) {
               long count = FightWireAudit.count(viewer, kind, npc.getId(), true);
               check(label + "_" + ROLES.get(i) + "_" + kind + "_" + npc.getId(), visible ? count > 0L : count == 0L);
            }
         }

         if (ghost) {
            for (ServerPlayer subject : players) {
               for (String kind : CUE_TYPES) {
                  String key = cueKey(kind, viewer, subject);
                  long sent = FightWireAudit.count(viewer, kind, subject.getId(), true) - BEFORE.get(key);
                  check(label + "_" + key, originalMembers(players, viewer, subject) ? sent > 0L : sent == 0L);
               }

               boolean full = originalMembers(players, viewer, subject);
               long headers = FightWireAudit.count(viewer, "ghost_look", subject.getId(), true);
               long removals = FightWireAudit.count(viewer, "remove_ghost", subject.getId(), true);
               check(label + "_one_header_per_subscription_" + viewer.getId() + "_" + subject.getId(), headers == removals + (full ? 0 : 1));
               if (!full) {
                  check(label + "_pose_" + viewer.getId() + "_" + subject.getId(), FightWireAudit.count(viewer, "ghost_pose", subject.getId(), true) > 0L);
               }
            }
         }
      }
   }

   private static boolean acked(String label) {
      return ROLES.stream().allMatch(role -> Files.exists(DIR.resolve(label + role + ".ack")));
   }

   private static String cueKey(String kind, ServerPlayer viewer, ServerPlayer source) {
      return "boss_" + kind + "_" + viewer.getId() + "_" + source.getId();
   }

   private static void check(String name, boolean result) {
      CHECKS.put(name, result);
   }

   private static void signal(String name, String content) {
      try {
         Path temporary = DIR.resolve(name + ".tmp");
         Files.writeString(temporary, content);
         Files.move(temporary, DIR.resolve(name), StandardCopyOption.ATOMIC_MOVE);
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private static void finish(MinecraftServer server) {
      finished = true;

      try {
         Map<String, Boolean> locator = LocatorPolicyAudit.run(server);
         locator.forEach((name, passed) -> check("locator_" + name, passed));
         Map<String, Object> benchmark = LocatorPolicyBench.comparePlayerCache(server);
         Map<String, Object> report = Map.of(
            "status",
            !CHECKS.isEmpty() && !CHECKS.containsValue(false) ? "passed" : "failed",
            "dedicated",
            server.isDedicatedServer(),
            "phase",
            phase,
            "checks",
            CHECKS,
            "actors",
            HISTORY,
            "merge",
            MERGE.report(),
            "wire",
            FightWireAudit.snapshot(),
            "locatorPolicy",
            locator,
            "locatorBench",
            benchmark
         );
         Files.writeString(Path.of(System.getProperty("blockclover.serverAuditOutput")), new GsonBuilder().setPrettyPrinting().create().toJson(report));
      } catch (IOException var7) {
         throw new UncheckedIOException(var7);
      } finally {
         FightWireAudit.end();
      }

      server.halt(false);
   }
}
