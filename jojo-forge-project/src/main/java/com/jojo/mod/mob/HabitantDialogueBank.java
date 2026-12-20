package com.jojo.mod.mob;

import net.minecraft.util.RandomSource;

public final class HabitantDialogueBank {
   public enum ReactionCategory {
      RAIN,
      THUNDER,
      MONSTER_FLEE,
      MONSTER_FIGHT_STAND,
      EXPLOSION,
      TIMESTOP_END,
      PLAYER_STAND_SEEN_BY_USER,
      PLAYER_STAND_FELT_BY_NONUSER,
      PLAYER_HORSE_RACE,
      PLAYER_LOW_HP,
      NEIGHBOR_HURT,
      ENEMY_DEFEATED,
      CHEER_RACERS,
      SILAS_BETRAYAL_SHOCK
   }

   private static final String[] FIRST_NAMES_CLASSIC = new String[]{
      "Mateo", "Diego", "Julián", "Tomás", "Samuel", "Héctor", "Lucas", "Bruno", "Gabriel", "Emilio", "Martín", "Rafael"
   };

   private static final String[] FIRST_NAMES_SLIM = new String[]{
      "Lucía", "Sofía", "Elena", "Clara", "Valeria", "Camila", "Irene", "Paula", "Nora", "Rosa", "Julia", "Abril"
   };

   private static final String[][] NPC_CONVERSATIONS = new String[][]{
      {"¿Escuchaste los cascos desde la salida? La Steel Ball Run ya está en marcha.", "Sí, dicen que Steven Steel apostó todo por esta etapa."},
      {"Ese jinete italiano de las bolas de acero... Gyro Zeppeli, ¿verdad?", "Lo vi girar una esfera sin tocarla. Ese tal Spin da escalofríos."},
      {"¿Crees que los corredores aguanten hasta Punta del Diablo?", "Si sobreviven al desierto y a los cazadores, quizá lleguen a la meta.", "Solo espero que descansen aquí antes de seguir."},
      {"Últimamente pasan cosas raras por el pueblo... sombras moviéndose rápido.", "Cuidado con lo que dices, hay usuarios de Stand mezclados entre los viajeros."},
      {"El establo no da abasto con tantos caballos de competición.", "Normal, todo el mundo quiere cruzar el continente por el gran premio."},
      {"¿Notaste a ese tipo nuevo llamado Silas?", "Siempre tan educado, pero apenas parpadea cuando mira a los corredores.", "Aun así ayuda con los suministros, supongo que es de fiar."},
      {"El pan recién horneado se vende rápido cuando pasan los participantes.", "Guarda algo para la noche, que el viento del oeste viene helado."},
      {"Dicen que en la Palma del Diablo el terreno mismo te pone a prueba.", "Mi abuelo juraba que los que salen vivos de ahí ya no son iguales."},
      {"¿Viste la flor que llevaba esa chica Fuko cerca de Steven Steel?", "Dicen que su Stand puede sanar heridas en segundos."},
      {"Hoy el aire huele a polvo y pólvora.", "Más vale tener la linterna lista antes de que caiga el sol."},
      {"Un caballo casi me pisa ayer practicando el galope.", "Esos competidores no frenan ni aunque les grites."},
      {"¿Qué opinas de Yefri? Cuando toma cerveza nadie se le acerca.", "Mientras siga tranquilo en el pueblo, mejor no provocarlo."},
      {"El herrero lleva toda la mañana reforzando herraduras.", "Con tantos kilómetros por delante, un buen herraje salva la carrera."},
      {"¿Escuchaste música anoche cerca de la hoguera?", "Sí, ayudó a calmar los nervios antes de dormir."},
      {"Hay rumores de atacantes montados rondando los caminos de noche.", "Por eso los vigilantes patrullan las farolas hasta el amanecer."},
      {"¡A veces siento como si alguien me empujara una fuerza invisible!", "Shh... no todos aquí pueden ver lo que ocurre a su alrededor."},
      {"Los girasoles al borde del camino se ven enormes esta temporada.", "Gyro decía algo sobre una espiral perfecta en la naturaleza."},
      {"¿Crees que alguien de este pueblo tenga un Stand?", "Prefiero no preguntar; aquí cada cual guarda sus secretos."},
      {"Cuando cae la tarde, nada supera un té de hierbas caliente.", "Y una buena cama en la posada antes de otro día largo."},
      {"¿Viste cómo brillaban las banderas en el arco de bienvenida?", "Queremos que los corredores recuerden esta aldea."},
      {"Dicen que la meta de la primera etapa está vigilada por alguien temible.", "Un tipo llamado DIO... solo oír el nombre me eriza la piel."},
      {"¿Has hablado con Silas hoy? Preguntaba demasiado por los mejores jinetes.", "Seguro solo siente curiosidad por la Steel Ball Run."},
      {"El viento del cañón trae arena roja hasta los porches.", "Al menos la lluvia limpia un poco el polvo cuando aparece."},
      {"Si ves a algún viajero malherido, llévalo con la herbolaria.", "Con gusto, aquí nos cuidamos entre vecinos."},
      {"¡Espero que el próximo año vuelva a pasar la carrera por aquí!", "Primero asegurémonos de que todos lleguen enteros a la meta."}
   };

   private static final String[] RAIN_LINES = new String[]{
      "¡Vaya lluvia! Mejor buscar techo.",
      "El camino se va a llenar de barro para los caballos.",
      "¡Rápido, adentro antes de empaparnos!"
   };

