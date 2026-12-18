package com.blockclover.loot;

import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

public final class RewardChestRules {
   public static final String ENTITY_ID = "reward_chest";
   public static final float WIDTH = 1.0F;
   public static final float HEIGHT = 0.85F;
   public static final int STATE_SPAWNING = 0;
   public static final int STATE_IDLE = 1;
   public static final int STATE_OPEN = 2;
   public static final String ANIM_SPAWN = "spawn";
   public static final String ANIM_IDLE = "idle";
   public static final String ANIM_OPEN = "open";
   public static final int SPAWN_TICKS = 10;
   public static final int OPEN_TICKS = 20;
   public static final double SPAWN_LAND_BEAT_SECONDS = 0.4;
   public static final double OPEN_LID_PEAK_SECONDS = 0.68;
   public static final double OPEN_LID_SETTLED_SECONDS = 1.0;
   public static final double OPEN_BURST_PEAK_SECONDS = 0.8;
   public static final double OPEN_HOLD_SETTLED_SECONDS = 1.58;
   public static final int SPAWN_LAND_SOUND_TICK = 8;
   public static final int OPEN_LATCH_SOUND_TICK = 0;
   public static final int OPEN_SWELL_SOUND_TICK = 5;
   public static final int OPEN_BURST_SOUND_TICK_COMMON = 15;
   public static final int OPEN_BURST_SOUND_TICK_UNCOMMON = 12;
   public static final int OPEN_BURST_SOUND_TICK_RARE = 14;
   public static final String BONE_ROOT = "root";
   public static final String BONE_BODY = "body";
   public static final String BONE_LID = "lid";
   public static final String BONE_FRONT_CLASP = "front_clasp";
   public static final String BONE_LID_CLASP = "lid_clasp";
   public static final String BONE_LID_CLOVER_GOLD = "lid_clover_gold";
   public static final String BONE_RARITY_GEM = "rarity_gem";
   public static final String BONE_LID_CLOVER_INLAY = "lid_clover_inlay";
   public static final List<String> EMISSIVE_BONES = List.of("rarity_gem", "lid_clover_inlay");
   public static final String RARITY_COMMON = "common";
   public static final String RARITY_UNCOMMON = "uncommon";
   public static final String RARITY_RARE = "rare";
   public static final String RARITY_EPIC = "epic";
   public static final String RARITY_LEGENDARY = "legendary";
   public static final String RARITY_MYTHIC = "mythic";
   public static final int NO_CUSTOM_TINT = -1;
   public static final int TINT_COMMON = 13025974;
   public static final int TINT_UNCOMMON = 5036388;
   public static final int TINT_RARE = 4099839;
   public static final int TINT_EPIC = 11560703;
   public static final int TINT_LEGENDARY = 16765517;
   public static final int TINT_MYTHIC = 15879250;
   public static final int BLOOM_DEEP_COMMON = 8156262;
   public static final int BLOOM_DEEP_UNCOMMON = 1226814;
   public static final int BLOOM_DEEP_RARE = 1204976;
   public static final int BLOOM_DEEP_EPIC = 8531176;
   public static final int BLOOM_DEEP_LEGENDARY = 14257680;
   public static final int BLOOM_DEEP_MYTHIC = 13573678;
   public static final int BLOOM_CORE_COMMON = 11314064;
   public static final int BLOOM_CORE_UNCOMMON = 3991658;
   public static final int BLOOM_CORE_RARE = 4038399;
   public static final int BLOOM_CORE_EPIC = 12219135;
   public static final int BLOOM_CORE_LEGENDARY = 16108098;
   public static final int BLOOM_CORE_MYTHIC = 16078950;
   public static final double BLOOM_POWER_COMMON = 0.52;
   public static final double BLOOM_POWER_UNCOMMON = 0.8;
   public static final double BLOOM_POWER_RARE = 0.96;
   public static final double BLOOM_POWER_EPIC = 1.04;
   public static final double BLOOM_POWER_LEGENDARY = 1.1;
   public static final double BLOOM_POWER_MYTHIC = 1.14;
   public static final double BLOOM_COL_HEIGHT_COMMON = 24.0;
   public static final double BLOOM_COL_HEIGHT_UNCOMMON = 38.0;
   public static final double BLOOM_COL_HEIGHT_RARE = 52.0;
   public static final double BLOOM_COL_HEIGHT_EPIC = 58.0;
   public static final double BLOOM_COL_HEIGHT_LEGENDARY = 64.0;
   public static final double BLOOM_COL_HEIGHT_MYTHIC = 68.0;
   public static final double BLOOM_GROUND_SIZE_COMMON = 34.0;
   public static final double BLOOM_GROUND_SIZE_UNCOMMON = 46.0;
   public static final double BLOOM_GROUND_SIZE_RARE = 58.0;
   public static final double BLOOM_GROUND_SIZE_EPIC = 63.0;
   public static final double BLOOM_GROUND_SIZE_LEGENDARY = 68.0;
   public static final double BLOOM_GROUND_SIZE_MYTHIC = 72.0;
   public static final int RAY_COUNT = 6;
   public static final int MOTE_COUNT = 8;
   private static final double[][] BLOOM_MOTES = new double[][]{
      {0.0, 2.35, 0.42, 2.2, 3.8, 0.88, 1.55},
      {0.3, 2.55, 1.55, 3.4, 4.4, 0.96, 1.35},
      {0.62, 2.2, 2.68, 2.6, 3.6, 0.82, 1.65},
      {0.95, 2.65, 3.82, 3.8, 4.8, 1.0, 1.25},
      {1.24, 2.4, 4.9, 2.0, 3.4, 0.86, 1.5},
      {1.56, 2.5, 5.85, 3.2, 4.2, 0.92, 1.4},
      {1.88, 2.3, 0.98, 4.2, 5.0, 0.78, 1.2},
      {2.15, 2.6, 3.25, 1.8, 3.2, 0.94, 1.45}
   };

