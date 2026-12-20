package com.blockclover.quest.site;

import com.blockclover.BlockClover;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterEvents;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.FighterLooks;
import com.blockclover.cutscene.RevchiAmbushCutscene;
import com.blockclover.encounter.FightGroups;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.people.PeopleDirector;
import com.blockclover.quest.people.RevchiFarewell;
import com.blockclover.stats.XpAwards;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import org.jspecify.annotations.Nullable;

public final class Encounters {
   private static final Map<String, List<String>> ALLIES = Map.of("chain_bandit", List.of("asta_ally", "yuno_ally"));
   private static final String JUL_WOLVES = "prelude/jul_wolves";
   private static final int RETRY_TICKS = 600;
   private static final int PART_TICKS = 100;
   private static final int COMPANION_PART_TICKS = 20;
   private static final Map<UUID, Map<String, Encounters.Fight>> FIGHTS = new HashMap<>();
   private static final Map<String, Long> REFUSED = new HashMap<>();
   private static final Set<String> LOGGED = new HashSet<>();

   private static List<String> alliesFor(String quest, String enemy) {
      List<String> byEnemy = ALLIES.get(enemy);
      if (byEnemy != null) {
         return byEnemy;
      } else {
         return "prelude/jul_wolves".equals(quest) ? List.of("yuno_ally") : List.of();
      }
   }

   private Encounters() {
   }

   public static void handoffRevchiFight(ServerPlayer player, Vec3 revchiAt, Vec3 astaAt, Vec3 yunoAt) {
      QuestState state = QuestService.state(player);
      QuestData data = QuestLoader.data();
      if (state != null && data != null && state.started && player.isAlive()) {
         ServerLevel level = player.level();

         for (QuestData.Quest q : QuestRules.activeQuests(data, state)) {
            QuestData.Step step = QuestRules.currentStep(data, state, q.id);
            if (step != null && "kill".equals(step.type) && "chain_bandit".equals(step.enemy)) {
               String key = q.id + "/" + step.id;
               Map<String, Encounters.Fight> fights = FIGHTS.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
               Encounters.Fight fight = fights.get(key);
               if (fight == null) {
                  fight = new Encounters.Fight(q.id, step, data, state);
                  fights.put(key, fight);
               }

               if (fight.foes.isEmpty() && !peerHosting(player, fight)) {
                  Vec3 site = SiteGround.place(level, fight.place);
                  if (site == null) {
                     site = revchiAt;
                  }

                  Vec3 playerGround = SiteGround.groundOf(level, player.position());
                  Vec3 bossPos = SiteGround.nearReachable(level, revchiAt, 3, null, site, playerGround);
                  if (bossPos == null) {
                     bossPos = SiteGround.near(level, revchiAt, 2);
                  }

                  if (bossPos == null) {
                     bossPos = revchiAt;
                  }

                  if (!level.isPositionEntityTicking(BlockPos.containing(bossPos))) {
                     return;
                  }

                  String kit = fight.kits.isEmpty() ? step.enemy : fight.kits.getFirst();
                  int lv = step.levels.getFirst();
                  Mob boss = spawn(fight.roster, player, kit, lv, bossPos, player.position(), "", "", "");
                  if (boss == null) {
                     return;
                  }

                  if (step.opponentName != null) {
                     boss.setCustomName(Component.translatable(step.opponentName));
                  }

                  fight.foes.put(boss, 0);
                  if (fight.allies.isEmpty()) {
                     Vec3 aPos = SiteGround.nearReachable(level, astaAt, 3, null, site, playerGround);
                     if (aPos == null) {
                        aPos = SiteGround.near(level, astaAt, 2);
                     }

                     Mob asta = aPos == null ? null : spawn(fight.roster, player, "asta_ally", lv, aPos, bossPos, "asta", "", "");
                     if (asta != null) {
                        fight.allies.add(asta);
                     }

                     Vec3 yPos = SiteGround.nearReachable(level, yunoAt, 3, null, site, playerGround);
                     if (yPos == null) {
                        yPos = SiteGround.near(level, yunoAt, 2);
                     }

                     Mob yuno = yPos == null ? null : spawn(fight.roster, player, "yuno_ally", lv, yPos, bossPos, "yuno", "", "");
                     if (yuno != null) {
                        fight.allies.add(yuno);
                     }
                  }

                  return;
               }

               return;
            }
         }
      }
   }

