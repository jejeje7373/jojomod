package com.jojo.mod.mob.lore;

import java.util.Locale;
import javax.annotation.Nullable;

/**
 * The 12 narrative archetypes for Steel Ball Run village inhabitants.
 */
public enum NarrativeArchetype {
   INOCENTE,
   HOMBRE_CORRIENTE,
   HEROE,
   CUIDADOR,
   EXPLORADOR,
   REBELDE,
   AMANTE,
   CREADOR,
   BUFON,
   SABIO,
   MAGO,
   GOBERNANTE;

   public boolean isCombative() {
      return this == HEROE || this == REBELDE || this == GOBERNANTE;
   }

   public boolean isFriendlyDominoTone() {
      return this == INOCENTE || this == HOMBRE_CORRIENTE || this == AMANTE || this == CUIDADOR;
   }

   public boolean isReservedDominoTone() {
      return this == SABIO || this == CREADOR || this == EXPLORADOR || this == GOBERNANTE;
   }

   public boolean isProtectiveDominoTone() {
      return this == CUIDADOR || this == GOBERNANTE || this == HEROE || this == REBELDE;
   }

   public boolean isHurtDominoTone() {
      return this == INOCENTE || this == HOMBRE_CORRIENTE || this == AMANTE || this == BUFON;
   }

   public static NarrativeArchetype fromHabitantArchetype(@Nullable HabitantArchetype arch, long seed) {
      if (arch == null) {
         return bySeed(seed);
      }
      return switch (arch) {
         case IDEALISTA, HERALDO_DEVOTO -> INOCENTE;
         case ANFITRION_GENEROSO, REFUGIO_DEL_VIAJERO -> Math.floorMod(seed, 2) == 0 ? HOMBRE_CORRIENTE : AMANTE;
         case GUARDIAN_COMPASIVO, SANADOR_ABNEGADO -> CUIDADOR;
         case GUARDIAN_ESTOICO -> Math.floorMod(seed, 2) == 0 ? HEROE : GOBERNANTE;
         case ARTESANO_PRAGMATICO, OBRERO_ESTOICO -> CREADOR;
         case BUFON_OBSERVADOR, PICARO_TRICKSTER, COMERCIANTE_OPORTUNISTA -> BUFON;
         case MENTOR_CANSADO, CRONISTA_CURIOSO -> Math.floorMod(seed, 2) == 0 ? SABIO : EXPLORADOR;
         case ERUDITO_OBSESIVO, ALQUIMISTA_SARCASTICO -> MAGO;
         case RENEGADO_CINICO, DESENCANTADO_TERCO, AMARGADO_SOLITARIO, CENTINELA_PARANOICO ->
            Math.floorMod(seed, 2) == 0 ? REBELDE : GOBERNANTE;
      };
   }

   public static NarrativeArchetype bySeed(long seed) {
      NarrativeArchetype[] values = values();
      return values[Math.floorMod(seed, values.length)];
   }

   public static NarrativeArchetype byName(@Nullable String raw) {
      if (raw == null || raw.isBlank()) {
         return HOMBRE_CORRIENTE;
      }
      String norm = raw.trim().toUpperCase(Locale.ROOT);
      for (NarrativeArchetype value : values()) {
         if (value.name().equals(norm)) {
            return value;
         }
      }
      return HOMBRE_CORRIENTE;
   }
}