   private RewardChestRules() {
   }

   public static String normalizeRarity(@Nullable String rarity) {
      if (rarity != null && !rarity.isBlank()) {
         String var1 = rarity.trim().toLowerCase(Locale.ROOT);

         return switch (var1) {
            case "common" -> "common";
            case "uncommon" -> "uncommon";
            case "rare" -> "rare";
            case "epic" -> "epic";
            case "legendary" -> "legendary";
            case "mythic" -> "mythic";
            default -> "common";
         };
      } else {
         return "common";
      }
   }

   public static int rarityTintRgb(@Nullable String rarity) {
      String var1 = normalizeRarity(rarity);

      return switch (var1) {
         case "uncommon" -> 5036388;
         case "rare" -> 4099839;
         case "epic" -> 11560703;
         case "legendary" -> 16765517;
         case "mythic" -> 15879250;
         default -> 13025974;
      };
   }

   public static int resolveTintRgb(@Nullable String rarity, int customTintRgb) {
      return customTintRgb == -1 ? rarityTintRgb(rarity) : customTintRgb & 16777215;
   }

   public static String openBurstRarityTier(@Nullable String rarity) {
      String var1 = normalizeRarity(rarity);

      return switch (var1) {
         case "common" -> "common";
         case "uncommon" -> "uncommon";
         default -> "rare";
      };
   }

   public static int openBurstSoundTick(@Nullable String rarity) {
      String var1 = openBurstRarityTier(rarity);

      return switch (var1) {
         case "common" -> 15;
         case "uncommon" -> 12;
         default -> 14;
      };
   }

   public static String animationForState(int state) {
      return switch (state) {
         case 0 -> "spawn";
         case 2 -> "open";
         default -> "idle";
      };
   }

   public static int glowTintArgb(int baseRgb, double timeSeconds, boolean opened) {
      double t = Double.isFinite(timeSeconds) ? Math.max(0.0, timeSeconds) : 0.0;
      double wave = Math.sin(t * Math.PI * 2.0 / 2.4);
      double pulse = opened ? 0.94 + 0.06 * wave : 0.86 + 0.14 * wave;
      int r = Math.clamp((long)((int)Math.round((baseRgb >> 16 & 0xFF) * pulse)), 0, 255);
      int g = Math.clamp((long)((int)Math.round((baseRgb >> 8 & 0xFF) * pulse)), 0, 255);
      int b = Math.clamp((long)((int)Math.round((baseRgb & 0xFF) * pulse)), 0, 255);
      return 0xFF000000 | r << 16 | g << 8 | b;
   }