   static void tick(ServerPlayer player) {
      QuestState state = QuestService.state(player);
      QuestData data = QuestLoader.data();
      if (state != null && data != null) {
         Map<String, Encounters.Fight> fights = FIGHTS.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
         Set<String> wanted = new HashSet<>();
         Set<String> story = new HashSet<>();
         if (state.started) {
            for (QuestData.Quest q : QuestRules.activeQuests(data, state)) {
               QuestData.Step step = QuestRules.currentStep(data, state, q.id);
               if (step != null && step.type.equals("kill") && (!q.errand() || !story.contains(step.place))) {
                  if (!"chain_bandit".equals(step.enemy) || !RevchiAmbushCutscene.active(player) && !RevchiAmbushCutscene.triggerStory(player)) {
                     if (!QuestRules.eventFightHeld(data, state, q, step)) {
                        story.add(step.place);
                        String key = q.id + "/" + step.id;
                        wanted.add(key);
                        QuestState.Progress progress = state.quests.get(q.id);
                        boolean keepSlots = q.roadFlag == null && step.remembersHuntSlots(data, state.month);
                        Encounters.Fight fight = fights.get(key);
                        if (fight == null
                           || fight.privateHunt != step.privateHunt(data, state.month)
                           || !fight.kits.equals(step.fighterKits(data, state.month))) {
                           if (fight != null) {
                              dismiss(fight);
                           }

                           fight = new Encounters.Fight(q.id, step, data, state);
                           fights.put(key, fight);
                        }

                        run(player, fight, step, progress, QuestRules.countOf(state, progress, step), keepSlots);
                     }
                  } else {
                     String key = q.id + "/" + step.id;
                     if (fights.containsKey(key)) {
                        wanted.add(key);
                     }
                  }
               }
            }
         }

         long now = player.level().getGameTime();
         boolean julWolvesLive = wanted.stream().anyMatch(k -> k.startsWith("prelude/jul_wolves/"));
         List<Mob> over = new ArrayList<>();
         fights.entrySet().removeIf(e -> {
            Encounters.Fight f = e.getValue();
            f.retreating.removeIf(Entity::isRemoved);
            if (!wanted.contains(e.getKey()) && !PartyEncounterSites.helperPresent(player.getUUID(), f.foes.keySet())) {
               f.foes.keySet().forEach(Entity::discard);
               f.foes.clear();
               f.helpers.forEach(Entity::discard);
               f.helpers.clear();
               if (f.allies.isEmpty()) {
                  f.retreating.forEach(Entity::discard);
                  return true;
               } else {
                  if (f.partAt < 0L) {
                     f.partAt = now + ("prelude/jul_wolves".equals(f.quest) ? 20 : 100);
                  }

                  boolean handBackNow = "prelude/jul_wolves".equals(f.quest) && julWolvesLive;
                  if (!handBackNow && now < f.partAt) {
                     return false;
                  } else {
                     over.addAll(f.allies);
                     f.retreating.forEach(Entity::discard);
                     return true;
                  }
               }
            } else {
               return false;
            }
         });
         over.forEach(ally -> PeopleDirector.handBack(player, ally));
      }
   }

