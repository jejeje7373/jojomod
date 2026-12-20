package com.jojo.mod.mob.lore;

import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;

/**
 * Progressive 4-stage first-person narrative discovery bank for all 20 built-in Habitante profiles.
 * Zero internal metadata or third-person narration is ever exposed to the player.
 */
public final class HabitantProgressiveLoreBank {
   public record StoryStage(
      String npcLine,
      String optionALabel,
      String replyA,
      String optionBLabel,
      String replyB
   ) {
   }

   private static final Map<String, StoryStage[]> PROFILES = new HashMap<>();

   private static final StoryStage[] DEFAULT_STAGES = new StoryStage[]{
      new StoryStage(
         "«Llevo años mirando pasar gente por esta calle, {player}. Siempre reviso que quede agua en el balde de la puerta antes de acostarme, aunque no espere a nadie.»",
         "«¿Por qué dejas agua si no esperas visitas?»",
         "«Costumbre vieja, supongo. Nunca sabes quién llega con la garganta seca después de anochecer.»",
         "«Es un buen gesto para los que van de paso.»",
         "«Alguien tiene que acordarse de los que vienen detrás, ¿no?»"
      ),
      new StoryStage(
         "«No siempre viví en un pueblo tan quieto, ¿sabes? Antes de llegar aquí… bueno, mejor dejamos eso. Tengo que barrer el porche antes de que baje el viento.»",
         "«Parecía que ibas a contar algo importante.»",
         "«Solo recuerdos que ya juntaron demasiado polvo, {player}. Otro día quizá.»",
         "«Entendido, no te quito más tiempo.»",
         "«Gracias por no hurgar donde todavía pica, viajero.»"
      ),
      new StoryStage(
         "«La primera vez que crucé este valle iba solo y sin una moneda. Un viejo me abrió su corral sin preguntarme de dónde venía ni qué había hecho. Desde entonces no sé cerrar la puerta con llave.»",
         "«Le devolviste el favor a todo el pueblo.»",
         "«Eso intento. Cada vez que ayudo a un desconocido siento que saldo un poco aquella noche.»",
         "«No todo el mundo merece esa confianza.»",
         "«Lo sé, {player}. Pero prefiero equivocarme por abrir la mano que volverme piedra.»"
      ),
      new StoryStage(
         "«Ya te conozco el paso antes de que dobles la esquina, {player}. A veces me da miedo quedarme aquí viendo partir a todo el mundo, pero mientras tú regreses entero, vale la pena seguir.»",
         "«Siempre es bueno volver a esta calle.»",
         "«Y aquí tendrás siempre silla y sombra cuando el camino te pese, amigo.»",
         "«Cuídate mientras sigo en la ruta.»",
         "«Ve con calma, {player}. Ya sabes dónde encontrarme.»"
      )
   };

