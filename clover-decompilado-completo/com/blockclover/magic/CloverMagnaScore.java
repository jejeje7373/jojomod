package com.blockclover.magic;

import java.util.List;

public final class CloverMagnaScore {
   public static final String CS_IGNITE = "magna/cs_ignite";
   public static final String CS_LAUNCH = "magna/cs_launch";
   public static final String CS_RUSH = "magna/cs_rush";
   public static final String CS_WIND = "magna/cs_wind";
   public static final String CS_SKID = "magna/cs_skid";
   public static final String CS_CRACKLE = "magna/cs_crackle";
   public static final String CS_STOMP = "magna/cs_stomp";
   public static final String CS_BLAST = "magna/cs_blast";
   public static final String CS_CRASH = "magna/cs_crash";
   public static final String CS_EMBERS = "magna/cs_embers";
   public static final String EX_SIZZLE_A = "magna/ex_sizzle_a";
   public static final String EX_SIZZLE_B = "magna/ex_sizzle_b";
   public static final String EX_OUT = "magna/ex_out";
   public static final String WF_INTAKE = "magna/wf_intake";
   public static final String WF_CATCH = "magna/wf_catch";
   public static final int WF_CATCH_DELAY_TICKS = 3;
   public static final int CS_LAND_B_DELAY_TICKS = 3;
   public static final List<CloverMagnaScore.Cue> CUES = List.of(
      new CloverMagnaScore.Cue("magna/cs_ignite", "cs_ignite", 0.71F, 1.0F),
      new CloverMagnaScore.Cue("magna/cs_launch", "cs_launch", 0.71F, 1.0F),
      new CloverMagnaScore.Cue("magna/cs_rush", "cs_rush", 0.71F, 1.0F),
      new CloverMagnaScore.Cue("magna/cs_wind", "cs_wind", 0.71F, 1.0F),
      new CloverMagnaScore.Cue("magna/cs_skid", "cs_skid", 0.71F, 1.0F),
      new CloverMagnaScore.Cue("magna/cs_crackle", "cs_crackle", 0.71F, 1.0F),
      new CloverMagnaScore.Cue("magna/cs_stomp", "cs_stomp", 0.71F, 1.0F),
      new CloverMagnaScore.Cue("magna/cs_blast", "cs_blast", 0.71F, 1.0F),
      new CloverMagnaScore.Cue("magna/cs_crash", "cs_crash", 0.71F, 1.0F),
      new CloverMagnaScore.Cue("magna/cs_embers", "cs_embers", 0.71F, 1.0F),
      new CloverMagnaScore.Cue("magna/ex_sizzle_a", "ex_sizzle_a", 0.71F, 1.0F),
      new CloverMagnaScore.Cue("magna/ex_sizzle_b", "ex_sizzle_b", 0.71F, 1.0F),
      new CloverMagnaScore.Cue("magna/ex_out", "ex_out", 0.71F, 1.0F),
      new CloverMagnaScore.Cue("magna/wf_intake", "wf_intake", 0.71F, 1.0F),
      new CloverMagnaScore.Cue("magna/wf_catch", "wf_catch", 0.71F, 1.0F)
   );

   private CloverMagnaScore() {
   }

   public record Cue(String key, String stem, float gain, float pitch) {
   }
}