   @Nullable
   private static Vec3 siteCenter(ServerLevel level, String place) {
      QuestLoader.Site built = QuestLoader.sites().get(place);
      if (built != null) {
         return new Vec3(built.x(), built.y(), built.z());
      } else {
         Vec3 fallback = SiteGround.place(level, place);
         if (fallback == null) {
            return null;
         } else {
            if (place.startsWith("rib_") || place.startsWith("skull")) {
               Vec3 floor = SiteGround.near(level, new Vec3(fallback.x, 55.0, fallback.z), 8);
               if (floor != null) {
                  return floor;
               }
            }

            return fallback;
         }
      }
   }

   private static boolean peerHosting(ServerPlayer player, Encounters.Fight fight) {
      String key = fight.quest + "/" + fight.stepId;
      boolean ownLive = fight.foes.keySet().stream().anyMatch(PartyEncounterSites::live);
      return PartyEncounterSites.hostedByPeer(player, ownLive, (id, actor) -> {
         Encounters.Fight peer = FIGHTS.getOrDefault(id, Map.of()).get(key);
         if (peer != null && peer.foes.containsKey(actor)) {
            fight.roster.inherit(FightGroups.roster(actor));
            return true;
         } else {
            return false;
         }
      });
   }

   private static void run(ServerPlayer player, Encounters.Fight f, QuestData.Step step, QuestState.Progress progress, int count, boolean keepSlots) {
      ServerLevel level = player.level();
      Vec3 site = siteCenter(level, f.place);
      if (site != null) {
         if (peerHosting(player, f)) {
            if (!f.foes.isEmpty() || !f.helpers.isEmpty() || !f.allies.isEmpty()) {
               dismiss(f);
            }
         } else {
            long now = level.getGameTime();
            double away = site.subtract(player.position()).horizontalDistance();
            boolean engagedNear = f.foes.keySet().stream().anyMatch(foe -> !foe.isRemoved() && foe.isAlive() && foe.distanceTo(player) <= 24.0F)
               || f.helpers.stream().anyMatch(helper -> !helper.isRemoved() && helper.isAlive() && helper.distanceTo(player) <= 24.0F);
            if (away > 72.0 && !engagedNear && !PartyEncounterSites.helperPresent(player.getUUID(), f.foes.keySet())) {
               f.awaySince = f.awaySince < 0L ? now : f.awaySince;
               if (now - f.awaySince >= 200L && (!f.foes.isEmpty() || !f.helpers.isEmpty() || !f.allies.isEmpty())) {
                  dismiss(f);
                  f.next = now + 100L;
               }
            } else {
               f.awaySince = -1L;
            }

            List<Vec3> activePads = f.foes.isEmpty() ? List.of() : spots(player, site, f);
            Vec3 activeArena = arenaOrigin(site, activePads);
            f.foes
               .keySet()
               .removeIf(
                  foe -> {
                     if (!foe.isRemoved() && foe.isAlive()) {
                        Encounters.Still was = f.still.get(foe.getUUID());
                        if (was == null || was.at.distanceToSqr(foe.position()) > 0.5) {
                           f.still.put(foe.getUUID(), was = new Encounters.Still(foe.position(), now));
                        }

                        boolean lost = foe.level() != level
                           || EncounterRules.lost(
                              activeArena.subtract(foe.position()).horizontalDistance(),
                              activeArena.y - foe.getY(),
                              (int)(now - was.since),
                              foe.distanceTo(player)
                           );
                        if (!lost) {
                           return false;
                        } else {
                           BlockClover.LOGGER
                              .info(
                                 "Quests: {} of {} lost at {} ({} from its site), health {}",
                                 new Object[]{f.enemy, f.place, foe.position(), activeArena.subtract(foe.position()).length(), foe.getHealth()}
                              );
                           Vec3 back = foe.level() == level
                              ? spawnPoint(player, site, activePads, 0, f.privateHunt ? foe.getDimensions(foe.getPose()) : null, f.item != null)
                              : null;
                           if (back != null && level.isPositionEntityTicking(BlockPos.containing(back))) {
                              foe.stopRiding();
                              foe.setDeltaMovement(Vec3.ZERO);
                              foe.resetFallDistance();
                              foe.teleportTo(back.x, back.y, back.z);
                              f.still.remove(foe.getUUID());
                              return false;
                           } else {
                              foe.discard();
                              f.next = Math.max(f.next, now + 40L);
                              return true;
                           }
                        }
                     } else {
                        return true;
                     }
                  }
               );
            f.helpers.removeIf(helper -> helper.isRemoved() || !helper.isAlive());
            f.allies.removeIf(allyx -> allyx.isRemoved() || !allyx.isAlive());
            boolean ready = now >= f.next && now >= REFUSED.getOrDefault(step.enemy, 0L);
            int cap = f.privateHunt && f.kits.size() > 2 ? Math.min(4, step.of()) : 2;
            int owed = EncounterRules.spawn(step.of(), count, f.foes.size(), cap, away <= 48.0, ready);
            if (step.oneAtATime && !FighterLooks.wolf(step.enemy)) {
               owed = Math.min(owed, Math.max(0, 1 - f.foes.size()));
            }

            List<Vec3> spots = owed == 0 ? List.of() : spots(player, site, f);
            int occupied = 0;
            if (owed > 0 && keepSlots) {
               occupied = EncounterRules.fallenSlots(step.of(), count, progress.roadBits);

               for (int slot : f.foes.values()) {
                  occupied |= 1 << slot;
               }
            }

            boolean mixedKits = f.kits.size() > 1 && f.kits.stream().distinct().count() > 1L;
            String groupId = !f.privateHunt || f.kits.size() <= 1 && step.of() <= 1 ? "" : f.quest + "/" + f.stepId;

            for (int i = 0; i < owed; i++) {
               int slot = keepSlots ? EncounterRules.nextSlot(occupied) : count + f.foes.size();
               if (slot >= step.of()) {
                  return;
               }

               String kit = !f.kits.isEmpty()
                  ? f.kits.get(slot % f.kits.size())
                  : (slot > 0 && step.enemy.endsWith("_leader") ? step.enemy.substring(0, step.enemy.length() - "_leader".length()) : step.enemy);
               if (now < REFUSED.getOrDefault(kit, 0L)) {
                  return;
               }

               Vec3 at = spawnPoint(
                  player, site, spots, keepSlots ? slot : i, f.privateHunt ? FighterKits.dimensions(kit) : null, f.item != null && f.next > 0L
               );
               if (at != null && level.isPositionEntityTicking(BlockPos.containing(at))) {
                  String role = step.fighterRoles.isEmpty() ? "" : step.fighterRoles.get(slot % step.fighterRoles.size());
                  int lv = step.levels != null && !step.levels.isEmpty() ? step.levels.get(slot % step.levels.size()) : 7;
                  Mob foe = spawn(f.roster, player, kit, lv, at, site, "", role, groupId);
                  if (foe == null) {
                     return;
                  }

                  if (step.opponentName == null || mixedKits && slot != 0 && !kit.equals(step.enemy)) {
                     if (mixedKits || step.oneAtATime) {
                        foe.setCustomName(Component.translatable("blockclover.prelude.enemy." + kit));
                     }
                  } else {
                     foe.setCustomName(Component.translatable(step.opponentName));
                  }

                  f.foes.put(foe, slot);
                  if (keepSlots) {
                     occupied |= 1 << slot;
                  }
               }
            }

            if (f.kits.size() > step.of() && !f.foes.isEmpty() && !f.helpersSpawned) {
               List<Vec3> helperSpots = spots.isEmpty() ? spots(player, site, f) : spots;

               for (int h = step.of(); h < f.kits.size(); h++) {
                  String helperKit = f.kits.get(h);
                  if (now >= REFUSED.getOrDefault(helperKit, 0L)) {
                     Vec3 at = spawnPoint(player, site, helperSpots, h, f.privateHunt ? FighterKits.dimensions(helperKit) : null, false);
                     if (at != null && level.isPositionEntityTicking(BlockPos.containing(at))) {
                        String rolex = step.fighterRoles.isEmpty() ? "" : step.fighterRoles.get(h % step.fighterRoles.size());
                        int baseLv = step.levels != null && !step.levels.isEmpty() ? step.levels.get(h % step.levels.size()) : 7;
                        int helperLv = Math.max(1, baseLv - (helperKit.equals(step.enemy) ? 0 : 1));
                        Mob helper = spawn(f.roster, player, helperKit, helperLv, at, site, "", rolex, groupId);
                        if (helper != null) {
                           if (mixedKits) {
                              helper.setCustomName(Component.translatable("blockclover.prelude.enemy." + helperKit));
                           }

                           f.helpers.add(helper);
                        }
                     }
                  }
               }

               if (!f.helpers.isEmpty()) {
                  f.helpersSpawned = true;
               }
            }

            List<String> allyKits = alliesFor(f.quest, step.enemy);
            if (!allyKits.isEmpty() && !f.foes.isEmpty() && f.allies.isEmpty() && !f.alliesSpawned) {
               int allyLevel = step.levels != null && !step.levels.isEmpty() ? step.levels.getFirst() : 7;
               Vec3 playerGround = SiteGround.groundOf(level, player.position());

               for (String kitx : allyKits) {
                  Vec3 beside = player.position().add(f.allies.isEmpty() ? 2.5 : -2.5, 0.0, 1.5);
                  Vec3 at = SiteGround.nearReachable(level, beside, 6, null, site, playerGround);
                  if (at == null) {
                     at = SiteGround.nearReachable(level, site, 6, null, site, playerGround);
                  }

                  Mob ally = at == null ? null : spawn(f.roster, player, kitx, allyLevel, at, site, kitx.substring(0, kitx.indexOf(95)), "", "");
                  if (ally != null) {
                     f.allies.add(ally);
                  }
               }

               if (!f.allies.isEmpty()) {
                  f.alliesSpawned = true;
               }
            }
         }
      }
   }

