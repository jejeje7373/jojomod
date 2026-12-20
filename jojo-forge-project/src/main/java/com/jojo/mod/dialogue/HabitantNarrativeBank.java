package com.jojo.mod.dialogue;

import com.jojo.mod.mob.lore.NarrativeArchetype;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;

/**
 * Verbatim narrative script bank for the 12 inhabitant archetypes, shared village bonds,
 * NPC-to-NPC micro-events, companion mentions, and domino-effect reactions.
 */
public final class HabitantNarrativeBank {
   public enum SceneKind {
      NORMAL,
      RACE,
      CRACK,
      NIGHT_OR_WEATHER,
      PROVOCATION
   }

   public record Choice(
      String id,
      String playerLabel,
      String npcReply,
      int repDelta,
      boolean triggersCombat,
      boolean hostile
   ) {
   }

   public record NarrativeScript(
      String id,
      SceneKind kind,
      String npcLine,
      List<Choice> choices
   ) {
   }

   public record BondDialogue(
      String id,
      String npcLine,
      List<Choice> choices
   ) {
   }

   public record DominoDialogue(
      String id,
      String npcLine,
      List<Choice> choices
   ) {
   }

   private static final Map<NarrativeArchetype, List<NarrativeScript>> ARCHETYPE_SCRIPTS =
      new EnumMap<>(NarrativeArchetype.class);

   public static final BondDialogue BOND_GOBERNANTE_REBELDE = new BondDialogue(
      "bond_vieja_rivalidad",
      "«¿Viste a {rival} merodeando cerca del corral? Hace tres inviernos lo saqué de una trifulca en el Saloon con media costilla partida, y todavía me mira como si le debiera el aire. Si te busca pleito, no le sigas el juego.»",
      List.of(
         new Choice(
            "bond_vr_1",
            "«Me pareció más cansado que peligroso.»",
            "«Cansado es cuando más errores comete. Igual… mientras se quede en esta calle, al menos sé que no lo mataron en el cañón.»",
            3, false, false
         ),
         new Choice(
            "bond_vr_2",
            "«Si tanto problema da, ¿por qué no lo echaste del pueblo?»",
            "«Porque el día que incendiaron el establo del norte, fue el primero en sacar a los caballos del humo. Aquí nada es tan simple.»",
            4, false, false
         )
      )
   );

   public static final BondDialogue BOND_CUIDADOR_HEROE = new BondDialogue(
      "bond_cuidado_protector",
      "«Si te cruzas con {protegido} en la plaza, dile de mi parte que no soy ciega: todavía cojea cuando cree que nadie lo mira. Se hace el invencible delante de los corredores y luego viene golpeando mi puerta de madrugada.»",
      List.of(
         new Choice(
            "bond_cp_1",
            "«Se lo diré, aunque no creo que me haga caso.»",
            "«Nunca hace caso. Por eso guardo siempre una venda extra detrás del mostrador.»",
            3, false, false
         ),
         new Choice(
            "bond_cp_2",
            "«Déjalo ser; el orgullo es lo único que le queda.»",
            "«El orgullo no sirve de mucho cuando la fiebre te tumba en la cama. Pero… tienes razón, a veces lo presiono demasiado.»",
            4, false, false
         )
      )
   );

   public static final BondDialogue BOND_BUFON_CREADOR = new BondDialogue(
      "bond_deuda_pendiente",
      "«Psst… hazme un favor y ponte un paso a la izquierda para taparme la cara. Ahí viene {acreedor} y todavía le debo dos herraduras desde la última lluvia. Si pregunta por mí, dile que me tragué el desierto.»",
      List.of(
         new Choice(
            "bond_dp_1",
            "«¿Y por qué no le pagas de una vez?»",
            "«Porque si le pago, me va a mirar decepcionado por tardar tanto; si le debo, al menos todavía nos hablamos cada martes. Es todo un arte.»",
            4, false, false
         ),
         new Choice(
            "bond_dp_2",
            "«Ni sueñes que voy a mentirle por ti.»",
            "«Qué estricto saliste… igual ya me vio. Deséame suerte, que tiene el martillo en la mano.»",
            1, false, false
         )
      )
   );

   public static final BondDialogue BOND_INOCENTE_MAGO = new BondDialogue(
      "bond_favor_silencioso",
      "«La gente cruza de vereda cuando pasa {incomprendido}, pero no les hagas caso. El año pasado mi mula se desplomó con fiebre y él dejó un frasco tibio en la cerca antes del alba. Ni siquiera esperó a que le diera las gracias.»",
      List.of(
         new Choice(
            "bond_fs_1",
            "«Aun así, da un poco de escalofríos hablar con él.»",
            "«Sí, habla rarísimo… como si escuchara relojes donde no hay ninguno. Pero las manos no mienten, y a mi mula la salvó.»",
            3, false, false
         ),
         new Choice(
            "bond_fs_2",
            "«Tendré más cuidado antes de juzgarlo.»",
            "«Qué bueno oír eso. En un pueblo tan chico, basta un rumor para dejar solo a alguien toda la vida.»",
            5, false, false
         )
      )
   );

   // Section 3B NPC-to-NPC micro-events
   public static final String[] MICRO_DEUDA_CREADOR_BUFON = new String[]{
      "Otra vez sin mirar para acá, {rel_name}. ¿Mis monedas siguen \"en camino desde la costa\"?",
      "¡Hombre, {rel_name}! Justo iba a buscarte… en cuanto gane la apuesta de esta tarde te pago con intereses.",
      "Eso dijiste antes de las lluvias. No me traigas nada roto a la fragua hasta que saldes cuenta."
   };

   public static final String[] MICRO_RIVALIDAD_GOBERNANTE_REBELDE = new String[]{
      "Tranquilo esta noche, {rel_name}. No quiero recoger vidrios mañana.",
      "Preocúpate por los forasteros con dinero, {rel_name}. Yo solo estoy tomando aire.",
      "Eso espero. Buenas noches."
   };

   // Section 3B Companion Mentions
   public static final String MENTION_YEFRI =
      "«¿Hablaste con Yefri? Se hace el vividor todo el día, pero anoche pagó la sopa de un chico que llegó sin un centavo y salió silbando para que nadie lo viera.»";
   public static final String MENTION_FUKO =
      "«Si Fuko está todavía en el pueblo al mediodía, presta atención. Ella nunca pierde media jornada sin un motivo real.»";
   public static final String MENTION_SILAS =
      "«Con Silas no cruzo muchas palabras, pero mientras él esté apoyado en esa esquina, ningún ladrón se acerca al hotel.»";

   public static final String MENTION_YEFRI_BUBBLE =
      "¿Hablaste con Yefri? Se hace el vividor todo el día, pero anoche pagó la sopa de un chico que llegó sin un centavo y salió silbando para que nadie lo viera.";
   public static final String MENTION_FUKO_BUBBLE =
      "Si Fuko está todavía en el pueblo al mediodía, presta atención. Ella nunca pierde media jornada sin un motivo real.";
   public static final String MENTION_SILAS_BUBBLE =
      "Con Silas no cruzo muchas palabras, pero mientras él esté apoyado en esa esquina, ningún ladrón se acerca al hotel.";

