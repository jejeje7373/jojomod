package com.blockclover.npc;

import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CloverAppearance;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

public final class NpcLooks {
   public static final String RESOURCE = "/blockclover/npc_looks.json";

   private NpcLooks() {
   }

   public static List<String> npcIds() {
      return List.copyOf(NpcLooks.Holder.LOOKS.keySet());
   }

   public static boolean has(String id) {
      return NpcLooks.Holder.LOOKS.containsKey(id) || AppearanceCatalog.get().portraits().containsKey(id) || ResidentLooks.look(id) != null;
   }

   public static NpcLooks.Look get(String id) {
      NpcLooks.Look look = NpcLooks.Holder.LOOKS.get(id);
      if (look != null) {
         return look;
      } else {
         NpcLooks.Look resident = ResidentLooks.look(id);
         if (resident != null) {
            return resident;
         } else {
            Map<String, CloverAppearance> portraits = AppearanceCatalog.get().portraits();
            CloverAppearance portrait = portraits.get(id);
            return new NpcLooks.Look(portrait == null ? portraits.get("commoner") : portrait, 1.0F);
         }
      }
   }

   private static Map<String, NpcLooks.Look> load() {
      try {
         Map var3;
         try (InputStream in = NpcLooks.class.getResourceAsStream("/blockclover/npc_looks.json")) {
            if (in == null) {
               throw new IllegalStateException("Missing /blockclover/npc_looks.json");
            }

            JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            Map<String, NpcLooks.Look> looks = new LinkedHashMap<>();
            json.getAsJsonObject("looks")
               .entrySet()
               .forEach(entry -> looks.put((String)entry.getKey(), parse((String)entry.getKey(), ((JsonElement)entry.getValue()).getAsJsonObject())));
            var3 = Collections.unmodifiableMap(looks);
         }

         return var3;
      } catch (IOException var6) {
         throw new IllegalStateException("Cannot read /blockclover/npc_looks.json", var6);
      }
   }

   private static NpcLooks.Look parse(String id, JsonObject json) {
      AppearanceCatalog catalog = AppearanceCatalog.get();
      CloverAppearance look = catalog.portraits().get(json.get("portrait").getAsString());
      if (look == null) {
         throw new IllegalStateException("/blockclover/npc_looks.json: " + id + " names an unknown portrait");
      } else {
         float scale = 1.0F;

         for (Entry<String, JsonElement> entry : json.entrySet()) {
            String field = entry.getKey();
            if (field.equals("scale")) {
               scale = entry.getValue().getAsFloat();
            } else if (!field.equals("portrait")) {
               String option = entry.getValue().getAsString();
               if (catalog.field(field) == null || !catalog.field(field).hasOption(option)) {
                  throw new IllegalStateException("/blockclover/npc_looks.json: " + id + " has no option " + field + " = " + option);
               }

               look = look.with(field, option);
            }
         }

         return new NpcLooks.Look(look, scale);
      }
   }

   private static final class Holder {
      static final Map<String, NpcLooks.Look> LOOKS = NpcLooks.load();
   }

   public record Look(CloverAppearance appearance, float scale) {
   }
}