   private static List<Vec3> spots(ServerPlayer player, Vec3 site, Encounters.Fight f) {
      int needed = Math.max(1, f.kits.size());
      List<Vec3> stepAnchors = SiteGround.anchors(f.place, f.stepId);
      if (!stepAnchors.isEmpty()) {
         List<Vec3> ordered = new ArrayList<>(stepAnchors);
         if (needed > 1 && ordered.size() < needed) {
            QuestLoader.Site built = QuestLoader.sites().get(f.place);
            double ring = built == null ? 8.0 : Math.max(3.0, Math.min(8.0, built.radius()));

            for (int i = 0; i < 8; i++) {
               ordered.add(site.add(ring * Math.cos(Math.PI * i / 4.0), 0.0, ring * Math.sin(Math.PI * i / 4.0)));
            }
         }

         return ordered;
      } else {
         List<Vec3> out = new ArrayList<>(SiteGround.anchors(f.place, f.enemy));
         Vec3 leader = null;
         if (f.enemy.endsWith("_leader") || f.enemy.endsWith("_boss")) {
            leader = firstAnchor(f.place, "leader", "captain", "boss_spawn");
            if (f.enemy.endsWith("_leader")) {
               String helperPrefix = f.enemy.substring(0, f.enemy.length() - "_leader".length());
               out.addAll(SiteGround.anchors(f.place, helperPrefix));
            }

            out.addAll(SiteGround.anchors(f.place, "boss_helper"));
            out.addAll(SiteGround.anchors(f.place, "helper"));
         } else if (out.isEmpty()) {
            out.addAll(SiteGround.anchors(f.place, "guard"));
            Vec3 caster = SiteGround.anchor(f.place, "caster");
            if (caster != null) {
               out.add(caster);
            }

            Vec3 antechamber = SiteGround.anchor(f.place, "antechamber");
            if (antechamber != null) {
               out.add(antechamber);
            }

            Vec3 puzzleRoom = SiteGround.anchor(f.place, "puzzle_room");
            if (puzzleRoom != null) {
               out.add(puzzleRoom);
            }
         }

         if (out.isEmpty() && leader == null || needed > 1 && out.size() + (leader != null ? 1 : 0) < needed) {
            QuestLoader.Site built = QuestLoader.sites().get(f.place);
            double ring = built == null ? 8.0 : Math.max(3.0, Math.min(8.0, built.radius()));

            for (int i = 0; i < 8; i++) {
               out.add(site.add(ring * Math.cos(Math.PI * i / 4.0), 0.0, ring * Math.sin(Math.PI * i / 4.0)));
            }
         }

         out.sort(Comparator.<Vec3>comparingDouble(at -> at.distanceToSqr(player.position())).reversed());
         if (leader != null) {
            out.add(0, leader);
         }

         return out;
      }
   }