   // Section 4A Domino: Player helped or gained high rep with bond
   public static final DominoDialogue DOMINO_HELPED_FRIENDLY = new DominoDialogue(
      "domino_helped_friendly",
      "«Oye, {amigo} me contó lo bien que te portaste hace un rato. En este pueblo las noticias buenas corren más despacio que las malas, pero me alegra que hayas pasado por aquí.»",
      List.of(
         new Choice(
            "dom_hf_1",
            "«Solo hice lo que tocaba.»",
            "«Pues hace falta más gente así en esta ruta. Si necesitas una mano con mi oficio, dímelo sin pena.»",
            4, false, false
         )
      )
   );

   public static final DominoDialogue DOMINO_HELPED_RESERVED = new DominoDialogue(
      "domino_helped_reserved",
      "«{amigo} habló bien de ti, y no suele regalar cumplidos a los forasteros. Eso me ahorra tener que vigilarte las manos.»",
      List.of(
         new Choice(
            "dom_hr_1",
            "«Me alegra ganarme algo de confianza aquí.»",
            "«La confianza en el desierto se gana despacio y se pierde en un segundo. Sigue así.»",
            4, false, false
         )
      )
   );

   // Section 4B Domino: Player hit or severely provoked bond
   public static final DominoDialogue DOMINO_HURT_PROTECTIVE = new DominoDialogue(
      "domino_hurt_protective",
      "«Ni te acerques. Ya sé lo que le hiciste a {amigo}. Si crees que puedes venir a golpear a nuestra gente y luego pedir favores como si nada, te equivocaste de aldea.»",
      List.of(
         new Choice(
            "dom_hp_1",
            "«Se salió de control, no era mi intención.»",
            "«Las disculpas dáselas a {amigo}, no a mí. Hasta que no arregles eso, aquí no tienes nada que buscar.»",
            -2, false, false
         ),
         new Choice(
            "dom_hp_2",
            "«Se lo buscó por bocón.»",
            "«¡Pues ahora te las ves conmigo!»",
            -15, true, true
         )
      )
   );

   public static final DominoDialogue DOMINO_HURT_SORROW = new DominoDialogue(
      "domino_hurt_sorrow",
      "«Vi a {amigo} sacudiéndose el polvo después de cruzarse contigo… pensé que eras distinto a los matones que trae esta carrera. Qué decepción.»",
      List.of(
         new Choice(
            "dom_hs_1",
            "«Lo siento. Me dejé llevar por la tensión.»",
            "«Ojalá fuera tan fácil borrarlo. Dale espacio y demuéstralo con hechos, no con palabras.»",
            0, false, false
         )
      )
   );

   // Section 4C Domino: Death of bond
   public static final String DOMINO_DEATH_BY_PLAYER =
      "«No tienes derecho a pronunciar el nombre de {amigo} en esta calle. Vete antes de que todo el pueblo recuerde dónde guarda las herramientas.»";

   public static final DominoDialogue DOMINO_DEATH_EXTERNAL = new DominoDialogue(
      "domino_death_external",
      "«El pueblo se siente demasiado callado desde que {amigo} ya no está… todavía me giro hacia la esquina esperando verlo cruzar. Sigue tu camino, viajero; hoy no tengo ánimos para conversar.»",
      List.of(
         new Choice(
            "dom_de_1",
            "«Lo siento mucho. Era buena gente.»",
            "«...Gracias. Cuídate allá afuera; esta tierra cobra demasiado caro.»",
            2, false, false
         )
      )
   );

   public static final DominoDialogue DOMINO_DEATH_RIVAL = new DominoDialogue(
      "domino_death_rival",
      "«Dicen que {rival} ya no va a volver a dar problemas por aquí. Debería sentir alivio, supongo… pero llevo media hora mirando su sitio vacío y lo único que siento es frío.»",
      List.of(
         new Choice(
            "dom_dr_1",
            "«Incluso un rival deja un hueco cuando se va.»",
            "«Sí. Al menos con él sabías exactamente dónde estabas parado. Que descanse, donde sea que esté.»",
            3, false, false
         )
      )
   );

