package com.jojo.mod.mob.lore;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.jojo.mod.JojoMod;
import com.jojo.mod.entity.ai.HabitantSbrPersona;
import com.jojo.mod.mob.HabitantRole;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;
import org.slf4j.Logger;

/**
 * Data-driven manager loading procedural Habitante lore profiles from
 * {@code data/<namespace>/habitante_lores/*.json} with built-in defaults for all 20 archetypes.
 */
@EventBusSubscriber(modid = JojoMod.MOD_ID, bus = Bus.FORGE)
public final class HabitantLoreManager extends SimpleJsonResourceReloadListener {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   private static final Logger LOGGER = LogUtils.getLogger();
   public static final HabitantLoreManager INSTANCE = new HabitantLoreManager();

   private static final Map<String, HabitantLoreProfile> BUILTIN_DEFAULTS = buildDefaults();
   private static volatile Map<String, HabitantLoreProfile> LOADED_PROFILES = BUILTIN_DEFAULTS;
   private static volatile List<HabitantLoreProfile> PROFILE_LIST = List.copyOf(BUILTIN_DEFAULTS.values());

   private HabitantLoreManager() {
      super(GSON, "habitante_lores");
   }

   @SubscribeEvent
   public static void onAddReloadListeners(AddReloadListenerEvent event) {
      event.addListener(INSTANCE);
   }

