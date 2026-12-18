package com.blockclover.client.worldevent;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.worldevent.EventPropMark;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Objects;
import java.util.Map.Entry;

final class EventPropPaint {
   static final int SIZE = 16;

   private EventPropPaint() {
   }

   static CloverTexelSurface atlas() {
      try {
         CloverTexelSurface var16;
         try (InputStreamReader in = new InputStreamReader(
               Objects.requireNonNull(EventPropPaint.class.getResourceAsStream("/assets/blockclover/world_event/prop_marks.json")), StandardCharsets.UTF_8
            )) {
            JsonObject sprites = JsonParser.parseReader(in).getAsJsonObject();
            HashMap<Character, Integer> palette = new HashMap<>();

            for (Entry<String, JsonElement> tone : sprites.getAsJsonObject("palette").entrySet()) {
               palette.put(tone.getKey().charAt(0), Integer.parseInt(tone.getValue().getAsString(), 16));
            }

            CloverTexelSurface sheet = new CloverTexelSurface(EventPropMark.values().length * 16, 16);

            for (EventPropMark mark : EventPropMark.values()) {
               if (mark != EventPropMark.NONE) {
                  String[] rows = new String[16];
                  JsonArray sprite = sprites.getAsJsonArray(mark.name().toLowerCase(Locale.ROOT));

                  for (int i = 0; i < 16; i++) {
                     rows[i] = sprite.get(i).getAsString();
                  }

                  sheet.sprite(mark.ordinal() * 16, 0, rows, palette);
               }
            }

            var16 = sheet;
         }

         return var16;
      } catch (IOException var13) {
         throw new UncheckedIOException(var13);
      }
   }
}
