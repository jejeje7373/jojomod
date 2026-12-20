package com.blockclover.quest;

import com.blockclover.farming.CloverFarming;
import com.blockclover.farming.FarmSites;
import com.blockclover.farming.FarmSites.Row;
import com.blockclover.network.FarmMotionPayload;
import com.blockclover.quest.site.Drills;
import com.blockclover.quest.site.HageFieldEncounters;
import com.blockclover.quest.site.HolloPouch;
import com.blockclover.quest.site.PreludePickups;
import com.blockclover.quest.site.RoadEncounters;
import com.blockclover.quest.site.RoadFieldwork;
import com.blockclover.quest.site.SiteGround;
import com.blockclover.worldgen.HageLandmarks;
import com.blockclover.worldgen.HageWorld;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class QuestWaypoints {
   public static final float BUNK_RADIUS = 0.5F;
   public static final List<BlockPos> BUNKS = HageLandmarks.CURRENT.bunks();
   private static final BlockPos DORM_MIN = HageLandmarks.CURRENT.dormMin();
   private static final BlockPos DORM_MAX = HageLandmarks.CURRENT.dormMax();
   private static volatile QuestWaypoints.NpcLocator npcs = (player, npc, place) -> null;
   private static final Map<String, Double> FLOOR_FALLBACK_Y = Map.of(
      "skull_clue_cache",
      55.0,
      "skull_bandit_nook",
      55.0,
      "skull_crypt",
      55.0,
      "rib_wolf_den_lair",
      55.0,
      "rib_bandit_hideout",
      55.0,
      "rib_captain_arena",
      55.0,
      "rib_spine_overlook",
      63.0
   );

   public static boolean inDorm(BlockPos pos) {
      return pos.getX() >= DORM_MIN.getX()
         && pos.getX() <= DORM_MAX.getX()
         && pos.getY() >= DORM_MIN.getY()
         && pos.getY() <= DORM_MAX.getY()
         && pos.getZ() >= DORM_MIN.getZ()
         && pos.getZ() <= DORM_MAX.getZ();
   }

   public static boolean isBunk(Level level, BlockPos pos) {
      return level.dimension() == HageWorld.LEVEL && inDorm(pos) && level.getBlockState(pos).is(BlockTags.BEDS);
   }

   static Vec3 bunk(Vec3 feet) {
      BlockPos downstairs = BUNKS.getFirst();
      if (!inDorm(BlockPos.containing(feet))) {
         return Vec3.atBottomCenterOf(downstairs);
      } else {
         int floor = BUNKS.stream().mapToInt(Vec3i::getY).filter(y -> feet.y > y - 1).max().orElse(downstairs.getY());
         return Vec3.atBottomCenterOf(
            (Vec3i)BUNKS.stream()
               .filter(b -> b.getY() == floor)
               .min(Comparator.comparingDouble(b -> feet.distanceToSqr(Vec3.atBottomCenterOf(b))))
               .orElse(downstairs)
         );
      }
   }

   private QuestWaypoints() {
   }

   public static void npcLocator(QuestWaypoints.NpcLocator locator) {
      npcs = locator;
   }

   public static Vec3 position(ServerLevel hage, QuestData.Place place) {
      QuestLoader.Site site = QuestLoader.sites().get(place.id);
      if (site != null) {
         return new Vec3(site.x(), site.y(), site.z());
      } else {
         int x = Mth.floor(place.x);
         int z = Mth.floor(place.z);
         boolean loaded = hage.hasChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
         if (!loaded) {
            Double floor = FLOOR_FALLBACK_Y.get(place.id);
            return new Vec3(place.x, floor != null ? floor : Double.NaN, place.z);
         } else {
            double surface = hage.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            Double floor = FLOOR_FALLBACK_Y.get(place.id);
            if (floor != null && surface > floor + 12.0) {
               Vec3 grounded = SiteGround.near(hage, new Vec3(place.x, floor, place.z), 6);
               return grounded != null ? grounded : new Vec3(place.x, floor, place.z);
            } else {
               return new Vec3(place.x, surface, place.z);
            }
         }
      }
   }

   static QuestWaypointPayload resolve(ServerPlayer player, QuestRules.Ctx ctx, QuestState state) {
      if (state.started && !state.untracked) {
         QuestRules.Tracker t = QuestRules.tracker(ctx, state);
         if (t.place() != null && !"release".equals(t.type()) && !"explore".equals(t.type()) && !QuestView.waitingLevel(ctx, state, t)) {
            String dimension = HageWorld.LEVEL.identifier().toString();
            QuestData.Step step = QuestRules.currentStep(ctx.data(), state, t.quest());
            String npc = step != null && step.waypoint != null && step.waypoint.npc != null ? step.waypoint.npc : "";
            if (step != null && step.type.equals("talk") && t.opens() != null && player.level().dimension() == HageWorld.LEVEL) {
               return QuestWaypointPayload.NONE;
            } else {
               QuestLoader.Site site = QuestLoader.sites().get(t.place().id);
               float siteRadius = (float)(site == null ? 8.0 : site.radius());
               float radius = siteRadius;
               boolean hasFieldGoal = false;
               boolean hasRoadFieldworkGoal = false;
               boolean isWaitRow = false;
               boolean isSleepBunk = false;
               boolean onRoadBreadcrumb = false;
               String waitDrill = "";
               if (player.level().dimension() != HageWorld.LEVEL) {
                  return new QuestWaypointPayload(false, true, dimension, t.place().name, npc, 0.0, 0.0, 0.0, siteRadius);
               } else {
                  Vec3 at = npc.isEmpty() ? null : npcs.find(player, npc, step.type.equals("talk") ? step.place : null);
                  if (step != null && step.place != null && step.waypoint != null && step.waypoint.anchor != null) {
                     at = SiteGround.anchor(step.place, step.waypoint.anchor);
                     if (at != null) {
                        radius = 3.0F;
                     }
                  }

                  if (step != null && "field_deed".equals(step.type) && step.deed != null) {
                     Vec3 fieldGoal = HageFieldEncounters.guide(player, step.deed);
                     if (fieldGoal != null) {
                        at = fieldGoal;
                        radius = 2.0F;
                        hasFieldGoal = true;
                     }
                  }

                  if (step != null
                     && step.type.equals("eat")
                     && !state.basket.isEmpty()
                     && ctx.data().dishes.stream().anyMatch(d -> state.basket.getOrDefault(d.id, 0) > 0)) {
                     return QuestWaypointPayload.NONE;
                  } else {
                     if (step != null && step.type.equals("recover") && "hollo_pouch".equals(step.item)) {
                        at = HolloPouch.guide(player);
                        radius = 1.0F;
                     } else if (step != null && step.type.equals("recover") && step.item != null && PreludePickups.handles(step.item)) {
                        Vec3 pickup = PreludePickups.guide(player, step.item);
                        if (pickup != null) {
                           at = pickup;
                           radius = 1.5F;
                        }
                     }

                     if (at == null && step != null && step.type.equals("drill")) {
                        at = Drills.guide(player, step.drill);
                        radius = at == null ? radius : 3.0F;
                     }

                     QuestData.Crop lack = step == null ? null : QuestRules.missing(ctx.data(), state, step);
                     if (step != null && step.type.equals("cook") && lack == null) {
                        at = Vec3.atCenterOf(FarmSites.STOVE);
                        radius = 0.5F;
                     }

                     if (step != null && step.type.equals("farm_visit") && step.field != null) {
                        FarmMotionPayload motion = CloverFarming.motion(player);
                        Row row = FarmSites.visitRow(step.field, player.position(), motion);
                        if (row != null) {
                           at = FarmSites.visitGuide(row, motion, player.level().getGameTime());
                           WaypointGuideRules.Classification cls = WaypointGuideRules.classifyQuestWaypoint(
                              "farm_visit", "", false, false, false, false, "", false, true, siteRadius, 0.5F
                           );
                           return new QuestWaypointPayload(
                              true, false, dimension, row.questName(), "", at.x, at.y, at.z, 0.5F, cls.pointTarget(), cls.areaRadius(), cls.leaveMargin()
                           );
                        }
                     }

                     if (at == null && step != null && (lack != null || step.type.equals("gather"))) {
                        Row row = lack != null ? FarmSites.row(lack.field, lack.id) : FarmSites.row(step.field, step.crop);
                        at = row == null ? null : row.work().get(1);
                        radius = row == null ? radius : 4.0F;
                     }

                     if ("wait".equals(t.type())) {
                        String id = t.step().substring(t.step().indexOf(58) + 1);
                        if (t.step().startsWith("discover:")) {
                           QuestData.Quest hidden = ctx.data().quest(id);
                           if (hidden != null && hidden.trigger != null) {
                              if (hidden.trigger.anchor != null) {
                                 at = SiteGround.anchor(hidden.trigger.place, hidden.trigger.anchor);
                                 if (at != null) {
                                    radius = 3.0F;
                                 }
                              } else if ("dialogue".equals(hidden.trigger.type) && hidden.trigger.npc != null) {
                                 npc = hidden.trigger.npc;
                                 at = npcs.find(player, npc, null);
                              }
                           }
                        } else {
                           Row row = t.step().startsWith("row:") ? FarmSites.row(t.place().id, id) : null;
                           isWaitRow = row != null;
                           if (t.step().startsWith("drill:")) {
                              waitDrill = id;
                           }

                           at = row != null ? row.work().get(1) : Drills.guide(player, id);
                           radius = at == null ? radius : (row != null ? 4.0F : 3.0F);
                        }
                     }

                     if (t.place().id.equals(ctx.data().rules.sleep.place)
                        && (step != null && step.type.equals("sleep") || step == null && t.type() == null && npc.isEmpty())) {
                        at = bunk(player.position());
                        radius = 0.5F;
                        isSleepBunk = true;
                     }

                     if (step != null && step.type.equals("road_escort") && !step.route.isEmpty()) {
                        int index = state.quests.get(t.quest()).routeIndex;
                        Vec3 next = roadPoint(step.route.get(Math.clamp((long)index, 0, step.route.size() - 1)));
                        Mob companion = RoadEncounters.companion(player);
                        at = companion != null && player.distanceToSqr(companion) > 144.0 ? companion.position() : next;
                        radius = 2.0F;
                     } else if (step != null && !step.guidePath.isEmpty()) {
                        Vec3 next = nextOnRoad(player.position(), step.guidePath);
                        Vec3 end = roadPoint(step.guidePath.getLast());
                        if (at == null || at.distanceToSqr(player.position()) > 144.0) {
                           at = next;
                           radius = 3.0F;
                           onRoadBreadcrumb = !next.equals(end);
                        }
                     }

                     if (step != null && (step.type.equals("road_action") || step.type.equals("road_fight"))) {
                        QuestLoader.Site arena = QuestLoader.sites().get(step.place);
                        if (arena != null && player.distanceToSqr(new Vec3(arena.x(), arena.y(), arena.z())) < 1764.0) {
                           boolean hunting = step.id.equals("hunter");
                           Vec3 goal = hunting ? null : RoadFieldwork.guide(player, t.quest(), step.id);
                           if (goal != null) {
                              hasRoadFieldworkGoal = true;
                           }

                           if (goal == null && step.type.equals("road_fight")) {
                              goal = RoadEncounters.foes(player)
                                 .stream()
                                 .filter(mob -> mob.isAlive() && !mob.isRemoved())
                                 .min(Comparator.comparingDouble(mob -> player.distanceToSqr(mob)))
                                 .map(mob -> mob.position())
                                 .orElse(null);
                           }

                           if (goal == null && hunting) {
                              goal = RoadFieldwork.guide(player, t.quest(), step.id);
                              if (goal != null) {
                                 hasRoadFieldworkGoal = true;
                              }
                           }

                           if (goal != null) {
                              at = goal;
                              radius = 2.0F;
                              onRoadBreadcrumb = false;
                           }
                        }
                     }

                     if (at == null) {
                        at = position(player.level(), t.place());
                     }

                     String effectiveType = !waitDrill.isEmpty() ? "drill" : (step == null ? "" : step.type);
                     String effectiveDrill = !waitDrill.isEmpty() ? waitDrill : (step != null && step.drill != null ? step.drill : "");
                     WaypointGuideRules.Classification cls = onRoadBreadcrumb
                        ? new WaypointGuideRules.Classification(true, 0.0F, 0.0F)
                        : WaypointGuideRules.classifyQuestWaypoint(
                           effectiveType,
                           effectiveDrill,
                           hasFieldGoal,
                           hasRoadFieldworkGoal,
                           lack != null,
                           false,
                           "",
                           isWaitRow,
                           isSleepBunk,
                           siteRadius,
                           radius
                        );
                     return new QuestWaypointPayload(
                        true,
                        false,
                        dimension,
                        t.place().name,
                        npc,
                        half(at.x),
                        half(at.y),
                        half(at.z),
                        radius,
                        cls.pointTarget(),
                        cls.areaRadius(),
                        cls.leaveMargin()
                     );
                  }
               }
            }
         } else {
            return QuestWaypointPayload.NONE;
         }
      } else {
         return QuestWaypointPayload.NONE;
      }
   }

   private static double half(double v) {
      return Double.isNaN(v) ? v : Math.round(v * 2.0) / 2.0;
   }

   private static Vec3 roadPoint(List<Double> p) {
      return new Vec3(p.get(0), p.get(1), p.get(2));
   }

   static Vec3 nextOnRoad(Vec3 feet, List<List<Double>> path) {
      int nearest = 0;
      double distance = Double.POSITIVE_INFINITY;

      for (int i = 0; i < path.size(); i++) {
         double d = feet.distanceToSqr(roadPoint(path.get(i)));
         if (d < distance) {
            nearest = i;
            distance = d;
         }
      }

      for (int ix = nearest; ix < path.size() - 1; ix++) {
         Vec3 bend = roadPoint(path.get(ix));
         if (feet.distanceToSqr(bend) > 49.0) {
            return bend;
         }
      }

      return roadPoint(path.getLast());
   }

   @FunctionalInterface
   public interface NpcLocator {
      @Nullable
      Vec3 find(ServerPlayer var1, String var2, @Nullable String var3);
   }
}
