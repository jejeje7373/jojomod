package com.blockclover.npc;

import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.AppearanceCatalog.Field;
import com.blockclover.worldgen.TownResidentsData;
import com.blockclover.worldgen.TownResidentsData.Town;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

public final class ResidentLooks {
   public static final String RESOURCE = "/blockclover/resident_looks.json";
   private static final Map<String, Map<String, String>> BY_TOWN = new ConcurrentHashMap<>();
   private static final Map<String, NpcLooks.Look> RESOLVED = new ConcurrentHashMap<>();

   private ResidentLooks() {
   }

   public static ResidentLookRules.Data data() {
      return ResidentLooks.Holder.DATA;
   }

   public static String lookFor(String townId, String slotId, String role) {
      String id = BY_TOWN.computeIfAbsent(townId, ResidentLooks::assign).get(slotId);
      if (id != null) {
         return id;
      } else {
         List<ResidentLookRules.Picked> alone = ResidentLookRules.pickTown(data(), townId, List.of(new ResidentLookRules.Slot(slotId, role)));
         return ResidentLookRules.lookId(alone.getFirst().look());
      }
   }

   private static Map<String, String> assign(String townId) {
      Map<String, String> ids = new HashMap<>();
      Town town = TownResidentsData.load().town(townId);
      if (town != null) {
         for (ResidentLookRules.Picked p : ResidentLookRules.pickTown(data(), townId, ResidentLookRules.townSlots(town))) {
            ids.put(p.id(), ResidentLookRules.lookId(p.look()));
         }
      }

      return Map.copyOf(ids);
   }

   public static boolean isResident(String id) {
      return id.startsWith("resident:");
   }

   @Nullable
   public static NpcLooks.Look look(String id) {
      if (!isResident(id)) {
         return null;
      } else {
         NpcLooks.Look cached = RESOLVED.get(id);
         if (cached != null) {
            return cached;
         } else {
            NpcLooks.Look look = resolve(id);
            if (look != null) {
               RESOLVED.put(id, look);
            }

            return look;
         }
      }
   }

   @Nullable
   private static NpcLooks.Look resolve(String id) {
      String[] values = id.substring("resident:".length()).split(",", -1);
      if (values.length != ResidentLookRules.FIELDS.size()) {
         return null;
      } else {
         AppearanceCatalog catalog = AppearanceCatalog.get();
         CloverAppearance look = catalog.portraits().get("commoner");
         float scale = 1.0F;

         for (int i = 0; i < values.length; i++) {
            String field = ResidentLookRules.FIELDS.get(i);
            if (field.equals("scale")) {
               try {
                  scale = Math.clamp((long)Integer.parseInt(values[i]), 40, 130) / 100.0F;
               } catch (NumberFormatException var8) {
                  return null;
               }
            } else {
               Field f = catalog.field(field);
               if (f == null || !f.hasOption(values[i])) {
                  return null;
               }

               look = look.with(field, values[i]);
            }
         }

         return new NpcLooks.Look(look, scale);
      }
   }

   private static ResidentLookRules.Data load() {
      try {
         ResidentLookRules.Data var1;
         try (InputStream in = ResidentLooks.class.getResourceAsStream("/blockclover/resident_looks.json")) {
            if (in == null) {
               throw new IllegalStateException("Missing /blockclover/resident_looks.json");
            }

            var1 = ResidentLookRules.parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
         }

         return var1;
      } catch (IOException var5) {
         throw new IllegalStateException("Cannot read /blockclover/resident_looks.json", var5);
      }
   }

   private static final class Holder {
      static final ResidentLookRules.Data DATA = ResidentLooks.load();
   }
}