   private static final String[] THUNDER_LINES = new String[]{
      "¡Ese trueno casi me tira de espaldas!",
      "¡Tormenta eléctrica! Todos a cubierto.",
      "¡Qué relámpago más cercano!"
   };

   private static final String[] MONSTER_FLEE_LINES = new String[]{
      "¡Monstruos cerca! ¡Corran!",
      "¡Ayuda! ¡Hay criaturas en la calle!",
      "¡Aléjense de mí, malditas bestias!"
   };

   private static final String[] MONSTER_STAND_LINES = new String[]{
      "¡No dejaré que arruines la aldea! ¡Sal, Stand!",
      "¡Te metiste con el vecino equivocado!",
      "¡Por la seguridad del pueblo, atrás!"
   };

   private static final String[] EXPLOSION_LINES = new String[]{
      "¡¿Qué fue esa explosión?!",
      "¡Cuidado, algo acaba de estallar cerca!",
      "¡¿Acaso hay un usuario de bombas aquí?!"
   };

   private static final String[] TIMESTOP_LINES = new String[]{
      "¿Eh...? Sentí que el mundo dio un salto...",
      "¡¿Por qué parpadeé y todo cambió de lugar?!",
      "Un escalofrío... como si el tiempo se hubiera congelado."
   };

   private static final String[] PLAYER_STAND_USER_LINES = new String[]{
      "Así que tú también ves los Stands... ten cuidado en la carrera.",
      "Percibo una energía de Stand muy intensa viniendo de ti.",
      "Otro usuario de Stand en la aldea... mantén la guardia en alto."
   };

   private static final String[] PLAYER_STAND_NONUSER_LINES = new String[]{
      "¿Qué es esa presión extraña a tu alrededor...?",
      "Siento un aire pesado cerca de ti, viajero.",
      "¿Por qué siento como si alguien más estuviera detrás de ti?"
   };

   private static final String[] PLAYER_HORSE_LINES = new String[]{
      "¡Buen corcel llevas para la Steel Ball Run!",
      "¡Dale duro en el trayecto, corredor!",
      "¡Cuidado con los atajos del desierto, jinete!"
   };

   private static final String[] PLAYER_LOW_HP_LINES = new String[]{
      "¡Estás muy herido! Descansa en una cama o busca a la herbolaria.",
      "¡Por Dios, apenas te mantienes en pie, viajero!",
      "¡Necesitas curarte antes de seguir cabalgando!"
   };

   private static final String[] NEIGHBOR_HURT_LINES = new String[]{
      "¡¿Qué haces?! ¡Deja en paz a nuestro vecino!",
      "¡Guardias! ¡Están atacando a un habitante!",
      "¡No toleraremos violencia contra la gente del pueblo!"
   };

   private static final String[] ENEMY_DEFEATED_LINES = new String[]{
      "¡Bien hecho! ¡Gracias por proteger la aldea!",
      "¡Increíble combate! La gente recordará esto.",
      "¡Qué alivio, ese peligro ya pasó!"
   };

   private static final String[] CHEER_LINES = new String[]{
      "¡Vamos, corredores! ¡Llegaron a la aldea!",
      "¡Ánimo! ¡Sigan adelante en la Steel Ball Run!",
      "¡Viva la Steel Ball Run! ¡Fuerza, jinetes!",
      "¡Bienvenidos a nuestra aldea!"
   };

   private static final String[] SILAS_SHOCK_LINES = new String[]{
      "¡¿Silas?! ¡¿Todo este tiempo eras un asesino?!",
      "¡No puede ser! ¡Confiábamos en él!",
      "¡Cuidado, viajero! ¡Silas tiene un Stand!"
   };

   private HabitantDialogueBank() {
   }

   public static String randomFirstName(RandomSource random, boolean slim) {
      String[] pool = slim ? FIRST_NAMES_SLIM : FIRST_NAMES_CLASSIC;
      return pool[random.nextInt(pool.length)];
   }

   public static String[] randomConversation(RandomSource random) {
      return NPC_CONVERSATIONS[random.nextInt(NPC_CONVERSATIONS.length)];
   }

   public static String randomReaction(RandomSource random, ReactionCategory category) {
      String[] pool = switch (category) {
         case RAIN -> RAIN_LINES;
         case THUNDER -> THUNDER_LINES;
         case MONSTER_FLEE -> MONSTER_FLEE_LINES;
         case MONSTER_FIGHT_STAND -> MONSTER_STAND_LINES;
         case EXPLOSION -> EXPLOSION_LINES;
         case TIMESTOP_END -> TIMESTOP_LINES;
         case PLAYER_STAND_SEEN_BY_USER -> PLAYER_STAND_USER_LINES;
         case PLAYER_STAND_FELT_BY_NONUSER -> PLAYER_STAND_NONUSER_LINES;
         case PLAYER_HORSE_RACE -> PLAYER_HORSE_LINES;
         case PLAYER_LOW_HP -> PLAYER_LOW_HP_LINES;
         case NEIGHBOR_HURT -> NEIGHBOR_HURT_LINES;
         case ENEMY_DEFEATED -> ENEMY_DEFEATED_LINES;
         case CHEER_RACERS -> CHEER_LINES;
         case SILAS_BETRAYAL_SHOCK -> SILAS_SHOCK_LINES;
      };
      return pool[random.nextInt(pool.length)];
   }
}