   @Nullable
   private static Vec3 firstAnchor(String place, String... names) {
      for (String name : names) {
         Vec3 at = SiteGround.anchor(place, name);
         if (at != null) {
            return at;
         }
      }

      return null;
   }

   private static Vec3 arenaOrigin(Vec3 site, List<Vec3> pads) {
      return !pads.isEmpty() && Math.abs(pads.getFirst().y - site.y) > 4.0 ? pads.getFirst() : site;
   }

   @Nullable
   private static Vec3 spawnPoint(ServerPlayer player, Vec3 site, List<Vec3> pads, int index, @Nullable EntityDimensions body, boolean replacement) {
      ServerLevel level = player.level();
      Vec3 playerGround = SiteGround.groundOf(level, player.position());
      if (playerGround == null) {
         return null;
      } else {
         Vec3 arenaOrigin = arenaOrigin(site, pads);
         Vec3 first = null;

         for (int i = 0; i < pads.size(); i++) {
            Vec3 pad = pads.get((index + i) % pads.size());
            Vec3 at = SiteGround.nearReachable(level, pad, 6, body, arenaOrigin, playerGround);
            if (at != null) {
               if (!replacement) {
                  return at;
               }

               if (first == null) {
                  first = at;
               }

               double height = body == null ? 0.8 : body.height() * 0.65;
               if (player.distanceToSqr(at) >= 16.0
                  && level.clip(new ClipContext(player.getEyePosition(), at.add(0.0, height, 0.0), Block.COLLIDER, Fluid.NONE, player)).getType() == Type.MISS) {
                  return at;
               }
            }
         }

         return first != null ? first : SiteGround.nearReachable(level, arenaOrigin, 8, body, arenaOrigin, playerGround);
      }
   }