   static {
      // 1. horse_vet
      PROFILES.put("horse_vet", new StoryStage[]{
         new StoryStage(
            "«Primero miro los cascos y las cinchas, luego miro la cara del jinete. Si tu caballo respira parejo, recién ahí me siento a conversar.»",
            "«Tratas a los caballos mejor que a la gente.»",
            "«Un caballo nunca miente cuando está cansado. Los hombres, en cambio, presumen hasta reventar.»",
            "«Eso dice mucho de tu oficio.»",
            "«Son cuarenta años limpiando errores ajenos con paño tibio y paciencia.»"
         ),
         new StoryStage(
            "«¿Ves esta marca blanca en mi costilla? Me la gané una noche de lluvia desatando una yegua… pero bueno, el dueño ni siquiera volvió a buscarla. No importa.»",
            "«¿De verdad la dejaron atada bajo la lluvia?»",
            "«La gente con prisa olvida rápido lo que no puede montar. Mejor hablemos de tu montura.»",
            "«Debió ser un golpe muy duro.»",
            "«Dolió menos que escucharla relinchar sola en la oscuridad. Dejémoslo ahí.»"
         ),
         new StoryStage(
            "«Hace años trabajé para un rancho que corría potros hasta partirles los tendones para ganar apuestas. Una madrugada corté las sogas de los seis y me fui con lo puesto. La alazana me pateó el pecho al salir… y aun así fue la mejor noche de mi vida.»",
            "«Salvaste a esos seis animales tú solo.»",
            "«No pude salvar a los anteriores, {player}. Por eso ahora no dejo pasar ni una espuela de más frente a mi puerta.»",
            "«Arriesgaste todo por ellos.»",
            "«Si no los cuidamos nosotros, ¿quién lo hace cuando suena el disparo de salida?»"
         ),
         new StoryStage(
            "«Contigo ya no tengo que revisar si traes el látigo gastado, {player}. A veces soy demasiado duro con los corredores antes de conocerlos, lo admito… pero contigo sé que tu caballo vuelve entero.»",
            "«Es porque me enseñaste a escucharlo.»",
            "«Y tú me recuerdas que todavía hay jinetes que merecen la ruta. Mi establo siempre es tuyo.»",
            "«Volveré a saludarte en la siguiente etapa.»",
            "«Aquí estaré con el agua tibia lista, amigo.»"
         )
      });

      // 2. village_baker
      PROFILES.put("village_baker", new StoryStage[]{
         new StoryStage(
            "«Enciendo el horno cuando todavía quedan estrellas arriba del cañón. Y si pasas sin monedas, igual te envuelvo una hogaza; odio ver que alguien salga con el estómago haciendo ruido.»",
            "«¿Regalas pan sin cobrarle a la gente?»",
            "«La harina sobra cuando uno amasa temprano, {player}. El hambre en el camino pesa el doble que el plomo.»",
            "«Ese olor se siente desde la entrada.»",
            "«Pasa cuando quieras, que siempre dejo dos hogazas de más sobre el mostrador.»"
         ),
         new StoryStage(
            "«Siempre preparo dos bolsas aparte antes del amanecer, por costumbre… aunque aquí en la casa ya solo como yo. Perdón, se me enfría la pala, mejor cuéntame cómo va tu ruta.»",
            "«¿A quién esperas con esas dos bolsas?»",
            "«A nadie ya, {player}. Solo es una maña vieja de quien no sabe cambiar la receta.»",
            "«No quiero interrumpir tu horneado.»",
            "«Gracias, muchacho. El fuego no perdona si uno se distrae mirando atrás.»"
         ),
         new StoryStage(
            "«Mi hermano menor cruzó las arenas del sur hace cinco años buscando fortuna. Le preparé apenas tres panes duros porque discutimos esa mañana por una tontería. Los que volvieron dijeron que se quedó sin víveres antes del segundo pozo… nunca volví a cerrar el horno sin dejar pan de sobra.»",
            "«No fue culpa tuya lo que pasó allá.»",
            "«Eso me digo cada mañana, {player}. Pero si un forastero se lleva una hogaza mía, siento que al menos hoy llegué a tiempo.»",
            "«Ahora entiendo por qué fías a todos.»",
            "«Aunque me estafen tres veces, prefiero perder unas monedas que volver a quedarme corto.»"
         ),
         new StoryStage(
            "«Cuando entras por la puerta, {player}, hasta el calor del horno se siente distinto. A veces sé que me toman por tonto por fiar tanto, pero verte volver sano me demuestra que no me equivoqué.»",
            "«Eres el corazón de esta calle.»",
            "«Exageras, muchacho… pero mientras quede harina, aquí siempre tendrás mesa puesta.»",
            "«Prometo no salir sin provisiones.»",
            "«Más te vale, que si no te alcanzo el paquete en mitad de la plaza.»"
         )
      });

      // 3. desert_water_carrier
      PROFILES.put("desert_water_carrier", new StoryStage[]{
         new StoryStage(
            "«Tapo cada cántaro con tela húmeda al caer la tarde y mido la sombra del pozo con una vara. La gente se ríe de mis cántaros hasta que lleva tres horas bajo este cielo.»",
            "«¿Para qué mides la sombra del pozo?»",
            "«La tierra avisa cuando un manantial va a secarse, {player}. Solo hay que saber mirar antes de tener la lengua partida.»",
            "«El agua aquí vale más que el oro.»",
            "«Mucho más. El oro no te quita la sal de los labios cuando el viento se detiene.»"
         ),
         new StoryStage(
            "«Hace años guié una caravana por el paso rojo… creí que conocía cada grieta, pero el sol me engañó una tarde. Desde entonces… no importa, bebe despacio y no hables tan rápido.»",
            "«¿Qué ocurrió con aquella caravana?»",
            "«El desierto cobró su parte, viajero. No me gusta repetir nombres que ya cubrió la arena.»",
            "«Tomaré el agua con calma, gracias.»",
            "«Bien. Aprender a esperar es medio camino recorrido.»"
         ),
         new StoryStage(
            "«Perdí a dos muchachos de aquella caravana porque juré que había agua detrás de la loma seca. Cuando llegamos, solo había sal blanca. Pasé tres días cavando con las uñas hasta encontrar una veta honda… desde ese día no dejo que nadie salga sin cantimplora llena.»",
            "«Cargaste con esa culpa demasiado tiempo.»",
            "«El desierto no perdona la soberbia, {player}. Hoy hablo poco y escucho más a la piedra.»",
            "«Gracias a ti nadie cae hoy por sed.»",
            "«Ojalá alcance. Con eso me conformo al cerrar los ojos cada noche.»"
         ),
         new StoryStage(
            "«Cuando te veo llegar sin prisa ni alardes, {player}, siento que el viento afloja un poco. A veces parezco un viejo fatalista, lo sé… pero contigo confío en que el camino no va a cobrarse otra vida.»",
            "«Tus consejos me han salvado ahí fuera.»",
            "«Entonces cada cántaro valió el viaje. Toma agua fresca siempre que cruces por aquí.»",
            "«Seguiré respetando la ruta.»",
            "«Que la sombra te acompañe en la siguiente etapa, amigo.»"
         )
      });

      // 4. town_healer
      PROFILES.put("town_healer", new StoryStage[]{
         new StoryStage(
            "«No te quedes parado ahí si traes polvo en algún corte. Llevo desde el alba hirviendo trapos y limpiando el mortero; en este pueblo siempre falta una mano limpia.»",
            "«¿Por qué trabajas sin parar ni un minuto?»",
            "«Porque las infecciones no esperan a que uno termine de desayunar, {player}.»",
            "«Se agradece que cuides así la aldea.»",
            "«Si no lo hago yo, nadie más sabe cerrar una herida sin empeorarla.»"
         ),
         new StoryStage(
            "«A veces, cuando huele a lona mojada y pólvora, me tiembla un poco el pulso al tomar la aguja… tonterías de viejo. Dame un segundo y se me pasa.»",
            "«¿Tus manos recuerdan alguna guerra?»",
            "«Demasiadas tiendas de campaña y muy poca luz, {player}. Mejor no abrir esa caja hoy.»",
            "«Tómate un respiro antes de seguir.»",
            "«Gracias… con un par de respiraciones vuelve la firmeza.»"
         ),
         new StoryStage(
            "«En los hospitales de campaña nos quedábamos sin vendas antes del mediodía y nos tocaba elegir a quién coser primero. Todavía escucho a los que dejé esperando en la fila de afuera. Por eso aquí no cierro la puerta ni cuando me caigo de sueño.»",
            "«Hiciste lo que pudiste en aquel infierno.»",
            "«Quizá, {player}. Pero cada vez que salvo a un jinete aquí siento que la balanza se inclina un milímetro a favor.»",
            "«También debes cuidar tus propias fuerzas.»",
            "«Prometo sentarme un rato cuando termine esta etapa. De verdad.»"
         ),
         new StoryStage(
            "«Contigo puedo soltar el mortero cinco minutos sin sentir culpa, {player}. Me exijo hasta romperme por miedo a fallar otra vez… pero tenerte cerca me recuerda que no tengo que cargar el pueblo entero solo.»",
            "«Siempre puedes contar conmigo aquí.»",
            "«Lo sé, amigo. Y eso vale más que cualquier frasco de mi estante.»",
            "«Cuida esas manos, hacen falta.»",
            "«Las cuidaré. Vuelve entero de la pista, ¿sí?»"
         )
      });

      // 5. saloon_innkeeper
      PROFILES.put("saloon_innkeeper", new StoryStage[]{
         new StoryStage(
            "«Cuelgo la farola de cobre cada tarde y anoto en mi libreta a todo el que pide cuarto, aunque solo se quede una noche. Aquí dentro no entran las pistolas.»",
            "«¿Para qué anotas todos los nombres?»",
            "«Para no olvidar quién durmió bajo mi techo, {player}. Aquí todos dejan las penas en la puerta.»",
            "«Mantienes mucha calma en este lugar.»",
            "«Limpiar copas mientras otros discuten enseña a no perder la cabeza.»"
         ),
         new StoryStage(
            "«La mitad de esta libreta está llena de nombres que ya no respondieron al llamado de la primavera… bah, qué cosas digo. ¿Te sirvo un poco de té?»",
            "«¿Tantos huéspedes no regresaron?»",
            "«El desierto es grande, {player}, y la gente corre muy rápido. Mejor cambiemos de tema.»",
            "«Un té vendría muy bien, gracias.»",
            "«Eso es, algo tibio siempre aclara la mente antes de seguir.»"
         ),
         new StoryStage(
            "«Hace diez años dos bandos se tirotearon frente a mi barra y no hice nada por miedo a que quemaran el local. Al amanecer tuve que barrer la madera rota junto al cuerpo de un chico que solo había pedido agua. Desde entonces juro que mientras esté esa farola encendida, nadie pelea en mi sala.»",
            "«Hiciste de este lugar un refugio real.»",
            "«No pude parar aquellas balas, {player}, pero sí puedo evitar que vuelvan a sonar aquí adentro.»",
            "«Mantener la neutralidad cuesta caro.»",
            "«A veces duele callarse ante un matón, pero mis huéspedes duermen en paz.»"
         ),
         new StoryStage(
            "«Cuando entras al Saloon ya ni busco el palo debajo del mostrador, {player}. A veces me reprocho evitar tantos líos para salvar el negocio… pero tú me demuestras que mantener la paz también tiene valor.»",
            "«Tu techo nos ha salvado a muchos.»",
            "«Y siempre habrá mesa tibia esperando tu nombre, amigo.»",
            "«Seguiré cuidando la tregua aquí.»",
            "«Brindemos con té por eso cuando vuelvas de la meta.»"
         )
      });

      // 6. route_musician
      PROFILES.put("route_musician", new StoryStage[]{
         new StoryStage(
            "«Siempre dejo un acorde a medias cuando pasa un jinete elegante; les molesta más una rima torcida que un insulto directo. ¿Te gusta la música o solo el ruido de las monedas?»",
            "«¿Por qué te burlas de los jinetes?»",
            "«Alguien tiene que reírse del circo antes de que nos lo creamos todos, {player}.»",
            "«Tocas muy bien a pesar de todo.»",
            "«Gracias, amigo. Cuatro dedos alcanzan si sabes dónde apretar.»"
         ),
         new StoryStage(
            "«Me falta el meñique izquierdo desde una noche en Nueva Orleans… qué tontería, ni sé por qué me miré la mano. Vamos, dime una palabra que rime con polvo.»",
            "«¿Cómo perdiste ese dedo allá?»",
            "«Apostando con gente que no entendía los chistes, {player}. No vale una copla seria.»",
            "«¿Qué tal “oro” o “desierto”?»",
            "«Ja, “desierto” rima con “muerto”, pero hoy prefiero algo más alegre.»"
         ),
         new StoryStage(
            "«Canté en un barco de Nueva Orleans una copla sobre un juez que robaba tierras. Sus matones me rompieron la mano contra la baranda para que dejara de tocar. Tuvieron razón medio año… hasta que aprendí a tocar con cuatro dedos y a decir la verdad riendo, porque así les cuesta más pegarte.»",
            "«No lograron callarte ni así.»",
            "«Cuando uno convierte el miedo en canción, {player}, pesa menos en la espalda.»",
            "«Usas el humor como escudo.»",
            "«Y funciona mejor que un chaleco de cuero, aunque por dentro a veces duela igual.»"
         ),
         new StoryStage(
            "«Contigo puedo soltar la guitarra y no hacer el payaso todo el rato, {player}. A veces me cansa sonreír cuando el camino se lleva gente buena… pero saber que entiendes mis coplas me devuelve el compás.»",
            "«Tus canciones guardan la historia real.»",
            "«Y la tuya va a tener el mejor verso si llegas entero a la meta, socio.»",
            "«Nos vemos en la próxima ronda.»",
            "«Aquí te guardo un acorde limpio para cuando vuelvas.»"
         )
      });

      // 7. stage_messenger
      PROFILES.put("stage_messenger", new StoryStage[]{
         new StoryStage(
            "«¡Llevo la cartera repleta de sobres sellados y cada hora reviso las correas! Si no entrego el parte a tiempo, nadie en la costa sabrá quién cruzó primero el valle.»",
            "«¿Tanto importa un papel en esta carrera?»",
            "«¡Por supuesto! Sin registro nadie recuerda el esfuerzo de los corredores de verdad.»",
            "«Se nota que amas tu trabajo.»",
            "«¡Cada sello limpio es una promesa cumplida, {player}!»"
         ),
         new StoryStage(
            "«A veces abro la bolsa y veo cartas sin dirección de vuelta, de madres esperando noticias… en fin, solo son papeles. ¿Cómo te fue en el último tramo?»",
            "«¿Llevas cartas familiares también?»",
            "«Sí, muchas… prefiero pensar que todas llegan a buenas manos, la verdad.»",
            "«El tramo estuvo duro pero firme.»",
            "«¡Así se habla! Eso es lo que vale anotar en la crónica.»"
         ),
         new StoryStage(
            "«Mi padre cruzó la frontera hace quince años y nunca supimos dónde cayó porque nadie llevó el registro de su grupo. Cuando Steven Steel abrió esta carrera, juré que ningún nombre de esta etapa se perdería sin que alguien lo escribiera en tinta firme.»",
            "«Honras la memoria de tu padre así.»",
            "«Quiero creer que sí, {player}. Aunque a veces confíe demasiado en quienes organizan esto… mi trabajo sigue siendo limpio.»",
            "«Es una carga pesada para ti solo.»",
            "«Pesa menos cuando veo jinetes honrados como tú cruzando el pueblo.»"
         ),
         new StoryStage(
            "«Contigo ya no tengo que disimular entusiasmo cuando me tiemblan las piernas, {player}. Sé que hay intereses oscuros detrás de los carteles… pero gracias a ti todavía creo que vale la pena contar esta historia.»",
            "«Tu tinta vale más que su oro.»",
            "«Gracias, amigo. Cuando llegues a la meta, tu nombre será el primero en mi cuaderno.»",
            "«Cuida esa cartera en la ruta.»",
            "«Con la vida si hace falta. ¡Buena suerte ahí fuera!»"
         )
      });

      // 8. retired_blacksmith
      PROFILES.put("retired_blacksmith", new StoryStage[]{
         new StoryStage(
            "«Enséñame esa hoja antes de hablar tanto. Hoy todo el mundo quiere correr rápido con acero barato que se parte al tercer golpe.»",
            "«¿Por qué desconfías del equipo moderno?»",
            "«Porque lo hacen con prisa para venderlo dos veces, {player}. El hierro bueno lleva sudor.»",
            "«Respeto tu ojo en la fragua.»",
            "«Hmph. Al menos no vienes pidiendo milagros gratis.»"
         ),
         new StoryStage(
            "«Tenía dos ayudantes jóvenes que se reían de mis golpes lentos… en fin, el yunque se enfría si uno charla de más. ¿Traes algo que templar o solo miras?»",
            "«¿Qué pasó con tus ayudantes?»",
            "«Querían hacer dinero rápido sin aprender el temple. No quiero seguir hablando de eso.»",
            "«Solo pasaba a saludar al herrero.»",
            "«Hmph. Raro es quien saluda sin pedir descuento.»"
         ),
         new StoryStage(
            "«Esos dos muchachos salieron a probar suerte con herraduras y cuchillos hechos a las apuradas para ahorrar carbón. Las piezas cedieron en un barranco y ninguno volvió del cañón. Desde aquel día prefiero romper un trabajo en el fuego antes que entregar algo indigno.»",
            "«Tu exigencia salva vidas en la ruta.»",
            "«Eso intento, {player}. Aunque parezca un viejo terco, prefiero que me odien vivo a llorar otro ataúd.»",
            "«Debe ser duro cargar ese recuerdo.»",
            "«El fuego no borra nada, pero al menos sirve para que no vuelva a pasar.»"
         ),
         new StoryStage(
            "«Contigo no tengo que hacerme el duro frente al yunque, {player}. Las manos ya me tiemblan al final del día y sé que no puedo arreglarlo todo… pero ver que cuidas tu equipo me quita un peso de encima.»",
            "«Aprendí mucho escuchándote.»",
            "«Y yo aprendí a no cerrar la puerta tan rápido, muchacho. Pasa cuando necesites acero limpio.»",
            "«Cuida esas manos en la forja.»",
            "«Hasta el último martillazo, amigo.»"
         )
      });

      // 9. route_cartographer
      PROFILES.put("route_cartographer", new StoryStage[]{
         new StoryStage(
            "«No apoyes el codo en el borde del mapa; estoy midiendo la deriva de las sombras al mediodía. Los mapas impresos de la costa mienten por cuatro grados.»",
            "«¿Por qué cambian tanto tus medidas?»",
            "«Ojalá fuera error mío, {player}. Aquí las dunas y las rocas no obedecen siempre al papel.»",
            "«Parece un trabajo obsesivo.»",
            "«La precisión es lo único que separa un regreso seguro de perderse en la nada.»"
         ),
         new StoryStage(
            "«Llevo el compás atado a la muñeca incluso cuando duermo… manía mía desde una noche cerca de la Palma. No hace falta que pongas esa cara; solo anoto datos.»",
            "«¿Qué viste cerca de la Palma?»",
            "«Sombras que apuntaban al revés sin nube alguna. Datos anómalos, nada más.»",
            "«Cada quien tiene sus métodos.»",
            "«Exacto. Los números no sienten miedo cuando el terreno se vuelve extraño.»"
         ),
         new StoryStage(
            "«Una expedición entera me siguió confiando en un plano oficial que decía que había paso limpio al norte. Cuando giramos entre las piedras altas, la brújula dio vueltas sola y perdimos tres días sin agua. Salí vivo por puro azar y juré dibujar cada grieta yo mismo aunque me quede ciego.»",
            "«Tus mapas evitan que otros caigan igual.»",
            "«No busco aplausos, {player}, solo coordenadas limpias donde la mentira no mate a nadie más.»",
            "«¿Y si lo extraño no cabe en un mapa?»",
            "«Entonces lo marco con tinta roja para que nadie cruce a ciegas.»"
         ),
         new StoryStage(
            "«Me paso la vida midiendo ángulos para no sentir pánico ante lo que no entiendo, {player}. Contigo puedo admitirlo sin parecer débil: hay cosas en esa ruta que ningún compás explica.»",
            "«Aun así, tus trazos nos guían.»",
            "«Y siempre te daré el rumbo más limpio que tenga, amigo. Cuídate allá fuera.»",
            "«Seguiré atento a tus marcas rojas.»",
            "«Hazlo. No quiero tener que borrar tu nombre de la lista.»"
         )
      });

      // 10. sbr_journalist
      PROFILES.put("sbr_journalist", new StoryStage[]{
         new StoryStage(
            "«Siempre llevo la pluma mojada en el bolsillo y anoto quién habla con quién en la esquina. La gente cuenta más cuando cree que nadie escucha.»",
            "«¿No te metes en líos por curiosear?»",
            "«A veces sí, {player}. Pero el silencio de los demás me da más miedo que un puñetazo.»",
            "«¿Qué buscas en esta aldea?»",
            "«Algo que no aparezca en los carteles bonitos de Steven Steel.»"
         ),
         new StoryStage(
            "«En Manhattan me cerraron una columna entera antes de que tocara la imprenta… bueno, cosas de editores nerviosos. Dime, ¿viste algo raro entre los jinetes?»",
            "«¿Qué decía esa columna censurada?»",
            "«Nombres que no debían cruzarse con dinero público, {player}. Mejor bajamos la voz.»",
            "«Solo gente tensa por el premio.»",
            "«Todos dicen eso… hasta que miras lo que llevan bajo la silla de montar.»"
         ),
         new StoryStage(
            "«Investigué tres desapariciones en el oeste ligadas a los mismos inversores que hoy financian la Steel Ball Run. La noche que envié el borrador, quemaron mi archivo y me invitaron a callarme. Vine aquí porque si no escribo lo que hacen a plena luz, nadie sabrá por qué desaparece gente en el desierto.»",
            "«Eso requiere mucho valor.»",
            "«O mucha terquedad, {player}. Sé que huelo el peligro demasiado cerca, pero callarme sería ser cómplice.»",
            "«Ten cuidado con a quién preguntas.»",
            "«Lo tengo. Pero contigo al menos sé que no hablo con un matón a sueldo.»"
         ),
         new StoryStage(
            "«Contigo puedo guardar la libreta un momento, {player}. Me acostumbré a mirar a todos como sospechosos… pero tú me demostraste que todavía queda gente derecha en esta locura.»",
            "«Si encuentro pruebas, te buscaré.»",
            "«Y yo me aseguraré de que el mundo entero las lea, amigo.»",
            "«Cuida tus espaldas en el Saloon.»",
            "«Siempre mirando la puerta. Vuelve entero de la etapa.»"
         )
      });

      // 11. frontier_merchant
      PROFILES.put("frontier_merchant", new StoryStage[]{
         new StoryStage(
            "«Todo tiene su precio justo al mediodía, {player}. Siempre peso las monedas dos veces con el diente antes de abrir el cajón.»",
            "«¿Tanto desconfías de tus clientes?»",
            "«En la frontera hasta el aire trae trampa, amigo. El que no pesa, pierde.»",
            "«Al menos tienes buenas provisiones.»",
            "«Las mejores de la calle, siempre listas para quien pague sin llorar.»"
         ),
         new StoryStage(
            "«Empecé vendiendo clavos oxidados en una carretilla rota cuando no tenía ni botas… en fin, qué más da eso ahora. ¿Buscas flechas o fruta?»",
            "«¿Cómo pasaste de clavos a un puesto?»",
            "«Trabajando mientras otros dormían y no fiando ni un vaso de agua, {player}.»",
            "«Solo miro los precios por hoy.»",
            "«Mirar es gratis; comprar salva el pellejo en el cañón.»"
         ),
         new StoryStage(
            "«Cuando era niño mi padre perdió la casa por avalar a un amigo que huyó al amanecer. Pasamos dos inviernos comiendo raíces hervidas mientras el pueblo miraba para otro lado. Me juré que nadie volvería a verme sin saldo a favor… aunque a veces me cueste recordar cuándo parar de contar.»",
            "«Es comprensible que te protejas así.»",
            "«Eso digo yo, {player}. No es codicia porque sí; es no volver a pasar frío nunca más.»",
            "«A veces el dinero no lo compra todo.»",
            "«Tienes razón… pero ayuda bastante a dormir bajo techo firme.»"
         ),
         new StoryStage(
            "«Contigo voy a dejar de pesar la moneda un segundo, {player}. Me paso el día midiendo a la gente por lo que gasta, pero contigo sé que la palabra vale más que el metal.»",
            "«Tus suministros me ayudaron mucho.»",
            "«Y siempre tendrás trato limpio en mi mostrador, socio. Buena ruta.»",
            "«Nos vemos cuando vuelva al pueblo.»",
            "«Aquí te guardo lo mejor del cajón, amigo.»"
         )
      });

      // 12. street_bettor
      PROFILES.put("street_bettor", new StoryStage[]{
         new StoryStage(
            "«Siempre hago rodar una moneda entre los nudillos antes de hablar; así sé si el día viene derecho o torcido. ¿Tú confías en la suerte o en las manos?»",
            "«En las manos y en el caballo.»",
            "«Ja, buena respuesta. Aunque un poco de suerte nunca estorba cuando dobla la esquina.»",
            "«¿Siempre estás apostando?»",
            "«En este mundo todo es apuesta, {player}; solo cambia el tamaño de la mesa.»"
         ),
         new StoryStage(
            "«Me bajaron a patadas de tres barcos del Misisipi por saber contar barajas… ja, qué tiempos. Pero bueno, eso quedó lejos. ¿Le metes ficha a la etapa?»",
            "«¿Hacías trampa en esos barcos?»",
            "«Solo miraba mejor que los dueños, {player}. Pero mejor no remover viejas deudas.»",
            "«Hoy prefiero guardar mis esmeraldas.»",
            "«Sensato. Aunque la prudencia rara vez paga el doble.»"
         ),
         new StoryStage(
            "«En esos barcos vi a tipos ricos apostar haciendas enteras mientras los marineros no tenían ni zapatos. Me daba tanto asco verlos reír que aprendí a limpiarles la mesa y repartir tragos en cubierta… hasta que me pillaron. Ahora la Steel Ball Run es el mismo juego con caballos.»",
            "«Te gusta burlarte de los poderosos.»",
            "«Alguien tiene que bajarles los humos, {player}, aunque a veces me meta la lengua donde no debo.»",
            "«Ten cuidado con esa lengua suelta.»",
            "«Si me callo me aburro, amigo. Pero tomo nota de tu consejo.»"
         ),
         new StoryStage(
            "«Contigo puedo guardar las cartas marcadas en la bota, {player}. Vivo buscando riesgo para no quedarme quieto pensando… pero me alegra tener un aliado de verdad en esta calle.»",
            "«Apuesto por ti como amigo también.»",
            "«¡Esa es la mejor mano que me reparten en años! Cuídate en la pista, socio.»",
            "«No pierdas todo antes de mi regreso.»",
            "«Prometido, guardaré una ficha limpia para brindar contigo.»"
         )
      });

      // 13. village_carpenter
      PROFILES.put("village_carpenter", new StoryStage[]{
         new StoryStage(
            "«No te apoyes en esa viga recién clavada. Paso la mañana enderezando cercas que tumban los jinetes sin frenar; aquí nadie mira por dónde pisa.»",
            "«¿Tantos daños dejan al pasar?»",
            "«Cada semana lo mismo, {player}. Ellos corren y yo clavo.»",
            "«Tu trabajo mantiene en pie la calle.»",
            "«Con tablas rectas y menos discursos, así aguanta un pueblo.»"
         ),
         new StoryStage(
            "«Cuando cayó aquel vendaval hace tres años me pasé cuatro noches con el martillo sin pegar ojo… bah, no hace falta contar batallitas. ¿Necesitas madera?»",
            "«¿Levantaste tú solo el bulevar?»",
            "«Con los pocos vecinos que no salieron corriendo, {player}. Pero ya pasó.»",
            "«Solo pasaba a ver cómo seguía todo.»",
            "«Seguirá firme mientras las vigas no se pudran por dentro.»"
         ),
         new StoryStage(
            "«Cuando el vendaval tumbó medio pueblo, casi todos querían irse y dejar las casas hechas astillas. Yo me quedé porque mi padre clavó la primera viga de este corral con las manos rotas. Si dejo caer estas paredes, borro lo único que quedó de él.»",
            "«Por eso cuidas tanto cada tabla.»",
            "«Un pueblo no vive de leyendas, {player}; vive de techos que aguanten cuando sopla el norte.»",
            "«A veces pareces muy impaciente.»",
            "«Es que cuando la gente habla mucho y trabaja poco, las paredes crujen.»"
         ),
         new StoryStage(
            "«Ya puedes apoyarte en el banco si quieres, {player}. Sé que soy áspero al principio, pero contigo no siento que esté hablando al viento.»",
            "«Eres el pilar de esta aldea.»",
            "«No exageres, muchacho… pero gracias. Aquí siempre tendrás techo firme.»",
            "«Volveré antes de que caiga la noche.»",
            "«Procura no romperme la cerca al salir.»"
         )
      });

      // 14. canyon_miner
      PROFILES.put("canyon_miner", new StoryStage[]{
         new StoryStage(
            "«Bajo al túnel antes de que salga el sol y subo con la cara negra de hollín. Aquí abajo no hay aplausos ni banderas, solo piedra dura.»",
            "«¿No te cansa trabajar bajo tierra?»",
            "«Cansa más deberle favores a alguien arriba, {player}.»",
            "«Sin tu hierro no habría herraduras.»",
            "«Exacto. Aunque los de arriba casi nunca se acuerdan de dónde sale.»"
         ),
         new StoryStage(
            "«Si una viga cruje dos veces seguidas en lo oscuro, sales corriendo sin mirar atrás… aprendí eso por las malas hace tiempo. Mejor dime si buscas mineral.»",
            "«¿Viviste algún derrumbe allá abajo?»",
            "«Uno bastó para quitarme las ganas de hablar de más, viajero.»",
            "«Respeto mucho tu oficio.»",
            "«Con eso basta. El respeto vale más que las monedas falsas.»"
         ),
         new StoryStage(
            "«Quedé atrapado seis horas tras un derrumbe cuando era joven porque el capataz ahorró en madera para sacar más oro. Salí con dos costillas rotas y juré picar solo por mi cuenta para pagar esta tierra y no volver a agachar la cabeza ante ningún patrón.»",
            "«Te ganaste tu libertad a pulso.»",
            "«Cada gramo de carbón y hierro me cuesta sudor limpio, {player}. Por eso no aguanto burlas.»",
            "«La dureza te volvió muy reservado.»",
            "«La piedra no perdona descuidos, amigo, pero al menos es honesta.»"
         ),
         new StoryStage(
            "«Contigo puedo soltar el pico un minuto sin sentir que pierdo el tiempo, {player}. A veces me vuelvo demasiado sombrío por vivir bajo tierra… pero me alegra saber que alguien afuera valora el esfuerzo limpio.»",
            "«Siempre cuentas con mi respeto.»",
            "«Y tú con mi hierro cuando lo necesites, amigo. Cuídate en el cañón.»",
            "«Nos vemos al salir de la etapa.»",
            "«Que la roca te dé paso firme ahí fuera.»"
         )
      });

      // 15. retired_sheriff
      PROFILES.put("retired_sheriff", new StoryStage[]{
         new StoryStage(
            "«Manos donde las vea y paso tranquilo. Aunque ya no cuelgue la estrella en el pecho, sigo vigilando esta esquina cada tarde.»",
            "«¿Por qué sigues rondando si estás retirado?»",
            "«Porque los buitres de la carrera no preguntan quién lleva placa antes de disparar.»",
            "«No busco problemas en el pueblo.»",
            "«Eso dicen todos al entrar. Los hechos me dirán quién eres.»"
         ),
         new StoryStage(
            "«Todavía guardo una estrella de latón doblada en el bolsillo… manía tonta. Si no tienes nada serio que informar, sigue tu camino.»",
            "«¿Por qué la dejaste de usar?»",
            "«Porque la ley del papel no sirve cuando alguien saca ventaja sucia al alba. Dejémoslo ahí.»",
            "«Mantendré los ojos abiertos por ti.»",
            "«Hmph. Al menos sabes mirar alrededor.»"
         ),
         new StoryStage(
            "«Enterré a mi ayudante en un duelo donde el otro traía un truco imposible que ni oímos disparar. Guardé la placa porque entendí que en esta ruta los asesinos llegan vestidos de caballeros. Por eso mido a cada forastero por cómo camina antes de darle la espalda.»",
            "«Entiendo por qué desconfías tanto.»",
            "«No es gusto mío ser tan duro, {player}. Pero un descuido me costó a alguien mejor que yo.»",
            "«A veces juzgas muy rápido.»",
            "«Prefiero equivocarme por frío que enterrar a otro vecino.»"
         ),
         new StoryStage(
            "«Contigo ya bajé la mano del cinto, {player}. Soy demasiado rígido con la gente, lo sé… pero después de todo lo que has hecho por esta calle, confío en tu palabra.»",
            "«Mantendremos seguro este lugar.»",
            "«Con gente como tú aquí, puedo dormir más de dos horas seguidas. Cuídate ahí fuera.»",
            "«Gracias por tu vigilancia, sheriff.»",
            "«Ya no llevo placa, amigo, pero mi palabra sigue valiendo lo mismo.»"
         )
      });

      // 16. ex_bandit
      PROFILES.put("ex_bandit", new StoryStage[]{
         new StoryStage(
            "«No te pongas detrás de mí si no quieres que me dé la vuelta rápido. Ya no asalto a nadie, pero la costumbre de mirar las salidas no se quita.»",
            "«¿Por qué estás siempre tan alerta?»",
            "«Cuando pasaste años durmiendo con un ojo abierto, la calma te suena a trampa.»",
            "«Tranquilo, vengo de frente.»",
            "«Mejor así. Prefiero a los que hablan claro aunque tengan mal genio.»"
         ),
         new StoryStage(
            "«No me mires la ballesta así; ahora solo la uso cuando aparecen monstruos o ratas cerca de las casas… aunque hubo un tiempo en que no preguntaba nombre.»",
            "«¿Qué te hizo dejar esa vida?»",
            "«Una deuda que no se paga con monedas, {player}. No es historia para curiosos.»",
            "«Cada quien tiene su pasado.»",
            "«Hmph. Ojalá todos en esta calle pensaran igual sin soltar sermones.»"
         ),
         new StoryStage(
            "«Mi propia banda me dejó sangrando en un desfiladero cuando caí del caballo. Dos vecinos de esta aldea me cargaron sin saber quién era y me cosieron en silencio. No me gustan los abrazos ni las disculpas, pero si alguien toca a esta gente, paga con mi ballesta.»",
            "«Les estás devolviendo la vida que te dieron.»",
            "«No me pongas halos de santo, {player}. Solo pago lo que debo en silencio.»",
            "«Respondes bien a quien te trata derecho.»",
            "«Trátame sin miedo ni burlas y te cubro la espalda hasta el final.»"
         ),
         new StoryStage(
            "«Tsk… contigo ya ni me molesto en hacerme el lobo solitario, {player}. Tengo la mecha corta y demasiado orgullo, pero sé reconocer a un buen aliado cuando lo veo.»",
            "«Cuentas conmigo en la ruta.»",
            "«Y tú con mis virotes cuando se ponga fea la noche. Vuelve entero, socio.»",
            "«Cuida ese temperamento aquí.»",
            "«Solo por ti me muerdo la lengua un par de veces al día.»"
         )
      });

      // 17. grumpy_rancher
      PROFILES.put("grumpy_rancher", new StoryStage[]{
         new StoryStage(
            "«¡Ojo con pisar el lindero del pasto! Cada vez que suena un disparo de carrera me dejan el heno hecho barro y las estacas partidas.»",
            "«¿Tan mal se portan los corredores?»",
            "«Pasan como si el valle fuera suyo, {player}, y nadie paga ni una estaca nueva.»",
            "«Dejaré mi caballo lejos del pasto.»",
            "«Bah… al fin alguien que entiende lo que cuesta sembrar aquí.»"
         ),
         new StoryStage(
            "«Hace dos temporadas me dejaron el corral plano una madrugada… en fin, para qué renegar si igual nadie escucha al que trabaja la tierra.»",
            "«¿Perdiste toda la cosecha ese año?»",
            "«Todo un año de agua y sol bajo cien herraduras, {player}. No quiero ni acordarme.»",
            "«Es justo que defiendas tu tierra.»",
            "«Claro que es justo, aunque me llamen viejo gruñón por hacerlo.»"
         ),
         new StoryStage(
            "«Aquella estampida rompió la cerca y tiró el granero cuando apenas habíamos pagado la deuda del pozo. Los organizadores pasaron en coche riendo y tiraron dos monedas al polvo. Desde entonces cargo el ceño fruncido porque si no grito yo, nos pasan por encima.»",
            "«Tenías todo el derecho de enfadarte.»",
            "«Gracias por entenderlo, {player}. No odio a los jinetes buenos, odio que pisen el trabajo ajeno.»",
            "«A veces descargas esa rabia con todos.»",
            "«Lo sé… pero cuesta bajar la guardia cuando nadie te responde por los daños.»"
         ),
         new StoryStage(
            "«Bah, contigo ya ni saco la horca cuando te acercas al corral, {player}. Me paso el día refunfuñando contra el mundo, pero me alegra que respetes este suelo.»",
            "«Cuidaré que nadie pise tu siembra.»",
            "«Con eso me devuelves la paz, muchacho. Pasa cuando quieras ración para tu caballo.»",
            "«Suerte con la cosecha de este año.»",
            "«Que llueva lo justo y que vuelvas entero, amigo.»"
         )
      });

      // 18. bitter_prospector
      PROFILES.put("bitter_prospector", new StoryStage[]{
         new StoryStage(
            "«Un paso atrás y no metas la mano cerca de mi saco. Aquí todo el mundo sonríe bonito hasta que ve un brillo amarillo en la piedra.»",
            "«No vengo a robarte nada.»",
            "«Eso dicen todos antes de preguntar dónde estuve picando ayer.»",
            "«Solo pasaba por la calle.»",
            "«Pues pasa de largo y deja en paz a quien trabaja solo.»"
         ),
         new StoryStage(
            "«Treinta años partiendo cuarzo y todavía guardo una pepita que resultó ser pura pirita… bah, ni sé para qué la llevo encima. No mires tanto.»",
            "«¿Te engañaron con pirita alguna vez?»",
            "«Me engañé yo mismo por creer en atajos, {player}. Ahora vete.»",
            "«Siento que te haya tocado duro.»",
            "«Hmph. Al menos no te reíste como los otros.»"
         ),
         new StoryStage(
            "«Dejé pasar familia, amigos y media juventud persiguiendo una veta en quebradas vacías. Cuando creí encontrarla, era oro de tontos y ya no quedaba nadie esperándome al volver. Por eso desconfío de toda sonrisa fácil: prefiero estar solo a que me quiten lo poco que queda.»",
            "«Nunca es tarde para empezar limpio.»",
            "«Hmph… a mi edad ya cuesta cambiar de piel, {player}, pero contigo casi me olvido de vigilar el saco.»",
            "«El oro no vale esa soledad.»",
            "«Tarde lo aprendí, muchacho. Tarde, pero al menos ya no me miento.»"
         ),
         new StoryStage(
            "«No sé por qué te cuento mis penas si ni a las mulas se las digo, {player}. Soy un viejo amargado y receloso… pero cuando vuelves entero al pueblo, siento un poco menos frío en la cabaña.»",
            "«No estás tan solo aquí, amigo.»",
            "«Tsk… qué cosas dices. Toma buen trato en mi yunque siempre que lo necesites.»",
            "«Cuídate y no te mates buscando vetas.»",
            "«Ya aprendí a parar antes de que caiga la noche. Buena ruta.»"
         )
      });

      // 19. skeptic_watchman
      PROFILES.put("skeptic_watchman", new StoryStage[]{
         new StoryStage(
            "«No te quedes en la sombra de ese alero; prefiero verte bajo la luz del farol mientras conversamos. Llevo contando pasos desde que cayó el sol.»",
            "«¿Esperas algún ataque esta noche?»",
            "«Siempre espero un ataque, {player}. Por eso todavía respiro.»",
            "«Solo soy un corredor más.»",
            "«Los peores problemas de esta carrera venían vestidos igual que tú.»"
         ),
         new StoryStage(
            "«No pego ojo más de una hora seguida… cuando cierra todo el pueblo, el silencio suena distinto. En fin, mantén las manos visibles.»",
            "«¿Por qué duermes tan poco?»",
            "«Porque la única noche que me confié, las sombras se movieron sin viento. No preguntes más.»",
            "«Gracias por vigilar las calles.»",
            "«Alguien tiene que hacerlo mientras los demás sueñan con premios.»"
         ),
         new StoryStage(
            "«Hace un año patrullaba el cañón con otros dos guardias cuando caímos en una emboscada donde no sonó un solo tiro y la arena nos cortó como cuchillo invisible. Solo salí yo. Desde entonces veo peligros en cada esquina porque si bajo la guardia una vez más, no amanezco.»",
            "«Lo que viste suena a un Stand enemigo.»",
            "«Llámalo como quieras, {player}. Sé que veo conspiraciones por todas partes, pero esa noche fue real.»",
            "«Vigilar así te va a consumir.»",
            "«Prefiero estar cansado y vivo que dormir tranquilo bajo tierra.»"
         ),
         new StoryStage(
            "«Contigo ya no cuento las sombras detrás de tu espalda, {player}. Me paso la vida sospechando de todo el que cruza el farol… pero contigo por fin sé quién está de nuestro lado.»",
            "«Cubriremos la aldea juntos.»",
            "«Con alguien como tú vigilando el camino, hasta me atrevo a cerrar los ojos un rato.»",
            "«Cuídate en tu ronda nocturna.»",
            "«Siempre alerta, amigo. Vuelve sano.»"
         )
      });

      // 20. cynical_apothecary
      PROFILES.put("cynical_apothecary", new StoryStage[]{
         new StoryStage(
            "«Si buscas un brebaje milagroso para correr sin entrenar, ahórrate el aliento. Mis frascos no curan la estupidez humana.»",
            "«Solo pregunto por tus preparados.»",
            "«Vaya, al menos sabes hacer preguntas sin lloriquear por descuentos.»",
            "«Tienes fama de tener tónicos fuertes.»",
            "«Fuertes y amargos, como toda verdad que sí funciona.»"
         ),
         new StoryStage(
            "«En las academias del este preferían vender agua con azúcar antes que probar extractos reales del desierto… pero bueno, no te aburro con pleitos viejos.»",
            "«¿Te echaron de allá por tus fórmulas?»",
            "«Digamos que mis profesores tenían el estómago tan débil como el carácter, {player}.»",
            "«Prefiero algo que sí funcione.»",
            "«Interesante. Pocos soportan el sabor de algo hecho en serio.»"
         ),
         new StoryStage(
            "«Me expulsaron de la facultad porque curé la fiebre de tres obreros con un extracto del desierto sin pedir permiso al consejo. Ellos querían venderles jarabes caros durante meses. Desde entonces trato a todos con sarcasmo para no tener que ver cómo desperdician lo que preparo.»",
            "«Hiciste lo correcto por esos obreros.»",
            "«Tsk… no me vengas con elogios baratos, {player}. Solo hice lo que la ciencia debía hacer.»",
            "«Tu sarcasmo aleja a quienes quieres ayudar.»",
            "«Quizá. Pero al menos quien vuelve a mi puerta sabe exactamente a qué atenerse.»"
         ),
         new StoryStage(
            "«Sorprendente… de verdad aguantaste mi mal carácter sin salir corriendo, {player}. Me burlo de medio pueblo para mantener distancia, lo admito… pero contigo no hace falta fingir desdén.»",
            "«Tus tónicos valen oro en la ruta.»",
            "«Y nunca te daré agua azucarada, amigo. Pasa por aquí cuando el camino te doblegue.»",
            "«Sigue preparando fórmulas reales.»",
            "«Mientras queden raíces amargas y gente derecha como tú, aquí sigo.»"
         )
      });
   }

   private HabitantProgressiveLoreBank() {
   }

   public static StoryStage stageFor(@Nullable String profileId, int stage) {
      StoryStage[] stages = (profileId == null || profileId.isBlank())
         ? DEFAULT_STAGES
         : PROFILES.getOrDefault(profileId, DEFAULT_STAGES);
      int idx = Math.max(0, Math.min(3, stage));
      return stages[idx];
   }
}