   static {
      ARCHETYPE_SCRIPTS.put(NarrativeArchetype.INOCENTE, List.of(
         new NarrativeScript(
            "inocente_1", SceneKind.NORMAL,
            "«¿Escuchaste los pájaros al amanecer? Cuando cantan tan cerca del pozo dicen que el día no va a quemar tanto. Traes polvo hasta en las pestañas… toma, mojé este paño limpio.»",
            List.of(
               new Choice("ino_1_a", "«Gracias. Hacía rato nadie tenía un gesto así.»",
                  "«No cuesta nada, de verdad. Si todos nos ayudáramos un poco en el camino, nadie se quedaría tirado entre las piedras.»", 5, false, false),
               new Choice("ino_1_b", "«Guárdalo para alguien que de verdad lo necesite.»",
                  "«Eso dicen los que más cansados vienen. Déjame al menos llenarte la botella antes de que sigas.»", 3, false, false)
            )
         ),
         new NarrativeScript(
            "inocente_2", SceneKind.RACE,
            "«Ayer vi pasar a tres jinetes riéndose como si fueran de paseo. Me dio tanta alegría… quiero pensar que al final de esta carrera todos se dan la mano, ¿no?»",
            List.of(
               new Choice("ino_2_a", "«Ojalá fuera así, pero por ese premio muchos juegan sucio.»",
                  "«...Ya. El herrero me dijo lo mismo. Igual prefiero saludarlos con una sonrisa; a lo mejor así les cuesta un poco más ser crueles.»", 3, false, false),
               new Choice("ino_2_b", "«Si alguien llega entero, ya es motivo para celebrar.»",
                  "«¡Exacto! Solo cruzar todo este desierto ya parece un milagro. Te voy a estar deseando suerte desde aquí.»", 5, false, false)
            )
         ),
         new NarrativeScript(
            "inocente_3", SceneKind.CRACK,
            "«El mes pasado le presté mi única manta a un corredor que tiritaba. Juró devolverla en el siguiente relevo… todavía miro el camino cada tarde, por si acaso.»",
            List.of(
               new Choice("ino_3_a", "«No va a volver. Aprende a cuidar lo tuyo.»",
                  "«Lo sé, en el fondo lo sé. Pero si dejo de prestar lo poco que tengo, siento que el desierto me ganó por dentro.»", 1, false, false),
               new Choice("ino_3_b", "«Quizá no pudo regresar, no que no quisiera.»",
                  "«Eso quiero creer. Que llegó a la meta y está bien. Me hace dormir más tranquilo pensarlo así.»", 5, false, false)
            )
         ),
         new NarrativeScript(
            "inocente_4", SceneKind.NIGHT_OR_WEATHER,
            "«¿Te da miedo cuando se apagan los faroles del Saloon? A mí antes sí, hasta que descubrí que de noche las estrellas se ven más cerca del suelo.»",
            List.of(
               new Choice("ino_4_a", "«De noche el desierto es más peligroso que bonito.»",
                  "«Por eso dejo siempre esta linterna encendida en el porche. Para que nadie que venga perdido crea que el pueblo está vacío.»", 3, false, false),
               new Choice("ino_4_b", "«Es un buen truco para no pensar en lo malo.»",
                  "«No es un truco… bueno, un poco sí. Pero funciona mejor que encerrarse a temblar.»", 4, false, false)
            )
         ),
         new NarrativeScript(
            "inocente_5", SceneKind.PROVOCATION,
            "«¡Oye! Se te cayó una correa de la alforja… espera, te la ato yo antes de que la pise algún caballo.»",
            List.of(
               new Choice("ino_5_a", "«Suelta mis cosas. No te pedí ayuda.»",
                  "«Perdón… no quería molestarte. Pensé que no te habías dado cuenta. Ya me hago a un lado.»", -6, false, true),
               new Choice("ino_5_b", "«Disculpa, vengo tenso por el camino.»",
                  "«No pasa nada, el calor nos pone ariscos a todos. Listo, ya quedó firme.»", 4, false, false)
            )
         )
      ));

      ARCHETYPE_SCRIPTS.put(NarrativeArchetype.HOMBRE_CORRIENTE, List.of(
         new NarrativeScript(
            "corriente_1", SceneKind.NORMAL,
            "«Uf, baja un cambio, que levantas tierra hasta en el plato de sopa. Siéntate un minuto a la sombra; las piernas no son de fierro y el pueblo no se va a mover.»",
            List.of(
               new Choice("cor_1_a", "«Cinco minutos y sigo. ¿Cómo anda todo por acá?»",
                  "«Igual que siempre: mucho calor, poco silencio y la mitad de la gente jurando que mañana se hace rica. Lo normal.»", 4, false, false),
               new Choice("cor_1_b", "«No tengo tiempo para descansar.»",
                  "«Eso dijo el último que pasó corriendo y a las dos cuadras se le acalambró el caballo. Tú verás, amigo.»", 1, false, false)
            )
         ),
         new NarrativeScript(
            "corriente_2", SceneKind.RACE,
            "«A mí me preguntas por esa carrera y te digo la verdad: no entiendo qué se les perdió tan lejos. Un buen pan tibio, sombra a las tres y nadie disparándote… ¿qué más quiere uno?»",
            List.of(
               new Choice("cor_2_a", "«Hay gente que necesita saber hasta dónde llega.»",
                  "«Sí, supongo que a algunos les pica el alma si se quedan quietos. A mí con que no me rompan la cerca ya me basta.»", 3, false, false),
               new Choice("cor_2_b", "«Suena envidiable visto desde el desierto.»",
                  "«Cuando te canses de tragar arena, aquí siempre sobra una silla y un jarro de agua. Sin preguntas.»", 5, false, false)
            )
         ),
         new NarrativeScript(
            "corriente_3", SceneKind.CRACK,
            "«A veces pasan cientos de caras por esta calle y ninguna mira dos veces. Te saludan como quien saluda a un poste de madera y siguen de largo.»",
            List.of(
               new Choice("cor_3_a", "«Pues yo sí te estoy escuchando.»",
                  "«Ja… gracias. Qué tontería dije, ¿no? Es que después de tantos años en el mismo rincón, uno se pregunta si dejó alguna huella.»", 6, false, false),
               new Choice("cor_3_b", "«Así es la vida en un pueblo de paso.»",
                  "«Cierto. Alguien tiene que quedarse barriendo el polvo que levantan los demás. Me tocó a mí.»", 2, false, false)
            )
         ),
         new NarrativeScript(
            "corriente_4", SceneKind.NIGHT_OR_WEATHER,
            "«Qué manera de caer agua… cuando el barro se pega a las botas no hay jinete elegante que aguante. Pasa debajo del techo antes de que te agarre un resfrío tonto.»",
            List.of(
               new Choice("cor_4_a", "«Se agradece el techo. ¿Siempre llueve así aquí?»",
                  "«Dos veces al año, y las dos veces nos pilla con goteras nuevas. Pero al menos lava el olor a establo.»", 4, false, false),
               new Choice("cor_4_b", "«Un poco de agua no me va a detener.»",
                  "«Valiente, pero mojado hasta los huesos. Si estornudas en mitad del cañón, acuérdate de que te avisé.»", 2, false, false)
            )
         ),
         new NarrativeScript(
            "corriente_5", SceneKind.PROVOCATION,
            "«Eh, tranquilo. Tienes el ceño tan fruncido que asustas hasta a las mulas. ¿Mal tramo allá afuera o te cobraron de más en la tienda?»",
            List.of(
               new Choice("cor_5_a", "«Métete en tu vida, don nadie.»",
                  "«Mira, no busco pleito y tampoco me ofendo fácil. Pero hablándole así a medio pueblo vas a terminar durmiendo solo en las rocas.»", -7, false, true),
               new Choice("cor_5_b", "«Un tramo pesado, nada más.»",
                  "«Se nota. Respira hondo, suelta los hombros y tómate algo frío. Mañana todo pesa la mitad.»", 4, false, false)
            )
         )
      ));

      ARCHETYPE_SCRIPTS.put(NarrativeArchetype.HEROE, List.of(
         new NarrativeScript(
            "heroe_1", SceneKind.NORMAL,
            "«Buena postura, aunque cargas demasiado peso en el hombro derecho. Si te topas con una pendiente larga, ese detalle te va a costar cinco minutos… y aquí cinco minutos son la diferencia entre ganar o ser un pie de página.»",
            List.of(
               new Choice("her_1_a", "«Buen ojo. ¿Corriste antes por estas rutas?»",
                  "«Crucé este cañón cuando todavía no había ni letreros. Si quieres llegar entero, escucha al caballo antes que a tu orgullo.»", 4, false, false),
               new Choice("her_1_b", "«No necesito que nadie me mida.»",
                  "«Todo el mundo te mide en cuanto cruzas el arco del pueblo. Mejor acostúmbrate.»", 0, false, false)
            )
         ),
         new NarrativeScript(
            "heroe_2", SceneKind.RACE,
            "«Esta gente habla del premio como si el dinero fuera lo importante. El oro se gasta en un año; cruzar un continente cuando todos apuestan a que vas a caer… eso no te lo quita nadie.»",
            List.of(
               new Choice("her_2_a", "«Entonces compartimos el mismo motivo.»",
                  "«Bien. No aflojes el paso cuando te ardan los pulmones. Quiero ver hasta dónde llegas.»", 5, false, false),
               new Choice("her_2_b", "«El orgullo no compra comida ni caballos.»",
                  "«No. Pero es lo único que te levanta del suelo cuando ya no te queda nada más.»", 2, false, false)
            )
         ),
         new NarrativeScript(
            "heroe_3", SceneKind.CRACK,
            "«Mira esta cicatriz en la muñeca. Me la hice por intentar saltar una zanja que cualquiera habría rodeado. Todos aplaudieron… y yo pasé tres meses sin poder sostener las riendas.»",
            List.of(
               new Choice("her_3_a", "«Al menos aprendiste cuándo frenar.»",
                  "«Eso quiero pensar. Aunque cuando veo pasar a los punteros, todavía me pican las manos por hacer otra locura.»", 4, false, false),
               new Choice("her_3_b", "«Fue una estupidez arriesgar tanto.»",
                  "«Quizá. Pero prefiero una cicatriz por intentarlo que morir intacto mirando desde la vereda.»", 1, false, false)
            )
         ),
         new NarrativeScript(
            "heroe_4", SceneKind.NIGHT_OR_WEATHER,
            "«Alguien anda rondando las colinas del oeste desde que cayó el sol. Si esperan que me encierre con llave como el resto, van listos.»",
            List.of(
               new Choice("her_4_a", "«Si hay peligro, mejor cubrirnos la espalda.»",
                  "«Así se habla. Quédate atento al flanco alto; si bajan, no los dejamos entrar al pueblo.»", 5, false, false),
               new Choice("her_4_b", "«Salir solo de noche es buscar la tumba.»",
                  "«Quedarse temblando detrás de una puerta también es una forma de morirse.»", 1, false, false)
            )
         ),
         new NarrativeScript(
            "heroe_5", SceneKind.PROVOCATION,
            "«¿Vas a seguir caminando así o te vas a parar derecho? En esta ruta los que dudan terminan comiendo polvo del resto.»",
            List.of(
               new Choice("her_5_a", "«Hablas mucho para alguien que está parado aquí sin correr.»",
                  "«¡Cierra la boca! Todavía te pongo en el suelo antes de que alcances la montura. ¡Ven y pruébalo!»", -15, true, true),
               new Choice("her_5_b", "«Guarda esa energía para algo que valga la pena.»",
                  "«...Tienes razón. Ando buscando pelea donde no la hay. Sigue tu camino.»", 4, false, false)
            )
         )
      ));

      ARCHETYPE_SCRIPTS.put(NarrativeArchetype.CUIDADOR, List.of(
         new NarrativeScript(
            "cuidador_1", SceneKind.NORMAL,
            "«Quieto ahí. No des un paso más con esa bota descosida y esa cara de no haber comido desde ayer. Siéntate en ese banco antes de que te desplomes frente a mi puerta.»",
            List.of(
               new Choice("cui_1_a", "«Gracias, de verdad necesitaba un respiro.»",
                  "«Claro que sí. Todos vienen haciéndose los invencibles hasta que el sol les apaga las luces. Come despacio.»", 5, false, false),
               new Choice("cui_1_b", "«Estoy bien, no hace falta tanto escándalo.»",
                  "«Nunca están bien cuando dicen eso. Si te caes a media legua de aquí, ¿quién te va a recoger? Haz caso una vez.»", 2, false, false)
            )
         ),
         new NarrativeScript(
            "cuidador_2", SceneKind.RACE,
            "«Cada semana pasan muchachos con los ojos llenos de gloria y los bolsillos vacíos. Los organizadores cuentan las apuestas; a mí me toca coserles las heridas cuando el caballo les falla.»",
            List.of(
               new Choice("cui_2_a", "«Haces más por ellos que cualquiera en esta ruta.»",
                  "«Alguien tiene que hacerlo. Si por mí fuera, cerraba esta etapa y los mandaba a todos de vuelta a su casa.»", 5, false, false),
               new Choice("cui_2_b", "«Ellos eligieron correr sabiendo el riesgo.»",
                  "«Nadie sabe de verdad lo que duele la arena en una herida abierta hasta que la tiene encima.»", 1, false, false)
            )
         ),
         new NarrativeScript(
            "cuidador_3", SceneKind.CRACK,
            "«...Perdón, ¿qué me dijiste? Llevo desde antes del alba hirviendo agua y revisando vendas. A veces siento que si me siento cinco minutos, este pueblo entero se desarma.»",
            List.of(
               new Choice("cui_3_a", "«Tú también mereces descansar un rato.»",
                  "«Qué amable eres… pero no hoy. Hay dos caballos cojos en el corral y el boticario se quedó sin gasas. Ya descansaré en invierno.»", 5, false, false),
               new Choice("cui_3_b", "«No puedes cargar con los errores de todo el mundo.»",
                  "«Lo sé. Lo repito cada noche… y cada mañana vuelvo a abrir la puerta igual.»", 4, false, false)
            )
         ),
         new NarrativeScript(
            "cuidador_4", SceneKind.NIGHT_OR_WEATHER,
            "«¡Entra de una vez! El viento está levantando piedras sueltas y los animales se están poniendo nerviosos. Si te quedas afuera te va a caer un letrero encima.»",
            List.of(
               new Choice("cui_4_a", "«Voy adentro. ¿Están todos a salvo?»",
                  "«Falta que vuelvan dos del pozo, pero ya mandé aviso. Quédate cerca del fuego hasta que afloje.»", 5, false, false),
               new Choice("cui_4_b", "«Puedo cuidarme solo.»",
                  "«Eso juran todos los necios. Después no vengas golpeando mi ventana a medianoche.»", -2, false, false)
            )
         ),
         new NarrativeScript(
            "cuidador_5", SceneKind.PROVOCATION,
            "«Te dije que no tocaras esos frascos con las manos llenas de tierra. Si arruinas lo poco limpio que tengo, nos quedamos sin nada para curar a los heridos.»",
            List.of(
               new Choice("cui_5_a", "«Qué insoportable eres, no te debo nada.»",
                  "«¡Pues lárgate entonces! Y cuando te sangren las costillas en mitad del camino, cúrate con tu mal genio.»", -8, false, true),
               new Choice("cui_5_b", "«Perdón, no me fijé. No volverá a pasar.»",
                  "«...Está bien. Perdona el grito, llevo demasiadas horas sin pegar ojo.»", 4, false, false)
            )
         )
      ));

      ARCHETYPE_SCRIPTS.put(NarrativeArchetype.EXPLORADOR, List.of(
         new NarrativeScript(
            "explorador_1", SceneKind.NORMAL,
            "«¿Ves esa línea clara allá en el cerro? Todo el mundo sigue el camino marcado por las carretas, pero por arriba el viento pega de frente y el caballo se cansa la mitad.»",
            List.of(
               new Choice("exp_1_a", "«Se nota que te conoces estas tierras de memoria.»",
                  "«De memoria no; el desierto cambia de humor cada temporada. Hay que leerlo de nuevo cada mañana, como a un animal salvaje.»", 4, false, false),
               new Choice("exp_1_b", "«¿Por qué no vendes esas rutas a los corredores?»",
                  "«Porque el día que ponga precio a un camino, voy a sentir que trabajo en una oficina. Qué horror.»", 3, false, false)
            )
         ),
         new NarrativeScript(
            "explorador_2", SceneKind.RACE,
            "«Lo único bueno de esta carrera es que obliga a cruzar lugares donde no hay ni cercas ni aduanas. Lástima que los corredores vayan tan apurados que no miran nada.»",
            List.of(
               new Choice("exp_2_a", "«Si te detienes a mirar el paisaje, pierdes.»",
                  "«Depende de qué llames perder. Yo he visto amaneceres en el cañón que valen más que diez bolsas de oro.»", 2, false, false),
               new Choice("exp_2_b", "«A mí también me gustaría recorrerlo sin prisa.»",
                  "«Entonces cuando termines esta locura, tira el mapa y sigue hacia donde no haya huellas. Ahí empieza lo bueno.»", 5, false, false)
            )
         ),
         new NarrativeScript(
            "explorador_3", SceneKind.CRACK,
            "«Cada vez que me quedo más de cuatro días en una aldea, empiezo a notar las grietas del techo y el ruido de la misma puerta. Es la señal para ensillar e irme… aunque a veces me da rabia no saber quedarme.»",
            List.of(
               new Choice("exp_3_a", "«No hay nada malo en pertenecer al camino.»",
                  "«Eso me digo cuando el cielo está despejado. Cuando hace frío y no hay nadie al otro lado de la fogata, ya no suena tan poético.»", 4, false, false),
               new Choice("exp_3_b", "«Algún día encontrarás un lugar que valga la pena.»",
                  "«Ojalá. Pero tendría que tener ventanas muy grandes y ninguna cerradura.»", 5, false, false)
            )
         ),
         new NarrativeScript(
            "explorador_4", SceneKind.NIGHT_OR_WEATHER,
            "«Huele a tierra mojada desde el sur. En veinte minutos va a caer un aguacero de esos que borran los senderos. Perfecto para despistar a cualquiera que te venga siguiendo.»",
            List.of(
               new Choice("exp_4_a", "«¿Crees que alguien venga siguiendo a los corredores?»",
                  "«En esta carrera siempre hay alguien mirando desde una roca alta. Aprende a caminar donde la piedra no guarda pisadas.»", 4, false, false),
               new Choice("exp_4_b", "«Entonces será mejor buscar refugio rápido.»",
                  "«Refugio hay de sobra en las cuevas bajas. Solo revisa antes que no haya serpientes con la misma idea.»", 3, false, false)
            )
         ),
         new NarrativeScript(
            "explorador_5", SceneKind.PROVOCATION,
            "«Si sigues mirando el suelo así, vas a pasar de largo la única curva buena del valle. Levanta la cabeza, viajero.»",
            List.of(
               new Choice("exp_5_a", "«Nadie te pidió lecciones de cómo caminar.»",
                  "«Ja, perfecto. Piérdete con estilo, entonces. El desierto adora a la gente terca.»", -5, false, true),
               new Choice("exp_5_b", "«Buen punto. ¿Qué debo buscar en el horizonte?»",
                  "«Las rocas partidas en dos hacia el noreste. Cuando las veas alineadas, vas por buen rumbo.»", 4, false, false)
            )
         )
      ));

      ARCHETYPE_SCRIPTS.put(NarrativeArchetype.REBELDE, List.of(
         new NarrativeScript(
            "rebelde_1", SceneKind.NORMAL,
            "«Otro con cara de obedecer reglamentos. Mira, mientras no vengas a cobrar impuestos ni a contarme qué bonita es la ley, puedes pasar por mi lado sin que tengamos problemas.»",
            List.of(
               new Choice("reb_1_a", "«Solo voy de paso. No represento a nadie.»",
                  "«Mejor. Aquí sobran los que llegan con papel timbrado y se van con lo que no trabajaron.»", 4, false, false),
               new Choice("reb_1_b", "«Sin reglas este lugar sería un matadero.»",
                  "«¿Y qué crees que es ahora? Solo que los que matan llevan traje limpio y palco reservado.»", 0, false, false)
            )
         ),
         new NarrativeScript(
            "rebelde_2", SceneKind.RACE,
            "«¿Sabes qué me da asco de esa carrera? Que los mismos señores que cerraron los pozos del valle ahora aplauden desde la meta mientras ustedes se rompen los huesos para entretenerlos.»",
            List.of(
               new Choice("reb_2_a", "«Entonces ganarles en su propio juego es la mejor venganza.»",
                  "«...Mira, esa es la primera respuesta inteligente que escucho en todo el día. Si les quitas el premio de las narices, invítame un trago.»", 5, false, false),
               new Choice("reb_2_b", "«Yo corro por mis propios motivos, no por ellos.»",
                  "«Todos dicen eso al principio. Asegúrate de no terminar vendiéndoles el alma en la última etapa.»", 2, false, false)
            )
         ),
         new NarrativeScript(
            "rebelde_3", SceneKind.CRACK,
            "«Me echaron de tres pueblos por no agachar la cabeza. Pensé que no me importaba… hasta que anoche escuché música en el Saloon y me di cuenta de que no tenía con quién sentarme adentro.»",
            List.of(
               new Choice("reb_3_a", "«No hace falta bajar la cabeza para tener aliados.»",
                  "«Fácil decirlo. La gente suele querer obediencia y la llama amistad. Pero… gracias por no mirarme como a un perro rabioso.»", 5, false, false),
               new Choice("reb_3_b", "«Si golpeas a todo el que se acerca, terminarás solo.»",
                  "«Tch. Hablas igual que mi viejo. Pero no te voy a mentir… algo de razón llevas.»", 2, false, false)
            )
         ),
         new NarrativeScript(
            "rebelde_4", SceneKind.NIGHT_OR_WEATHER,
            "«Me gusta esta hora. Cuando los cobardes cierran los postigos y la calle queda limpia, por fin se puede respirar sin que nadie te diga dónde pisar.»",
            List.of(
               new Choice("reb_4_a", "«Parece que disfrutas el peligro.»",
                  "«Disfruto el silencio. Y saber exactamente de dónde viene el golpe si alguien se atreve.»", 3, false, false),
               new Choice("reb_4_b", "«Cuida tu espalda igual; la noche no tiene bandos.»",
                  "«Lo sé de sobra. Nunca duermo con las dos botas fuera.»", 4, false, false)
            )
         ),
         new NarrativeScript(
            "rebelde_5", SceneKind.PROVOCATION,
            "«Me estás tapando el paso y ya tuve un día de perros. Muévete o te muevo yo.»",
            List.of(
               new Choice("reb_5_a", "«Inténtalo si te alcanzan los puños.»",
                  "«¡Por fin alguien que no llora! ¡A ver cuánto aguantas de pie!»", -15, true, true),
               new Choice("reb_5_b", "«Tranquilo, paso por el costado. No quiero pleito contigo.»",
                  "«...Bien. Al menos sabes elegir tus peleas. Larga vida en la ruta.»", 4, false, false)
            )
         )
      ));

      ARCHETYPE_SCRIPTS.put(NarrativeArchetype.AMANTE, List.of(
         new NarrativeScript(
            "amante_1", SceneKind.NORMAL,
            "«Qué luz tan rara trae esta tarde… pinta la madera de cobre y hace que hasta el polvo parezca oro. Tienes ojos de alguien que corre tras algo que le quema en el pecho.»",
            List.of(
               new Choice("ama_1_a", "«Ojalá fuera tan poético. Solo intento no quedarme atrás.»",
                  "«Nadie cruza un desierto entero solo por inercia. Aunque no lo digas en voz alta, algo te está llamando desde la meta.»", 4, false, false),
               new Choice("ama_1_b", "«Tienes una forma bonita de ver un lugar tan seco.»",
                  "«Si uno no busca belleza en lo árido, termina volviéndose igual de duro que las piedras.»", 5, false, false)
            )
         ),
         new NarrativeScript(
            "amante_2", SceneKind.RACE,
            "«Me hipnotiza ver pasar a los jinetes cuando el caballo y la persona respiran al mismo ritmo. Es casi una danza… brutal, sí, pero imposible de apartar la vista.»",
            List.of(
               new Choice("ama_2_a", "«Cuando el caballo confía en ti, de verdad se siente así.»",
                  "«Cuídalo como a un tesoro, entonces. Un vínculo así vale más que cualquier trofeo frío.»", 5, false, false),
               new Choice("ama_2_b", "«Desde arriba se siente más como polvo, sudor y dolor.»",
                  "«Todas las cosas que importan duelen un poco. Si no dolieran, nadie escribiría canciones sobre ellas.»", 3, false, false)
            )
         ),
         new NarrativeScript(
            "amante_3", SceneKind.CRACK,
            "«La gente llega, ríe conmigo una noche, promete escribir desde la siguiente ciudad… y al amanecer solo queda el hueco de sus herraduras en la arena. A veces me pregunto por qué sigo encariñándome.»",
            List.of(
               new Choice("ama_3_a", "«Los buenos momentos no dejan de valer porque sean cortos.»",
                  "«Qué frase tan cruel y tan cierta… supongo que prefiero arder un rato que pasar la vida entero tibio.»", 5, false, false),
               new Choice("ama_3_b", "«No te prometo cartas, pero me acordaré de esta charla.»",
                  "«Con eso me basta. Un recuerdo honesto pesa más que mil promesas vacías.»", 5, false, false)
            )
         ),
         new NarrativeScript(
            "amante_4", SceneKind.NIGHT_OR_WEATHER,
            "«Mira ese cielo rojo antes de que se apague del todo. Qué desperdicio que medio pueblo esté encerrado contando monedas en vez de mirar afuera.»",
            List.of(
               new Choice("ama_4_a", "«Un minuto de calma no le hace daño a nadie.»",
                  "«Exacto. Respira hondo y guárdate este color en la memoria para cuando el camino se ponga gris.»", 4, false, false),
               new Choice("ama_4_b", "«El cielo no paga la posada.»",
                  "«No… pero te recuerda por qué vale la pena seguir vivo para pagarla mañana.»", 2, false, false)
            )
         ),
         new NarrativeScript(
            "amante_5", SceneKind.PROVOCATION,
            "«Qué gesto tan amargo llevas. ¿Quién te rompió la sonrisa allá en el camino?»",
            List.of(
               new Choice("ama_5_a", "«Ahórrate las cursilerías, me das dolor de cabeza.»",
                  "«Qué triste debe ser cargar un corazón tan seco. Sigue corriendo, entonces… ojalá nunca te alcances a ti mismo.»", -7, false, true),
               new Choice("ama_5_b", "«Solo es cansancio. No es contigo.»",
                  "«Me alivia oírlo. Ven, tómate un segundo; no dejes que la prisa te vuelva piedra.»", 4, false, false)
            )
         )
      ));

      ARCHETYPE_SCRIPTS.put(NarrativeArchetype.CREADOR, List.of(
         new NarrativeScript(
            "creador_1", SceneKind.NORMAL,
            "«No te apoyes en esa mesa, la unión todavía está fresca. Dos milímetros de desvío y en tres semanas el calor del desierto la parte en dos. La gente ya no sabe hacer cosas que duren.»",
            List.of(
               new Choice("cre_1_a", "«Se ve sólido desde aquí. Tienes buena mano.»",
                  "«\"Se ve\" no sirve. Tiene que aguantar golpes, lluvia y descuidos. Si quieres que revise tu equipo, dámelo, pero no me apures.»", 4, false, false),
               new Choice("cre_1_b", "«A veces lo rápido sirve más que lo perfecto.»",
                  "«Eso dicen los que compran herraduras baratas y terminan caminando descalzos en el cañón.»", 0, false, false)
            )
         ),
         new NarrativeScript(
            "creador_2", SceneKind.RACE,
            "«Todo el mundo habla de los jinetes, pero nadie mira las sillas de montar, los ejes de las carretas ni el temple del acero que los sostiene. Sin un buen artesano detrás, el mejor corredor no llega ni al primer río.»",
            List.of(
               new Choice("cre_2_a", "«Tienes razón. Sin buen equipo no hay carrera.»",
                  "«Al fin alguien con cabeza. Cuida el cuero, aceita el metal y respeta el trabajo de quien te salvó el pellejo sin salir en los diarios.»", 5, false, false),
               new Choice("cre_2_b", "«Al final el que arriesga el cuerpo es el jinete.»",
                  "«Y el que decide si el estribo aguanta o se corta en un salto soy yo. Cada quien carga su parte.»", 2, false, false)
            )
         ),
         new NarrativeScript(
            "creador_3", SceneKind.CRACK,
            "«Tiré tres piezas al fuego esta semana. Ninguna estaba mal… pero ninguna era lo que tenía en la cabeza. A veces creo que me voy a morir dejando puros borradores.»",
            List.of(
               new Choice("cre_3_a", "«Una obra terminada siempre vale más que una perfecta que no existe.»",
                  "«...Duele oírlo, porque sé que llevas razón. Mañana termino esta, con sus defectos y todo.»", 5, false, false),
               new Choice("cre_3_b", "«Si te conformas con menos, dejarías de ser quien eres.»",
                  "«Exacto. Aunque esa manía me cueste el sueño, no sé trabajar de otra manera.»", 4, false, false)
            )
         ),
         new NarrativeScript(
            "creador_4", SceneKind.NIGHT_OR_WEATHER,
            "«¿Por qué sigo con la lámpara encendida? Porque de noche nadie viene a regatear precios ni a preguntar si \"ya está listo\". Solo estamos el material y yo.»",
            List.of(
               new Choice("cre_4_a", "«Te dejo trabajar tranquilo entonces.»",
                  "«Gracias. Y si mañana necesitas ajustar algo antes de salir, pasa temprano, cuando el pulso está firme.»", 4, false, false),
               new Choice("cre_4_b", "«Te vas a arruinar la vista con tan poca luz.»",
                  "«Las manos ya saben dónde golpear sin mirar. Lo difícil es callar la cabeza.»", 3, false, false)
            )
         ),
         new NarrativeScript(
            "creador_5", SceneKind.PROVOCATION,
            "«Traes el filo mellado y lleno de muescas. ¿Usaste esa herramienta para abrir latas o para picar piedras?»",
            List.of(
               new Choice("cre_5_a", "«No te metas en cómo uso mis cosas, viejo terco.»",
                  "«Pues quédate con tu chatarra entonces. Cuando se te parta en la mano, no vengas llorando a mi puerta.»", -7, false, true),
               new Choice("cre_5_b", "«El camino no perdona. ¿Puedes salvarlo?»",
                  "«Milagros no hago, pero al menos lo dejo digno de volver a usarse. Espera un segundo.»", 4, false, false)
            )
         )
      ));

      ARCHETYPE_SCRIPTS.put(NarrativeArchetype.BUFON, List.of(
         new NarrativeScript(
            "bufon_1", SceneKind.NORMAL,
            "«¡Abran paso! Llegó el próximo millonario… o la próxima cena de los buitres, todavía no cierran las apuestas. Dime, ¿te pongo monedas a favor o me compro mejor un buen sombrero?»",
            List.of(
               new Choice("buf_1_a", "«Apuesta todo a mí y te compras dos sombreros.»",
                  "«¡Esa es la actitud! Aunque por si acaso voy a guardar unas monedas en la bota… uno nunca sabe dónde pisa el caballo.»", 4, false, false),
               new Choice("buf_1_b", "«Qué boca tan grande tienes.»",
                  "«Y qué oído tan fino, amigo. En este pueblo el que no sabe reírse del desastre se vuelve loco antes del jueves.»", 2, false, false)
            )
         ),
         new NarrativeScript(
            "bufon_2", SceneKind.RACE,
            "«Me encanta la Steel Ball Run: reúne en el mismo desierto a santos, estafadores, ricos aburridos y locos con demasiado talento. Es mejor que el teatro… y además la entrada es gratis.»",
            List.of(
               new Choice("buf_2_a", "«¿Y tú en cuál de esos grupos entras?»",
                  "«Yo soy el que vende entradas falsas en la puerta y te avisa cuando viene el guardia. Un oficio digno.»", 4, false, false),
               new Choice("buf_2_b", "«Te ríes ahora, pero allá afuera muere gente.»",
                  "«...Ya lo sé. Más de los que salen en el periódico. Si no hago un chiste de vez en cuando, me paso el día mirando el suelo.»", 3, false, false)
            )
         ),
         new NarrativeScript(
            "bufon_3", SceneKind.CRACK,
            "«¿Por qué siempre sonrío? Porque la última vez que me puse serio perdí a mi socio y medio pueblo se quedó callado. La risa es mala armadura, pero pesa menos que el hierro.»",
            List.of(
               new Choice("buf_3_a", "«Conmigo no hace falta que hagas el show.»",
                  "«Uy, cuidado, que me vas a arruinar la reputación de tipo sin corazón. Pero… se agradece. En serio.»", 5, false, false),
               new Choice("buf_3_b", "«Mientras te mantenga entero, sirve.»",
                  "«Esa es la idea. Y si alguna vez ves que dejo de bromear… corre, porque se pudrió todo.»", 4, false, false)
            )
         ),
         new NarrativeScript(
            "bufon_4", SceneKind.NIGHT_OR_WEATHER,
            "«Psst. Qué buena hora para pasear solo con cara de distraído. Si vas hacia el barranco mañana, revisa la cincha dos veces; anoche vi a dos graciosos merodeando los establos.»",
            List.of(
               new Choice("buf_4_a", "«¿Por qué me avisas gratis?»",
                  "«Porque si te sabotean antes de salir, pierdo la apuesta que hice por ti. No te emociones, es puro negocio… casi.»", 4, false, false),
               new Choice("buf_4_b", "«Gracias. Te debo una.»",
                  "«Anótala con tinta firme, que yo cobro favores en los momentos más incómodos.»", 5, false, false)
            )
         ),
         new NarrativeScript(
            "bufon_5", SceneKind.PROVOCATION,
            "«Oye, esa cara larga le quita clientes a la cuadra. ¿Te picó un escorpión o naciste así de serio?»",
            List.of(
               new Choice("buf_5_a", "«Un chiste más y te cierro la boca yo mismo.»",
                  "«¡Alto ahí, fiera! Qué carácter tan delicado. Tranquilo, ya guardo las bromas… por cinco minutos.»", -5, false, true),
               new Choice("buf_5_b", "«Nací así. ¿Algún problema?»",
                  "«Ninguno, ninguno. Al menos los bandidos te van a pensar dos veces antes de asaltarte.»", 3, false, false)
            )
         )
      ));

      ARCHETYPE_SCRIPTS.put(NarrativeArchetype.SABIO, List.of(
         new NarrativeScript(
            "sabio_1", SceneKind.NORMAL,
            "«Bebes rápido cuando llegas a un pozo y respiras corto al hablar. Estás gastando más energía en la prisa que en el recorrido. Así no se cruza un continente.»",
            List.of(
               new Choice("sab_1_a", "«Entonces, ¿cuál es el secreto para aguantar?»",
                  "«Ritmo. El desierto no mata al más lento; mata al que corre cuando debería observar y duda cuando debería moverse.»", 4, false, false),
               new Choice("sab_1_b", "«No pedí un sermón, solo agua.»",
                  "«El agua dura una hora. Entender cómo no morirte de sed dura toda la carrera. Toma ambas cosas.»", 1, false, false)
            )
         ),
         new NarrativeScript(
            "sabio_2", SceneKind.RACE,
            "«He registrado cada etapa desde la salida. Los que lideran el primer tramo rara vez tocan la meta: el orgullo los vuelve predecibles, y en esta ruta lo predecible muere primero.»",
            List.of(
               new Choice("sab_2_a", "«¿Tienes algún consejo sobre lo que viene adelante?»",
                  "«Desconfía de los tramos demasiado tranquilos. Cuando el camino parece fácil, suele ser porque alguien ya preparó el tablero antes que tú.»", 4, false, false),
               new Choice("sab_2_b", "«Hablas de los corredores como si fueran piezas de ajedrez.»",
                  "«Porque los organizadores los mueven como tales. Mi trabajo es recordarles que todavía pueden pensar por sí mismos.»", 4, false, false)
            )
         ),
         new NarrativeScript(
            "sabio_3", SceneKind.CRACK,
            "«Hace años tuve un aprendiz tan brillante como terco. Le di todos los mapas correctos, menos una advertencia sobre su propia ambición. No volvió del tercer paso.»",
            List.of(
               new Choice("sab_3_a", "«No fue culpa tuya lo que eligió hacer.»",
                  "«Quizá. Pero la verdad sin compasión a veces empuja igual que una mentira. Por eso hoy hablo menos y escucho más.»", 5, false, false),
               new Choice("sab_3_b", "«Al menos lo que aprendiste puede salvar a otros.»",
                  "«Eso espero. Sería una lástima que tanto silencio no sirviera para nadie.»", 4, false, false)
            )
         ),
         new NarrativeScript(
            "sabio_4", SceneKind.NIGHT_OR_WEATHER,
            "«El viento del norte trae arena fina y silenciosa. Mañana la visibilidad será mala a mediodía. Quien salga sin planificar el agua se va a extraviar antes de las dos.»",
            List.of(
               new Choice("sab_4_a", "«Gracias por el dato. Lo tendré en cuenta.»",
                  "«No me des las gracias; úsalo. Un buen consejo que se queda en el aire es solo ruido.»", 4, false, false),
               new Choice("sab_4_b", "«¿Nunca duermes?»",
                  "«Poco. Cuando uno carga demasiados nombres en la memoria, las noches son largas.»", 3, false, false)
            )
         ),
         new NarrativeScript(
            "sabio_5", SceneKind.PROVOCATION,
            "«Te mueves con demasiada confianza para alguien que apenas conoce el terreno.»",
            List.of(
               new Choice("sab_5_a", "«Tú qué sabes de lo que puedo hacer, viejo.»",
                  "«Sé lo suficiente para ver que te molesta una verdad dicha en voz baja. Sigue, entonces; el desierto es un maestro mucho menos amable que yo.»", -6, false, true),
               new Choice("sab_5_b", "«Si sabes algo que no veo, dímelo directo.»",
                  "«Mejor. Mira el horizonte antes de galopar y nunca subestimes al rival que no hace ruido.»", 4, false, false)
            )
         )
      ));

      ARCHETYPE_SCRIPTS.put(NarrativeArchetype.MAGO, List.of(
         new NarrativeScript(
            "mago_1", SceneKind.NORMAL,
            "«Qué curioso… cuando pasaste junto al farol, la llama se inclinó hacia ti sin que soplara viento. La mayoría cree que esta es solo una carrera de caballos. Pobres ingenuos.»",
            List.of(
               new Choice("mag_1_a", "«¿A qué te refieres exactamente?»",
                  "«A que el aire alrededor de ciertos viajeros vibra distinto. Si alguna vez sientes que el tiempo tropieza o que una sombra se mueve tarde… no creas que es el sol.»", 4, false, false),
               new Choice("mag_1_b", "«Hablas puras tonterías para asustar a la gente.»",
                  "«Ojalá fueran tonterías. Sería mucho más cómodo vivir con los ojos cerrados como el resto del pueblo.»", -1, false, false)
            )
         ),
         new NarrativeScript(
            "mago_2", SceneKind.RACE,
            "«¿De verdad crees que movieron tanto dinero y tanta gente solo para ver qué caballo corre más rápido? Cuando alguien arma un tablero de este tamaño, el premio visible nunca es el verdadero premio.»",
            List.of(
               new Choice("mag_2_a", "«¿Sabes qué buscan realmente?»",
                  "«Piezas sueltas. Fragmentos que cambian las reglas del mundo para quien sepa leerlos. Mantén los ojos abiertos cuando la tierra brille donde no debería.»", 5, false, false),
               new Choice("mag_2_b", "«A mí solo me importa llegar primero.»",
                  "«Admirable sencillez. Lástima que las fuerzas que despiertan en esta ruta no respeten las líneas de meta.»", 2, false, false)
            )
         ),
         new NarrativeScript(
            "mago_3", SceneKind.CRACK,
            "«Durante años creí que podía medir cualquier fenómeno en un frasco o una fórmula. Hasta que vi a un hombre doblar el aire con una mirada frente a la estación. Desde entonces duermo con la luz prendida.»",
            List.of(
               new Choice("mag_3_a", "«Entonces no lo sabes todo, después de todo.»",
                  "«...No. Y admitirlo me quema la garganta. Pero al menos sé lo bastante para no subestimar lo invisible.»", 4, false, false),
               new Choice("mag_3_b", "«Suena a que te topaste con un Usuario de Stand.»",
                  "«Llámalo como quieras. El nombre no lo hace menos peligroso. Ten cuidado con a quién le das la espalda.»", 5, false, false)
            )
         ),
         new NarrativeScript(
            "mago_4", SceneKind.NIGHT_OR_WEATHER,
            "«No pises ese círculo de ceniza. No es superstición; es solo una marca para saber si algo cruzó la plaza mientras el pueblo dormía. Anoche se borró hacia el este.»",
            List.of(
               new Choice("mag_4_a", "«¿Pudo ser simplemente el viento?»",
                  "«El viento no borra una línea recta de tres pasos y deja el resto intacto. Si sigues hacia el este, lleva los sentidos bien despiertos.»", 4, false, false),
               new Choice("mag_4_b", "«Me das escalofríos.»",
                  "«El escalofrío es útil. Mantiene vivo a quien tiene la sensatez de escucharlo.»", 3, false, false)
            )
         ),
         new NarrativeScript(
            "mago_5", SceneKind.PROVOCATION,
            "«Tienes la mirada pesada. Demasiado poder cerca y muy poca paciencia para entenderlo.»",
            List.of(
               new Choice("mag_5_a", "«Cierra la boca, charlatán, antes de que te haga tragar tus frascos.»",
                  "«Qué temperamento tan primitivo… vete. Cuando te topes con algo que no puedas golpear con los puños, te acordarás de esta charla.»", -7, false, true),
               new Choice("mag_5_b", "«Si tienes algo útil que ofrecer, muéstralo sin rodeos.»",
                  "«Directo. Me agrada. Tengo un tónico que despeja la mente cuando todo se vuelve confuso… por el precio justo.»", 4, false, false)
            )
         )
      ));

      ARCHETYPE_SCRIPTS.put(NarrativeArchetype.GOBERNANTE, List.of(
         new NarrativeScript(
            "gobernante_1", SceneKind.NORMAL,
            "«Baja el trote al entrar al pueblo. Aquí hay niños cruzando la calle y gente trabajando; tu prisa termina donde empieza el respeto por este lugar. ¿Nos entendemos?»",
            List.of(
               new Choice("gob_1_a", "«Entendido. No vengo a causar problemas.»",
                  "«Bien. Así da gusto tratar con forasteros. El abrevadero está junto al establo y el Hotel tiene lugar arriba. Si necesitas algo serio, búscame.»", 5, false, false),
               new Choice("gob_1_b", "«No sabía que eras dueño de la calle.»",
                  "«No soy dueño de nada. Soy el que responde cuando un idiota atropella a alguien y sigue de largo. Así que sí: aquí mando yo.»", -2, false, false)
            )
         ),
         new NarrativeScript(
            "gobernante_2", SceneKind.RACE,
            "«Esta carrera nos deja monedas en la tienda, no lo voy a negar. Pero también trae matones, deudas y pólvora seca. Cada vez que llega una etapa, paso tres días sin dormir esperando que no arda el pueblo.»",
            List.of(
               new Choice("gob_2_a", "«Haces un buen trabajo manteniendo esto en pie.»",
                  "«No busco aplausos, busco paz. Pero… se agradece que alguien de afuera note lo que cuesta sostener cuatro paredes en medio del desierto.»", 5, false, false),
               new Choice("gob_2_b", "«Si te molesta tanto, cierra el paso.»",
                  "«Si fuera tan fácil ya lo habría hecho. El pueblo necesita ese dinero para pasar el invierno. Gobernar es elegir siempre el daño menor.»", 2, false, false)
            )
         ),
         new NarrativeScript(
            "gobernante_3", SceneKind.CRACK,
            "«Todos me miran esperando que tenga la respuesta correcta cuando algo sale mal. No tienen idea de cuántas veces decido con el estómago apretado, rezando por no equivocarme.»",
            List.of(
               new Choice("gob_3_a", "«Nadie nace sabiendo cargar con un pueblo entero.»",
                  "«...No digas eso muy fuerte, que se me cae la fachada. Gracias, viajero. A veces cansa fingir que uno es de piedra.»", 5, false, false),
               new Choice("gob_3_b", "«Mientras sigas dando la cara, ya haces más que la mayoría.»",
                  "«Eso intento. Cuando deje de dar la cara, será hora de colgar las botas.»", 4, false, false)
            )
         ),
         new NarrativeScript(
            "gobernante_4", SceneKind.NIGHT_OR_WEATHER,
            "«Hora de despejar la calle. Si no tienes asunto urgente, busca una cama y descansa; de noche cualquier sombra parece amenaza y mis nervios ya están bastante cortos.»",
            List.of(
               new Choice("gob_4_a", "«Solo doy una última vuelta y entro al Hotel.»",
                  "«Hazlo rápido y mantén las manos visibles cerca de los puestos. Buenas noches.»", 4, false, false),
               new Choice("gob_4_b", "«¿Esperas problemas esta noche?»",
                  "«Siempre espero problemas. Por eso este pueblo sigue en pie mientras otros solo son madera quemada.»", 3, false, false)
            )
         ),
         new NarrativeScript(
            "gobernante_5", SceneKind.PROVOCATION,
            "«Te advertí que no levantaras la voz frente al Saloon. Da media vuelta y cálmate antes de que esto escale.»",
            List.of(
               new Choice("gob_5_a", "«¿Y qué vas a hacer si no me da la gana?»",
                  "«¡Entonces aprendes modales contra el suelo, insolente!»", -15, true, true),
               new Choice("gob_5_b", "«Tienes razón, me pasé. Ya bajo el tono.»",
                  "«...Correcto. Saber frenar a tiempo también es señal de carácter. Sigue tu noche en paz.»", 4, false, false)
            )
         )
      ));
   }

   private HabitantNarrativeBank() {
   }

   public static List<NarrativeScript> scriptsFor(NarrativeArchetype archetype) {
      return ARCHETYPE_SCRIPTS.getOrDefault(
         archetype == null ? NarrativeArchetype.HOMBRE_CORRIENTE : archetype,
         ARCHETYPE_SCRIPTS.get(NarrativeArchetype.HOMBRE_CORRIENTE)
      );
   }

   @Nullable
   public static NarrativeScript findScript(NarrativeArchetype archetype, String id) {
      if (id == null) {
         return null;
      }
      for (NarrativeScript s : scriptsFor(archetype)) {
         if (s.id().equals(id)) {
            return s;
         }
      }
      return null;
   }

   @Nullable
   public static BondDialogue bondDialogueFor(NarrativeArchetype archetype) {
      return switch (archetype) {
         case GOBERNANTE -> BOND_GOBERNANTE_REBELDE;
         case CUIDADOR -> BOND_CUIDADOR_HEROE;
         case BUFON -> BOND_BUFON_CREADOR;
         case INOCENTE -> BOND_INOCENTE_MAGO;
         default -> null;
      };
   }
}
