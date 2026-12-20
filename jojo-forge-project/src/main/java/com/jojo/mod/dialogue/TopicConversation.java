package com.jojo.mod.dialogue;

import com.jojo.mod.mob.lore.HabitantPersonality;
import java.util.List;
import javax.annotation.Nullable;

/**
 * Verbatim 2-to-3 turn thematic conversations for village gossip/advice, Steel Ball Run status,
 * and special delicate subtopics (Saint's Corpse, Silas Vance, Stands).
 */
public final class TopicConversation {
   public record Turn3Choice(
      String id,
      String playerLabel,
      String npcFinalReply,
      int repDelta
   ) {
   }

   public record Turn2Branch(
      String id,
      String playerLabel,
      String npcReply,
      int repDelta,
      List<Turn3Choice> followups
   ) {
   }

   public record TopicDialogue(
      String id,
      String turn1NpcText,
      List<Turn2Branch> branches
   ) {
   }

   private static final String[] FRIENDLY_MENU_GREETINGS = new String[]{
      "«Dime, ¿qué más traes en mente, {player}?»",
      "«Tengo un minuto todavía. ¿De qué quieres hablar?»"
   };
   private static final String[] NEUTRAL_MENU_GREETINGS = new String[]{
      "«¿Alguna otra cosa antes de que siga con lo mío?»",
      "«Habla claro, ¿qué más necesitas?»"
   };
   private static final String[] ANTIPATICO_MENU_GREETINGS = new String[]{
      "«¿Algo más o ya me dejas trabajar en paz?»",
      "«Hazlo corto. No tengo toda la tarde.»"
   };

   // -------------------------------------------------------------------------
   // 1. CONSEJOS Y CHISMES DEL PUEBLO
   // -------------------------------------------------------------------------

   public static final TopicDialogue GOSSIP_FUKO = new TopicDialogue(
      "gossip_fuko",
      "«Si Fuko está todavía en el pueblo al mediodía, presta atención. Ella nunca pierde media jornada sin un motivo real.»",
      List.of(
         new Turn2Branch(
            "gf_1",
            "«¿La viste buscando algo o a alguien?»",
            "«No habló con nadie. Se quedó media hora mirando el camino del norte desde el corral, con esa cara que pone cuando algo no le cuadra. Si yo fuera tú, revisaría las rocas altas antes de salir.»",
            2,
            List.of(
               new Turn3Choice("gf_1a", "«Gracias por el aviso. Iré con cuidado.»",
                  "«Más te vale. Cuando Fuko frunce el ceño, el desierto suele traer sorpresa.»", 4),
               new Turn3Choice("gf_1b", "«¿Por qué me lo cuentas a mí y no al resto?»",
                  "«Porque medio pueblo se asusta con cualquier sombra, y tú al menos no saliste corriendo al oírlo.»", 2)
            )
         ),
         new Turn2Branch(
            "gf_2",
            "«Quizá solo se cansó del polvo como cualquiera.»",
            "«¿Fuko cansada de caminar? Antes veo llover hacia arriba. Cuando ella frena, es porque escuchó algo que los demás todavía no oímos.»",
            0,
            List.of(
               new Turn3Choice("gf_2a", "«Entonces mejor voy a hablar con ella.»",
                  "«Buena idea. Solo no te le acerques por la espalda.»", 2)
            )
         ),
         new Turn2Branch(
            "gf_3",
            "«Me da igual lo que haga esa mujer.»",
            "«Bueno, tú verás. En esta ruta ignorar a quien mejor lee el terreno suele salir bastante caro.»",
            -2,
            List.of()
         )
      )
   );

   public static final TopicDialogue GOSSIP_YEFRI = new TopicDialogue(
      "gossip_yefri",
      "«¿Te cruzaste con Yefri? Lleva toda la mañana riéndose de los apostadores, pero anoche pagó la cena de un corredor herido y salió silbando para que nadie lo viera.»",
      List.of(
         new Turn2Branch(
            "gy_1",
            "«Vaya… se hace el cínico y resulta ser buena gente.»",
            "«No se lo digas en la cara o te va a cobrar el doble por cualquier favor. Le tiene más miedo a que lo crean blando que a quedarse sin monedas.»",
            2,
            List.of(
               new Turn3Choice("gy_1a", "«Guardaré el secreto, tranquilo.»",
                  "«Mejor así. Gente como él hace falta aquí, aunque jure lo contrario.»", 4),
               new Turn3Choice("gy_1b", "«¿Y tú cómo sabes que pagó él?»",
                  "«Porque dejó una moneda marcada en el mostrador. En un pueblo chico nadie es tan discreto como cree.»", 1)
            )
         ),
         new Turn2Branch(
            "gy_2",
            "«Seguro lo hizo esperando cobrarle el favor después.»",
            "«Eso pensé yo al principio… pero el chico ni siquiera sabe quién pagó. A veces la gente sorprende, incluso en este polvo.»",
            0,
            List.of(
               new Turn3Choice("gy_2a", "«Tendré que verlo con otros ojos.»",
                  "«Solo cuídate de sus apuestas; ahí sí que no perdona a nadie.»", 2)
            )
         )
      )
   );

