package com.jojo.mod.cinematic;

/**
 * Configuracion centralizada de duraciones (en segundos) para la cinematica de
 * evolucion de Tusk ACT 2 (sceneId == 8). Modifica las 4 duraciones principales
 * para afinar el ritmo ("pacing") y todas las fases, camaras, animaciones y VFX
 * se recalculan automaticamente.
 */
public final class TuskAct2CinematicTiming {
   // =========================================================================
   // DURACIONES EDITABLES DEL RITMO (EN SEGUNDOS)
   // =========================================================================

   /** Fase 1 (0.0s -> 2.5s): El respiro y determinacion en el rostro. */
   public static final float FACE_HOLD_SECONDS = 2.5F;

   /** Fase 2 (2.5s -> 4.5s): Activacion progresiva del Stand en la mano derecha. */
   public static final float STAND_ACTIVATE_SECONDS = 2.0F;

   /** Fase 3 (4.5s -> 6.8s): Apuntado epico con el brazo y acumulacion de tension. */
   public static final float AIM_HOLD_SECONDS = 2.3F;

   /** Fase 4 (6.8s -> 9.5s): Hit-stop, paleta JoJo, speedlines, disparo y revelacion ACT 2. */
   public static final float CLIMAX_SECONDS = 2.7F;

   // =========================================================================
   // SUB-TIEMPOS DE RITMO FINO
   // =========================================================================

   /** Retraso tras aparecer las estrellas para encender los anillos de viento en unas. */
   public static final float STAND_STARS_TO_NAILS_DELAY_SECONDS = 0.5F;

   /** Pausa dramatica (~0.6s) manteniendo la camara fija sobre la mano girando. */
   public static final float STAND_HAND_HOLD_SECONDS = 0.6F;

   /** Duracion del hit-stop al detonar el climax (4 ticks = 0.20s). */
   public static final float HIT_STOP_SECONDS = 0.20F;

   /** Ventana de fade-out limpio al terminar la Fase 4. */
   public static final float FADE_OUT_SECONDS = 0.55F;

   // =========================================================================
   // MARCADORES DERIVADOS (CALCULADOS AUTOMATICAMENTE)
   // =========================================================================

   public static final float PHASE1_END = FACE_HOLD_SECONDS;
   public static final float PHASE2_END = PHASE1_END + STAND_ACTIVATE_SECONDS;
   public static final float PHASE3_END = PHASE2_END + AIM_HOLD_SECONDS;
   public static final float TOTAL_SECONDS = PHASE3_END + CLIMAX_SECONDS;

   public static final int TOTAL_DURATION_TICKS = Math.max(20, Math.round(TOTAL_SECONDS * 20.0F));
   public static final int STAND_ACTIVATE_TICK = Math.round(PHASE1_END * 20.0F);
   public static final int STAND_NAILS_IGNITE_TICK = Math.round((PHASE1_END + STAND_STARS_TO_NAILS_DELAY_SECONDS) * 20.0F);
   public static final int AIM_START_TICK = Math.round(PHASE2_END * 20.0F);
   public static final int CLIMAX_TICK = Math.round(PHASE3_END * 20.0F);
   public static final int HIT_STOP_END_TICK = Math.round((PHASE3_END + HIT_STOP_SECONDS) * 20.0F);
   public static final int ANIM_FADE_OUT_TICK = Math.max(CLIMAX_TICK + 4, Math.round((TOTAL_SECONDS - 0.70F) * 20.0F));

   private TuskAct2CinematicTiming() {
   }
}
