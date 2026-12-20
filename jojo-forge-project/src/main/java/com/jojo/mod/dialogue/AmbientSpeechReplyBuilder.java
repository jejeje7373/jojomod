package com.jojo.mod.dialogue;

import com.jojo.mod.dialogue.network.C2SDialogueActionPacket;
import java.text.Normalizer;
import java.util.Locale;

/**
 * Builds a transient opening dialogue node when a player clicks on an NPC
 * shortly after the NPC spoke an ambient line in the world.
 */
public final class AmbientSpeechReplyBuilder {
   public static final String NODE_ID = "__recent_ambient_speech__";

   private enum SpeechTheme {
      NIGHT,
      WEATHER,
      RACE,
      MYSTERY,
      SALOON,
      GENERAL
   }

   private AmbientSpeechReplyBuilder() {
   }

   public static DialogueNode buildNode(String spokenLine, String mainEntryNodeId) {
      String cleanLine = spokenLine == null ? "" : spokenLine.trim();
      String nodeText = "«" + cleanLine + "»\n\n— ¿Me escuchaste, {player}? Pensaba en voz alta. ¿Qué te parece?";
      DialogueNode.Builder builder = DialogueNode.builder(NODE_ID, nodeText);

      switch (classifyTheme(cleanLine)) {
         case NIGHT -> {
            addReplyOption(
               builder,
               "ambient_night_calm",
               "«La noche aquí tiene una calma especial.»",
               DialogueOption.STYLE_FRIENDLY,
               1,
               mainEntryNodeId,
               "«Verdad que sí, {player}. Cuando las farolas brillan sobre la arena, el pueblo respira distinto.»"
            );
            addReplyOption(
               builder,
               "ambient_night_safe",
               "«¿Es seguro caminar de noche por la aldea?»",
               DialogueOption.STYLE_NORMAL,
               0,
               mainEntryNodeId,
               "«Mientras el sheriff ronde y las fogatas sigan encendidas, estarás seguro. Aunque en el desierto nunca sobra cautela.»"
            );
         }
         case WEATHER -> {
            addReplyOption(
               builder,
               "ambient_weather_harsh",
               "«El clima de estas tierras no perdona a nadie.»",
               DialogueOption.STYLE_FRIENDLY,
               1,
               mainEntryNodeId,
               "«Dímelo a mí, {player}. Aquí uno aprende a leer el cielo antes de ensillar el caballo.»"
            );
            addReplyOption(
               builder,
               "ambient_weather_race",
               "«¿Afectará esto a los jinetes de la ruta?»",
               DialogueOption.STYLE_NORMAL,
               0,
               mainEntryNodeId,
               "«Mucho. En el camino abierto cualquier ráfaga o aguacero puede cambiar el orden de llegada.»"
            );
         }
         case RACE -> {
            addReplyOption(
               builder,
               "ambient_race_hype",
               "«Se nota la emoción por la Steel Ball Run.»",
               DialogueOption.STYLE_FRIENDLY,
               1,
               mainEntryNodeId,
               "«¡Todo el pueblo habla de lo mismo, {player}! Cincuenta millones de dólares ponen a cualquiera nervioso.»"
            );
            addReplyOption(
               builder,
               "ambient_race_riders",
               "«¿Viste algún competidor destacado por aquí?»",
               DialogueOption.STYLE_NORMAL,
               1,
               mainEntryNodeId,
               "«Varios pasaron revisando provisiones y monturas. Si corres en la etapa, no bajes la guardia.»"
            );
         }
         case MYSTERY -> {
            addReplyOption(
               builder,
               "ambient_mystery_ask",
               "«¿Notaste algo fuera de lo común últimamente?»",
               DialogueOption.STYLE_QUEST,
               1,
               mainEntryNodeId,
               "«Demasiado para mi gusto, {player}. Gente con miradas afiladas y cosas que el ojo común no alcanza a explicar.»"
            );
            addReplyOption(
               builder,
               "ambient_mystery_guard",
               "«Si hay problemas en el pueblo, me encargo.»",
               DialogueOption.STYLE_DANGER,
               0,
               mainEntryNodeId,
               "«Vaya temple tienes. Me alegra saber que no todos los forasteros vienen solo a buscar pelea.»"
            );
         }
         case SALOON -> {
            addReplyOption(
               builder,
               "ambient_saloon_cheer",
               "«¡Nada como el ambiente del Saloon para animarse!»",
               DialogueOption.STYLE_FRIENDLY,
               2,
               mainEntryNodeId,
               "«¡Esa es la actitud, {player}! Entre música, polvo y un buen trago se olvidan los kilómetros de ruta.»"
            );
            addReplyOption(
               builder,
               "ambient_saloon_crowd",
               "«¿Suelen reunirse todos allí al caer la tarde?»",
               DialogueOption.STYLE_NORMAL,
               1,
               mainEntryNodeId,
               "«Casi todo el pueblo termina pasando por el Saloon cuando baja el calor del día.»"
            );
         }
         case GENERAL -> {
            addReplyOption(
               builder,
               "ambient_general_approach",
               "«Te escuché decir eso y quise acercarme.»",
               DialogueOption.STYLE_FRIENDLY,
               1,
               mainEntryNodeId,
               "«Hiciste bien, {player}. Siempre se agradece una buena charla en medio de tanto ajetreo.»"
            );
            addReplyOption(
               builder,
               "ambient_general_town",
               "«¿Cómo ves las cosas por el pueblo hoy?»",
               DialogueOption.STYLE_NORMAL,
               1,
               mainEntryNodeId,
               "«Movidas, entre forasteros, caballos y rumores de la carrera. Pero aquí seguimos en pie.»"
            );
         }
      }

      builder.option(
         DialogueOption.builder("ambient_main_menu", "Hablar de otros temas (Menú principal)")
            .style(DialogueOption.STYLE_NORMAL)
            .next(mainEntryNodeId)
            .build()
      );
      builder.option(
         DialogueOption.builder(C2SDialogueActionPacket.ACTION_CLOSE, "Despedirse")
            .style(DialogueOption.STYLE_CLOSE)
            .build()
      );
      return builder.build();
   }

