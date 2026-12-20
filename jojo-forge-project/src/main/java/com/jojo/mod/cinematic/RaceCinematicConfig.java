package com.jojo.mod.cinematic;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * Configuracion centralizada del sistema nativo de cinemáticas de la carrera
 * Steel Ball Run (sin dependencia de CMDCam ni mods externos).
 *
 * <p>Por defecto ({@link #USE_FIXED_MAP_COORDINATES} = {@code false}), ambas
 * escenas calculan sus puntos automaticamente alrededor de la cama o de la
 * hoguera donde se encuentre el jugador, buscando terreno libre y seguro.
 * Si utilizas un mapa preconstruido con coordenadas fijas, cambia
 * {@link #USE_FIXED_MAP_COORDINATES} a {@code true} y rellena los bloques
 * marcados con {@code PLACEHOLDER}.
 */
public final class RaceCinematicConfig {
   private RaceCinematicConfig() {
   }

   // =========================================================================
   // MODO DE COORDENADAS E IDEMPOTENCIA
   // =========================================================================

   /**
    * false = modo dinamico (funciona automaticamente en cualquier aldea/cama y
    *         en cualquier hoguera encendida del mundo, escaneando terreno seguro).
    * true  = modo mapa fijo (exige estar en los radios fijos y usa las
    *         coordenadas exactas definidas abajo).
    */
   public static final boolean USE_FIXED_MAP_COORDINATES = false;

   /** Tag persistente del jugador para evitar repetir la Escena 1. */
   public static final String TAG_SCENE1_DONE = "cinematic_scene1_done";

   /** Tag persistente del jugador para evitar repetir la Escena 2. */
   public static final String TAG_SCENE2_DONE = "cinematic_scene2_done";

   /** Tag persistente del jugador para la cinematica de inicio de carrera. */
   public static final String TAG_RACE_START_DONE = "cinematic_race_start_done";

   /** Tag persistente del jugador para la cinematica de llegada a la aldea del trayecto. */
   public static final String TAG_VILLAGE_ARRIVAL_DONE = "cinematic_village_arrival_done";

   /** Tag persistente del jugador para la cinematica de encuentro con Gyro Zeppeli. */
   public static final String TAG_GYRO_MEET_DONE = "cinematic_gyro_meet_done";

   /** Tag persistente del jugador para la traicion de Silas Vance. */
   public static final String TAG_SILAS_BETRAYAL_DONE = "cinematic_silas_betrayal_done";

   /** Tag persistente del jugador para el descubrimiento de la aldea inicial de la SBR. */
   public static final String TAG_START_VILLAGE_DISCOVERY_DONE = "cinematic_start_village_discovery_done";

   /** Tag persistente del jugador para la evolucion a Tusk ACT 1. */
   public static final String TAG_TUSK_ACT1_EVO_DONE = "cinematic_tusk_act1_evo_done";

   /** Tag persistente del jugador para la evolucion a Tusk ACT 2. */
   public static final String TAG_TUSK_ACT2_EVO_DONE = "cinematic_tusk_act2_evo_done";

   /** Tag persistente del jugador para la evolucion a Tusk ACT 3. */
   public static final String TAG_TUSK_ACT3_EVO_DONE = "cinematic_tusk_act3_evo_done";

   /** Tag persistente del jugador para la cinematica del tramo final de la carrera. */
   public static final String TAG_RACE_FINISH_DONE = "cinematic_race_finish_done";

   public static final int SCENE_RACE_START_DURATION_TICKS = 450;
   public static final int SCENE_RACE_FINISH_DURATION_TICKS = 4580;
   public static final int SCENE_VILLAGE_ARRIVAL_DURATION_TICKS = 260;
   public static final int SCENE_GYRO_MEET_DURATION_TICKS = 160;
   public static final int SCENE_SILAS_BETRAYAL_DURATION_TICKS = 180;
   public static final int SCENE_START_VILLAGE_DISCOVERY_DURATION_TICKS = 180;
   public static final int SCENE_TUSK_ACT1_DURATION_TICKS = 90;
   public static final int SCENE_TUSK_ACT2_DURATION_TICKS = TuskAct2CinematicTiming.TOTAL_DURATION_TICKS;
   public static final int SCENE_TUSK_ACT3_DURATION_TICKS = 260;

   /**
    * false = cada escena se ejecuta una vez por jugador (mediante tags).
    * true  = cada escena se ejecuta una sola vez globalmente en todo el mundo
    *         (SavedData + tags).
    */
   public static final boolean GLOBAL_ONCE_PER_WORLD = false;

   /** Dimension donde se disparan ambas cinemáticas. */
   public static final ResourceKey<Level> TARGET_DIMENSION = Level.OVERWORLD;

   // =========================================================================
   // ESCENA 1: EMBOSCADA NOCTURNA EN LA ALDEA
   // =========================================================================

   /** Rango horario nocturno en el que Minecraft permite dormir (ticks del dia). */
   public static final long SCENE1_MIN_DAYTIME = 12542L;
   public static final long SCENE1_MAX_DAYTIME = 23458L;

   /** Duracion total de la Escena 1 en ticks (20 ticks = 1s; 220 = 11s). */
   public static final int SCENE1_DURATION_TICKS = 220;

   /** PLACEHOLDER <X_ALDEA>, <Y_ALDEA>, <Z_ALDEA> (solo usado si USE_FIXED_MAP_COORDINATES = true). */
   public static final double VILLAGE_CENTER_X = 100.0;
   public static final double VILLAGE_CENTER_Y = 64.0;
   public static final double VILLAGE_CENTER_Z = 200.0;

   /** PLACEHOLDER <R_ALDEA>: Radio (en bloques) de deteccion en modo mapa fijo. */
   public static final double VILLAGE_RADIUS = 48.0;

   /** PLACEHOLDER <X_SPAWN_JINETES>, <Y_SPAWN_JINETES>, <Z_SPAWN_JINETES> (solo modo fijo). */
   public static final double RIDERS_SPAWN_X = 140.0;
   public static final double RIDERS_SPAWN_Y = 64.0;
   public static final double RIDERS_SPAWN_Z = 200.0;

   /** PLACEHOLDER <X_DESTINO_ALDEA>, <Y_DESTINO_ALDEA>, <Z_DESTINO_ALDEA> (solo modo fijo). */
   public static final double RIDERS_DEST_X = 112.0;
   public static final double RIDERS_DEST_Y = 64.0;
   public static final double RIDERS_DEST_Z = 200.0;

   /** Cantidad de usuarios de Stand montados a caballo en la emboscada. */
   public static final int RIDER_COUNT = 3;

   /** Separacion lateral (en bloques) entre los 3 caballos en formacion. */
   public static final double RIDER_FORMATION_SPACING = 2.4;

   /** Multiplicador de velocidad de navegacion de los caballos durante la cinematica. */
   public static final double HORSE_CINEMATIC_SPEED = 1.45;

   /** Atributo MOVEMENT_SPEED base de los caballos de la emboscada. */
   public static final double HORSE_BASE_SPEED = 0.28;

   /** Indice de skin para Killer Queen (0 = skin por defecto). */
   public static final int KILLER_QUEEN_SKIN = 0;

   /**
    * Si es true, al terminar la Escena 1 los jinetes desmontan del caballo
    * para poder perseguir y combatir al jugador con IA vanilla + JCraft.
    */
   public static final boolean DISMOUNT_RIDERS_ON_SCENE1_END = true;

   // =========================================================================
   // ESCENA 2: APARICION DEL BOSS YEFRI EN LA HOGUERA (CAMPFIRE)
   // =========================================================================

   /** Rango horario nocturno obligatorio para la Escena 2 (ticks del dia). */
   public static final long SCENE2_MIN_DAYTIME = 13000L;
   public static final long SCENE2_MAX_DAYTIME = 23000L;

   /** Duracion total de la Escena 2 en ticks (20 ticks = 1s; 200 = 10s). */
   public static final int SCENE2_DURATION_TICKS = 200;

   /** Radio de deteccion alrededor de cualquier hoguera (modo dinamico) o de la hoguera fija. */
   public static final double CAMPFIRE_RADIUS = 8.0;

   /** En modo dinamico, exige que la hoguera este encendida (CampfireBlock.LIT = true). */
   public static final boolean REQUIRE_LIT_CAMPFIRE = true;

   /** PLACEHOLDER <X_HOGUERA>, <Y_HOGUERA>, <Z_HOGUERA> (solo si USE_FIXED_MAP_COORDINATES = true). */
   public static final double CAMPFIRE_X = 350.0;
   public static final double CAMPFIRE_Y = 64.0;
   public static final double CAMPFIRE_Z = 420.0;

   /** PLACEHOLDER <X_SPAWN_YEFRI>, <Y_SPAWN_YEFRI>, <Z_SPAWN_YEFRI> (solo si USE_FIXED_MAP_COORDINATES = true). */
   public static final double YEFRI_SPAWN_X = 362.0;
   public static final double YEFRI_SPAWN_Y = 64.0;
   public static final double YEFRI_SPAWN_Z = 420.0;

   /**
    * Ticks de espera tras iniciar la camara (ya colocada de espaldas a Yefri)
    * antes de spawnear a Yefri para garantizar cero "pop-in" en pantalla.
    */
   public static final int YEFRI_SPAWN_DELAY_TICKS = 5;

   /** Duracion (en ticks) del estado violento de Yefri al iniciar el combate (6000 = 5 minutos). */
   public static final int YEFRI_COMBAT_VIOLENT_TICKS = 6000;

   // =========================================================================
   // SISTEMA DE DETECCION DE "SENTADO" JUNTO A LA HOGUERA
   // =========================================================================

   /**
    * ID del tipo de entidad usada por tu mod/datapack para sentarse
    * (ej. "sit:entity_sit", "another_furniture:seat", "refurbished_furniture:seat").
    *
    * <p>En modo "auto" detecta cualquier vehiculo tipo asiento que no sea un
    * caballo, bote, vagoneta, cerdo, strider, camello o llama. Usa el comando
    * "/jojo cinematic status" mientras estes sentado para ver el ID exacto.
    */
   public static final String SEAT_ENTITY_ID = "auto";

   /**
    * Tag de scoreboard alternativo que un datapack o sistema de asientos pueda
    * asignar al jugador cuando esta sentado.
    */
   public static final String SITTING_SCOREBOARD_TAG = "campfire_sitting";

   /**
    * Activar en true si quieres permitir pruebas rapidas agachandote (Shift)
    * junto a la hoguera cuando aun no haya mod de asientos instalado.
    */
   public static final boolean ALLOW_CROUCH_FALLBACK = false;
}
