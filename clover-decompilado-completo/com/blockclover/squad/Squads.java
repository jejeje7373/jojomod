package com.blockclover.squad;

import com.blockclover.appearance.CloverAppearances;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.StatusLabels;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

public final class Squads {
   private Squads() {
   }

   public static PlayerSquad get(Player player) {
      PlayerSquad squad = (PlayerSquad)player.getExistingDataOrNull(CloverAttachments.PLAYER_SQUAD);
      return squad == null ? PlayerSquad.NONE : squad;
   }

   public static String squad(Player player) {
      return get(player).squad();
   }

   public static boolean showRobe(Player player) {
      return get(player).showRobe();
   }

   public static boolean set(ServerPlayer player, @Nullable String squad) {
      String id = squad != null && !squad.equals("none") ? squad : "";
      return !id.isEmpty() && !PlayerSquad.valid(id) ? false : put(player, get(player).withSquad(id));
   }

   public static boolean setShowRobe(ServerPlayer player, boolean show) {
      return put(player, get(player).withShowRobe(show));
   }

   private static boolean put(ServerPlayer player, PlayerSquad next) {
      PlayerSquad previous = get(player);
      if (next.equals(previous)) {
         return false;
      } else {
         player.setData(CloverAttachments.PLAYER_SQUAD, next);
         CloverAppearances.raceChanged(player);
         if (!previous.squad().equals(next.squad())) {
            StatusLabels.refresh(player);
         }

         return true;
      }
   }
}
