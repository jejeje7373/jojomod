package com.jojo.mod.entity.ai;

import com.jojo.mod.mob.HabitantDialogueBank;
import com.jojo.mod.mob.HabitantEntity;
import net.minecraft.util.RandomSource;

/**
 * Additional role-based SBR reactions, cross-character dialogues, and gossip/reputation lines
 * used by SmartBrainLib behaviors for Habitantes, Yefri, Fuko, and Silas.
 */
public final class NpcDialogueBankExtra {
   private static final String[] SPECTATOR_HORSE_LINES = new String[]{
      "¡Qué galope tan limpio llevas! ¡Sigue así!",
      "¡Ese caballo vuela sobre la arena!",
      "¡Fuerza, jinete! La Steel Ball Run no perdona a los lentos."
   };

   private static final String[] SPECTATOR_LEADER_LINES = new String[]{
      "¡AHÍ VA EL LÍDER DE LA CARRERA! ¡Increíble ritmo!",
      "¡Mirad cómo domina la punta! ¡Viva la Steel Ball Run!",
      "¡Nadie puede seguirle el paso al puntero hoy!"
   };

   private static final String[] JOURNALIST_HORSE_LINES = new String[]{
      "¡Anotando el paso de este corredor para la crónica de la etapa!",
      "¿Cuál es su estrategia para Punta del Diablo, jinete?",
      "¡El público querrá leer cada detalle de esta cabalgata!"
   };

   private static final String[] JOURNALIST_LEADER_LINES = new String[]{
      "¡TITULAR DE PORTADA: el número uno acaba de pasar frente a nosotros!",
      "¡Impresionante ventaja del líder! Tomando nota de su tiempo parcial.",
      "¡Si mantiene esa velocidad hasta DIO, hará historia en la Stage 1!"
   };

   private static final String[] VENDOR_HORSE_LINES = new String[]{
      "¡Té herbal y herraduras reforzadas! ¡No corras sin provisiones!",
      "¡Agua fresca y pan caliente para los jinetes valientes!",
      "¡Equípate antes de cruzar la Palma del Diablo!"
   };

   private static final String[] VENDOR_LEADER_LINES = new String[]{
      "¡El puntero merece el mejor suministro del pueblo! ¡Ánimo, campeón!",
      "¡Con ese ritmo llegarás a la meta antes de que se enfríe mi té!"
   };

   private static final String[] BETTOR_HORSE_LINES = new String[]{
      "¡Aún hay apuestas abiertas sobre quién cruza primero la Stage 1!",
      "¡Buena zancada de ese corcel! Voy a subir mi ficha por ti."
   };

   private static final String[] BETTOR_LEADER_LINES = new String[]{
      "¡SABÍA QUE DEBÍA APOSTAR POR EL LÍDER! ¡Vamos, no aflojes!",
      "¡Las cuotas acaban de dispararse al verte en primer lugar!"
   };

   private static final String[][] FUKO_SILAS_CHATS = new String[][]{
      {"Silas... algo en tu mirada me inquieta cuando observas a los corredores.", "No te preocupes, Fuko. Solo admiro su determinación."},
      {"Gold Experience siente una presión extraña cerca de ti, Silas.", "Debe ser el calor del cañón antes de la próxima etapa."}
   };

   private static final String[][] YEFRI_FUKO_CHATS = new String[][]{
      {"¡Oye Fuko! ¿Viste cómo mis burbujas levantaron polvo hoy?", "Sí, Yefri... solo promete no beber cerveza en mitad de la ruta."},
      {"Si aparecen cazadores de Stand, tú curas y yo los mando a volar.", "¡Trato hecho! Cuidemos también a los vecinos de la aldea."}
   };

   private static final String[][] YEFRI_SILAS_CHATS = new String[][]{
      {"Ese Silas habla muy bonito, pero mis burbujas no se fían ni un pelo.", "Qué carácter tan directo tienes, Yefri. Nos llevaremos bien en la meta."},
      {"¿Seguro que no eres otro cazador escondido entre los puestos?", "Solo soy un viajero interesado en el gran premio, igual que tú."}
   };

   private static final String[][] HABITANT_FUKO_CHATS = new String[][]{
      {"¡Gracias por cuidar a los heridos del camino, Fuko!", "Mientras pueda ayudar con Gold Experience, nadie quedará atrás."},
      {"Tu Stand trae flores incluso a esta tierra seca.", "La vida siempre encuentra un modo de abrirse paso."}
   };

