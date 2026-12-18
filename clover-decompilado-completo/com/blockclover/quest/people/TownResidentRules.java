package com.blockclover.quest.people;

import com.blockclover.npc.ResidentLooks;
import com.blockclover.worldgen.TownResidentsData;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class TownResidentRules {
   public static final double ENTER_RADIUS = 56.0;
   public static final double KEEP_RADIUS = 72.0;
   public static final int FADE_OUT_TICKS = 18;
   public static final int ENTER_FADE_TICKS = 4;
   public static final double DOOR_MIN_PLAYER_DIST = 5.0;
   public static final double ROAD_MIN_PLAYER_DIST = 18.0;
   public static final double SPEAKER_CLEARANCE = 3.0;
   public static final double WALK_CLIP_SPEED = 1.328;
   public static final double RUN_CLIP_SPEED = 3.522;
   public static final double SPRINT_CLIP_SPEED = 6.581;
   public static final double GAIT_HYSTERESIS_LOG = 0.3;
   public static final double GAIT_MIN_HOLD_SECONDS = 1.25;
   public static final int GAIT_HOLD_TICKS = 25;
   public static final double GAIT_BLEND_SECONDS = 0.3;
   public static final double JOG_BLOCKS_PER_SECOND = 3.52;
   public static final double SPRINT_BLOCKS_PER_SECOND = 6.25;
   public static final double CHAT_MIN_DIST = 0.8;
   public static final double CHAT_MAX_DIST = 3.6;
   public static final double CHAT_COMFORT_DIST = 1.8;
   public static final double CHAT_MAX_DY = 1.6;
   public static final int CHAT_MIN_TICKS = 80;
   public static final int CHAT_MAX_TICKS = 120;
   public static final int CHAT_COOLDOWN_TICKS = 220;

   private TownResidentRules() {
   }

   public static String periodForHour(int hour) {
      int h = Math.floorMod(hour, 24);
      if (h >= 6 && h < 11) {
         return "morning";
      } else if (h >= 11 && h < 14) {
         return "midday";
      } else if (h >= 14 && h < 18) {
         return "afternoon";
      } else {
         return h >= 18 && h < 22 ? "evening" : "night";
      }
   }

   public static boolean scheduled(List<String> periods, int hour) {
      return periods.contains(periodForHour(hour));
   }

   public static List<Integer> itinerary(TownResidentsData.Route route) {
      return buildItinerary(route.stops().size(), route.isLoop());
   }

   public static List<Integer> sequenceItinerary(TownResidentsData.Sequence sequence) {
      return buildItinerary(sequence.waypoints().size(), sequence.isLoop());
   }

   private static List<Integer> buildItinerary(int n, boolean loop) {
      if (n <= 0) {
         return List.of();
      } else {
         List<Integer> order = new ArrayList<>(!loop && n > 2 ? n * 2 - 2 : n);

         for (int i = 0; i < n; i++) {
            order.add(i);
         }

         if (!loop && n > 2) {
            for (int i = n - 2; i >= 1; i--) {
               order.add(i);
            }
         }

         return List.copyOf(order);
      }
   }

   public static int nextOrdinal(int currentOrdinal, int itinerarySize) {
      return itinerarySize <= 0 ? 0 : Math.floorMod(currentOrdinal + 1, itinerarySize);
   }

   public static int selectNextSequence(TownResidentsData.Route route, int hour, int cycle, int currentIndex) {
      List<TownResidentsData.Sequence> seqs = route.effectiveSequences();
      if (seqs.size() <= 1) {
         return 0;
      } else {
         String period = periodForHour(hour);
         List<Integer> preferred = new ArrayList<>(seqs.size());

         for (int i = 0; i < seqs.size(); i++) {
            List<String> periods = seqs.get(i).periods();
            if (periods.isEmpty() || periods.contains(period)) {
               preferred.add(i);
            }
         }

         List<Integer> pool = preferred.isEmpty() ? indices(seqs.size()) : preferred;
         List<Integer> candidates = pool;
         if (pool.size() > 1 && currentIndex >= 0) {
            candidates = new ArrayList<>(pool.size());

            for (int idx : pool) {
               if (idx != currentIndex) {
                  candidates.add(idx);
               }
            }
         } else if (pool.size() == 1 && pool.getFirst() == currentIndex) {
            return Math.floorMod(currentIndex + 1, seqs.size());
         }

         int seed = Math.floorMod(fnv1a(route.id()) + cycle * 7, Integer.MAX_VALUE);
         return candidates.get(seed % candidates.size());
      }
   }

   private static List<Integer> indices(int n) {
      List<Integer> list = new ArrayList<>(n);

      for (int i = 0; i < n; i++) {
         list.add(i);
      }

      return list;
   }

   static int fnv1a(String text) {
      int h = -2128831035;

      for (int i = 0; i < text.length(); i++) {
         h ^= text.charAt(i);
         h *= 16777619;
      }

      return h & 2147483647;
   }

   public static int initialStaggerOrdinal(String slotId, int itinerarySize) {
      return itinerarySize <= 1 ? 0 : Math.floorMod(fnv1a(slotId), itinerarySize);
   }

   public static boolean activeForPlayers(Vec3 anchor, List<Vec3> playerPositions, boolean currentlyActive) {
      double limit = currentlyActive ? 72.0 : 56.0;
      double limitSq = limit * limit;

      for (Vec3 player : playerPositions) {
         double dx = player.x - anchor.x;
         double dz = player.z - anchor.z;
         if (dx * dx + dz * dz <= limitSq) {
            return true;
         }
      }

      return false;
   }

   public static int spawnOrdinalForPlayers(TownResidentsData.Route route, List<Vec3> playerPositions, int preferredOrdinal) {
      return spawnOrdinalForStops(route.stops(), itinerary(route), playerPositions, preferredOrdinal);
   }

   public static int spawnOrdinalForSequence(TownResidentsData.Sequence sequence, List<Vec3> playerPositions, int preferredOrdinal) {
      return spawnOrdinalForStops(sequence.waypoints(), sequenceItinerary(sequence), playerPositions, preferredOrdinal);
   }

   public static double minHorizontalDistance(Vec3 pt, List<Vec3> playerPositions) {
      double bestSq = Double.POSITIVE_INFINITY;

      for (Vec3 player : playerPositions) {
         double dx = player.x - pt.x;
         double dz = player.z - pt.z;
         double dSq = dx * dx + dz * dz;
         if (dSq < bestSq) {
            bestSq = dSq;
         }
      }

      return Double.isFinite(bestSq) ? Math.sqrt(bestSq) : Double.POSITIVE_INFINITY;
   }

   private static int spawnOrdinalForStops(List<TownResidentsData.Stop> stops, List<Integer> order, List<Vec3> playerPositions, int preferredOrdinal) {
      if (!order.isEmpty() && !stops.isEmpty() && !playerPositions.isEmpty()) {
         int bestDoorOrdinal = -1;
         double bestDoorDist = Double.POSITIVE_INFINITY;
         int bestPeripheralOrdinal = -1;
         double bestPeripheralDist = Double.POSITIVE_INFINITY;
         int farthestInRangeOrdinal = -1;
         double farthestInRangeDist = -1.0;

         for (int ord = 0; ord < stops.size(); ord++) {
            TownResidentsData.Stop stop = stops.get(ord);
            double minDist = minHorizontalDistance(stopCenter(stop), playerPositions);
            if (!(minDist > 56.0)) {
               if (minDist > farthestInRangeDist) {
                  farthestInRangeDist = minDist;
                  farthestInRangeOrdinal = ord;
               }

               if (stop.hasDoor() && minDist >= 5.0 && minDist < bestDoorDist) {
                  bestDoorDist = minDist;
                  bestDoorOrdinal = ord;
               } else if (!stop.hasDoor() && minDist >= 18.0 && minDist < bestPeripheralDist) {
                  bestPeripheralDist = minDist;
                  bestPeripheralOrdinal = ord;
               }
            }
         }

         if (bestDoorOrdinal >= 0) {
            return bestDoorOrdinal;
         } else {
            int clampedPref = Math.floorMod(preferredOrdinal, order.size());
            TownResidentsData.Stop prefStop = stops.get(order.get(clampedPref));
            double prefDist = minHorizontalDistance(stopCenter(prefStop), playerPositions);
            if (prefDist <= 56.0 && prefDist >= (prefStop.hasDoor() ? 5.0 : 18.0)) {
               return clampedPref;
            } else {
               return bestPeripheralOrdinal >= 0 ? bestPeripheralOrdinal : farthestInRangeOrdinal;
            }
         }
      } else {
         return -1;
      }
   }

   public static Vec3 stopCenter(TownResidentsData.Stop stop) {
      BlockPos pos = stop.at();
      return new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
   }

   public static boolean townNearPlayers(TownResidentsData.Town town, List<Vec3> playerPositions) {
      double pad = 80.0;
      TownResidentsData.Bounds b = town.bounds();

      for (Vec3 p : playerPositions) {
         if (p.x >= b.minX() - pad && p.x <= b.maxX() + pad && p.z >= b.minZ() - pad && p.z <= b.maxZ() + pad) {
            return true;
         }
      }

      return false;
   }

   public static boolean visibleToViewer(String townId, Vec3 residentPos, Vec3 viewerPos, boolean viewerEvacuatingSaussy) {
      return "saussy".equals(townId) && viewerEvacuatingSaussy ? false : residentPos.distanceToSqr(viewerPos) <= 5184.0;
   }

   public static boolean evacuatingSaussy(@Nullable String configuredQuestId, @Nullable String configuredStepId, @Nullable String viewerActiveStepId) {
      return configuredQuestId != null && configuredStepId != null && Objects.equals(configuredStepId, viewerActiveStepId);
   }

   public static boolean canStartPairChat(Vec3 a, Vec3 b, boolean aBusy, boolean bBusy) {
      if (!aBusy && !bBusy) {
         if (Math.abs(a.y - b.y) > 1.6) {
            return false;
         } else {
            double dx = b.x - a.x;
            double dz = b.z - a.z;
            double dSq = dx * dx + dz * dz;
            return dSq >= 0.6400000000000001 && dSq <= 12.96;
         }
      } else {
         return false;
      }
   }

   public static int chatDurationTicks(String slotA, String slotB, long gameTime) {
      int seed = Math.floorMod(fnv1a(slotA + "|" + slotB) + (int)gameTime, Integer.MAX_VALUE);
      return 80 + seed % 41;
   }

   public static boolean firstSpeakerIsA(String slotA, String slotB, long gameTime) {
      return (fnv1a(slotA + "|" + slotB) + (int)gameTime & 1) == 0;
   }

   public static List<TownResidentRules.Slot> scheduledSlots(TownResidentsData.Town town, int hour) {
      int cap = Math.max(0, town.ambientTargetCount());
      if (cap != 0 && !"night".equals(periodForHour(hour))) {
         List<TownResidentRules.Slot> slots = new ArrayList<>(cap);

         for (TownResidentsData.Route route : town.routes()) {
            if (slots.size() >= cap) {
               break;
            }

            if (!route.stops().isEmpty() && scheduled(route.periods(), hour)) {
               int roleIdx = route.roles().isEmpty() ? 0 : Math.floorMod(fnv1a(route.id()), route.roles().size());
               String role = route.roles().isEmpty() ? "villager" : route.roles().get(roleIdx);
               slots.add(new TownResidentRules.Slot(route.id(), town.id(), role, route, null));
            }
         }

         if (slots.isEmpty()) {
            for (TownResidentsData.Place place : town.places()) {
               if (slots.size() >= cap) {
                  break;
               }

               if (scheduled(place.periods(), hour)) {
                  slots.add(new TownResidentRules.Slot(place.id(), town.id(), place.role(), null, place));
               }
            }
         }

         return List.copyOf(slots);
      } else {
         return List.of();
      }
   }

   public static boolean clearOfSpeakers(Vec3 candidate, List<Vec3> speakerPositions, double exclusionRadius) {
      double minDist = Math.max(3.0, exclusionRadius);
      double minSq = minDist * minDist;

      for (Vec3 speaker : speakerPositions) {
         if (candidate.distanceToSqr(speaker) < minSq) {
            return false;
         }
      }

      return true;
   }

   public static String lookFor(String townId, String slotId, String role) {
      boolean guard = switch (role) {
         case "magic_knight", "royal_guard", "guard", "watch" -> true;
         default -> false;
      };
      return guard && !"hage".equals(townId) ? "knight" : ResidentLooks.lookFor(townId, slotId, role);
   }

   public static double walkBlocksPerSecond(double exportedSpeed) {
      double clamped = Math.clamp(Double.isFinite(exportedSpeed) ? exportedSpeed : 0.42, 0.3, 0.65);
      return Math.clamp(1.328 + (clamped - 0.42) * 2.2, 1.06, 1.6);
   }

   public static boolean isRunningPace(@Nullable String pace) {
      return "jog".equals(pace) || "sprint".equals(pace);
   }

   public static double paceBlocksPerSecond(double exportedSpeed, @Nullable String pace) {
      double clamped = Math.clamp(Double.isFinite(exportedSpeed) ? exportedSpeed : 0.42, 0.3, 0.65);
      if ("sprint".equals(pace)) {
         return Math.clamp(6.25 + (clamped - 0.48) * 1.2, 6.05, 6.48);
      } else {
         return "jog".equals(pace) ? Math.clamp(3.52 + (clamped - 0.46) * 1.2, 3.38, 3.68) : walkBlocksPerSecond(clamped);
      }
   }

   public static int chooseMoveTakeIndex(
      double smoothedSpeed, double[] takeSpeeds, int currentIdx, double secondsSinceChange, @Nullable String authoritativeGait
   ) {
      if (takeSpeeds != null && takeSpeeds.length != 0) {
         int last = takeSpeeds.length - 1;
         int targetFromGait = gaitTakeIndex(authoritativeGait, last);
         if (targetFromGait >= 0) {
            if (currentIdx >= 0 && currentIdx <= last && targetFromGait != currentIdx) {
               return secondsSinceChange >= 1.25 ? targetFromGait : currentIdx;
            } else {
               return targetFromGait;
            }
         } else {
            double speed = Math.max(1.0E-4, Double.isFinite(smoothedSpeed) ? smoothedSpeed : takeSpeeds[0]);
            int bestIdx = 0;
            double bestErr = Math.abs(Math.log(speed / Math.max(1.0E-4, takeSpeeds[0])));

            for (int i = 1; i < takeSpeeds.length; i++) {
               double err = Math.abs(Math.log(speed / Math.max(1.0E-4, takeSpeeds[i])));
               if (err < bestErr) {
                  bestErr = err;
                  bestIdx = i;
               }
            }

            if (currentIdx < 0 || currentIdx > last || bestIdx == currentIdx) {
               return bestIdx;
            } else if (!(secondsSinceChange >= 1.25)) {
               return currentIdx;
            } else {
               double currentErr = Math.abs(Math.log(speed / Math.max(1.0E-4, takeSpeeds[currentIdx])));
               return bestErr + 0.3 < currentErr ? bestIdx : currentIdx;
            }
         }
      } else {
         return 0;
      }
   }

   public static double smoothClientSpeed(double prevSpeed, double rawSpeed, int consecutiveLowTicks) {
      double prev = Double.isFinite(prevSpeed) ? Math.max(0.0, prevSpeed) : 0.0;
      double raw = Double.isFinite(rawSpeed) ? Math.max(0.0, rawSpeed) : 0.0;
      if (consecutiveLowTicks >= 3) {
         return raw;
      } else {
         double alpha = consecutiveLowTicks == 2 ? 0.65 : 0.25;
         return prev + (raw - prev) * alpha;
      }
   }

   private static int gaitTakeIndex(@Nullable String gait, int maxIdx) {
      if ("walk".equals(gait)) {
         return 0;
      } else if ("jog".equals(gait)) {
         return Math.min(1, maxIdx);
      } else {
         return "sprint".equals(gait) ? Math.min(2, maxIdx) : -1;
      }
   }

   public record Slot(String id, String townId, String role, @Nullable TownResidentsData.Route route, @Nullable TownResidentsData.Place place) {
      public Vec3 anchor() {
         if (this.route != null) {
            TownResidentsData.Sequence firstSeq = this.route.effectiveSequences().getFirst();
            BlockPos pos = firstSeq.waypoints().getFirst().at();
            return new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
         } else {
            BlockPos pos = Objects.requireNonNull(this.place).at();
            return new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
         }
      }
   }
}