   @Nullable
   static Mob spawn(ServerPlayer player, String kit, int level, Vec3 at, Vec3 facing, String standsIn) {
      return spawn(player, kit, level, at, facing, standsIn, "", "");
   }

   @Nullable
   private static Mob spawn(
      EncounterRoster roster, ServerPlayer player, String kit, int level, Vec3 at, Vec3 facing, String standsIn, String role, String groupId
   ) {
      return roster.spawn(player, () -> spawn(player, kit, level, at, facing, standsIn, role, groupId));
   }

   @Nullable
   private static Mob spawn(ServerPlayer player, String kit, int level, Vec3 at, Vec3 facing, String standsIn, String role, String groupId) {
      ServerLevel world = player.level();
      float yaw = (float)Math.toDegrees(Math.atan2(at.x - facing.x, facing.z - at.z));
      if (!standsIn.isEmpty()) {
         Vec3 speaker = PeopleDirector.handOver(player, standsIn, at);
         if (!"hage_trial_knight".equals(kit)) {
            at = speaker;
         }
      }

      String npcId = standsIn.isEmpty() ? kit : "fighter_" + standsIn;
      Mob mob = FighterKits.spawn(world, kit, at, yaw, player.getUUID(), npcId);
      if (mob != null && "chain_bandit".equals(kit) && standsIn.isEmpty()) {
         mob.setHomeTo(BlockPos.containing(facing), 48);
      }

      if ("road_bandit".equals(kit) && !role.isEmpty() && mob instanceof CloverPerson person) {
         person.setLook("road_bandit_" + role);
      }

      if (mob != null && !FighterKits.attach(mob, kit, level, player.getUUID(), role, null, true, groupId)) {
         mob.discard();
         REFUSED.put(kit, world.getGameTime() + 600L);
         if (LOGGED.add(kit)) {
            BlockClover.LOGGER.warn("Quests: fighter kit {} did not attach, so nothing is spawned for it", kit);
         }

         return null;
      } else {
         return mob;
      }
   }

