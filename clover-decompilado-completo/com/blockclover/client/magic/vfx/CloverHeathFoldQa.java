package com.blockclover.client.magic.vfx;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class CloverHeathFoldQa {
   public static volatile boolean record;
   public static volatile List<double[]> cells = List.of();
   public static final Map<String, List<double[]>> pieces = new ConcurrentHashMap<>();

   private CloverHeathFoldQa() {
   }

   static boolean watched(String layer) {
      return layer.startsWith("ridge_") || layer.equals("rim_crest") || layer.equals("puff") || layer.equals("dryice");
   }
}