   public static int bloomDeepRgb(@Nullable String rarity, int customTintRgb) {
      if (customTintRgb != -1) {
         return customTintRgb & 16777215;
      } else {
         String var2 = normalizeRarity(rarity);

         return switch (var2) {
            case "uncommon" -> 1226814;
            case "rare" -> 1204976;
            case "epic" -> 8531176;
            case "legendary" -> 14257680;
            case "mythic" -> 13573678;
            default -> 8156262;
         };
      }
   }

   public static int bloomCoreRgb(@Nullable String rarity, int customTintRgb) {
      if (customTintRgb != -1) {
         int rgb = customTintRgb & 16777215;
         int r = Math.clamp((long)((int)Math.round((rgb >> 16 & 0xFF) + (255 - (rgb >> 16 & 0xFF)) * 0.28)), 0, 255);
         int g = Math.clamp((long)((int)Math.round((rgb >> 8 & 0xFF) + (255 - (rgb >> 8 & 0xFF)) * 0.28)), 0, 255);
         int b = Math.clamp((long)((int)Math.round((rgb & 0xFF) + (255 - (rgb & 0xFF)) * 0.28)), 0, 255);
         return r << 16 | g << 8 | b;
      } else {
         String rgb = normalizeRarity(rarity);

         return switch (rgb) {
            case "uncommon" -> 3991658;
            case "rare" -> 4038399;
            case "epic" -> 12219135;
            case "legendary" -> 16108098;
            case "mythic" -> 16078950;
            default -> 11314064;
         };
      }
   }

   public static double bloomPower(@Nullable String rarity, int customTintRgb) {
      String var4 = normalizeRarity(rarity);

      double tierPower = switch (var4) {
         case "uncommon" -> 0.8;
         case "rare" -> 0.96;
         case "epic" -> 1.04;
         case "legendary" -> 1.1;
         case "mythic" -> 1.14;
         default -> 0.52;
      };
      return customTintRgb == -1 ? tierPower : Math.max(0.96, tierPower);
   }

   public static double bloomColumnHeightU(@Nullable String rarity) {
      String var1 = normalizeRarity(rarity);

      return switch (var1) {
         case "uncommon" -> 38.0;
         case "rare" -> 52.0;
         case "epic" -> 58.0;
         case "legendary" -> 64.0;
         case "mythic" -> 68.0;
         default -> 24.0;
      };
   }

   public static double bloomGroundSizeU(@Nullable String rarity) {
      String var1 = normalizeRarity(rarity);

      return switch (var1) {
         case "uncommon" -> 46.0;
         case "rare" -> 58.0;
         case "epic" -> 63.0;
         case "legendary" -> 68.0;
         case "mythic" -> 72.0;
         default -> 34.0;
      };
   }

   public static double selfLightBoost(double openSeconds) {
      if (Double.isFinite(openSeconds) && !(openSeconds <= 0.0)) {
         double lift = smoothstep(0.08, 0.62, openSeconds);
         double burst = smoothstep(0.46, 0.78, openSeconds) * (1.0 - smoothstep(0.94, 1.58, openSeconds));
         return Math.clamp(0.72 * lift + 0.28 * burst, 0.0, 1.0);
      } else {
         return 0.0;
      }
   }

