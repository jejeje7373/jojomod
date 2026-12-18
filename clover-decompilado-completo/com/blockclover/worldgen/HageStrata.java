package com.blockclover.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

public final class HageStrata {
   private final double tilt0;
   private final double tilt1;
   private final double jCell;
   private final double jAmp;
   private final double jGrain;
   private final int jSalt;
   private final double sCell;
   private final double sSlant;
   private final double sYAmp;
   private final double sYCell;
   private final int sSalt;
   private final int[] bandLength;
   private final int[][] bandBlocks;
   private final double[][] bandThresholds;
   private final boolean[] bandMixed;
   private final int period;
   private final List<String> blocks = new ArrayList<>();

   public HageStrata(JsonObject strata) {
      JsonArray tilt = strata.getAsJsonArray("tilt");
      this.tilt0 = tilt.get(0).getAsDouble();
      this.tilt1 = tilt.get(1).getAsDouble();
      JsonObject j = strata.getAsJsonObject("jitter");
      this.jCell = j.get("cell").getAsDouble();
      this.jAmp = j.get("amp").getAsDouble();
      this.jGrain = j.get("grain").getAsDouble();
      this.jSalt = j.get("salt").getAsInt();
      JsonObject k = strata.getAsJsonObject("streak");
      this.sCell = k.get("cell").getAsDouble();
      this.sSlant = k.get("slant").getAsDouble();
      this.sYAmp = k.get("yAmp").getAsDouble();
      this.sYCell = k.get("yCell").getAsDouble();
      this.sSalt = k.get("salt").getAsInt();
      JsonObject mixes = strata.getAsJsonObject("mixes");
      JsonArray bands = strata.getAsJsonArray("bands");
      int n = bands.size();
      int p = 0;
      this.bandLength = new int[n];
      this.bandBlocks = new int[n][];
      this.bandThresholds = new double[n][];
      this.bandMixed = new boolean[n];

      for (int b = 0; b < n; b++) {
         JsonArray band = bands.get(b).getAsJsonArray();
         String bed = band.get(0).getAsString();
         this.bandLength[b] = band.get(1).getAsInt();
         p += this.bandLength[b];
         if (mixes != null && mixes.has(bed)) {
            JsonArray mix = mixes.getAsJsonArray(bed);
            this.bandMixed[b] = true;
            this.bandBlocks[b] = new int[mix.size()];
            this.bandThresholds[b] = new double[mix.size()];

            for (int m = 0; m < mix.size(); m++) {
               JsonArray e = mix.get(m).getAsJsonArray();
               this.bandBlocks[b][m] = this.blockIndex(e.get(0).getAsString());
               this.bandThresholds[b][m] = e.get(1).getAsDouble();
            }
         } else {
            this.bandBlocks[b] = new int[]{this.blockIndex(bed)};
         }
      }

      this.period = p;
   }

   private int blockIndex(String id) {
      int i = this.blocks.indexOf(id);
      if (i < 0) {
         this.blocks.add(id);
         i = this.blocks.size() - 1;
      }

      return i;
   }

   public List<String> blocks() {
      return this.blocks;
   }

   public int at(int x, int y, int z) {
      return this.at(x, y, z, this.columnShift(x, z));
   }

   public int columnShift(int x, int z) {
      int wob = (int)Math.round(value2(x, z, this.jCell, this.jSalt) * this.jAmp + (hash2(x, z, this.jSalt + 1) - 0.5) * this.jGrain);
      return wob + (int)Math.floor(x * this.tilt0 + z * this.tilt1);
   }

   public int at(int x, int y, int z, int shift) {
      int t = y + shift;
      int m = (t % this.period + this.period) % this.period;
      int bed = -1;

      for (int b = 0; b < this.bandLength.length; b++) {
         if (m < this.bandLength[b]) {
            bed = b;
            break;
         }

         m -= this.bandLength[b];
      }

      if (!this.bandMixed[bed]) {
         return this.bandBlocks[bed][0];
      } else {
         double v = value2(x + y * this.sSlant, z + y * this.sSlant, this.sCell, this.sSalt) + this.sYAmp * value3(x, y, z, this.sYCell, this.sSalt + 1);
         int[] mix = this.bandBlocks[bed];
         double[] th = this.bandThresholds[bed];

         for (int i = 0; i < mix.length; i++) {
            if (v < th[i]) {
               return mix[i];
            }
         }

         return mix[mix.length - 1];
      }
   }

   public static double hash2(int x, int z, int salt) {
      int h = x * 668265261 ^ z * 374761393 ^ salt * -1640531535;
      h = (h ^ h >>> 15) * -2048144789;
      h = (h ^ h >>> 13) * -1028477387;
      h ^= h >>> 16;
      return (h & 4294967295L) / 4.2949673E9F;
   }

   private static double fade(double t) {
      return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
   }

   private static double lerp(double a, double b, double t) {
      return a + (b - a) * t;
   }

   public static double value2(double x, double z, double cell, int salt) {
      double fx = x / cell;
      double fz = z / cell;
      int ix = (int)Math.floor(fx);
      int iz = (int)Math.floor(fz);
      double tx = fade(fx - ix);
      double tz = fade(fz - iz);
      double a = hash2(ix, iz, salt);
      double b = hash2(ix + 1, iz, salt);
      double c = hash2(ix, iz + 1, salt);
      double d = hash2(ix + 1, iz + 1, salt);
      return lerp(lerp(a, b, tx), lerp(c, d, tx), tz) * 2.0 - 1.0;
   }

   static double value3(int x, int y, int z, double cell, int salt) {
      double fx = x / cell;
      double fy = y / cell;
      double fz = z / cell;
      int ix = (int)Math.floor(fx);
      int iy = (int)Math.floor(fy);
      int iz = (int)Math.floor(fz);
      double tx = fade(fx - ix);
      double ty = fade(fy - iy);
      double tz = fade(fz - iz);
      double a = lerp(
         lerp(c3(ix, iy, iz, 0, 0, 0, salt), c3(ix, iy, iz, 1, 0, 0, salt), tx), lerp(c3(ix, iy, iz, 0, 0, 1, salt), c3(ix, iy, iz, 1, 0, 1, salt), tx), tz
      );
      double b = lerp(
         lerp(c3(ix, iy, iz, 0, 1, 0, salt), c3(ix, iy, iz, 1, 1, 0, salt), tx), lerp(c3(ix, iy, iz, 0, 1, 1, salt), c3(ix, iy, iz, 1, 1, 1, salt), tx), tz
      );
      return lerp(a, b, ty) * 2.0 - 1.0;
   }

   private static double c3(int ix, int iy, int iz, int dx, int dy, int dz, int salt) {
      return hash2(ix + dx, iz + dz + (iy + dy) * 7919, salt);
   }
}
