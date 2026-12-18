package com.blockclover.quest.people;

import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.cutscene.RevchiAmbushCutscene;
import com.blockclover.encounter.FightTracking;
import com.blockclover.network.CeremonyStatePayload;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestDialogueEndPayload;
import com.blockclover.quest.QuestEvents;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestServiceRules;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.QuestWaypoints;
import com.blockclover.quest.StoryClock;
import com.blockclover.quest.site.DynamicEncounterDirector;
import com.blockclover.quest.site.QuestSites;
import com.blockclover.quest.site.RoadEncounters;
import com.blockclover.worldgen.HageWorld;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract;
import org.jspecify.annotations.Nullable;

public final class PeopleDirector {
   private static final List<String> FIGHTERS = List.of("asta", "yuno", "knight");
   private static final int POLL_TICKS = 10;
   private static final double NEAR = 96.0;
   private static final double FAR = 112.0;
   private static final double HAND_BACK_WALK = 16.0;
   private static final double SEEN = 48.0;
   private static final int PATIENCE = 30;
   private static final int TALK_PATIENCE = 3;
   private static final double HAND = 12.0;
   private static final int WALK_POLLS = 40;
   private static final double STRAY = 2.0;
   private static final Map<PeopleDirector.Key, PeopleDirector.Body> BODIES = new HashMap<>();
   private static final Map<UUID, PeopleDirector.Viewer> VIEWERS = new HashMap<>();

   private PeopleDirector() {
   }

   public static void register() {
      StoryHooks.register();
      NpcExit.register();
      NashRace.register();
      RevchiFarewell.register();
      SparStandIn.register();
      TownResidentDirector.register();
      ResidentDialogue.register();
      QuestEvents.onDialogueEnd((player, npc, reason) -> {
         SparStandIn.clearTalking(player, npc);
         PeopleDirector.Viewer viewer = VIEWERS.get(player.getUUID());
         if (viewer != null && viewer.departingSpeaker != null) {
            StoryPerson speaker = viewer.departingSpeaker;
            viewer.departingSpeaker = null;
            PeopleDirector.Body body = viewer.shown.get(npc);
            if (reason == QuestDialogueEndPayload.Reason.DONE && body != null && body.entity == speaker) {
               speaker.leaveAfterTalk(player);
               if (speaker.leaves(player)) {
                  viewer.leaving.put(npc, speaker);
               }

               body.viewers.remove(player.getUUID());
               viewer.shown.remove(npc);
               viewer.dirty = true;
               viewer.needsShow = true;
            }
         }
      });
      QuestEvents.onChanged((player, state) -> {
         PeopleDirector.Viewer viewer = VIEWERS.get(player.getUUID());
         if (viewer != null) {
            viewer.dirty = true;
         }
      });
      QuestWaypoints.npcLocator(PeopleDirector::locate);
      NeoForge.EVENT_BUS.addListener(e -> pollTick(e.getServer()));
      NeoForge.EVENT_BUS.addListener(PeopleDirector::onInteract);
      NeoForge.EVENT_BUS.addListener(e -> {
         BODIES.clear();
         VIEWERS.clear();
      });
   }