   public static RewardChestRules.OpenBloom openBloom(double openSeconds, double power, double columnHeightU, double groundSizeU) {
      if (Double.isFinite(openSeconds)
         && !(openSeconds <= 0.0)
         && Double.isFinite(power)
         && !(power <= 0.0)
         && Double.isFinite(columnHeightU)
         && !(columnHeightU <= 0.0)
         && Double.isFinite(groundSizeU)
         && !(groundSizeU <= 0.0)) {
         double p = Math.clamp(power, 0.0, 1.25);
         double lift = smoothstep(0.08, 0.62, openSeconds);
         double hold = smoothstep(0.26, 0.8, openSeconds);
         double burst = smoothstep(0.46, 0.78, openSeconds) * (1.0 - smoothstep(0.94, 1.58, openSeconds));
         double breath = 0.88 + 0.12 * Math.sin(openSeconds * Math.PI * 2.0 / 2.6);
         double seamAlpha = Math.min(0.84, 0.72 * p * smoothstep(0.03, 0.16, openSeconds) * (1.0 - smoothstep(0.36, 0.68, openSeconds)));
         double seamHeightU = 2.8 + 2.4 * smoothstep(0.04, 0.46, openSeconds);
         double cloverAlpha = Math.min(0.7, p * (0.3 * burst + 0.34 * hold * breath + 0.14 * lift * (1.0 - hold)) * smoothstep(0.12, 0.42, openSeconds));
         double cloverScale = 0.9 + 0.14 * smoothstep(0.14, 0.78, openSeconds) - 0.04 * smoothstep(0.98, 1.58, openSeconds);
         double floorPoolAlpha = Math.min(0.62, p * (0.28 * burst + 0.32 * hold * breath + 0.22 * lift * (1.0 - hold)) * smoothstep(0.06, 0.38, openSeconds));
         double mouthPoolAlpha = Math.min(0.56, p * (0.26 * burst + 0.28 * hold * breath + 0.2 * lift * (1.0 - hold)) * smoothstep(0.08, 0.4, openSeconds));
         double groundAlpha = Math.min(0.66, p * (0.34 * burst + 0.32 * hold * breath + 0.24 * lift * (1.0 - hold)) * smoothstep(0.08, 0.44, openSeconds));
         double outGroundSizeU = groundSizeU * (0.72 + 0.16 * hold + 0.22 * burst);
         double ringProg = Math.clamp((openSeconds - 0.56) / 0.88, 0.0, 1.0);
         double ringAlpha = ringProg > 0.0 && ringProg < 1.0
            ? Math.min(0.56, 0.46 * p * smoothstep(0.0, 0.14, ringProg) * (1.0 - smoothstep(0.28, 1.0, ringProg)))
            : 0.0;
         double ringEase = 1.0 - (1.0 - ringProg) * (1.0 - ringProg);
         double ringSizeU = 15.0 + (groundSizeU * 1.18 - 15.0) * ringEase;
         double colBuild = smoothstep(0.08, 0.44, openSeconds);
         double outColumnHeightU = columnHeightU * (0.58 * colBuild + 0.46 * burst);
         double columnWidthScale = 0.72 + 0.2 * hold + 0.22 * burst;
         double columnOuterAlpha = Math.min(0.38, p * (0.2 * burst + 0.16 * hold * breath + 0.22 * lift * (1.0 - hold)) * colBuild);
         double columnCoreAlpha = Math.min(0.26, p * (0.12 * burst + 0.08 * hold * breath + 0.1 * lift * (1.0 - hold)) * colBuild);
         double rayBuild = smoothstep(0.1, 0.46, openSeconds);
         double rayAlpha = Math.min(0.46, p * (0.28 * burst + 0.15 * hold * breath + 0.18 * lift * (1.0 - hold)) * rayBuild);
         double rayLengthU = columnHeightU * (0.52 * rayBuild + 0.38 * burst);
         double raySpinRad = openSeconds * 0.28;
         double veilAlpha = Math.min(0.36, p * (0.2 * burst + 0.12 * hold * breath) * smoothstep(0.12, 0.48, openSeconds));
         double veilScaleU = (16.0 + 0.2 * columnHeightU) * (0.74 + 0.26 * burst);
         double moteGain = Math.min(0.86, p * (0.4 * burst + 0.44 * hold) * smoothstep(0.16, 0.5, openSeconds));
         double selfLightBoost = Math.clamp(0.72 * lift + 0.28 * burst, 0.0, 1.0);
         return new RewardChestRules.OpenBloom(
            seamAlpha,
            seamHeightU,
            cloverAlpha,
            cloverScale,
            floorPoolAlpha,
            mouthPoolAlpha,
            groundAlpha,
            outGroundSizeU,
            ringAlpha,
            ringSizeU,
            columnOuterAlpha,
            columnCoreAlpha,
            outColumnHeightU,
            columnWidthScale,
            rayAlpha,
            rayLengthU,
            raySpinRad,
            veilAlpha,
            veilScaleU,
            moteGain,
            selfLightBoost
         );
      } else {
         return RewardChestRules.OpenBloom.NONE;
      }
   }

