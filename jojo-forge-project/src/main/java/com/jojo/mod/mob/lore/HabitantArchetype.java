package com.jojo.mod.mob.lore;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import javax.annotation.Nullable;

/**
 * Literary and RPG archetypes defining each Habitante's worldview, dialogue voice,
 * and social compatibility during village micro-events.
 */
public enum HabitantArchetype {
   GUARDIAN_COMPASIVO("Guardián Compasivo", Group.ALTRUIST),
   ANFITRION_GENEROSO("Anfitrión Generoso", Group.HOSPITALITY),
   HERALDO_DEVOTO("Heraldo Devoto", Group.ALTRUIST),
   SANADOR_ABNEGADO("Sanador Abnegado", Group.ALTRUIST),
   REFUGIO_DEL_VIAJERO("Refugio del Viajero", Group.HOSPITALITY),
   BUFON_OBSERVADOR("Bufón Observador", Group.HOSPITALITY),
   IDEALISTA("Idealista", Group.ALTRUIST),
   MENTOR_CANSADO("Mentor Cansado", Group.CRAFTSMAN),
   ERUDITO_OBSESIVO("Erudito Obsesivo", Group.SCHOLAR),
   CRONISTA_CURIOSO("Cronista Curioso", Group.SCHOLAR),
   COMERCIANTE_OPORTUNISTA("Comerciante Oportunista", Group.OPPORTUNIST),
   PICARO_TRICKSTER("Pícaro Trickster", Group.OPPORTUNIST),
   ARTESANO_PRAGMATICO("Artesano Pragmático", Group.CRAFTSMAN),
   OBRERO_ESTOICO("Obrero Estoico", Group.CRAFTSMAN),
   GUARDIAN_ESTOICO("Guardián Estoico", Group.CRAFTSMAN),
   RENEGADO_CINICO("Renegado Cínico", Group.CYNIC),
   DESENCANTADO_TERCO("Desencantado Terco", Group.CYNIC),
   AMARGADO_SOLITARIO("Amargado Solitario", Group.CYNIC),
   CENTINELA_PARANOICO("Centinela Paranoico", Group.CYNIC),
   ALQUIMISTA_SARCASTICO("Alquimista Sarcástico", Group.SCHOLAR);

   public enum Relation {
      AFFINE,
      NEUTRAL,
      OPPOSED
   }

   private enum Group {
      ALTRUIST,
      HOSPITALITY,
      SCHOLAR,
      CRAFTSMAN,
      OPPORTUNIST,
      CYNIC
   }

   private final String displayName;
   private final Group group;

   HabitantArchetype(String displayName, Group group) {
      this.displayName = displayName;
      this.group = group;
   }

   public String displayName() {
      return this.displayName;
   }

   public static HabitantArchetype byName(@Nullable String raw) {
      return byName(raw, ARTESANO_PRAGMATICO);
   }

   public static HabitantArchetype byName(@Nullable String raw, HabitantArchetype fallback) {
      if (raw == null || raw.isBlank()) {
         return fallback;
      }
      String norm = raw.trim().toUpperCase(Locale.ROOT);
      for (HabitantArchetype value : values()) {
         if (value.name().equals(norm)) {
            return value;
         }
      }
      return fallback;
   }

   public Relation relationTo(@Nullable HabitantArchetype other) {
      if (other == null) {
         return Relation.NEUTRAL;
      }
      if (this == other) {
         return Relation.AFFINE;
      }
      if (isOpposedPair(this, other)) {
         return Relation.OPPOSED;
      }
      if (this.group == other.group) {
         return Relation.AFFINE;
      }
      if ((this.group == Group.ALTRUIST && other.group == Group.HOSPITALITY)
         || (this.group == Group.HOSPITALITY && other.group == Group.ALTRUIST)) {
         return Relation.AFFINE;
      }
      if (this == BUFON_OBSERVADOR && (other == PICARO_TRICKSTER || other == CRONISTA_CURIOSO)) {
         return Relation.AFFINE;
      }
      if (other == BUFON_OBSERVADOR && (this == PICARO_TRICKSTER || this == CRONISTA_CURIOSO)) {
         return Relation.AFFINE;
      }
      if (this.group == Group.ALTRUIST && other.group == Group.CYNIC) {
         return Relation.OPPOSED;
      }
      if (this.group == Group.CYNIC && other.group == Group.ALTRUIST) {
         return Relation.OPPOSED;
      }
      return Relation.NEUTRAL;
   }

   private static boolean isOpposedPair(HabitantArchetype a, HabitantArchetype b) {
      Set<HabitantArchetype> pair = EnumSet.of(a, b);
      return pair.equals(EnumSet.of(IDEALISTA, RENEGADO_CINICO))
         || pair.equals(EnumSet.of(GUARDIAN_ESTOICO, PICARO_TRICKSTER))
         || pair.equals(EnumSet.of(SANADOR_ABNEGADO, ALQUIMISTA_SARCASTICO))
         || pair.equals(EnumSet.of(MENTOR_CANSADO, COMERCIANTE_OPORTUNISTA))
         || pair.equals(EnumSet.of(CRONISTA_CURIOSO, CENTINELA_PARANOICO))
         || pair.equals(EnumSet.of(HERALDO_DEVOTO, DESENCANTADO_TERCO))
         || pair.equals(EnumSet.of(GUARDIAN_COMPASIVO, AMARGADO_SOLITARIO))
         || pair.equals(EnumSet.of(ANFITRION_GENEROSO, RENEGADO_CINICO))
         || pair.equals(EnumSet.of(BUFON_OBSERVADOR, GUARDIAN_ESTOICO))
         || pair.equals(EnumSet.of(ARTESANO_PRAGMATICO, PICARO_TRICKSTER));
   }
}
