package com.blockclover.magic;

import com.blockclover.BlockClover;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.resources.Identifier;

public final class CloverCastMobility {
   private static final Map<String, CloverCastMobility.Page> PAGES = new HashMap<>();

   private CloverCastMobility() {
   }

   private static void add(List<String> moves, String group, Function<String, List<? extends CloverCastMobility.Window>> motion) {
      Identifier modifier = BlockClover.id(group);

      for (String move : moves) {
         PAGES.put(move, new CloverCastMobility.Page(modifier, motion.apply(move)));
      }
   }

   public static CloverCastMobility.Page page(String move) {
      return PAGES.get(move);
   }

   public static double speed(String move, double age) {
      CloverCastMobility.Page page = page(move);
      return page == null ? 1.0 : page.speed(age);
   }

   static {
      add(CloverYunoKit.PAGES, "yuno_cast_speed", CloverYunoKit::motion);
      add(CloverMagnaKit.PAGES, "magna_movement", id -> CloverMagnaKit.page(id).motion());
      add(CloverLotusKit.PAGES, "lotus_movement", id -> CloverLotusKit.page(id).motion());
      add(CloverMarsKit.ALL, "mineral_cast_speed", id -> CloverMarsKit.page(id).motion());
      add(CloverHeathKit.ALL_MOVES, "ice_magic_speed", id -> CloverHeathKit.page(id).motion());
      add(CloverMimosaKit.PAGES, "mimosa_movement", id -> CloverMimosaKit.page(id).motion());
      add(CloverNoelleKit.PAGES, "water_movement", id -> CloverNoelleKit.page(id).motion());
      add(CloverSekkeKit.PAGES, "sekke_movement", id -> CloverSekkeKit.page(id).motion());
      add(CloverLuckKit.PAGES, "luck_movement", id -> CloverLuckKit.page(id).motion());
      add(CloverRevchiKit.PAGES, "revchi_movement", id -> CloverRevchiKit.page(id).motion());
   }

   public record Page(Identifier modifier, List<? extends CloverCastMobility.Window> windows) {
      public double speed(double age) {
         for (CloverCastMobility.Window window : this.windows) {
            if (!window.held() && age >= window.from() && age < window.to()) {
               return window.factor();
            }
         }

         return 1.0;
      }
   }

   public interface Window {
      int from();

      int to();

      double factor();

      default boolean held() {
         return false;
      }
   }
}