   private static void onInteract(EntityInteract event) {
      if (event.getTarget() instanceof CloverPerson person && person.isSilent() && !person.npcId().isEmpty()) {
         event.setCanceled(true);
         event.setCancellationResult(InteractionResult.SUCCESS);
         if (event.getHand() == InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer player) {
            if (DynamicEncounterDirector.tryInteract(player, person)) {
               return;
            }

            if (person instanceof StoryPerson body && body.broadcastToPlayer(player)) {
               PeopleDirector.Viewer viewer = VIEWERS.get(player.getUUID());
               PeopleDirector.Body shown = viewer == null ? null : viewer.shown.get(body.npcId());
               String place = shown != null && shown.entity == body && !body.leaves(player)
                  ? shown.key.place
                  : (NashRace.waits(player, body) ? "overlook" : (RevchiFarewell.canTalk(player, body) ? "lane" : null));
               if (place != null && !StoryHooks.moreBread(player, body.npcId())) {
                  if (QuestService.openDialogue(player, body.npcId(), body, place.equals("@follow") ? null : place)) {
                     body.talker = player;
                     QuestState state = QuestService.state(player);
                     if (viewer != null && state != null && state.session != null && state.session.quest != null) {
                        QuestData.Step step = QuestRules.currentStep(QuestLoader.data(), state, state.session.quest);
                        if (step != null && step.leaveAfterTalk) {
                           viewer.departingSpeaker = body;
                        }
                     }
                  } else {
                     ResidentDialogue.openStoryFallback(player, body);
                  }
               }
            } else {
               String sparPlace = SparStandIn.talkPlace(player, person);
               if (sparPlace != null) {
                  if (QuestService.openDialogue(player, person.npcId(), person, sparPlace)) {
                     SparStandIn.setTalking(player, person, true);
                  } else {
                     ResidentDialogue.openStoryFallback(player, person);
                  }
               }
            }
         }
      }
   }

   public static Vec3 handOver(ServerPlayer player, String npc, Vec3 at) {
      PeopleDirector.Viewer viewer = VIEWERS.get(player.getUUID());
      PeopleDirector.Body have = viewer == null ? null : viewer.shown.get(npc);
      if (have != null && have.entity != null && !have.entity.isRemoved() && !(have.entity.position().distanceToSqr(at) > 144.0)) {
         have.viewers.remove(player.getUUID());
         viewer.shown.remove(npc);
         viewer.dirty = true;
         viewer.needsShow = true;
         ((FightTracking.Refresh)player.level().getChunkSource().chunkMap).blockclover$refresh(have.entity, player);
         return have.entity.position();
      } else {
         return at;
      }
   }

   public static void handBack(ServerPlayer player, Mob fighter) {
      String id = fighter instanceof CloverPerson person ? person.npcId() : "";
      handBack(player, fighter, id.startsWith("fighter_") ? id.substring("fighter_".length()) : "");
   }

   public static void handBack(ServerPlayer player, Mob standIn, String npc) {
      PeopleDirector.Viewer viewer = VIEWERS.get(player.getUUID());
      boolean seen = viewer != null
         && standIn instanceof CloverPerson
         && standIn.isAlive()
         && player.isAlive()
         && !player.hasDisconnected()
         && player.level() == standIn.level()
         && sees(player, standIn.position());
      standIn.discard();
      if (seen && !npc.isEmpty()) {
         viewer.handed.put(npc, standIn.position());
         viewer.dirty = true;
         viewer.needsShow = true;
         pollSingle(player.level(), player);
      }
   }

   static boolean sees(ServerPlayer player, Vec3 at) {
      PeopleDirector.Viewer viewer = VIEWERS.get(player.getUUID());
      return viewer != null && !viewer.fresh && player.level().getGameTime() - viewer.since > 40L && NpcExit.sees(player, at);
   }

   private static boolean talking(ServerPlayer player, String npc) {
      QuestState state = QuestService.state(player);
      return state != null && state.session != null && npc.equals(state.session.npc);
   }