   @Override
   protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager resourceManager, ProfilerFiller profiler) {
      Map<String, HabitantLoreProfile> merged = new LinkedHashMap<>(BUILTIN_DEFAULTS);
      int parsedCount = 0;

      for (Map.Entry<ResourceLocation, JsonElement> entry : objects.entrySet()) {
         ResourceLocation rl = entry.getKey();
         JsonElement el = entry.getValue();
         if (el == null || !el.isJsonObject()) {
            LOGGER.warn("[JoJo HabitanteLore] Skipping non-object JSON resource: {}", rl);
            continue;
         }
         try {
            HabitantLoreProfile profile = parseProfile(stem(rl.getPath()), el.getAsJsonObject());
            if (profile != null) {
               merged.put(profile.id(), profile);
               parsedCount++;
            }
         } catch (Exception ex) {
            LOGGER.error("[JoJo HabitanteLore] Failed to parse habitant lore '{}'", rl, ex);
         }
      }

      LOADED_PROFILES = Collections.unmodifiableMap(merged);
      PROFILE_LIST = List.copyOf(merged.values());
      LOGGER.info("[JoJo HabitanteLore] Loaded {} JSON lore profile(s); {} total active.", parsedCount, PROFILE_LIST.size());
   }

   @Nullable
   public static HabitantLoreProfile getById(@Nullable String id) {
      if (id == null || id.isBlank()) {
         return null;
      }
      return LOADED_PROFILES.get(id.trim().toLowerCase(Locale.ROOT));
   }

   public static HabitantLoreProfile pickRandom(RandomSource random) {
      List<HabitantLoreProfile> list = PROFILE_LIST;
      if (list.isEmpty()) {
         return fallbackDefault();
      }
      return list.get(random.nextInt(list.size()));
   }

   public static Collection<HabitantLoreProfile> allProfiles() {
      return PROFILE_LIST;
   }

   public static HabitantLoreProfile fallbackDefault() {
      return BUILTIN_DEFAULTS.values().iterator().next();
   }

   @Nullable
   private static HabitantLoreProfile parseProfile(String fallbackId, JsonObject obj) {
      String id = GsonHelper.getAsString(obj, "id", fallbackId).trim().toLowerCase(Locale.ROOT);
      if (id.isEmpty()) {
         return null;
      }
      HabitantLoreProfile base = BUILTIN_DEFAULTS.get(id);

      String professionId = GsonHelper.getAsString(obj, "profession", base != null ? base.professionId() : id);
      String professionName = GsonHelper.getAsString(obj, "profession_name", base != null ? base.professionName() : capitalize(professionId));
      HabitantArchetype defaultArchetype = base != null ? base.archetype() : HabitantArchetype.ARTESANO_PRAGMATICO;
      HabitantArchetype archetype = HabitantArchetype.byName(
         GsonHelper.getAsString(obj, "archetype", defaultArchetype.name()),
         defaultArchetype
      );
      String archetypeName = GsonHelper.getAsString(obj, "archetype_title", base != null ? base.archetypeName() : archetype.displayName());
      String motivation = GsonHelper.getAsString(obj, "motivation", base != null ? base.motivation() : "Sobrevivir con dignidad en la frontera");
      String flaw = GsonHelper.getAsString(obj, "flaw", base != null ? base.flaw() : "Desconfianza ante los desconocidos");
      String speechStyle = GsonHelper.getAsString(obj, "speech_style", base != null ? base.speechStyle() : "Directo, austero y con acento del Viejo Oeste");
      HabitantPersonality personality = HabitantPersonality.byName(
         GsonHelper.getAsString(obj, "personality", base != null ? base.personality().name() : "NEUTRAL")
      );
      HabitantRole role = parseRole(
         GsonHelper.getAsString(obj, "habitant_role", base != null ? base.habitantRole().name() : "TRAVELER")
      );
      HabitantSbrPersona persona = HabitantSbrPersona.byName(
         GsonHelper.getAsString(obj, "sbr_persona", base != null ? base.sbrPersona().name() : "ESPECTADOR")
      );
      String mainHand = GsonHelper.getAsString(obj, "main_hand_item", base != null ? base.mainHandItemId() : "");
      String offHand = GsonHelper.getAsString(obj, "off_hand_item", base != null ? base.offHandItemId() : "");
      String lore = GsonHelper.getAsString(obj, "lore", base != null ? base.lore() : "");
      String greeting = GsonHelper.getAsString(obj, "greeting", base != null ? base.greeting() : "");
      String raceReactionLine = GsonHelper.getAsString(obj, "race_reaction_line", base != null ? base.raceReactionLine() : "");

      String helpTypeStr = GsonHelper.getAsString(obj, "help_type", base != null ? base.helpType().name() : "FEED_PLAYER");
      HabitantHelpType helpType = HabitantHelpType.byName(helpTypeStr);
      if (helpType == null) {
         helpType = base != null ? base.helpType() : HabitantHelpType.FEED_PLAYER;
      }

      String helpLabel = GsonHelper.getAsString(obj, "help_label", base != null ? base.helpLabel() : "Pedir ayuda");
      int helpCooldown = Math.max(100, GsonHelper.getAsInt(obj, "help_cooldown_ticks", base != null ? base.helpCooldownTicks() : 2400));
      String helpCostItem = GsonHelper.getAsString(obj, "help_cost_item", base != null ? base.helpCostItemId() : "");
      int helpCostCount = Math.max(0, GsonHelper.getAsInt(obj, "help_cost_count", base != null ? base.helpCostCount() : 0));
      int helpMinRep = GsonHelper.getAsInt(obj, "help_min_reputation", base != null ? base.helpMinReputation() : 0);
      String helpSuccess = GsonHelper.getAsString(obj, "help_success_text", base != null ? base.helpSuccessText() : "");
      int tolerance = Math.max(1, GsonHelper.getAsInt(obj, "tolerance", base != null ? base.tolerance() : 2));
      float calmDifficulty = Mth.clamp(GsonHelper.getAsFloat(obj, "calm_difficulty", base != null ? base.calmDifficulty() : 0.45F), 0.0F, 1.0F);
      String angryLine = GsonHelper.getAsString(obj, "angry_line", base != null ? base.angryLine() : "¡Ya me hartaste!");
      String calmSuccess = GsonHelper.getAsString(obj, "calm_success_line", base != null ? base.calmSuccessLine() : "Está bien... dejémoslo así.");
      String calmFail = GsonHelper.getAsString(obj, "calm_fail_line", base != null ? base.calmFailLine() : "¡Tus disculpas no bastan ahora!");

      HabitantLoreProfile.GreetingReplies fallbackGreeting = base != null && base.greetingReplies() != null
         ? base.greetingReplies()
         : HabitantLoreProfile.defaultGreetingReplies(archetype, professionName);
      HabitantLoreProfile.GreetingReplies greetingReplies = parseGreetingReplies(obj, fallbackGreeting);

      HabitantLoreProfile.StoryReplies fallbackStory = base != null && base.storyReplies() != null
         ? base.storyReplies()
         : HabitantLoreProfile.defaultStoryReplies(professionName);
      HabitantLoreProfile.StoryReplies storyReplies = parseStoryReplies(obj, fallbackStory);

      return new HabitantLoreProfile(
         id,
         professionId,
         professionName,
         archetypeName,
         archetype,
         motivation,
         flaw,
         speechStyle,
         personality,
         role,
         persona,
         mainHand,
         offHand,
         lore,
         greeting,
         raceReactionLine,
         helpType,
         helpLabel,
         helpCooldown,
         helpCostItem,
         helpCostCount,
         helpMinRep,
         helpSuccess,
         tolerance,
         calmDifficulty,
         angryLine,
         calmSuccess,
         calmFail,
         greetingReplies,
         storyReplies
      );
   }

   private static HabitantLoreProfile.GreetingReplies parseGreetingReplies(
      JsonObject root,
      HabitantLoreProfile.GreetingReplies fallback
   ) {
      if (!root.has("greeting_replies") || !root.get("greeting_replies").isJsonObject()) {
         return fallback;
      }
      JsonObject gr = root.getAsJsonObject("greeting_replies");
      JsonObject pos = GsonHelper.isObjectNode(gr, "positive") ? gr.getAsJsonObject("positive") : null;
      JsonObject neu = GsonHelper.isObjectNode(gr, "neutral") ? gr.getAsJsonObject("neutral") : null;
      JsonObject dis = GsonHelper.isObjectNode(gr, "dismissive") ? gr.getAsJsonObject("dismissive") : null;

      return new HabitantLoreProfile.GreetingReplies(
         pos != null ? GsonHelper.getAsString(pos, "player_line", fallback.positivePlayer()) : fallback.positivePlayer(),
         pos != null ? GsonHelper.getAsString(pos, "npc_reply", fallback.positiveNpc()) : fallback.positiveNpc(),
         pos != null ? GsonHelper.getAsBoolean(pos, "triggers_help", fallback.positiveTriggersHelp()) : fallback.positiveTriggersHelp(),
         pos != null ? GsonHelper.getAsString(pos, "followup_player", fallback.positiveFollowupPlayer()) : fallback.positiveFollowupPlayer(),
         pos != null ? GsonHelper.getAsString(pos, "followup_npc", fallback.positiveFollowupNpc()) : fallback.positiveFollowupNpc(),
         neu != null ? GsonHelper.getAsString(neu, "player_line", fallback.neutralPlayer()) : fallback.neutralPlayer(),
         neu != null ? GsonHelper.getAsString(neu, "npc_reply", fallback.neutralNpc()) : fallback.neutralNpc(),
         neu != null ? GsonHelper.getAsString(neu, "followup_player", fallback.neutralFollowupPlayer()) : fallback.neutralFollowupPlayer(),
         neu != null ? GsonHelper.getAsString(neu, "followup_npc", fallback.neutralFollowupNpc()) : fallback.neutralFollowupNpc(),
         dis != null ? GsonHelper.getAsString(dis, "player_line", fallback.dismissivePlayer()) : fallback.dismissivePlayer(),
         dis != null ? GsonHelper.getAsString(dis, "npc_reply", fallback.dismissiveNpc()) : fallback.dismissiveNpc()
      );
   }

   private static HabitantLoreProfile.StoryReplies parseStoryReplies(
      JsonObject root,
      HabitantLoreProfile.StoryReplies fallback
   ) {
      if (!root.has("story_replies") || !root.get("story_replies").isJsonObject()) {
         return fallback;
      }
      JsonObject sr = root.getAsJsonObject("story_replies");
      JsonObject emp = GsonHelper.isObjectNode(sr, "empathetic") ? sr.getAsJsonObject("empathetic") : null;
      JsonObject cur = GsonHelper.isObjectNode(sr, "curious") ? sr.getAsJsonObject("curious") : null;

      return new HabitantLoreProfile.StoryReplies(
         emp != null ? GsonHelper.getAsString(emp, "player_line", fallback.empatheticPlayer()) : fallback.empatheticPlayer(),
         emp != null ? GsonHelper.getAsString(emp, "npc_reply", fallback.empatheticNpc()) : fallback.empatheticNpc(),
         cur != null ? GsonHelper.getAsString(cur, "player_line", fallback.curiousPlayer()) : fallback.curiousPlayer(),
         cur != null ? GsonHelper.getAsString(cur, "npc_reply", fallback.curiousNpc()) : fallback.curiousNpc()
      );
   }

   private static HabitantRole parseRole(String raw) {
      if (raw != null && !raw.isBlank()) {
         String norm = raw.trim().toUpperCase(Locale.ROOT);
         for (HabitantRole role : HabitantRole.values()) {
            if (role.name().equals(norm) && role != HabitantRole.SECRET_ENEMY) {
               return role;
            }
         }
      }
      return HabitantRole.TRAVELER;
   }

   private static String stem(String path) {
      int slash = path.lastIndexOf('/');
      return slash >= 0 ? path.substring(slash + 1) : path;
   }

   private static String capitalize(String s) {
      if (s == null || s.isEmpty()) {
         return "Habitante";
      }
      return Character.toUpperCase(s.charAt(0)) + s.substring(1);
   }

   private static Map<String, HabitantLoreProfile> buildDefaults() {
      List<HabitantLoreProfile> all = new ArrayList<>(20);

      // 7 AMIGABLES
      all.add(defaultProfile(
         "horse_vet", "veterinario_caballos", "Veterinario de Caballos", "Guardián Compasivo",
         HabitantArchetype.GUARDIAN_COMPASIVO,
         "Evitar que la ambición ciega de la Steel Ball Run destroce a los caballos inocentes",
         "Anteponer el bienestar de cualquier bestia al orgullo de su jinete",
         "Sereno, maternal con los animales y firme con la voz baja de quien doma potros heridos",
         HabitantPersonality.AMIGABLE, HabitantRole.RANCHER, HabitantSbrPersona.ESPECTADOR,
         "minecraft:golden_apple", "minecraft:wheat",
         "Aprendió a leer el pulso equino en ranchos del oeste antes de que Steven Steel trazara la primera línea de salida. Guarda cicatrices de patadas recibidas por desatar yeguas maltratadas.",
         "«Acércate despacio, {player}; los animales huelen la prisa y la mentira antes que los hombres. Si tratas con nobleza a tu montura, mi establo es tuyo.»",
         "«Cincuenta millones de dólares nublan el juicio de los hombres, pero un caballo solo corre hasta donde alcanza su corazón.»",
         HabitantHelpType.HEAL_HORSE, "Curar cascos y aliento de tu caballo (Gratis)", 1800, "", 0, -10,
         "«Respira hondo, muchacho... Ya bajó su fiebre y aseguré la herradura floja. Tu caballo volverá a galopar sin dolor hacia {checkpoint}.»",
         3, 0.15F,
         "«¡Basta! Quien escupe veneno frente a mis establos también castiga las espuelas. ¡Largo de aquí!»",
         "«Está bien, {player}... hasta el potro más bronco merece una segunda rienda. No vuelvas a levantar la voz aquí.»",
         "«¡Las bestias aún tiemblan por tu griterío! Vuelve cuando tengas templado el pulso.»"
      ));

      all.add(defaultProfile(
         "village_baker", "panadero", "Panadero del Pueblo", "Anfitrión Generoso",
         HabitantArchetype.ANFITRION_GENEROSO,
         "Que ningún desconocido parta hacia el desierto rojo sin pan tibio en la alforja",
         "Ingenuidad obstinada que lo hace fiar hasta al último pillo del camino",
         "Cálido, abundante en comparaciones de cocina y refranes de mesa compartida",
         HabitantPersonality.AMIGABLE, HabitantRole.MERCHANT, HabitantSbrPersona.VENDEDOR,
         "minecraft:bread", "",
         "Enciende el horno de adobe cuando las estrellas aún cuelgan sobre el cañón. Perdió a un hermano en las arenas del sur por falta de víveres, y desde entonces jura que su masa pagará el tributo por todos.",
         "«¡Pasa, pasa antes de que se enfríe la corteza, {player}! En esta frontera el polvo separa a los hombres, pero una hogaza partida los vuelve familia.»",
         "«¡Que corran los jinetes todo lo que quieran! Mientras crucen mi calle, todos probarán pan fresco antes de tragar arena rumbo a {checkpoint}.»",
         HabitantHelpType.FEED_PLAYER, "Aceptar hogazas recién horneadas (Gratis)", 2400, "", 0, -10,
         "«¡Toma, envuelve estas hogazas en tu pañuelo, {player}! La masa madre da piernas firmes cuando el desierto aprieta.»",
         3, 0.12F,
         "«¡Hasta el pan más dulce se agria cuando lo escupen con soberbia! ¡Fuera de mi mostrador!»",
         "«Anda, limpia esa cara de pólvora, {player}... Todos nos quemamos alguna vez con el horno demasiado alto.»",
         "«¡Todavía me tiembla la mano sobre la pala! ¡No te acerques a la harina con esa furia!»"
      ));

      all.add(defaultProfile(
         "desert_water_carrier", "aguatero", "Aguatero del Desierto", "Heraldo Devoto",
         HabitantArchetype.HERALDO_DEVOTO,
         "Mantener vivos los manantiales ocultos y guiar al sediento antes del colapso",
         "Solemnidad fatalista; habla del desierto como si fuera un tribunal divino",
         "Poético, pausado, cargado de metáforas sobre la sed, la sal y los espejismos",
         HabitantPersonality.AMIGABLE, HabitantRole.TRAVELER, HabitantSbrPersona.ESPECTADOR,
         "minecraft:potion", "",
         "Conoce las venas subterráneas bajo la arcilla roja como las líneas de su propia palma. Cree que la carrera despierta algo antiguo bajo la arena y que solo el agua limpia mantiene lúcida el alma.",
         "«El sol es un juez implacable, {player}. Vi hombres reír al alba y suplicar a la sombra al mediodía. Toma asiento junto a mis cántaros.»",
         "«Ayer eran cientos persiguiendo gloria; hoy la arena bebe su sudor. Quien no respete la ruta hacia {checkpoint} acabará hablando con los buitres.»",
         HabitantHelpType.WATER_AND_HEAT_RESIST, "Beber agua de manantial contra el calor (Gratis)", 2000, "", 0, -10,
         "«Bebe en tres sorbos lentos, {player}. Que la frescura de la piedra profunda te blinde contra el fuego de este cielo.»",
         3, 0.15F,
         "«¡Insensato! ¡Escupes en el pozo y luego llorarás cuando se te raje la lengua al sol!»",
         "«El viento también cambia de rumbo cuando cae la tarde... Bebe, pero recuerda la lección de la sed.»",
         "«¡Tu orgullo hierve más fuerte que la arena del mediodía! ¡Apártate!»"
      ));

      all.add(defaultProfile(
         "town_healer", "curandero", "Curandero del Pueblo", "Sanador Abnegado",
         HabitantArchetype.SANADOR_ABNEGADO,
         "Cerrar heridas ajenas para compensar vidas que no pudo salvar en la guerra civil",
         "Se exige demasiado hasta olvidar su propio agotamiento y callar su dolor",
         "Suave, clínico pero compasivo, atento a cada gesto y cicatriz del interlocutor",
         HabitantPersonality.AMIGABLE, HabitantRole.HERBALIST, HabitantSbrPersona.ESPECTADOR,
         "minecraft:potion", "minecraft:poppy",
         "Sus manos tiemblan levemente cuando recuerda los hospitales de campaña de hace décadas, pero al sostener vendajes y cataplasmas recuperan una precisión asombrosa.",
         "«No hace falta que disimules esa cojera, {player}. Pasa, siéntate junto al mortero; he visto heridas peores bajo banderas más tristes.»",
         "«Traen fiebre de oro en las venas y huesos molidos en los estribos. Alguien tiene que remendar lo que deja atrás la Steel Ball Run.»",
         HabitantHelpType.HEAL_AND_CLEANSE, "Limpiar heridas y purgar venenos (Gratis)", 2400, "", 0, -10,
         "«Listo, {player}. Saqué el veneno y cerré lo peor del corte; no vuelvas a tentar a la muerte en balde.»",
         3, 0.10F,
         "«¡Curé asesinos y desertores, pero no permitiré que nadie profane este refugio con violencia!»",
         "«De acuerdo, respira despacio... El pulso se te ha serenado. Puedes quedarte si guardas respeto.»",
         "«¡Sigues febril de rabia! ¡No pondré mis vendas al alcance de tu puño!»"
      ));

      all.add(defaultProfile(
         "saloon_innkeeper", "posadero", "Posadero del Saloon", "Refugio del Viajero",
         HabitantArchetype.REFUGIO_DEL_VIAJERO,
         "Ofrecer una mesa tibia y un techo neutral donde enemigos y jinetes bajen las armas",
         "Evita tomar partido en conflictos graves con tal de proteger su local",
         "Hospitalario, sagaz, con la calma campechana de quien ha limpiado copas bajo tiroteos",
         HabitantPersonality.AMIGABLE, HabitantRole.INNKEEPER, HabitantSbrPersona.VENDEDOR,
         "minecraft:lantern", "jojo:herbal_tea",
         "Colgó una farola de cobre en la puerta el día que fundaron la parada y jamás dejó que se apagara. Guarda en una libreta los nombres de todos los que duermen bajo su techo por si algún día no regresan.",
         "«Limpia las botas en el felpudo y deja las penas fuera, {player}. Aquí dentro todos tienen derecho a una silla firme y un té caliente.»",
         "«Mientras suene el piano y el agua siga hirviendo, los corredores encuentran valor para mirar el camino de mañana hacia {checkpoint}.»",
         HabitantHelpType.REST_AND_TEA, "Servir té herbal reconfortante (Gratis)", 2400, "", 0, -5,
         "«Sírvete este té de salvia y miel, {player}. Dicen que espanta hasta los malos augurios de la Palma del Diablo.»",
         3, 0.18F,
         "«¡En este salón se respeta la tregua de la casa o se sale por la puerta de madera de cabeza!»",
         "«Trato hecho, {player}. Limpio la barra, tú limpias tu tono, y hacemos como que no pasó nada.»",
         "«¡Aún huele a pólvora tu genio! ¡Vuelve cuando se te haya pasado el trago amargo!»"
      ));

      all.add(defaultProfile(
         "route_musician", "musico", "Músico de la Ruta", "Bufón Observador",
         HabitantArchetype.BUFON_OBSERVADOR,
         "Convertir en balada las verdades incómodas que nadie se atreve a decir en voz alta",
         "Esconde su propia melancolía tras bromas rápidas e ironías cantadas",
         "Rítmico, mordaz con humor elegante, siempre tarareando o rimando sobre la marcha",
         HabitantPersonality.AMIGABLE, HabitantRole.MUSICIAN, HabitantSbrPersona.ESPECTADOR,
         "minecraft:note_block", "",
         "Perdió un dedo apostando en Nueva Orleans, pero aun así toca mejor que cualquier pianista del bulevar. Observa a ricos, pistoleros y usuarios de Stand sabiendo que al final todos caben en la misma copla.",
         "«¡Eh, {player}, paso firme y mirada de duelo! ¿Quieres escuchar la canción de los hombres que corren tras un espejismo dorado?»",
         "«¡Qué espectáculo tan fino! Caballeros con sombrero de seda tragando polvo detrás de un tal Gyro Zeppeli y un rubio con cara de pocos amigos.»",
         HabitantHelpType.MORALE_SONG, "Escuchar balada de aliento (Gratis)", 2000, "", 0, -10,
         "«¡Toma nota de este acorde, {player}! Que te marque el compás hasta {checkpoint} antes de que el viento cambie de canción.»",
         3, 0.15F,
         "«¡Desafinaste feo, forastero! ¡Veamos si bailas igual de rápido sin música de fondo!»",
         "«¡Ja! Eso sonó mejor. Si afinas los modales, siempre tendrás un verso a tu favor.»",
         "«¡Ese ruido tuyo sigue sonando a cuerda rota! ¡Déjame templar en paz!»"
      ));

      all.add(defaultProfile(
         "stage_messenger", "mensajero", "Mensajero de Etapa", "Idealista",
         HabitantArchetype.IDEALISTA,
         "Creer que la Steel Ball Run unirá la frontera y que su registro hará justicia a cada corredor",
         "Candidez excesiva; confía en promesas grandilocuentes sin ver intereses ocultos",
         "Entusiasta, rápido al hablar, lleno de fechas, millas y fe inquebrantable en la hazaña",
         HabitantPersonality.AMIGABLE, HabitantRole.TRAVELER, HabitantSbrPersona.ESPECTADOR,
         "minecraft:compass", "minecraft:paper",
         "Cabalgó tres días seguidos solo para entregar a tiempo los sellos de la primera etapa. Lleva la cartera repleta de cartas para madres y esposas que esperan noticias desde la costa este.",
         "«¡Justo a tiempo, {player}! ¿No sientes que hoy estamos presenciando una página entera de la historia americana?»",
         "«¡Cuando {race_leader} cruza a galope hacia {checkpoint}, hasta las piedras del cañón parecen aplaudir! ¡Todo sacrificio en la ruta vale la pena!»",
         HabitantHelpType.RACE_SCOUT_REPORT, "Solicitar parte oficial de la etapa (Gratis)", 1600, "", 0, -10,
         "«¡Aquí tienes los tiempos medidos y el paso más limpio del valle, {player}! ¡Haz historia en este tramo!»",
         2, 0.22F,
         "«¡Ni siquiera en nombre de la carrera voy a tolerar que pisotees el correo oficial!»",
         "«¡Menos mal! Sabía que en el fondo un corredor de la SBR tenía honor.»",
         "«¡Me rompiste el ánimo y casi me rasgas los sobres! ¡Sigue tu camino!»"
      ));

      // 7 NEUTRALES
      all.add(defaultProfile(
         "retired_blacksmith", "herrero_jubilado", "Herrero Jubilado", "Mentor Cansado",
         HabitantArchetype.MENTOR_CANSADO,
         "Transmitir respeto por el oficio bien hecho antes de que sus manos se rindan del todo",
         "Terquedad orgullosa; desprecia la prisa moderna y a quienes buscan atajos sin sudor",
         "Seco, grave, lacónico, con voz rasposa de fragua y carbón",
         HabitantPersonality.NEUTRAL, HabitantRole.BLACKSMITH, HabitantSbrPersona.ESPECTADOR,
         "minecraft:iron_pickaxe", "minecraft:iron_ingot",
         "Templó las espuelas del primer regimiento fronterizo y vio morir a dos aprendices por usar hierro barato. Ya no regala el fuego de su yunque: solo atiende a quien demuestra respeto por su equipo.",
         "«Quítate el polvo y enséñame el filo, {player}. Una herramienta descuidada dice más de su dueño que diez discursos.»",
         "«Corren como locos por premios de papel, pero bastaría una herradura mal clavada para dejarlos a pie en medio del cañón.»",
         HabitantHelpType.REPAIR_MAINHAND, "Templar arma o herramienta dañada (1 Esmeralda)", 2400, "minecraft:emerald", 1, 0,
         "«Ahí lo tienes. Acero limpio, sin rebabas ni excusas. Cuídalo como si te fuera la vida en ello.»",
         2, 0.45F,
         "«¡¿Crees que las canas me volvieron blando?! ¡Vas a probar el peso de treinta años de martillo!»",
         "«Hmph. Sabes tragar orgullo a tiempo. No es poco en estos tiempos.»",
         "«¡El hierro frío no se endereza con disculpas tibias! ¡Aléjate de mi yunque!»"
      ));

      all.add(defaultProfile(
         "route_cartographer", "cartografo", "Cartógrafo de Ruta", "Erudito Obsesivo",
         HabitantArchetype.ERUDITO_OBSESIVO,
         "Cartografiar hasta la última grieta anómala entre el desierto y la Palma del Diablo",
         "Obsesión fría; trata paisajes y tragedias humanas como simples coordenadas geométricas",
         "Preciso, técnico, enumerando rumbos, cotas y distancias como quien recita un tratado",
         HabitantPersonality.NEUTRAL, HabitantRole.TRAVELER, HabitantSbrPersona.ESPECTADOR,
         "minecraft:map", "minecraft:compass",
         "Duerme con el compás entre los dedos tras descubrir que ciertos cañones cambian de sombra a una hora imposible. Cada trazo suyo vale oro para no perderse donde fallan los mapas impresos.",
         "«No pises la tinta fresca, {player}. Si buscas rumbo exacto y no supersticiones de cantina, hablemos de cifras.»",
         "«La mayoría calcula mal la deriva de las dunas rumbo a {checkpoint}. Un error de cuatro grados equivale a perder medio día.»",
         HabitantHelpType.CARTOGRAPHER_NAV, "Adquirir carta de rumbo y brújula (1 Esmeralda)", 2800, "minecraft:emerald", 1, 0,
         "«Coordenadas verificadas al norte magnético, {player}. Sigue el trazo rojo y no mires atrás si el viento gira.»",
         2, 0.40F,
         "«¡Manchaste meses de levantamiento topográfico! ¡Voy a calibrarte la mandíbula a mano!»",
         "«Bien. Rectificación anotada. Mantén tus botas fuera de mi mesa de dibujo.»",
         "«¡Tus cálculos de cortesía siguen dando error negativo!»"
      ));

      all.add(defaultProfile(
         "sbr_journalist", "periodista", "Periodista de la SBR", "Cronista Curioso",
         HabitantArchetype.CRONISTA_CURIOSO,
         "Desenterrar la verdad oculta tras los patrocinadores de la Steel Ball Run y sus extraños jinetes",
         "Indiscreción temeraria; olfatea secretos ajenos sin medir el peligro que desata",
         "Ágil, inquisitivo, encadenando preguntas punzantes mientras toma notas mentales",
         HabitantPersonality.NEUTRAL, HabitantRole.TRAVELER, HabitantSbrPersona.PERIODISTA,
         "minecraft:writable_book", "minecraft:feather",
         "Renunció a un periódico de Manhattan cuando le censuraron una columna sobre desapariciones en el oeste. Sospecha que la carrera es la cortina de humo más cara de la década.",
         "«¡Quieto un segundo, {player}! Tienes cara de saber más de lo que dice el boletín de Steven Steel. ¿Charlamos entre líneas?»",
         "«Oficialmente todo es gloria y velocidad hacia {checkpoint}. Extraoficialmente, demasiados jinetes llevan armas que no sirven para cazar coyotes.»",
         HabitantHelpType.PRESS_INTEL, "Intercambiar primicias de ruta (Rep >= 5)", 2400, "", 0, 5,
         "«¡Oro puro para la rotativa, {player}! Toma mis apuntes sobre los punteros y este adelanto por la exclusiva.»",
         2, 0.35F,
         "«¡¿Censuras a la prensa a golpes?! ¡El titular de mañana llevará tu nombre en grande!»",
         "«Acepto la fe de erratas, {player}. Pero la próxima vez habla antes de golpear el tintero.»",
         "«¡Sin derecho a réplica! ¡Ahora aguanta la crónica completa!»"
      ));

      all.add(defaultProfile(
         "frontier_merchant", "comerciante", "Comerciante de Frontera", "Comerciante Oportunista",
         HabitantArchetype.COMERCIANTE_OPORTUNISTA,
         "Exprimir cada etapa de la carrera para retirarse lejos de este polvo con bolsas llenas",
         "Codicia calculadora; mide hasta la amistad por su margen de ganancia",
         "Zalamero, ágil con los números, sonriendo siempre mientras pesa la moneda ajena",
         HabitantPersonality.NEUTRAL, HabitantRole.MERCHANT, HabitantSbrPersona.VENDEDOR,
         "minecraft:emerald", "minecraft:arrow",
         "Comenzó vendiendo clavos oxidados y hoy abastece a caravanas enteras. Sabe que en tiempo de fiebre del oro no se enriquece el que cava, sino el que vende las flechas y las manzanas.",
         "«¡Ah, un cliente con pulso firme! Entra, {player}: en la frontera el precio sube al mediodía, pero para ti haré una excepción... hoy.»",
         "«Mientras los jinetes se matan por llegar a {checkpoint}, yo vendo las provisiones del camino de ida y las vendas del camino de vuelta.»",
         HabitantHelpType.SUPPLY_SWAP_ARROWS, "Comprar lote de flechas y fruta (1 Esmeralda)", 2000, "minecraft:emerald", 1, 0,
         "«¡Trato sellado y sin letra chica, {player}! Doce flechas rectas y fruta fresca para la alforja.»",
         2, 0.45F,
         "«¡Nadie llama ladrón a un mercader honrado sin pagar el recargo en dientes!»",
         "«Bueno, bueno... los malos entendidos también tienen arreglo si hay saldo a favor.»",
         "«¡Esa disculpa no cubre ni el coste del inventario! ¡Defiéndete!»"
      ));

      all.add(defaultProfile(
         "street_bettor", "apostador", "Apostador Callejero", "Pícaro Trickster",
         HabitantArchetype.PICARO_TRICKSTER,
         "Burlarse de los poderosos apostando en las esquinas y sabiendo quién hará trampa primero",
         "Adicción al riesgo y lengua demasiado suelta cuando gana dos manos seguidas",
         "Picaresco, irreverente, guiñando verdades a medias entre risas y chasquidos",
         HabitantPersonality.NEUTRAL, HabitantRole.TRAVELER, HabitantSbrPersona.APOSTADOR,
         "minecraft:emerald", "minecraft:gold_nugget",
         "Fue expulsado de tres barcos fluviales del Misisipi por contar cartas demasiado bien. Dice que la Steel Ball Run es solo la mesa de póker más larga del mundo y que él ya vio las marcas de la baraja.",
         "«¿Olor a pólvora y suerte nueva? Ven acá, {player}. Una moneda habla más claro que diez sermones del sheriff.»",
         "«¿Los favoritos en ruta a {checkpoint}? Todos miran a los famosos, pero en esta carrera gana quien sabe cuándo esconder el as.»",
         HabitantHelpType.BET_LUCK_PAYOUT, "Probar suerte con información y apuesta (1 Esmeralda)", 2200, "minecraft:emerald", 1, 0,
         "«¡Rodaron los dados de la etapa, {player}! Mira lo que cayó de este lado del sombrero.»",
         2, 0.50F,
         "«¡¿Me cantas farol en mi propia acera?! ¡Vamos a cobrar en nudillos al contado!»",
         "«¡Ja! Me gusta quien sabe doblar la apuesta sin llorar. Quedamos en tablas.»",
         "«¡No intentes timar a un pícaro con disculpas marcadas!»"
      ));

      all.add(defaultProfile(
         "village_carpenter", "carpintero", "Carpintero de Aldea", "Artesano Pragmático",
         HabitantArchetype.ARTESANO_PRAGMATICO,
         "Mantener en pie los techos, porches y corrales de la aldea sin perder jornadas en palabrería",
         "Impaciencia áspera frente a soñadores y clientes indecisos",
         "Práctico, directo al grano, hablando en medidas, tablas y clavos bien puestos",
         HabitantPersonality.NEUTRAL, HabitantRole.RANCHER, HabitantSbrPersona.ESPECTADOR,
         "minecraft:iron_axe", "minecraft:oak_planks",
         "Levantó medio bulevar después del último vendaval y repara cada valla que derriban los caballos desbocados. Para él un pueblo no vive de leyendas: vive de vigas que no crujan de noche.",
         "«Si no vienes a taparme la luz ni a mover las escuadras, dime qué necesitas, {player}.»",
         "«Cada vez que pasa la Steel Ball Run me dejan tres cercas rotas y dos balcones flojos. Más trabajo y el mismo sol.»",
         HabitantHelpType.CARPENTER_WOOD, "Adquirir tablones secos y antorchas (1 Esmeralda)", 2000, "minecraft:emerald", 1, 0,
         "«Madera curada y ocho antorchas que no se apagan con la brisa, {player}. Carga y no estorbes.»",
         2, 0.48F,
         "«¡A ti te faltan un par de clavos en la sesera! ¡Voy a ajustártelos a mano!»",
         "«Bien. Suelta la herramienta, respira y no toques mi banco de trabajo.»",
         "«¡No me vengas con barniz barato encima de la madera astillada!»"
      ));

      all.add(defaultProfile(
         "canyon_miner", "minero", "Minero del Cañón", "Obrero Estoico",
         HabitantArchetype.OBRERO_ESTOICO,
         "Sacar suficiente mineral del subsuelo para pagar la tierra y no deberle nada a nadie",
         "Resignación sombría que lo vuelve brusco cuando alguien menosprecia el trabajo duro",
         "Sobrio, cansado pero digno, con frases cortas forjadas en el silencio de las galerías",
         HabitantPersonality.NEUTRAL, HabitantRole.BLACKSMITH, HabitantSbrPersona.ESPECTADOR,
         "minecraft:iron_pickaxe", "minecraft:coal",
         "Pasa diez horas bajo la roca roja antes de que empiece el alboroto de los jinetes arriba. Sabe escuchar el crujido de una viga antes de un derrumbe y distingue la falsa bravura al instante.",
         "«Aquí abajo todos sangramos del mismo color, {player}. Si buscas carbón o hierro limpio, habla claro.»",
         "«Arriba aplauden la velocidad; abajo seguimos picando la misma piedra dura para que tengan herraduras y rieles.»",
         HabitantHelpType.MINER_ORE, "Intercambiar carbón y hierro de galería (1 Esmeralda)", 2400, "minecraft:emerald", 1, 0,
         "«Peso cabal y sin escoria, {player}. Que este hierro te sirva mejor que las promesas de la carrera.»",
         2, 0.50F,
         "«¡Muchos callos llevo en las manos para aguantar burlas de señorito! ¡Ven aquí!»",
         "«Hmph... está bien. La piedra aguanta golpes, y yo también sé parar a tiempo.»",
         "«¡Cuando la veta se rompe no hay quien la pegue con palabras bonitas!»"
      ));

      // 6 ANTIPÁTICOS
      all.add(defaultProfile(
         "retired_sheriff", "sheriff_retirado", "Sheriff Retirado", "Guardián Estoico",
         HabitantArchetype.GUARDIAN_ESTOICO,
         "Impedir que los cazadores y forajidos de la Steel Ball Run conviertan el pueblo en un matadero",
         "Rigidez implacable; juzga antes por la apariencia y no perdona con facilidad",
         "Cortante, autoritario, medido como un veredicto pronunciado frente a la horca",
         HabitantPersonality.ANTIPATICO, HabitantRole.GUARD, HabitantSbrPersona.ESPECTADOR,
         "minecraft:iron_sword", "minecraft:shield",
         "Guardó la estrella de latón tras enterrar a su ayudante en un duelo injusto al amanecer. Aunque ya no lleva el cargo, sigue rondando las esquinas midiendo a cada forastero por cómo apoya la mano cerca del cinto.",
         "«Quieto ahí y las manos a la vista, {player}. He visto pasar demasiados héroes de feria como para fiarme de una sonrisa.»",
         "«Una carrera de cincuenta millones atrae moscas, buitres y pistoleros con trucos raros. Más te vale tener el temple limpio si cruzas hacia {checkpoint}.»",
         HabitantHelpType.COMBAT_DRILL_BUFF, "Solicitar adiestramiento táctico (Rep >= 20)", 3000, "", 0, 20,
         "«Escucha una sola vez, {player}: no regales la espalda, rompe la distancia y golpea primero. No desperdicies esta lección.»",
         1, 0.80F,
         "«¡Se acabó la cortesía! ¡Voy a enseñarte por qué nadie desafiaba esta placa!»",
         "«Hmph. Sabes recular cuando ves acero firme. Mantén la línea si quieres seguir entero.»",
         "«¡La ley del polvo no se ablanda con disculpas de cobarde!»"
      ));

      all.add(defaultProfile(
         "ex_bandit", "ex_bandido", "Ex-Bandido Arrepentido", "Renegado Cínico",
         HabitantArchetype.RENEGADO_CINICO,
         "Seguir vivo en silencio sin volver a derramar sangre inocente ni deber favores a nadie",
         "Orgullo feroz y mecha cortísima; responde al respeto firme pero estalla ante la condescendencia",
         "Áspero, sarcástico, directo al hueso con la jerga fría de quien asaltaba diligencias",
         HabitantPersonality.ANTIPATICO, HabitantRole.GUARD, HabitantSbrPersona.ESPECTADOR,
         "minecraft:crossbow", "minecraft:arrow",
         "Antes cobraba peaje con plomo en los desfiladeros del norte hasta que una familia del pueblo lo curó cuando su propia banda lo dejó por muerto. Odia los sermones, pero si le hablas de frente sin miedo ni burla, responde como un perro fiel.",
         "«Ahórrate los discursos de domingo, {player}. Dime qué quieres mirándome a los ojos o sigue tu camino antes de que pierda las ganas de ser bueno.»",
         "«¿Que la carrera es noble? ¡Ja! Es el mismo robo de siempre pero con fotógrafos y champán en {checkpoint}.»",
         HabitantHelpType.BANDIT_ESCORT_ASSIST, "Pedir respaldo armado contra peligros (Rep >= 25)", 3200, "", 0, 25,
         "«Tsk... No te acostumbres, {player}. Toma estas flechas y deja que mi ballesta limpie la basura si se acercan monstruos.»",
         1, 0.85F,
         "«¡¿Te crees muy valiente picando a un lobo viejo?! ¡Veamos si aguantas la mordida!»",
         "«Tsk... No bajaste la mirada al disculparte. Está bien, por hoy guardo los virotes.»",
         "«¡En los caminos de antes nadie sobrevivía tras soltar esa lengua! ¡Defiéndete!»"
      ));

      all.add(defaultProfile(
         "grumpy_rancher", "ranchero_malhumorado", "Ranchero Malhumorado", "Desencantado Terco",
         HabitantArchetype.DESENCANTADO_TERCO,
         "Defender sus cercas y su cosecha frente al atropello de la carrera y los forasteros",
         "Rencor empecinado; culpa de cada desgracia del valle al desfile de corredores",
         "Gruñón, quejumbroso, golpeando las palabras como quien clava estacas en tierra seca",
         HabitantPersonality.ANTIPATICO, HabitantRole.RANCHER, HabitantSbrPersona.ESPECTADOR,
         "minecraft:wheat", "minecraft:lead",
         "Vio cómo una estampida de jinetes aplastó su mejor siembra hace dos temporadas sin que nadie pagara una moneda. Desde entonces mira todo galope ajeno con el ceño fruncido y la horca a mano.",
         "«¡Fuera del lindero, {player}! Si vienes a pisotear el pasto como los demás señoritos de la carrera, da media vuelta.»",
         "«¡Mucho aplauso y mucha bandera hacia {checkpoint}, pero nadie recoge la basura ni arregla las cercas que rompen al pasar!»",
         HabitantHelpType.HORSE_FEED_PACK, "Conseguir ración especial de corral (Rep >= 20)", 2600, "", 0, 20,
         "«Bah... al menos no trataste a mi tierra como estiércol, {player}. Llévate estas zanahorias doradas para tu caballo.»",
         1, 0.70F,
         "«¡¿Encima te ríes de un hombre que trabaja la tierra?! ¡Te voy a sacar a patadas del corral!»",
         "«Grr... está bien, quédate fuera del heno y no habrá más problemas.»",
         "«¡Demasiado tarde para venir mansito después de pisotearme el ánimo!»"
      ));

      all.add(defaultProfile(
         "bitter_prospector", "buscador_amargado", "Buscador de Oro Amargado", "Amargado Solitario",
         HabitantArchetype.AMARGADO_SOLITARIO,
         "Encontrar por fin la veta que justifique treinta años perdidos en quebradas vacías",
         "Paranoia avara; sospecha que cualquiera que le sonríe quiere robarle su alforja",
         "Receloso, entrecortado, mascullando entre dientes mientras vigila los bolsillos ajenos",
         HabitantPersonality.ANTIPATICO, HabitantRole.BLACKSMITH, HabitantSbrPersona.ESPECTADOR,
         "minecraft:golden_pickaxe", "minecraft:raw_gold",
         "Enterró su juventud entre piedras amarillas que resultaron ser pirita. La fiebre del oro lo dejó solo, hablando con las mulas y midiendo a cada viajero como un posible ladrón.",
         "«¡Un paso atrás y quietas las manos, {player}! Aquí no hay nada que brillar salvo tu propia sombra.»",
         "«Cincuenta millones dicen... ¡Ja! Cuando el oro parece fácil, siempre hay alguien más listo cavando tu tumba antes de {checkpoint}.»",
         HabitantHelpType.PROSPECTOR_GOLD, "Fundir 1 Esmeralda por 3 Lingotes de Oro (Rep >= 25)", 3000, "minecraft:emerald", 1, 25,
         "«Hmph... Solo porque cumpliste tu palabra sin meter la mano en mi saco. Toma tres lingotes limpios y lárgate.»",
         1, 0.78F,
         "«¡¿Me llamas viejo chiflado?! ¡A ver si aguantas el golpe de quien parte cuarzo todo el día!»",
         "«Grr... mantén distancia de mi alforja y te dejaré respirar tranquilo.»",
         "«¡No engañas a un viejo gambusino con saliva dulce!»"
      ));

      all.add(defaultProfile(
         "skeptic_watchman", "vigilante_esceptico", "Vigilante Escéptico", "Centinela Paranoico",
         HabitantArchetype.CENTINELA_PARANOICO,
         "Detectar a tiempo a los asesinos y usuarios de Stand que se infiltran entre los espectadores",
         "Hipervigilancia obsesiva; ve conspiraciones incluso en viajeros inocentes",
         "Tenso, susurrante y alerta, escaneando esquinas y sombras antes de responder",
         HabitantPersonality.ANTIPATICO, HabitantRole.GUARD, HabitantSbrPersona.ESPECTADOR,
         "minecraft:lantern", "minecraft:iron_sword",
         "Sobrevivió a una emboscada nocturna donde nadie oyó un disparo y las sombras se movieron solas. Desde aquella noche duerme a intervalos de una hora y anota quién cruza bajo cada farola.",
         "«No hagas movimientos bruscos cerca de la luz, {player}. Llevo contando tus pasos desde la esquina del saloon.»",
         "«La carrera atrae cosas que no aparecen en los periódicos. Cuando anochece rumbo a {checkpoint}, hasta los silencios vigilan.»",
         HabitantHelpType.NIGHT_WATCH_BUFF, "Pedir equipo de ronda nocturna (Rep >= 20)", 2800, "", 0, 20,
         "«Bien... comprobé que no escondes juego sucio. Toma antorchas y agudiza la vista en la oscuridad.»",
         1, 0.75F,
         "«¡Lo sabía! ¡Sabía que eras otro problema esperando oscuridad! ¡En guardia!»",
         "«Está bien... mantente bajo los faroles donde pueda verte y suspenderé el arresto.»",
         "«¡Demasiado tarde para jurar inocencia en mitad de mi ronda!»"
      ));

      all.add(defaultProfile(
         "cynical_apothecary", "boticario_cinico", "Boticario Cínico", "Alquimista Sarcástico",
         HabitantArchetype.ALQUIMISTA_SARCASTICO,
         "Perfeccionar tónicos extremos sin soportar la estupidez de los turistas ni los fanfarrones",
         "Desdén intelectual; se burla de la ignorancia ajena hasta cerrar cualquier puerta",
         "Mordaz, irónico, elegante en el insulto y seco al recetar",
         HabitantPersonality.ANTIPATICO, HabitantRole.HERBALIST, HabitantSbrPersona.ESPECTADOR,
         "minecraft:potion", "minecraft:sugar",
         "Estudió farmacia en el este antes de ser expulsado por experimentar con extractos del desierto demasiado potentes para estómagos delicados. Trata a los jinetes como sujetos de prueba ruidosos.",
         "«¿Otro milagro embotellado para ganar sin talento, {player}? Habla breve, que mis destilados no esperan a los necios.»",
         "«Fascinante: pagan fortunas por correr hasta {checkpoint} y luego suplican tónicos gratuitos cuando el sol les fríe el seso.»",
         HabitantHelpType.APOTHECARY_TONIC, "Solicitar tónico fortificante amargo (Rep >= 25)", 3000, "", 0, 25,
         "«Trágatelo sin lloriquear, {player}. Sabe a hiel y cobre, pero te dejará los músculos como hierro templado.»",
         1, 0.80F,
         "«¡Qué fascinante estupidez! ¡Veamos qué tal tolera tu cráneo un tratamiento de choque!»",
         "«Tsk... Sorprendente: incluso alguien como tú puede aprender modales básicos.»",
         "«¡No desperdicio reactivos ni paciencia con especímenes irremediables!»"
      ));

      Map<String, HabitantLoreProfile> map = new LinkedHashMap<>();
      for (HabitantLoreProfile p : all) {
         map.put(p.id(), p);
      }
      return Collections.unmodifiableMap(map);
   }

   private static HabitantLoreProfile defaultProfile(
      String id,
      String professionId,
      String professionName,
      String archetypeName,
      HabitantArchetype archetype,
      String motivation,
      String flaw,
      String speechStyle,
      HabitantPersonality personality,
      HabitantRole habitantRole,
      HabitantSbrPersona sbrPersona,
      String mainHandItemId,
      String offHandItemId,
      String lore,
      String greeting,
      String raceReactionLine,
      HabitantHelpType helpType,
      String helpLabel,
      int helpCooldownTicks,
      String helpCostItemId,
      int helpCostCount,
      int helpMinReputation,
      String helpSuccessText,
      int tolerance,
      float calmDifficulty,
      String angryLine,
      String calmSuccessLine,
      String calmFailLine
   ) {
      return new HabitantLoreProfile(
         id, professionId, professionName, archetypeName, archetype, motivation, flaw, speechStyle,
         personality, habitantRole, sbrPersona, mainHandItemId, offHandItemId, lore, greeting,
         raceReactionLine, helpType, helpLabel, helpCooldownTicks, helpCostItemId, helpCostCount,
         helpMinReputation, helpSuccessText, tolerance, calmDifficulty, angryLine, calmSuccessLine,
         calmFailLine,
         HabitantLoreProfile.defaultGreetingReplies(archetype, professionName),
         HabitantLoreProfile.defaultStoryReplies(professionName)
      );
   }
}