   private static void addReplyOption(
      DialogueNode.Builder builder,
      String id,
      String label,
      byte style,
      int reputationDelta,
      String mainEntryNodeId,
      String responseText
   ) {
      DialogueOption.Builder opt = DialogueOption.builder(id, label)
         .style(style)
         .next(mainEntryNodeId)
         .action(ctx -> DialogueActionResult.redirect(mainEntryNodeId, responseText));
      if (reputationDelta != 0) {
         opt.reputation(reputationDelta);
      }
      builder.option(opt.build());
   }

   private static SpeechTheme classifyTheme(String text) {
      String norm = normalize(text);
      if (containsAny(norm, "cae el sol", "noche", "silencio", "oscuro", "oscura", "luna", "estrella", "sombra", "farol", "vela", "dormir", "descansar", "duerme")) {
         return SpeechTheme.NIGHT;
      }
      if (containsAny(norm, "saloon", "trago", "bebida", "whisky", "musica", "baile", "bailar", "cantar", "piano", "brindis", "tonada", "copa", "cerveza", "cantina")) {
         return SpeechTheme.SALOON;
      }
      if (containsAny(norm, "carrera", "caballo", "galope", "jinete", "steel ball", "sbr", "ruta", "etapa", "meta", "premio", "silla", "herradura", "establo")) {
         return SpeechTheme.RACE;
      }
      if (containsAny(norm, "stand", "tiempo", "misterio", "peligro", "bandido", "duelo", "poder", "espiritu", "cuidado", "extrano", "extrana", "raro", "rara", "sospech")) {
         return SpeechTheme.MYSTERY;
      }
      if (containsAny(norm, "lluvia", "llueve", "tormenta", "trueno", "rayo", "calor", "viento", "arena", "polvo", "nube", "clima", "fresco", "sol")) {
         return SpeechTheme.WEATHER;
      }
      return SpeechTheme.GENERAL;
   }

   private static String normalize(String raw) {
      String lower = raw.toLowerCase(Locale.ROOT);
      String decomposed = Normalizer.normalize(lower, Normalizer.Form.NFD);
      return decomposed.replaceAll("\\p{M}+", "");
   }

   private static boolean containsAny(String haystack, String... needles) {
      for (String needle : needles) {
         if (haystack.contains(needle)) {
            return true;
         }
      }
      return false;
   }
}
