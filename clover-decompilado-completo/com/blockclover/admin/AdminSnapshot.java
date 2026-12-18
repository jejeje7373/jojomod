package com.blockclover.admin;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record AdminSnapshot(
   long now,
   List<AdminSnapshot.Player> players,
   List<AdminSnapshot.Stage> story,
   List<AdminSnapshot.Cell> cells,
   Map<String, Long> causes,
   List<AdminSnapshot.Retention> retention,
   Map<String, Long> counters
) {
   public record Cell(String dimension, int x, int z, String area, long deaths) {
   }

   public record Death(long at, String cause, String dimension, int x, int y, int z, String area, String step) {
   }

   public record Player(
      UUID id,
      String name,
      boolean online,
      boolean afk,
      long firstSeen,
      long lastSeen,
      long sessions,
      long total,
      long active,
      int level,
      String race,
      String status,
      String book,
      String step,
      String quitStep,
      String area,
      long deaths,
      Map<Integer, Long> levels,
      Map<String, Long> steps,
      List<AdminSnapshot.Session> recentSessions,
      List<AdminSnapshot.Death> recentDeaths,
      Map<String, Long> counters
   ) {
   }

   public record Retention(int day, int eligible, int returned) {
   }

   public record Session(long start, long end, long active, String step) {
   }

   public record Stage(
      String key, String title, String objective, int order, int reached, int completed, int here, int away, long completedActive, long hereActive, long deaths
   ) {
   }
}
