package com.blockclover.client.character;

import com.blockclover.BlockClover;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

public enum CharacterRenderMode {
   VANILLA(false, false, false),
   FULL(true, false, false),
   FULL_OUTLINE(true, true, false),
   LOD(true, true, true);

   public static final CharacterRenderMode DEFAULT = LOD;
   private static volatile CharacterRenderMode current = fromEnvironment();
   public final boolean draws;
   public final boolean outline;
   public final boolean lod;

   private CharacterRenderMode(boolean draws, boolean outline, boolean lod) {
      this.draws = draws;
      this.outline = outline;
      this.lod = lod;
   }

   public static CharacterRenderMode get() {
      return current;
   }

   public static void set(CharacterRenderMode mode) {
      if (mode != current) {
         current = mode;
         BlockClover.LOGGER.info("Character renderer mode: {}", mode.id());
      }
   }

   public String id() {
      return this.name().toLowerCase(Locale.ROOT);
   }

   @Nullable
   public static CharacterRenderMode parse(@Nullable String id) {
      if (id == null) {
         return null;
      } else {
         String key = id.trim().toLowerCase(Locale.ROOT);
         if (!key.equals("off") && !key.equals("false")) {
            if (!key.equals("on") && !key.equals("true")) {
               for (CharacterRenderMode mode : values()) {
                  if (mode.id().equals(key)) {
                     return mode;
                  }
               }

               return null;
            } else {
               return DEFAULT;
            }
         } else {
            return VANILLA;
         }
      }
   }

   private static CharacterRenderMode fromEnvironment() {
      CharacterRenderMode chosen = parse(System.getProperty("blockclover.characterRenderer"));
      if (chosen == null) {
         chosen = parse(System.getenv("CLOVER_CHARACTER_RENDERER"));
      }

      if (chosen == null) {
         String bench = System.getenv("CLOVER_BENCH_LABEL");
         if (bench != null && bench.trim().toLowerCase(Locale.ROOT).startsWith("vanilla")) {
            chosen = VANILLA;
         }
      }

      return chosen == null ? DEFAULT : chosen;
   }
}