   @Nullable
   public static Encounters.HuntTarget huntTarget(UUID owner, String quest, String step, Mob fighter) {
      Map<String, Encounters.Fight> fights = FIGHTS.get(owner);
      Encounters.Fight fight = fights == null ? null : fights.get(quest + "/" + step);
      Integer slot = fight == null ? null : fight.foes.get(fighter);
      return slot == null ? null : new Encounters.HuntTarget(fight.enemy, fight.place, slot);
   }

   static void wounded(Post event) {
   }

   static void defeated(ServerLevel level, Mob fighter, @Nullable UUID owner, @Nullable UUID killer) {
      Map<String, Encounters.Fight> fights = owner == null ? null : FIGHTS.get(owner);
      ServerPlayer player = fights == null ? null : level.getServer().getPlayerList().getPlayer(owner);
      if (fights != null) {
         for (Encounters.Fight f : fights.values()) {
            if (f.foes.containsKey(fighter)) {
               List<ServerPlayer> present = FighterEvents.defeatParticipants(fighter);
               if (!PartyEncounterSites.creditedBlow(present, killer)) {
                  return;
               }

               List<ServerPlayer> credited = present.stream()
                  .filter(member -> QuestService.encounterDefeat(member, fighter, f.quest, f.stepId, killer))
                  .toList();
               f.foes.remove(fighter);
               f.still.remove(fighter.getUUID());
               f.next = level.getGameTime() + 40L;
               if (credited.isEmpty()) {
                  return;
               }

               if (f.item != null) {
                  boolean drops = EncounterRules.trophyDrops(f.dropChance, f.dry, fighter.getRandom().nextDouble());
                  f.dry = drops ? 0 : f.dry + 1;
                  if (drops) {
                     credited.stream().filter(member -> XpAwards.earnedEncounter(member, fighter)).forEach(member -> Errands.drop(fighter, member, f.item));
                  }
               }

               if (player != null && credited.contains(player) && ALLIES.containsKey(f.enemy) && RevchiFarewell.victory(player, f.allies)) {
                  f.allies.clear();
               }

               return;
            }
         }
      }
   }

