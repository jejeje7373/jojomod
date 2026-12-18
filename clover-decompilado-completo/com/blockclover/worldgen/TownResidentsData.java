package com.blockclover.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import org.jspecify.annotations.Nullable;

public final class TownResidentsData {
   public static final String RESOURCE = "/data/blockclover/world/town_residents.json";
   @Nullable
   private static volatile TownResidentsData cached;
   public final int version;
   public final double exclusionRadius;
   public final List<TownResidentsData.Town> towns;
   private final Map<String, TownResidentsData.Town> byId;

   private TownResidentsData(int version, double exclusionRadius, List<TownResidentsData.Town> towns) {
      this.version = version;
      this.exclusionRadius = exclusionRadius;
      this.towns = List.copyOf(towns);
      Map<String, TownResidentsData.Town> map = new LinkedHashMap<>();

      for (TownResidentsData.Town t : towns) {
         map.put(t.id(), t);
      }

      this.byId = Collections.unmodifiableMap(map);
   }

   public static TownResidentsData load() {
      TownResidentsData data = cached;
      if (data != null) {
         return data;
      } else {
         synchronized (TownResidentsData.class) {
            if (cached != null) {
               return cached;
            } else {
               cached = parseResource();
               return cached;
            }
         }
      }
   }

   @Nullable
   public TownResidentsData.Town town(String id) {
      return this.byId.get(id);
   }

   @Nullable
   public TownResidentsData.Town townContaining(double x, double z) {
      for (TownResidentsData.Town t : this.towns) {
         if (t.bounds().contains(x, z)) {
            return t;
         }
      }

      return null;
   }

