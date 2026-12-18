package com.blockclover.release;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

public record ReleaseRoadmap(List<ReleaseRoadmap.Stage> stages) {
   public static final int MAX_AREAS = 128;
   public static final ReleaseRoadmap DEFAULT = bundled();

   public ReleaseRoadmap(List<ReleaseRoadmap.Stage> stages) {
      stages = List.copyOf(stages);
      if (!stages.isEmpty() && "hage".equals(stages.getFirst().id)) {
         HashSet<String> ids = new HashSet<>();
         HashSet<String> selectors = new HashSet<>();
         int count = 0;

         for (ReleaseRoadmap.Stage stage : stages) {
            if (!ids.add(stage.id)) {
               throw new IllegalArgumentException("Duplicate stage " + stage.id);
            }

            count += stage.areas.size();

            for (String selector : stage.quests) {
               if (selector.isBlank() || !selectors.add(selector)) {
                  throw new IllegalArgumentException("Invalid quest selector " + selector);
               }
            }
         }

         if (count > 128) {
            throw new IllegalArgumentException("Too many release areas");
         } else {
            this.stages = stages;
         }
      } else {
         throw new IllegalArgumentException("The first release must be Hage");
      }
   }

   private static ReleaseRoadmap bundled() {
      InputStream stream = ReleaseRoadmap.class.getResourceAsStream("/data/blockclover/release/roadmap.json");

      try {
         ReleaseRoadmap var2;
         try (InputStreamReader reader = new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8)) {
            var2 = read(reader);
         }

         return var2;
      } catch (IOException var6) {
         throw new IllegalStateException("Cannot read the bundled release roadmap", var6);
      }
   }

   static ReleaseRoadmap read(Reader reader) {
      return Objects.requireNonNull((ReleaseRoadmap)new Gson().fromJson(reader, ReleaseRoadmap.class));
   }

   public int resolve(String id) {
      for (int i = 0; i < this.stages.size(); i++) {
         if (this.stages.get(i).id.equals(id)) {
            return i + 1;
         }
      }

      return 1;
   }

   public int required(String questId) {
      int best = 0;
      int required = Integer.MAX_VALUE;

      for (int i = 0; i < this.stages.size(); i++) {
         for (String selector : this.stages.get(i).quests) {
            if (selector.length() > best && (selector.endsWith("/") ? questId.startsWith(selector) : questId.equals(selector))) {
               required = i + 1;
               best = selector.length();
            }
         }
      }

      return required;
   }

   public List<ReleaseRoadmap.Area> areas(int stage) {
      ArrayList<ReleaseRoadmap.Area> areas = new ArrayList<>();

      for (int i = 0; i < Math.min(stage, this.stages.size()); i++) {
         areas.addAll(this.stages.get(i).areas);
      }

      return List.copyOf(areas);
   }

   public static boolean contains(List<ReleaseRoadmap.Area> areas, double x, double z) {
      for (int i = 0; i < areas.size(); i++) {
         if (areas.get(i).contains(x, z)) {
            return true;
         }
      }

      return false;
   }

   public static boolean covers(List<ReleaseRoadmap.Area> areas, double x0, double z0, double x1, double z1) {
      if (x0 < x1 && z0 < z1) {
         for (int i = 0; i < areas.size(); i++) {
            if (areas.get(i).contains(x0, z0, x1, z1)) {
               return true;
            }
         }

         if (areas.size() < 2) {
            return false;
         } else {
            while (x0 < x1) {
               double nextX = x1;
               double covered = z0;

               while (covered < z1) {
                  double end = covered;

                  for (int ix = 0; ix < areas.size(); ix++) {
                     ReleaseRoadmap.Area area = areas.get(ix);
                     if (x0 >= area.west && x0 < area.east && covered >= area.north && covered < area.south) {
                        end = Math.max(end, (double)area.south);
                        nextX = Math.min(nextX, (double)area.east);
                     }
                  }

                  if (end == covered) {
                     return false;
                  }

                  covered = end;
               }

               x0 = nextX;
            }

            return true;
         }
      } else {
         return false;
      }
   }

   public record Area(int west, int north, int east, int south) {
      public Area(int west, int north, int east, int south) {
         if (west < east && north < south) {
            this.west = west;
            this.north = north;
            this.east = east;
            this.south = south;
         } else {
            throw new IllegalArgumentException("Empty release area");
         }
      }

      public boolean contains(double x, double z) {
         return x >= this.west && x < this.east && z >= this.north && z < this.south;
      }

      public boolean contains(double x0, double z0, double x1, double z1) {
         return x0 >= this.west && x1 <= this.east && z0 >= this.north && z1 <= this.south;
      }
   }

   public record Stage(String id, List<ReleaseRoadmap.Area> areas, List<String> quests, String notice) {
      public Stage(String id, List<ReleaseRoadmap.Area> areas, List<String> quests, String notice) {
         areas = List.copyOf(areas);
         quests = List.copyOf(quests);
         if (!id.isBlank() && !areas.isEmpty() && !notice.isBlank()) {
            this.id = id;
            this.areas = areas;
            this.quests = quests;
            this.notice = notice;
         } else {
            throw new IllegalArgumentException("Incomplete release stage");
         }
      }
   }
}