   private static final String[][] HABITANT_YEFRI_CHATS = new String[][]{
      {"¡Ese Stand tuyo de burbujas da bastante respeto, Yefri!", "¡Jajaja! Mientras no me provoques ni escondas la cerveza, somos panas."},
      {"¿Crees que alcances a Diego Brando en la recta final?", "¡Pff, ese lagarto no tiene nada contra Soft & Wet!"}
   };

   private static final String[][] HABITANT_SILAS_CHATS = new String[][]{
      {"Silas siempre parece calcular cada paso de los competidores.", "En la Steel Ball Run, observar bien vale más que correr a ciegas."},
      {"Gracias por ayudar con los suministros del puesto, Silas.", "Es lo mínimo por una aldea tan acogedora."}
   };

   private static final String[] LOW_REP_GOSSIP_LINES = new String[]{
      "Ten ojo con %s... anda causando problemas por aquí.",
      "Dicen en el pueblo que no conviene darle la espalda a %s.",
      "Avisa a los vigilantes si ves a %s acercarse demasiado."
   };

   private static final String[] LOW_REP_DIRECT_HABITANT = new String[]{
      "Mantén las manos quietas... todavía recordamos lo que hiciste.",
      "No eres bien recibido cerca de mi casa. Aléjate.",
      "Los vecinos ya saben de qué pie cojeas."
   };

   private static final String[] LOW_REP_DIRECT_YEFRI = new String[]{
      "Oye, tú... no me caes nada bien últimamente. Vigila tus pasos.",
      "Un paso en falso más y te presento a Soft & Wet."
   };

   private static final String[] LOW_REP_DIRECT_FUKO = new String[]{
      "Me duele verte actuar sin respeto por la vida de los demás...",
      "No confío en ti hasta que cambies tu forma de tratar a la gente."
   };

   private static final String[] LOW_REP_DIRECT_SILAS = new String[]{
      "Qué torpe es ganarse enemigos en plena Steel Ball Run...",
      "Con esa reputación no durarás ni dos millas después de la meta."
   };

   private NpcDialogueBankExtra() {
   }

   public static String randomRaceReaction(
      RandomSource random,
      AbstractSmartNpcEntity npc,
      boolean racerIsLeader,
      boolean racerLowHp,
      boolean racerMounted
   ) {
      NpcIdentity id = npc.getNpcIdentity();
      if (id == NpcIdentity.FUKO) {
         if (racerLowHp) {
            return "¡Cuidado, estás muy herido! ¡Acércate si necesitas que Gold Experience te cure!";
         }
         if (racerIsLeader) {
            return "¡Vas en primer lugar! ¡Mantén la calma y protege a tu caballo hasta la meta!";
         }
         return "¡Ánimo en la carrera! ¡El viento está de nuestro lado!";
      }
      if (id == NpcIdentity.YEFRI) {
         if (racerLowHp) {
            return "¡Ey, no te desmayes ahora que falta lo mejor de la ruta!";
         }
         if (racerIsLeader) {
            return "¡ESO ES TODO! ¡Dejaste mordiendo el polvo al pelotón! ¡DALE GAS!";
         }
         return "¡Apretar el paso, que Diego y Gyro no esperan a nadie!";
      }
      if (id == NpcIdentity.SILAS) {
         if (racerLowHp) {
            return "Qué estado tan vulnerable... en esta carrera eso puede costarte caro.";
         }
         if (racerIsLeader) {
            return "Vas en cabeza... veamos cuánto tiempo logras sostener esa ventaja.";
         }
         return "Cada milla nos acerca al secreto que aguarda en la meta...";
      }

      if (racerLowHp) {
         return HabitantDialogueBank.randomReaction(random, HabitantDialogueBank.ReactionCategory.PLAYER_LOW_HP);
      }

      HabitantSbrPersona persona = npc instanceof HabitantEntity hab ? hab.getSbrPersona() : HabitantSbrPersona.ESPECTADOR;
      if (racerIsLeader) {
         String[] pool = switch (persona) {
            case PERIODISTA -> JOURNALIST_LEADER_LINES;
            case VENDEDOR -> VENDOR_LEADER_LINES;
            case APOSTADOR -> BETTOR_LEADER_LINES;
            case ESPECTADOR -> SPECTATOR_LEADER_LINES;
         };
         return pool[random.nextInt(pool.length)];
      }
      if (racerMounted) {
         String[] pool = switch (persona) {
            case PERIODISTA -> JOURNALIST_HORSE_LINES;
            case VENDEDOR -> VENDOR_HORSE_LINES;
            case APOSTADOR -> BETTOR_HORSE_LINES;
            case ESPECTADOR -> SPECTATOR_HORSE_LINES;
         };
         return pool[random.nextInt(pool.length)];
      }
      return HabitantDialogueBank.randomReaction(random, HabitantDialogueBank.ReactionCategory.CHEER_RACERS);
   }