   public static final TopicDialogue GOSSIP_SURVIVAL = new TopicDialogue(
      "gossip_survival",
      "«Un consejo gratis antes de que salgas: no le exijas de más al caballo apenas cruces el arco. A media legua el suelo se vuelve arena suelta y ahí es donde se quiebran los apurados.»",
      List.of(
         new Turn2Branch(
            "gs_1",
            "«¿Hay algún rodeo más firme por los bordes?»",
            "«Sí, pegado a las paredes de arcilla roja. Es un poco más largo, pero el terreno aguanta el trote y además te da sombra un rato.»",
            2,
            List.of(
               new Turn3Choice("gs_1a", "«Me acabas de ahorrar un buen problema.»",
                  "«Para eso estamos. Ya vi demasiados caballos cojeando de vuelta al establo.»", 4),
               new Turn3Choice("gs_1b", "«¿No es peligroso ir pegado a las rocas?»",
                  "«Un poco si hay emboscada, así que lleva los ojos arriba. Pero sigue siendo mejor que hundirse en la arena.»", 2)
            )
         ),
         new Turn2Branch(
            "gs_2",
            "«Mi caballo aguanta eso y más.»",
            "«Eso dicen todos antes de bajarse a empujar las riendas bajo el sol. Ojalá tengas razón, forastero.»",
            0,
            List.of()
         )
      )
   );

   public static final TopicDialogue GOSSIP_NIGHT = new TopicDialogue(
      "gossip_night",
      "«Anoche los perros no ladraron… solo se metieron debajo de los porches temblando. Cuando los animales se callan así, es porque pasó alguien por la calle que no quería ser visto.»",
      List.of(
         new Turn2Branch(
            "gn_1",
            "«¿Crees que eran bandidos o corredores?»",
            "«Los bandidos hacen ruido, se ríen, golpean puertas. Quien pasó anoche caminaba tan despacio que ni la madera crujió. Eso me pone los pelos de punta.»",
            2,
            List.of(
               new Turn3Choice("gn_1a", "«Estaré atento si acampo por aquí.»",
                  "«Duerme en el Hotel con el pestillo puesto. Esta noche no está para hacerse el valiente.»", 2),
               new Turn3Choice("gn_1b", "«Suena a que el calor ya te está afectando.»",
                  "«Ríete si quieres. Ojalá solo sea el calor y no algo peor.»", -2)
            )
         )
      )
   );

   // -------------------------------------------------------------------------
   // 2. CÓMO VA LA STEEL BALL RUN
   // -------------------------------------------------------------------------

   public static final TopicDialogue RACE_LEADER = new TopicDialogue(
      "race_leader",
      "«Dicen que {race_leader} va marcando el paso allá adelante. En el Saloon ya nadie habla de otra cosa; unos juran que no lo alcanza nadie y otros apuestan a que va a reventar antes del cañón.»",
      List.of(
         new Turn2Branch(
            "rl_1",
            "«¿Tan rápido va {race_leader}?»",
            "«Rápido y sin mirar atrás. Pero escúchame: en una carrera tan larga, el que quema todas sus fuerzas en la primera etapa suele pagar la cuenta en la siguiente.»",
            2,
            List.of(
               new Turn3Choice("rl_1a", "«Entonces solo tengo que mantener mi ritmo.»",
                  "«Exacto. Deja que los ansiosos se desgasten solos; tú guarda aire para el final.»", 4),
               new Turn3Choice("rl_1b", "«No pienso dejar que me saque tanta ventaja.»",
                  "«Me gusta ese fuego, pero no revientes a tu montura por orgullo.»", 2)
            )
         ),
         new Turn2Branch(
            "rl_2",
            "«Ya lo voy a alcanzar cuando menos se lo espere.»",
            "«Ja, así hablan los que de verdad vienen a competir. Si pasas a {race_leader} antes del próximo puesto, medio pueblo va a perder la camisa en las apuestas.»",
            2,
            List.of(
               new Turn3Choice("rl_2a", "«Pues dile al pueblo que vaya preparando el bolsillo.»",
                  "«Trato hecho. Voy a estar atento a los telegramas para ver si cumples.»", 2)
            )
         )
      )
   );

