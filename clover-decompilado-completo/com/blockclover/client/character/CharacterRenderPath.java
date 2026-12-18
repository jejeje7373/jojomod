package com.blockclover.client.character;

import com.blockclover.BlockClover;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

public enum CharacterRenderPath {
   OLD(false, false),
   DEPTH(false, true),
   PACKED(true, false),
   NEW(true, true);

   public static final CharacterRenderPath DEFAULT = NEW;
   private static volatile CharacterRenderPath current = fromEnvironment();
   public final boolean packed;
   public final boolean batchedDepth;

   private CharacterRenderPath(boolean packed, boolean batchedDepth) {
      this.packed = packed;
      this.batchedDepth = batchedDepth;
   }

   public static CharacterRenderPath get() {
      return current;
   }

   public static void set(CharacterRenderPath path) {
      if (path != current) {
         current = path;
         BlockClover.LOGGER.info("Character render path: {}", path.id());
      }
   }

   public String id() {
      return this.name().toLowerCase(Locale.ROOT);
   }

   @Nullable
   public static CharacterRenderPath parse(@Nullable String id) {
      if (id == null) {
         return null;
      } else {
         String key = id.trim().toLowerCase(Locale.ROOT);

         for (CharacterRenderPath path : values()) {
            if (path.id().equals(key)) {
               return path;
            }
         }

         return null;
      }
   }

   private static CharacterRenderPath fromEnvironment() {
      CharacterRenderPath chosen = parse(System.getProperty("blockclover.characterPath"));
      if (chosen == null) {
         chosen = parse(System.getenv("CLOVER_CHARACTER_PATH"));
      }

      return chosen == null ? DEFAULT : chosen;
   }
}