   public static String[] randomCrossConversation(RandomSource random, AbstractSmartNpcEntity speaker, AbstractSmartNpcEntity listener) {
      NpcIdentity a = speaker.getNpcIdentity();
      NpcIdentity b = listener.getNpcIdentity();

      if ((a == NpcIdentity.FUKO && b == NpcIdentity.SILAS) || (a == NpcIdentity.SILAS && b == NpcIdentity.FUKO)) {
         String[] pair = FUKO_SILAS_CHATS[random.nextInt(FUKO_SILAS_CHATS.length)];
         return a == NpcIdentity.FUKO ? pair : new String[]{pair[1], pair[0]};
      }
      if ((a == NpcIdentity.YEFRI && b == NpcIdentity.FUKO) || (a == NpcIdentity.FUKO && b == NpcIdentity.YEFRI)) {
         String[] pair = YEFRI_FUKO_CHATS[random.nextInt(YEFRI_FUKO_CHATS.length)];
         return a == NpcIdentity.YEFRI ? pair : new String[]{pair[1], pair[0]};
      }
      if ((a == NpcIdentity.YEFRI && b == NpcIdentity.SILAS) || (a == NpcIdentity.SILAS && b == NpcIdentity.YEFRI)) {
         String[] pair = YEFRI_SILAS_CHATS[random.nextInt(YEFRI_SILAS_CHATS.length)];
         return a == NpcIdentity.YEFRI ? pair : new String[]{pair[1], pair[0]};
      }
      if ((a == NpcIdentity.HABITANT && b == NpcIdentity.FUKO) || (a == NpcIdentity.FUKO && b == NpcIdentity.HABITANT)) {
         String[] pair = HABITANT_FUKO_CHATS[random.nextInt(HABITANT_FUKO_CHATS.length)];
         return a == NpcIdentity.HABITANT ? pair : new String[]{pair[1], pair[0]};
      }
      if ((a == NpcIdentity.HABITANT && b == NpcIdentity.YEFRI) || (a == NpcIdentity.YEFRI && b == NpcIdentity.HABITANT)) {
         String[] pair = HABITANT_YEFRI_CHATS[random.nextInt(HABITANT_YEFRI_CHATS.length)];
         return a == NpcIdentity.HABITANT ? pair : new String[]{pair[1], pair[0]};
      }
      if ((a == NpcIdentity.HABITANT && b == NpcIdentity.SILAS) || (a == NpcIdentity.SILAS && b == NpcIdentity.HABITANT)) {
         String[] pair = HABITANT_SILAS_CHATS[random.nextInt(HABITANT_SILAS_CHATS.length)];
         return a == NpcIdentity.HABITANT ? pair : new String[]{pair[1], pair[0]};
      }
      return HabitantDialogueBank.randomConversation(random);
   }

   public static String randomLowRepGossip(RandomSource random, String playerName) {
      String template = LOW_REP_GOSSIP_LINES[random.nextInt(LOW_REP_GOSSIP_LINES.length)];
      return String.format(template, playerName == null ? "ese forastero" : playerName);
   }

   public static String randomLowRepDirectWarning(RandomSource random, NpcIdentity identity) {
      String[] pool = switch (identity) {
         case YEFRI -> LOW_REP_DIRECT_YEFRI;
         case FUKO -> LOW_REP_DIRECT_FUKO;
         case SILAS -> LOW_REP_DIRECT_SILAS;
         case HABITANT -> LOW_REP_DIRECT_HABITANT;
      };
      return pool[random.nextInt(pool.length)];
   }
}