   public static final TopicDialogue RACE_DANGER = new TopicDialogue(
      "race_danger",
      "«Esta etapa engañó a varios hoy. Salieron riendo porque el camino se ve ancho, y hace una hora trajeron a dos corredores insolados que no aguantaron ni hasta el mediodía.»",
      List.of(
         new Turn2Branch(
            "rd_1",
            "«¿Tan duro pega el sol más adelante?»",
            "«No es solo el sol, es la falta de sombra y el viento caliente que te seca la garganta sin que te des cuenta. Lleva agua de sobra y no galopes a lo loco.»",
            2,
            List.of(
               new Turn3Choice("rd_1a", "«Revisaré mis suministros antes de salir.»",
                  "«Haces bien. En esta etapa gana el que usa la cabeza, no el que grita más fuerte.»", 4)
            )
         ),
         new Turn2Branch(
            "rd_2",
            "«A mí no me va a tumbar un poco de calor.»",
            "«Ojalá seas tan duro como suenas. El desierto no respeta a los valientes, solo a los preparados.»",
            0,
            List.of()
         )
      )
   );

   public static final TopicDialogue RACE_BUSINESS = new TopicDialogue(
      "race_business",
      "«Desde que empezó la Steel Ball Run este pueblo parece otro. Hay oro corriendo por las mesas, sí, pero también caras nuevas mirando demasiado las bolsas ajenas.»",
      List.of(
         new Turn2Branch(
            "rb_1",
            "«¿Al menos les sirve el dinero que deja?»",
            "«Para arreglar techos y comprar grano, claro que sirve. Lo único que pido es que cuando pase el último jinete, no nos dejen solo vidrios rotos y deudas.»",
            2,
            List.of(
               new Turn3Choice("rb_1a", "«Por mi parte no voy a causar problemas aquí.»",
                  "«Se agradece oír eso. Ojalá todos los corredores pensaran igual.»", 4)
            )
         ),
         new Turn2Branch(
            "rb_2",
            "«Si hay gente vigilando bolsas, mejor ir armado.»",
            "«Atento sí, pero no saques nada en medio de la calle o el sheriff te saca a patadas antes de preguntar.»",
            0,
            List.of()
         )
      )
   );

   // -------------------------------------------------------------------------
   // 3. SUBTEMAS ESPECIALES (Cadáver Santo, Silas Vance, Stands)
   // -------------------------------------------------------------------------

   public static final TopicDialogue SUBTOPIC_CORPSE = new TopicDialogue(
      "subtopic_corpse",
      "«Shh… no digas esas palabras tan fuerte frente a la plaza. La gente aquí cree que eso es solo un cuento de borrachos, pero hace semanas que pasan tipos de traje preguntando por mapas viejos.»",
      List.of(
         new Turn2Branch(
            "sc_1",
            "«¿Qué clase de mapas estaban buscando?»",
            "«Rutas antiguas del desierto, zonas donde las brújulas se vuelven locas o donde nadie construye porque la tierra \"se siente rara\". Yo no quise venderles nada y se fueron mirando feo.»",
            2,
            List.of(
               new Turn3Choice("sc_1a", "«Hiciste bien en no meterte con ellos.»",
                  "«Eso creo. Si tú estás buscando eso de verdad… ten cuidado con a quién le das la espalda.»", 4),
               new Turn3Choice("sc_1b", "«Si recuerdas algún lugar raro, me serviría.»",
                  "«Solo sé que hacia el este las rocas brillan raro al anochecer. Más que eso, no quiero saber.»", 2)
            )
         ),
         new Turn2Branch(
            "sc_2",
            "«¿Entonces tú crees que el rumor es cierto?»",
            "«No sé si es santo o maldito, pero nadie gasta tanto dinero ni manda gente armada por un simple cuento.»",
            1,
            List.of(
               new Turn3Choice("sc_2a", "«Buen punto. Gracias por hablarme claro.»",
                  "«Guarda discreción, ¿sí? Aquí las paredes son de madera fina.»", 2)
            )
         )
      )
   );

