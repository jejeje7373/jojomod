package com.blockclover.admin;

import java.util.List;

public record AdminPage(
   int page,
   int index,
   int pages,
   String query,
   int sort,
   boolean descending,
   int matches,
   AdminPage.Summary summary,
   List<AdminPage.Level> levels,
   long peak,
   long slow,
   AdminSnapshot data,
   boolean economy
) {
   public record Level(int level, int current, int reached, long average) {
   }

   public record Summary(int online, int afk, int total, long sessions, long play, long active, long deaths) {
   }
}