   public static boolean fillMotePose(int index, double openSeconds, double moteGain, double columnHeightU, double[] out5) {
      if (index >= 0
         && index < BLOOM_MOTES.length
         && out5.length >= 5
         && Double.isFinite(openSeconds)
         && !(openSeconds <= 0.0)
         && Double.isFinite(moteGain)
         && !(moteGain <= 0.004)
         && Double.isFinite(columnHeightU)
         && !(columnHeightU <= 0.0)) {
         double[] m = BLOOM_MOTES[index];
         double cycle = m[1];
         double u = ((openSeconds + m[0]) % cycle + cycle) % cycle / cycle;
         double alpha = moteGain * Math.sin(Math.PI * u);
         if (alpha <= 0.004) {
            return false;
         } else {
            double r = m[3] + m[4] * u;
            double spin = m[2] + u * 0.55;
            out5[0] = Math.cos(spin) * r;
            out5[1] = 7.6 + columnHeightU * 0.72 * m[5] * u;
            out5[2] = Math.sin(spin) * r;
            out5[3] = m[6];
            out5[4] = alpha;
            return true;
         }
      } else {
         return false;
      }
   }

   public static RewardChestRules.MotePose motePose(int index, double openSeconds, double moteGain, double columnHeightU) {
      double[] buf = new double[5];
      return !fillMotePose(index, openSeconds, moteGain, columnHeightU, buf)
         ? RewardChestRules.MotePose.HIDDEN
         : new RewardChestRules.MotePose(buf[0], buf[1], buf[2], buf[3], buf[4]);
   }

   private static double smoothstep(double edge0, double edge1, double x) {
      if (edge1 <= edge0) {
         return x < edge0 ? 0.0 : 1.0;
      } else {
         double t = Math.clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0);
         return t * t * (3.0 - 2.0 * t);
      }
   }

   public record MotePose(double xU, double yU, double zU, double sizeU, double alpha) {
      public static final RewardChestRules.MotePose HIDDEN = new RewardChestRules.MotePose(0.0, 0.0, 0.0, 0.0, 0.0);

      public boolean visible() {
         return this.alpha > 0.004 && this.sizeU > 0.0;
      }
   }

   public record OpenBloom(
      double seamAlpha,
      double seamHeightU,
      double cloverAlpha,
      double cloverScale,
      double floorPoolAlpha,
      double mouthPoolAlpha,
      double groundAlpha,
      double groundSizeU,
      double ringAlpha,
      double ringSizeU,
      double columnOuterAlpha,
      double columnCoreAlpha,
      double columnHeightU,
      double columnWidthScale,
      double rayAlpha,
      double rayLengthU,
      double raySpinRad,
      double veilAlpha,
      double veilScaleU,
      double moteGain,
      double selfLightBoost
   ) {
      public static final RewardChestRules.OpenBloom NONE = new RewardChestRules.OpenBloom(
         0.0, 2.8, 0.0, 0.9, 0.0, 0.0, 0.0, 24.0, 0.0, 16.0, 0.0, 0.0, 12.0, 0.7, 0.0, 12.0, 0.0, 0.0, 16.0, 0.0, 0.0
      );

      public boolean visible() {
         return this.seamAlpha > 0.004
            || this.cloverAlpha > 0.004
            || this.floorPoolAlpha > 0.004
            || this.mouthPoolAlpha > 0.004
            || this.groundAlpha > 0.004
            || this.ringAlpha > 0.004
            || this.columnOuterAlpha > 0.004 && this.columnHeightU > 0.5
            || this.columnCoreAlpha > 0.004 && this.columnHeightU > 0.5
            || this.rayAlpha > 0.004 && this.rayLengthU > 0.5
            || this.veilAlpha > 0.004
            || this.moteGain > 0.004;
      }
   }
}
