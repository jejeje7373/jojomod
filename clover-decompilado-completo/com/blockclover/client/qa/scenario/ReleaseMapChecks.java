package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.release.ClientReleaseGate;
import com.blockclover.worldgen.HageWorld;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.protocol.game.ClientboundMapItemDataPacket;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData.MapPatch;

public final class ReleaseMapChecks {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final MapId ID = new MapId(123456);
   private static final int WEST = 8255;
   private static final int EAST = 8256;
   private static MapItemSavedData chart;

   private ReleaseMapChecks() {
   }

   public static void append(ClientAudit.Script s) {
      s.action(
         "gate_chart_hage",
         GAME,
         0.0F,
         (mc, log) -> {
            HageQa.result(
               log, "map_client_hage", ClientReleaseGate.allows(767.5, 0.5) && !ClientReleaseGate.allows(768.0, 0.5), "stage=" + ClientReleaseGate.current()
            );
            HageQa.onServer(
               mc,
               player -> {
                  chart = MapItemSavedData.createFresh(768.0, 0.0, (byte)0, true, false, HageWorld.LEVEL);
                  chart.setColor(63, 64, (byte)21);
                  chart.setColor(64, 64, (byte)29);
                  chart.addClientSideDecorations(List.of(pin(-2), pin(2)));
                  chart.getHoldingPlayer(player);
                  ClientboundMapItemDataPacket packet = (ClientboundMapItemDataPacket)chart.getUpdatePacket(ID, player);
                  byte[] patch = ((MapPatch)packet.colorPatch().orElseThrow()).mapColors();
                  List<MapDecoration> pins = (List<MapDecoration>)packet.decorations().orElseThrow();
                  HageQa.result(
                     log,
                     "chart_closed_pixels_and_pins",
                     patch[8255] == 21 && patch[8256] == 0 && chart.colors[8256] == 29 && pins.size() == 1 && pins.getFirst().x() == -2,
                     "x767=" + patch[8255] + " x768=" + patch[8256] + " saved=" + chart.colors[8256] + " pins=" + pins.size()
                  );
                  chart.setColor(64, 64, (byte)37);
                  MapPatch delta = (MapPatch)((ClientboundMapItemDataPacket)chart.getUpdatePacket(ID, player)).colorPatch().orElseThrow();
                  HageQa.result(
                     log,
                     "chart_delta_and_idle",
                     delta.width() == 1 && delta.mapColors()[0] == 0 && chart.colors[8256] == 37 && chart.getUpdatePacket(ID, player) == null,
                     "origin=" + delta.startX() + "," + delta.startY() + " saved=" + chart.colors[8256]
                  );
                  return null;
               }
            );
         }
      );
   }

   public static void opened(ClientAudit.Script s) {
      s.waitFor("gate_chart_client_open", GAME, 0.1F, 5.0F, mc -> ClientReleaseGate.allows(768.0, 0.5) && !ClientReleaseGate.allows(2784.0, 0.5));
      s.action(
         "gate_chart_road",
         GAME,
         0.0F,
         (mc, log) -> HageQa.onServer(
            mc,
            player -> {
               try {
                  ClientboundMapItemDataPacket packet = (ClientboundMapItemDataPacket)chart.getUpdatePacket(ID, player);
                  byte[] patch = ((MapPatch)packet.colorPatch().orElseThrow()).mapColors();
                  List<MapDecoration> pins = (List<MapDecoration>)packet.decorations().orElseThrow();
                  HageQa.result(
                     log,
                     "chart_restored_once",
                     patch[8255] == 21 && patch[8256] == 37 && pins.size() == 2 && chart.getUpdatePacket(ID, player) == null,
                     "x768=" + patch[8256] + " saved=" + chart.colors[8256] + " pins=" + pins.size()
                  );
               } finally {
                  chart = null;
               }

               return null;
            }
         )
      );
   }

   private static MapDecoration pin(int x) {
      return new MapDecoration(MapDecorationTypes.PLAYER, (byte)x, (byte)0, (byte)0, Optional.empty());
   }
}
