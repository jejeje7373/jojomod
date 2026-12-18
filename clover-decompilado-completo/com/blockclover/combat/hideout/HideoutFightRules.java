package com.blockclover.combat.hideout;

import java.util.ArrayList;
import java.util.List;

public final class HideoutFightRules {
   public static final String KILN_PLACE_ID = "hideout_cinder_kiln";
   public static final String BELFRY_PLACE_ID = "hideout_hollow_belfry";
   public static final String KILN_BOSS_ROOM = "kiln_heart";
   public static final String BELFRY_BOSS_ROOM = "bell_loft";
   public static final String KILN_GOLEM_KIT = "kiln_golem";
   public static final String CINDER_MOTH_KIT = "cinder_moth";
   public static final String KILN_MOTHER_KIT = "kiln_mother";
   public static final String TOLL_SENTINEL_KIT = "toll_sentinel";
   public static final String ECHO_BAT_KIT = "echo_bat";
   public static final String BELL_COLOSSUS_KIT = "bell_colossus";
   public static final double PHASE2_HP_THRESHOLD = 0.5;
   public static final double ADD_SUMMON_HP_THRESHOLD = 0.4;
   public static final int ADD_SUMMON_COUNT = 2;
   public static final double[][] KILN_MOTH_OFFSETS = new double[][]{{-1.0, -4.0}, {1.0, -4.0}};
   public static final double[][] BELFRY_BAT_OFFSETS = new double[][]{{-3.0, 4.0}, {11.0, -4.0}};
   public static final double ROOM_WALL_MARGIN = 1.5;
   public static final int CONTROL_IMMUNE_TICKS = 40;
   public static final int ECHO_WINDOW_TICKS = 20;
   public static final int BURN_DEDUPE_TICKS = 30;
   public static final int RESET_GRACE_TICKS = 100;
   public static final int WIN_LOCKOUT_MINUTES = 60;
   public static final int DEATH_LOCKOUT_MINUTES = 0;

   private HideoutFightRules() {
   }

   public static HideoutFightRules.BossPhase phaseForHealth(double hpFraction) {
      return hpFraction <= 0.5 ? HideoutFightRules.BossPhase.PHASE_2 : HideoutFightRules.BossPhase.PHASE_1;
   }

   public static boolean shouldSummonAdds(double hpFraction, boolean alreadySummoned) {
      return !alreadySummoned && hpFraction <= 0.4;
   }

   public static List<HideoutFightRules.Spot> addSpawnSpots(String bossKit, HideoutFightRules.Spot bossPos, HideoutFightRules.RoomBounds bounds) {
      double[][] offsets = "kiln_mother".equals(bossKit) ? KILN_MOTH_OFFSETS : BELFRY_BAT_OFFSETS;
      List<HideoutFightRules.Spot> out = new ArrayList<>(offsets.length);

      for (double[] off : offsets) {
         out.add(bounds.clamp(bossPos.x() + off[0], bossPos.z() + off[1], 1.5));
      }

      return List.copyOf(out);
   }

   public static String addKitForBoss(String bossKit) {
      return "kiln_mother".equals(bossKit) ? "cinder_moth" : "echo_bat";
   }

   public static String placeForBoss(String bossKit) {
      return "kiln_mother".equals(bossKit) ? "hideout_cinder_kiln" : "hideout_hollow_belfry";
   }

   public static String roomForBoss(String bossKit) {
      return "kiln_mother".equals(bossKit) ? "kiln_heart" : "bell_loft";
   }

   public static String musicSetForBoss(String bossKit) {
      return "kiln_mother".equals(bossKit) ? "kiln_mother" : "bell_colossus";
   }

   public static boolean isHideoutBoss(String kit) {
      return "kiln_mother".equals(kit) || "bell_colossus".equals(kit);
   }

   public static boolean shouldReset(int aliveInRun, int aliveInBossRoom, int ticksRoomEmpty) {
      return aliveInRun <= 0 || aliveInBossRoom <= 0 && ticksRoomEmpty >= 100;
   }

   public static HideoutFightRules.ResetState resetState(HideoutFightRules.Spot bossSpawn) {
      return new HideoutFightRules.ResetState(bossSpawn, 1.0, HideoutFightRules.BossPhase.PHASE_1, true, true, true);
   }