   private static TownResidentsData parseResource() {
      try {
         TownResidentsData var28;
         try (
            InputStream stream = Objects.requireNonNull(
               TownResidentsData.class.getResourceAsStream("/data/blockclover/world/town_residents.json"),
               "Missing resource /data/blockclover/world/town_residents.json"
            );
            InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
         ) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            int version = root.get("version").getAsInt();
            double exclusionRadius = root.get("exclusionRadius").getAsDouble();
            List<TownResidentsData.Town> towns = new ArrayList<>();

            for (JsonElement te : root.getAsJsonArray("towns")) {
               JsonObject to = te.getAsJsonObject();
               JsonObject bo = to.getAsJsonObject("bounds");
               TownResidentsData.Bounds bounds = new TownResidentsData.Bounds(
                  bo.get("minX").getAsInt(), bo.get("maxX").getAsInt(), bo.get("minZ").getAsInt(), bo.get("maxZ").getAsInt()
               );
               List<TownResidentsData.Place> places = new ArrayList<>();

               for (JsonElement pe : to.getAsJsonArray("places")) {
                  JsonObject po = pe.getAsJsonObject();
                  places.add(
                     new TownResidentsData.Place(
                        po.get("id").getAsString(),
                        po.get("kind").getAsString(),
                        po.get("role").getAsString(),
                        parsePos(po.getAsJsonArray("at")),
                        po.get("yaw").getAsInt(),
                        parseStrings(po.getAsJsonArray("periods"))
                     )
                  );
               }

               List<TownResidentsData.Route> routes = new ArrayList<>();

               for (JsonElement re : to.getAsJsonArray("routes")) {
                  JsonObject ro = re.getAsJsonObject();
                  List<TownResidentsData.Stop> stops = parseStops(ro.getAsJsonArray("stops"));
                  List<TownResidentsData.Sequence> sequences = new ArrayList<>();
                  if (ro.has("sequences") && ro.get("sequences").isJsonArray()) {
                     for (JsonElement sqe : ro.getAsJsonArray("sequences")) {
                        JsonObject sqo = sqe.getAsJsonObject();
                        List<TownResidentsData.Stop> waypoints = parseStops(sqo.getAsJsonArray("waypoints"));
                        if (!waypoints.isEmpty()) {
                           sequences.add(
                              new TownResidentsData.Sequence(
                                 sqo.get("id").getAsString(), sqo.get("kind").getAsString(), parseStrings(sqo.getAsJsonArray("periods")), waypoints
                              )
                           );
                        }
                     }
                  }

                  String carryProp = ro.has("carryProp") && !ro.get("carryProp").isJsonNull() ? ro.get("carryProp").getAsString() : "";
                  boolean choreWorker = ro.has("choreWorker") && ro.get("choreWorker").getAsBoolean();
                  routes.add(
                     new TownResidentsData.Route(
                        ro.get("id").getAsString(),
                        ro.get("kind").getAsString(),
                        parseStrings(ro.getAsJsonArray("roles")),
                        parseStrings(ro.getAsJsonArray("periods")),
                        ro.get("speed").getAsDouble(),
                        stops,
                        List.copyOf(sequences),
                        carryProp,
                        choreWorker
                     )
                  );
               }

               towns.add(
                  new TownResidentsData.Town(
                     to.get("id").getAsString(),
                     to.get("name").getAsString(),
                     parsePos(to.getAsJsonArray("center")),
                     bounds,
                     to.get("ambientTargetCount").getAsInt(),
                     List.copyOf(places),
                     List.copyOf(routes)
                  )
               );
            }

            var28 = new TownResidentsData(version, exclusionRadius, towns);
         }

         return var28;
      } catch (IOException var27) {
         throw new UncheckedIOException("Failed to load /data/blockclover/world/town_residents.json", var27);
      }
   }

   private static List<TownResidentsData.Stop> parseStops(JsonArray arr) {
      List<TownResidentsData.Stop> stops = new ArrayList<>(arr.size());

      for (JsonElement se : arr) {
         JsonObject so = se.getAsJsonObject();
         BlockPos doorPos = so.has("doorPos") && so.get("doorPos").isJsonArray() ? parsePos(so.getAsJsonArray("doorPos")) : null;
         String chore = so.has("chore") && !so.get("chore").isJsonNull() ? so.get("chore").getAsString() : "";
         String prop = so.has("prop") && !so.get("prop").isJsonNull() ? so.get("prop").getAsString() : "";
         String pace = so.has("pace") && !so.get("pace").isJsonNull() ? so.get("pace").getAsString() : "walk";
         stops.add(
            new TownResidentsData.Stop(parsePos(so.getAsJsonArray("at")), so.get("dwellTicks").getAsInt(), so.get("yaw").getAsInt(), doorPos, chore, prop, pace)
         );
      }

      return List.copyOf(stops);
   }

   private static BlockPos parsePos(JsonArray arr) {
      return new BlockPos(arr.get(0).getAsInt(), arr.get(1).getAsInt(), arr.get(2).getAsInt());
   }

   private static List<String> parseStrings(JsonArray arr) {
      List<String> list = new ArrayList<>(arr.size());

      for (JsonElement e : arr) {
         list.add(e.getAsString());
      }

      return List.copyOf(list);
   }

   public record Bounds(int minX, int maxX, int minZ, int maxZ) {
      public boolean contains(double x, double z) {
         return x >= this.minX && x <= this.maxX && z >= this.minZ && z <= this.maxZ;
      }
   }

   public record Place(String id, String kind, String role, BlockPos at, int yaw, List<String> periods) {
   }

   public record Route(
      String id,
      String kind,
      List<String> roles,
      List<String> periods,
      double speed,
      List<TownResidentsData.Stop> stops,
      List<TownResidentsData.Sequence> sequences,
      String carryProp,
      boolean choreWorker
   ) {
      public Route(String id, String kind, List<String> roles, List<String> periods, double speed, List<TownResidentsData.Stop> stops) {
         this(id, kind, roles, periods, speed, stops, List.of(), "", false);
      }

      public Route(
         String id,
         String kind,
         List<String> roles,
         List<String> periods,
         double speed,
         List<TownResidentsData.Stop> stops,
         List<TownResidentsData.Sequence> sequences
      ) {
         this(id, kind, roles, periods, speed, stops, sequences, "", false);
      }

      public boolean isLoop() {
         return "loop".equals(this.kind);
      }

      public List<TownResidentsData.Sequence> effectiveSequences() {
         return !this.sequences.isEmpty() ? this.sequences : List.of(new TownResidentsData.Sequence("default", this.kind, this.periods, this.stops));
      }
   }

   public record Sequence(String id, String kind, List<String> periods, List<TownResidentsData.Stop> waypoints) {
      public boolean isLoop() {
         return "loop".equals(this.kind);
      }
   }

   public record Stop(BlockPos at, int dwellTicks, int yaw, @Nullable BlockPos doorPos, String chore, String prop, String pace) {
      public Stop(BlockPos at, int dwellTicks, int yaw) {
         this(at, dwellTicks, yaw, null, "", "", "walk");
      }

      public Stop(BlockPos at, int dwellTicks, int yaw, @Nullable BlockPos doorPos, String chore, String prop) {
         this(at, dwellTicks, yaw, doorPos, chore, prop, "walk");
      }

      public boolean hasDoor() {
         return this.doorPos != null;
      }
   }

   public record Town(
      String id,
      String name,
      BlockPos center,
      TownResidentsData.Bounds bounds,
      int ambientTargetCount,
      List<TownResidentsData.Place> places,
      List<TownResidentsData.Route> routes
   ) {
   }
}
