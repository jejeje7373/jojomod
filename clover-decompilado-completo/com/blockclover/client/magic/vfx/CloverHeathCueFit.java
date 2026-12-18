package com.blockclover.client.magic.vfx;

import com.blockclover.magic.CloverHeathGeometry;
import com.blockclover.magic.CloverMoveDef;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

final class CloverHeathCueFit {
   private CloverHeathCueFit() {
   }

   static CloverMoveDef forMove(CloverMoveDef def) {
      if (!"heath_heavenly_ice_fang".equals(def.id()) && !"heath_ground_freeze".equals(def.id())) {
         return def;
      } else {
         JsonObject cueDef = def.json().deepCopy();

         for (JsonElement entry : cueDef.getAsJsonArray("layers")) {
            JsonObject layer = entry.getAsJsonObject();
            String var5 = layer.get("id").getAsString();
            switch (var5) {
               case "guard_gleam":
               case "guard_chips":
                  layer.getAsJsonArray("offset").set(0, new JsonPrimitive(0.78));
                  if ("model".equals(layer.get("kind").getAsString())) {
                     layer.addProperty("scale", 0.18);
                  }
                  break;
               case "guard_gleam_fp":
                  layer.addProperty("scale", 0.5);
                  break;
               case "ledger_pip":
               case "ledger_motes":
               case "ledger_chips":
                  JsonArray offset = layer.getAsJsonArray("offset");
                  double[] tip = CloverHeathGeometry.DATA.fangTip();
                  double height = Math.clamp(offset.get(1).getAsDouble() / tip[1], 0.0, 1.0);
                  JsonArray onShaft = new JsonArray();
                  onShaft.add(offset.get(0).getAsDouble() + tip[0] * height);
                  onShaft.add(offset.get(1));
                  onShaft.add(tip[2] * height + CloverHeathGeometry.DATA.fangRadius() * (1.0 - height));
                  layer.add("offset", onShaft);
            }
         }

         return CloverMoveDef.parse(cueDef);
      }
   }
}