   public record Arena(HideoutFightRules.RoomBounds bounds, double floorY, double ceilingY) {
      public HideoutFightRules.ArenaStep step(boolean entered, double x, double y, double z) {
         if (this.bounds.contains(x, z, 0.0) && !(y < this.floorY - 1.0E-5)) {
            boolean interior = this.bounds.contains(x, z, 1.5);
            if (entered || interior && !(y >= this.ceilingY)) {
               return interior && Math.abs(y - this.floorY) <= 1.0E-5 ? HideoutFightRules.ArenaStep.REMEMBER : HideoutFightRules.ArenaStep.INSIDE;
            } else {
               return HideoutFightRules.ArenaStep.APPROACH;
            }
         } else {
            return entered ? HideoutFightRules.ArenaStep.RECOVER : HideoutFightRules.ArenaStep.APPROACH;
         }
      }
   }

   public static enum ArenaStep {
      APPROACH,
      INSIDE,
      REMEMBER,
      RECOVER;
   }

   public static enum BossPhase {
      PHASE_1(0, 0.0),
      PHASE_2(1, 1.0);

      private final int musicIndex;
      private final double layerGain;

      private BossPhase(int musicIndex, double layerGain) {
         this.musicIndex = musicIndex;
         this.layerGain = layerGain;
      }

      public int musicIndex() {
         return this.musicIndex;
      }

      public double layerGain() {
         return this.layerGain;
      }
   }

   public record ResetState(
      HideoutFightRules.Spot home, double healthFraction, HideoutFightRules.BossPhase phase, boolean addsReset, boolean despawnAdds, boolean clearStatuses
   ) {
   }

   public record RoomBounds(double minX, double maxX, double minZ, double maxZ) {
      public boolean contains(double x, double z, double inset) {
         return x >= this.minX + inset && x < this.maxX - inset && z >= this.minZ + inset && z < this.maxZ - inset;
      }

      public HideoutFightRules.Spot clamp(double x, double z, double margin) {
         double loX = Math.min(this.minX + margin, (this.minX + this.maxX) * 0.5);
         double hiX = Math.max(this.maxX - margin, (this.minX + this.maxX) * 0.5);
         double loZ = Math.min(this.minZ + margin, (this.minZ + this.maxZ) * 0.5);
         double hiZ = Math.max(this.maxZ - margin, (this.minZ + this.maxZ) * 0.5);
         return new HideoutFightRules.Spot(Math.max(loX, Math.min(hiX, x)), Math.max(loZ, Math.min(hiZ, z)));
      }
   }

   public record Spot(double x, double z) {
   }

   public static final class StatusState {
      private long silencedUntil = Long.MIN_VALUE;
      private long offBalanceUntil = Long.MIN_VALUE;
      private long controlImmuneUntil = Long.MIN_VALUE;
      private long lastEchoAt = -4611686018427387904L;
      private int echoCount;
      private String lastBurnMove = "";
      private long lastBurnAt = -4611686018427387904L;

      public boolean isSilenced(long now) {
         return now < this.silencedUntil;
      }

      public boolean isOffBalance(long now) {
         return now < this.offBalanceUntil;
      }

      public boolean cannotCast(long now) {
         return this.isSilenced(now) || this.isOffBalance(now);
      }

      public boolean controlAllowed(long now) {
         return now >= this.controlImmuneUntil;
      }

      public boolean applySilence(long now, int ticks) {
         if (ticks > 0 && this.controlAllowed(now)) {
            long until = now + ticks;
            this.silencedUntil = until;
            this.controlImmuneUntil = until + 40L;
            return true;
         } else {
            return false;
         }
      }

      public boolean applyOffBalance(long now, int ticks) {
         if (ticks > 0 && this.controlAllowed(now)) {
            long until = now + ticks;
            this.offBalanceUntil = until;
            this.controlImmuneUntil = until + 40L;
            return true;
         } else {
            return false;
         }
      }

      public boolean applyEcho(long now, int silenceTicks) {
         this.echoCount = now - this.lastEchoAt > 20L ? 1 : this.echoCount + 1;
         this.lastEchoAt = now;
         if (this.echoCount >= 2) {
            this.echoCount = 0;
            return this.applySilence(now, silenceTicks);
         } else {
            return false;
         }
      }

      public int burnStacksToAdd(long now, String moveId, int requestedStacks) {
         if (requestedStacks <= 0) {
            return 0;
         } else {
            boolean sameCast = moveId != null && moveId.equals(this.lastBurnMove) && now - this.lastBurnAt < 30L;
            if (sameCast) {
               return 0;
            } else {
               this.lastBurnMove = moveId == null ? "" : moveId;
               this.lastBurnAt = now;
               return requestedStacks;
            }
         }
      }

      public boolean isIdle(long now) {
         return now >= this.silencedUntil
            && now >= this.offBalanceUntil
            && now >= this.controlImmuneUntil
            && now - this.lastEchoAt > 20L
            && now - this.lastBurnAt >= 30L;
      }
   }
}