   private static boolean sentTo(ServerPlayer player, PeopleDirector.Key want) {
      QuestData data = QuestLoader.data();
      QuestState state = QuestService.state(player);
      if (data != null && state != null && state.started) {
         for (QuestData.Quest q : QuestRules.activeQuests(data, state)) {
            QuestData.Step step = QuestRules.currentStep(data, state, q.id);
            if (step != null && step.type.equals("talk") && want.npc.equals(step.npc) && want.place.equals(step.place)) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   @Nullable
   private static Vec3 locate(ServerPlayer player, String npc, @Nullable String place) {
      Vec3 spar = SparStandIn.locate(player, npc);
      if (spar != null) {
         return spar;
      } else {
         Vec3 companion = RevchiFarewell.locate(player, npc);
         if (companion != null) {
            return companion;
         } else {
            Vec3 waiting = npc.equals("nash") ? NashRace.waitsAt(player) : null;
            if (waiting != null) {
               return waiting;
            } else {
               PeopleDirector.Viewer viewer = VIEWERS.get(player.getUUID());
               PeopleDirector.Key want = viewer == null ? null : viewer.plan.get(npc);
               if (place != null && (want == null || !want.place.equals(place) && !want.place.equals("@follow"))) {
                  want = new PeopleDirector.Key(npc, place, null, false);
               }

               if (want == null) {
                  return null;
               } else {
                  PeopleDirector.Body shown = viewer == null ? null : viewer.shown.get(npc);
                  if (shown != null && shown.key.equals(want)) {
                     return shown.at();
                  } else {
                     QuestData data = QuestLoader.data();
                     PeoplePlan.Spot spot = data == null ? null : spot(data, want, player);
                     return spot == null ? null : spot.at();
                  }
               }
            }
         }
      }
   }

   @Nullable
   private static PeoplePlan.Spot spot(QuestData data, PeopleDirector.Key key, ServerPlayer player) {
      if (key.place.equals("@follow")) {
         return new PeoplePlan.Spot(player.position(), player.getYRot());
      } else {
         int order = 0;

         while (order < data.npcs.size() && !data.npcs.get(order).id.equals(key.npc)) {
            order++;
         }

         return PeoplePlan.spot(key.npc, key.place, order, QuestLoader.sites()::get);
      }
   }

   private static boolean plan(QuestData data, ServerPlayer player, PeopleDirector.Viewer viewer) {
      int hour = QuestServiceRules.hour(StoryClock.timeOfDay(player));
      CeremonyStatePayload ceremony = CloverCeremony.snapshot(player);
      boolean veiled = ceremony.received() && !ceremony.departed();
      Set<String> hidden = null;

      for (String fighter : FIGHTERS) {
         if (QuestSites.fighting(player, fighter)) {
            if (hidden == null) {
               hidden = new HashSet<>();
            }

            hidden.add(fighter);
         }
      }

      Set<String> sparHidden = SparStandIn.hiddenFor(player);
      if (!sparHidden.isEmpty()) {
         if (hidden == null) {
            hidden = new HashSet<>();
         }

         hidden.addAll(sparHidden);
      }

      List<String> farewellHidden = RevchiFarewell.companionsFor(player);
      if (!farewellHidden.isEmpty()) {
         if (hidden == null) {
            hidden = new HashSet<>();
         }

         hidden.addAll(farewellHidden);
      }

      if (RevchiAmbushCutscene.active(player)) {
         if (hidden == null) {
            hidden = new HashSet<>();
         }

         hidden.add("asta");
         hidden.add("yuno");
      }

      if (RoadEncounters.companion(player) instanceof CloverPerson seller && seller.npcId().equals("road_seller")) {
         if (hidden == null) {
            hidden = new HashSet<>();
         }

         hidden.add("road_seller");
      }

      if (NashRace.standsIn(player)) {
         if (hidden == null) {
            hidden = new HashSet<>();
         }

         hidden.add("nash");
      }

      QuestState state = QuestService.state(player);
      if (!ceremony.departed() && !veiled && (PeoplePlan.ceremonyAhead(data, state) || ceremony.startTick() >= 0L)) {
         if (hidden == null) {
            hidden = new HashSet<>();
         }

         hidden.add("drouot");
      }

      Set<String> resolvedHidden = hidden == null ? Set.of() : hidden;
      if (!viewer.dirty && viewer.hour == hour && viewer.veiled == veiled && viewer.hidden.equals(resolvedHidden)) {
         return false;
      } else {
         viewer.dirty = false;
         viewer.hour = hour;
         viewer.veiled = veiled;
         viewer.hidden = resolvedHidden;
         Map<String, PeopleDirector.Key> plan = new HashMap<>();
         PeoplePlan.of(data, state, hour, resolvedHidden, (place, npc) -> PeoplePlan.hasAnchor(QuestLoader.sites().get(place), npc))
            .forEach(
               (npc, place) -> plan.put(
                  npc,
                  new PeopleDirector.Key(
                     npc,
                     place,
                     !place.equals("@follow") && !npc.startsWith("road_") ? null : player.getUUID(),
                     veiled && npc.equals("drouot") && place.equals("tower")
                  )
               )
            );
         viewer.plan = plan;
         viewer.needsShow = true;
         return true;
      }
   }

   private static void pollTick(MinecraftServer server) {
      ServerLevel hage = server.getLevel(HageWorld.LEVEL);
      QuestData data = QuestLoader.data();
      if (hage != null && data != null) {
         int tick = server.getTickCount();
         List<ServerPlayer> players = hage.players();
         if (!players.isEmpty()) {
            FightTracking.Refresh tracking = (FightTracking.Refresh)hage.getChunkSource().chunkMap;

            for (ServerPlayer player : players) {
               if (Math.floorMod(tick + player.getId(), 10) == 0) {
                  pollViewer(hage, data, tracking, player);
               }
            }
         }

         if (tick % 10 == 2) {
            maintainBodies(hage, players);
         }
      }
   }

   private static void pollSingle(ServerLevel hage, ServerPlayer player) {
      QuestData data = QuestLoader.data();
      if (data != null && hage.dimension() == HageWorld.LEVEL) {
         FightTracking.Refresh tracking = (FightTracking.Refresh)hage.getChunkSource().chunkMap;
         pollViewer(hage, data, tracking, player);
         maintainBodies(hage, hage.players());
      }
   }

   private static void pollViewer(ServerLevel hage, QuestData data, FightTracking.Refresh tracking, ServerPlayer player) {
      StoryHooks.poll(player);
      PeopleDirector.Viewer viewer = VIEWERS.computeIfAbsent(player.getUUID(), id -> new PeopleDirector.Viewer());
      if (viewer.fresh || viewer.at.distanceToSqr(player.position()) > 400.0) {
         viewer.since = hage.getGameTime();
      }

      viewer.at = player.position();
      boolean planChanged = plan(data, player, viewer);
      if (planChanged || viewer.needsShow || viewer.fresh || !viewer.waits.isEmpty() || !viewer.handed.isEmpty() || !viewer.leaving.isEmpty()) {
         List<StoryPerson> touched = null;

         for (QuestData.Npc npc : data.npcs) {
            touched = show(hage, data, player, viewer, npc.id, touched);
         }

         viewer.fresh = false;
         viewer.needsShow = !viewer.waits.isEmpty() || !viewer.handed.isEmpty() || !viewer.leaving.isEmpty();
         if (touched != null) {
            for (StoryPerson entity : touched) {
               if (!entity.isRemoved()) {
                  tracking.blockclover$refresh(entity, player);
               }
            }
         }
      }
   }

   private static void maintainBodies(ServerLevel hage, List<ServerPlayer> players) {
      Map<UUID, ServerPlayer> online = (Map<UUID, ServerPlayer>)(players.isEmpty() ? Map.of() : new HashMap<>(players.size() * 2));
      boolean anyTalking = false;

      for (ServerPlayer player : players) {
         online.put(player.getUUID(), player);
         if (!anyTalking) {
            QuestState st = QuestService.state(player);
            if (st != null && st.session != null) {
               anyTalking = true;
            }
         }
      }

      if (!VIEWERS.isEmpty()) {
         VIEWERS.entrySet().removeIf(e -> {
            if (online.containsKey(e.getKey())) {
               return false;
            } else {
               e.getValue().shown.values().forEach(bodyx -> bodyx.viewers.remove(e.getKey()));
               return true;
            }
         });
      }

      if (!BODIES.isEmpty()) {
         BODIES.values().removeIf(bodyx -> {
            if (bodyx.viewers.isEmpty()) {
               drop(bodyx);
               return true;
            } else {
               return false;
            }
         });

         for (PeopleDirector.Body body : BODIES.values()) {
            keep(hage, body, online, anyTalking);
         }
      }
   }

   static boolean handBackWalksInPlace(boolean wantPresent, boolean personalOwner, boolean bodyAlreadyShared, double distanceSq) {
      return wantPresent && !personalOwner && !bodyAlreadyShared && distanceSq <= 256.0;
   }

   @Nullable
   private static List<StoryPerson> show(
      ServerLevel hage, QuestData data, ServerPlayer player, PeopleDirector.Viewer viewer, String npc, @Nullable List<StoryPerson> touched
   ) {
      StoryPerson departing = viewer.leaving.get(npc);
      if (departing != null && (departing.isRemoved() || !departing.leaves(player))) {
         viewer.leaving.remove(npc);
         departing = null;
      }

      PeopleDirector.Key want = viewer.plan.get(npc);
      PeopleDirector.Body have = viewer.shown.get(npc);
      Vec3 from = viewer.handed.remove(npc);
      if (from != null) {
         PeoplePlan.Spot wantSpot = want == null ? null : spot(data, want, player);
         boolean walkInPlace = departing == null
            && wantSpot != null
            && handBackWalksInPlace(true, want.owner != null, BODIES.containsKey(want), wantSpot.at().distanceToSqr(from));
         if (!walkInPlace) {
            StoryPerson leaver = StoryPerson.spawn(hage, npc, from, player.getYRot() + 180.0F, Set.of(player.getUUID()), false, true);
            if (leaver != null) {
               leaver.leave(player);
               leaver.retire();
               if (leaver.leaves(player)) {
                  viewer.leaving.put(npc, leaver);
                  departing = leaver;
               }
            }

            from = null;
         }
      }

      if (departing != null) {
         if (have != null && !Objects.equals(have.key, want) && !talking(player, npc)) {
            have.viewers.remove(player.getUUID());
            viewer.shown.remove(npc);
            if (have.entity != null) {
               if (touched == null) {
                  touched = new ArrayList<>(4);
               }

               touched.add(have.entity);
            }
         }

         return touched;
      } else if (Objects.equals(have == null ? null : have.key, want)) {
         viewer.waits.remove(npc);
         return touched;
      } else if (have != null && talking(player, npc)) {
         return touched;
      } else {
         PeopleDirector.Body there = want == null ? null : BODIES.get(want);
         PeoplePlan.Spot spot = there != null ? there.spot : (want == null ? null : spot(data, want, player));
         if (want != null && spot == null) {
            want = null;
         }

         if (have != null && want != null && there == null && walks(hage, have, want, spot)) {
            return touched;
         } else {
            int waited = viewer.waits.merge(npc, 1, Integer::sum);
            boolean at = have == null || have.entity == null || unseen(player, have.at());
            boolean talked = have != null && have.entity != null && have.entity.justTalked();
            boolean raceGate = want != null && "nash".equals(npc) && want.place.equals("yard_gate");
            if (raceGate
               || viewer.fresh
               || from != null
               || waited >= (talked ? 3 : 30)
               || viewer.hidden.contains(npc)
               || at && (want == null || want.owner != null || unseen(player, there != null ? there.at() : spot.at()) || sentTo(player, want))) {
               viewer.waits.remove(npc);
               if (have != null) {
                  have.viewers.remove(player.getUUID());
                  viewer.shown.remove(npc);
                  if (have.entity != null) {
                     if (!viewer.fresh && !raceGate) {
                        have.entity.leave(player);
                        if (have.entity.leaves(player)) {
                           viewer.leaving.put(npc, have.entity);
                           departing = have.entity;
                        }
                     }

                     if (touched == null) {
                        touched = new ArrayList<>(4);
                     }

                     touched.add(have.entity);
                  }
               }

               if (want != null && departing == null) {
                  PeopleDirector.Body body = BODIES.computeIfAbsent(want, key -> new PeopleDirector.Body(key, spot));
                  body.from = from;
                  body.viewers.add(player.getUUID());
                  if (body.entity != null) {
                     body.entity.stay(player);
                     if (touched == null) {
                        touched = new ArrayList<>(4);
                     }

                     touched.add(body.entity);
                  }

                  viewer.shown.put(npc, body);
               }

               return touched;
            } else {
               return touched;
            }
         }
      }
   }

   private static boolean walks(ServerLevel hage, PeopleDirector.Body body, PeopleDirector.Key want, PeoplePlan.Spot spot) {
      StoryPerson person = body.entity;
      if (person != null && !person.isRemoved() && want.place.equals("@follow")) {
         for (UUID id : body.viewers) {
            PeopleDirector.Viewer viewer = VIEWERS.get(id);
            ServerPlayer player = hage.getServer().getPlayerList().getPlayer(id);
            if (viewer == null || player == null || !want.equals(viewer.plan.get(body.key.npc)) || talking(player, body.key.npc)) {
               return false;
            }
         }

         BODIES.remove(body.key);
         body.key = want;
         body.spot = spot;
         body.ground = null;
         BODIES.put(want, body);
         return true;
      } else {
         return false;
      }
   }

   static boolean unseen(ServerPlayer player, Vec3 at) {
      Vec3 head = at.add(0.0, 1.4, 0.0);
      Vec3 to = head.subtract(player.getEyePosition());
      return !(to.lengthSqr() > 2304.0) && !(to.normalize().dot(player.getLookAngle()) < 0.2)
         ? player.level().clip(new ClipContext(player.getEyePosition(), head, Block.VISUAL, Fluid.NONE, player)).getType() != Type.MISS
         : true;
   }

   private static void drop(PeopleDirector.Body body) {
      if (body.entity != null) {
         body.entity.retire();
         body.entity = null;
      }
   }

   private static void keep(ServerLevel hage, PeopleDirector.Body body, Map<UUID, ServerPlayer> online, boolean anyTalking) {
      if (body.entity != null && body.entity.isRemoved()) {
         body.entity = null;
      }

      ServerPlayer owner = body.key.owner == null ? null : online.get(body.key.owner);
      boolean near = owner != null && body.key.place.equals("@follow");
      boolean needUnseen = body.entity != null && body.walking > 40 && body.walking <= 120;
      boolean unseen = true;
      ServerPlayer talker = null;
      double rangeSq = body.entity == null ? 96.0 : 112.0;
      rangeSq *= rangeSq;
      Vec3 bodyAt = body.at();

      for (UUID id : body.viewers) {
         ServerPlayer player = online.get(id);
         if (player != null) {
            if (!near) {
               double dx = player.getX() - bodyAt.x;
               double dz = player.getZ() - bodyAt.z;
               if (dx * dx + dz * dz < rangeSq) {
                  near = true;
               }
            }

            if (needUnseen && unseen) {
               unseen = unseen(player, bodyAt);
            }

            if (anyTalking && talker == null && talking(player, body.key.npc)) {
               talker = player;
            }

            if (near && (!needUnseen || !unseen) && (!anyTalking || talker != null)) {
               break;
            }
         }
      }

      if (!near) {
         drop(body);
      } else {
         if (body.entity != null) {
            body.entity.talker = talker;
            body.entity.rest = body.key.place.equals("@follow") ? Float.NaN : body.spot.yaw();
            if (talker != null) {
               return;
            }
         }

         if (owner != null && body.key.place.equals("@follow")) {
            follow(hage, body, owner);
         } else if (body.entity == null) {
            if (hage.isPositionEntityTicking(BlockPos.containing(body.spot.at()))) {
               Vec3 from = body.from;
               body.from = null;
               body.walking = from == null ? 0 : 1;
               body.ground = body.key.veiled ? body.spot.at() : StoryPerson.ground(hage, body.spot.at());
               body.entity = StoryPerson.spawn(
                  hage, body.key.npc, from == null ? body.ground : from, body.spot.yaw(), body.viewers, body.key.veiled, body.key.veiled || from != null
               );
               if (body.entity != null) {
                  body.entity.rest = body.key.place.equals("@follow") ? Float.NaN : body.spot.yaw();
               }
            }
         } else {
            stay(hage, body, unseen);
         }
      }
   }

   private static void stay(ServerLevel hage, PeopleDirector.Body body, boolean unseen) {
      StoryPerson person = body.entity;
      Vec3 ground = body.ground == null ? body.spot.at() : body.ground;
      if (person.position().distanceToSqr(ground) <= (body.walking > 0 ? 1.0 : 4.0)) {
         if (body.walking > 0) {
            body.walking = 0;
            person.getNavigation().stop();
         }
      } else if (body.walking != 0 && (body.walking <= 40 || !unseen) && body.walking <= 120) {
         body.walking++;
         if (person.getNavigation().isDone()) {
            person.getNavigation().moveTo(ground.x, ground.y, ground.z, 0.8);
         }
      } else {
         body.walking = 0;
         person.getNavigation().stop();
         person.snapTo(ground.x, ground.y, ground.z, body.spot.yaw(), 0.0F);
         person.face(body.spot.yaw());
      }
   }

   private static void follow(ServerLevel hage, PeopleDirector.Body body, ServerPlayer owner) {
      if (!owner.isSpectator() && owner.isAlive()) {
         double away = body.entity == null ? Double.MAX_VALUE : body.entity.distanceToSqr(owner);
         if (away > 400.0) {
            if (!owner.onGround()) {
               return;
            }

            Vec3 look = owner.getLookAngle();
            Vec3 at = StoryPerson.ground(hage, owner.position().subtract(new Vec3(look.x, 0.0, look.z).normalize().scale(2.5)));
            if (body.entity == null) {
               body.entity = StoryPerson.spawn(hage, body.key.npc, at, owner.getYRot(), body.viewers, false);
            } else {
               body.entity.getNavigation().stop();
               body.entity.snapTo(at.x, at.y, at.z, owner.getYRot(), 0.0F);
            }
         } else if (away > 16.0) {
            body.entity.getNavigation().moveTo(owner, away > 64.0 ? 1.3 : 1.0);
         } else if (away < 6.25) {
            body.entity.getNavigation().stop();
         }
      }
   }

   private static final class Body {
      PeopleDirector.Key key;
      PeoplePlan.Spot spot;
      @Nullable
      Vec3 ground;
      @Nullable
      Vec3 from;
      final Set<UUID> viewers = new HashSet<>();
      @Nullable
      StoryPerson entity;
      int walking;

      Body(PeopleDirector.Key key, PeoplePlan.Spot spot) {
         this.key = key;
         this.spot = spot;
      }

      Vec3 at() {
         return this.entity != null && !this.entity.isRemoved() ? this.entity.position() : (this.ground != null ? this.ground : this.spot.at());
      }
   }

   private record Key(String npc, String place, @Nullable UUID owner, boolean veiled) {
   }

   private static final class Viewer {
      boolean dirty = true;
      boolean fresh = true;
      int hour = -1;
      boolean veiled;
      Map<String, PeopleDirector.Key> plan = Map.of();
      Set<String> hidden = Set.of();
      final Map<String, PeopleDirector.Body> shown = new HashMap<>();
      @Nullable
      StoryPerson departingSpeaker;
      final Map<String, Integer> waits = new HashMap<>();
      final Map<String, Vec3> handed = new HashMap<>();
      final Map<String, StoryPerson> leaving = new HashMap<>();
      Vec3 at = Vec3.ZERO;
      long since;
      boolean needsShow = true;
   }
}