   public static final TopicDialogue SUBTOPIC_SILAS = new TopicDialogue(
      "subtopic_silas",
      "«¿Silas? Todo el mundo lo conoce, aunque pocos se atreven a sentarse en su misma mesa. Llegó hace tiempo con la mirada de alguien que ya perdió lo único que le importaba.»",
      List.of(
         new Turn2Branch(
            "ss_1",
            "«¿Es peligroso o solo tiene mal carácter?»",
            "«Las dos cosas si lo buscas. Pero te digo algo: cuando unos forajidos intentaron robar los caballos del corral el año pasado, Silas se paró solo en la entrada y se fueron sin disparar un tiro.»",
            2,
            List.of(
               new Turn3Choice("ss_1a", "«Entonces el pueblo le debe bastante.»",
                  "«Sí, aunque él se enfurecería si alguien se lo agradeciera en voz alta. Así es él.»", 4),
               new Turn3Choice("ss_1b", "«Parece alguien a quien conviene tener de aliado.»",
                  "«Si logras que confíe en ti, sí. Pero no le mientas nunca; huele las mentiras a diez pasos.»", 2)
            )
         ),
         new Turn2Branch(
            "ss_2",
            "«Me pareció bastante hostil cuando hablamos.»",
            "«Con los forasteros siempre empieza así. No te lo tomes personal; simplemente desconfía de cualquiera que venga con la carrera.»",
            1,
            List.of(
               new Turn3Choice("ss_2a", "«Entendido. Iré directo al grano con él.»",
                  "«Es lo mejor que puedes hacer. Silas odia los rodeos.»", 2)
            )
         )
      )
   );

   public static final TopicDialogue SUBTOPIC_SILAS_POST_BETRAYAL = new TopicDialogue(
      "subtopic_silas_post",
      "«No me hables de Silas. Vivía en nuestra misma calle y nadie vio venir lo que tramaba hasta que mostró su verdadera cara.»",
      List.of(
         new Turn2Branch(
            "ssp_1",
            "«Tenía bien escondido su juego desde el principio.»",
            "«Demasiado bien. Menos mal que estabas aquí cuando se quitó la máscara, {player}.»",
            3,
            List.of()
         ),
         new Turn2Branch(
            "ssp_2",
            "«Habrá que vigilar mejor a los que llegan solos.»",
            "«Eso seguro. Esta aldea no va a olvidar tan rápido ese susto.»",
            2,
            List.of()
         )
      )
   );

   public static final TopicDialogue SUBTOPIC_STANDS = new TopicDialogue(
      "subtopic_stands",
      "«Sabía que no me equivocaba contigo… el aire se tensa cuando te acercas. ¿Desde cuándo cargas con \"eso\"?»",
      List.of(
         new Turn2Branch(
            "st_1",
            "«Desde hace poco. Todavía estoy aprendiendo a controlarlo.»",
            "«Entonces escúchame bien: no lo muestres por orgullo. En esta carrera hay gente que caza a los nuestros apenas nota una chispa rara.»",
            3,
            List.of(
               new Turn3Choice("st_1a", "«Gracias por la advertencia. Seré discreto.»",
                  "«Sobrevive primero, luce tu poder después. Que tengas suerte allá afuera.»", 4),
               new Turn3Choice("st_1b", "«¿Y tú por qué escondes el tuyo en un pueblo?»",
                  "«Porque ya vi cómo terminan los que se creen invencibles. Aquí al menos duermo entero.»", 2)
            )
         ),
         new Turn2Branch(
            "st_2",
            "«Lo suficiente para defenderme de cualquiera.»",
            "«Cuidado con esa confianza. Los peores enemigos no te golpean de frente; te cambian las reglas del terreno cuando ya es tarde.»",
            2,
            List.of(
               new Turn3Choice("st_2a", "«Lo tendré en mente. Gracias.»",
                  "«Mantén los sentidos alerta. Entre los corredores hay más de uno como nosotros.»", 2)
            )
         )
      )
   );

   private TopicConversation() {
   }

   public static String topicsMenuGreeting(@Nullable HabitantPersonality personality, long seed) {
      String[] pool = switch (personality == null ? HabitantPersonality.NEUTRAL : personality) {
         case AMIGABLE -> FRIENDLY_MENU_GREETINGS;
         case ANTIPATICO -> ANTIPATICO_MENU_GREETINGS;
         case NEUTRAL -> NEUTRAL_MENU_GREETINGS;
      };
      return pool[Math.floorMod(seed, pool.length)];
   }
}