   static boolean withholdKillXp(ServerLevel level, Mob foe, @Nullable UUID killer) {
      UUID owner = Combat.claimOf(foe).owner();
      Map<String, Encounters.Fight> fights = FIGHTS.get(owner);
      if (owner != null && fights != null) {
         for (Encounters.Fight fight : fights.values()) {
            if (fight.foes.containsKey(foe)) {
               return !EncounterRules.paysKillXp(fight.item != null, fight.privateHunt, PartyEncounterSites.creditedBlow(FightGroups.participants(foe), killer));
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private static void dismiss(Encounters.Fight f) {
      f.roster.end();
      f.retreating.forEach(Entity::discard);
      f.retreating.clear();
      f.helpers.forEach(Entity::discard);
      f.allies.forEach(Entity::discard);
      f.foes.keySet().forEach(Entity::discard);
      f.foes.clear();
      f.helpers.clear();
      f.allies.clear();
      f.still.clear();
      f.alliesSpawned = false;
      f.helpersSpawned = false;
   }

   static void clear(ServerPlayer player, boolean forget) {
      UUID owner = player.getUUID();
      Map<String, Encounters.Fight> fights = FIGHTS.get(owner);
      if (fights != null) {
         for (Entry<String, Encounters.Fight> entry : List.copyOf(fights.entrySet())) {
            String key = entry.getKey();
            Encounters.Fight f = entry.getValue();
            if (!PartyEncounterSites.retain(f, player, List.copyOf(f.foes.keySet()), () -> {
               if (fights.remove(key, f)) {
                  dismiss(f);
               }

               if (fights.isEmpty()) {
                  FIGHTS.remove(owner, fights);
               }
            })) {
               dismiss(f);
               f.next = player.level().getGameTime() + 100L;
               if (forget) {
                  fights.remove(key);
               }
            }
         }

         if (fights.isEmpty()) {
            FIGHTS.remove(owner, fights);
         }
      }
   }

   static void stop() {
      FIGHTS.clear();
      REFUSED.clear();
      LOGGED.clear();
   }

   static boolean standsIn(UUID player, String npc) {
      return FIGHTS.getOrDefault(player, Map.of())
         .values()
         .stream()
         .flatMap(f -> f.allies.stream())
         .anyMatch(m -> m instanceof CloverPerson p && p.npcId().equals("fighter_" + npc));
   }

   public static List<Mob> foes(ServerPlayer player) {
      return Stream.concat(
            FIGHTS.getOrDefault(player.getUUID(), Map.of()).values().stream().flatMap(f -> f.foes.keySet().stream()), RoadEncounters.foes(player).stream()
         )
         .toList();
   }

   public static List<Mob> helpers(ServerPlayer player) {
      return FIGHTS.getOrDefault(player.getUUID(), Map.of())
         .values()
         .stream()
         .flatMap(f -> f.helpers.stream())
         .filter(m -> !m.isRemoved() && m.isAlive())
         .toList();
   }

   public static void qaClear(ServerPlayer player) {
      clear(player, true);
   }

   public static List<Mob> companions(UUID owner, Mob foe) {
      Map<String, Encounters.Fight> fights = FIGHTS.get(owner);
      if (fights != null) {
         for (Encounters.Fight fight : fights.values()) {
            if (fight.foes.containsKey(foe) || fight.helpers.contains(foe)) {
               return List.copyOf(fight.allies);
            }
         }
      }

      return List.of();
   }

   public static boolean refused(String kit) {
      return LOGGED.contains(kit);
   }

   private static final class Fight {
      final EncounterRoster roster = new EncounterRoster();
      final String quest;
      final String stepId;
      final String place;
      final String enemy;
      final List<String> kits;
      final boolean privateHunt;
      final double retreatHealth;
      final List<Mob> retreating = new ArrayList<>();
      @Nullable
      final String item;
      final double dropChance;
      int dry;
      final Map<Mob, Integer> foes = new LinkedHashMap<>();
      final List<Mob> helpers = new ArrayList<>();
      final List<Mob> allies = new ArrayList<>();
      final Map<UUID, Encounters.Still> still = new HashMap<>();
      boolean alliesSpawned;
      boolean helpersSpawned;
      long next;
      long awaySince = -1L;
      long partAt = -1L;

      Fight(String quest, QuestData.Step step, QuestData data, QuestState state) {
         this.quest = quest;
         this.stepId = step.id;
         this.place = step.place;
         this.enemy = step.enemy;
         this.kits = step.fighterKits(data, state.month);
         this.privateHunt = step.privateHunt(data, state.month);
         this.retreatHealth = step.retreatHealth;
         this.item = step.item;
         this.dropChance = step.dropChance;
      }
   }

   public record HuntTarget(String enemy, String place, int slot) {
   }

   private record Still(Vec3 at, long since) {
   }
}
