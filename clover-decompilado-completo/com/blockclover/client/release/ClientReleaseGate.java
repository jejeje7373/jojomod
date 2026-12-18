package com.blockclover.client.release;

import com.blockclover.client.quest.QuestHud;
import com.blockclover.release.ReleaseRoadmap;
import com.blockclover.release.ReleaseSyncPayload;
import java.util.List;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;

public final class ClientReleaseGate {
   private static final ReleaseSyncPayload INITIAL = new ReleaseSyncPayload(1, ReleaseRoadmap.DEFAULT.areas(1));
   private static ReleaseSyncPayload view = INITIAL;
   private static ReleaseRoadmap.Area bounds = boundsOf(INITIAL.areas());

   private ClientReleaseGate() {
   }

   public static void register(IEventBus bus) {
      bus.addListener(event -> event.register(ReleaseSyncPayload.TYPE, (payload, context) -> accept(payload)));
      NeoForge.EVENT_BUS.addListener(event -> accept(INITIAL));
   }

   private static void accept(ReleaseSyncPayload update) {
      if (update.stage() != view.stage()) {
         QuestHud.dismissReleaseGate();
      }

      bounds = boundsOf(update.areas());
      view = update;
   }

   private static ReleaseRoadmap.Area boundsOf(List<ReleaseRoadmap.Area> areas) {
      ReleaseRoadmap.Area first = areas.getFirst();
      int west = first.west();
      int north = first.north();
      int east = first.east();
      int south = first.south();

      for (ReleaseRoadmap.Area area : areas) {
         west = Math.min(west, area.west());
         north = Math.min(north, area.north());
         east = Math.max(east, area.east());
         south = Math.max(south, area.south());
      }

      return new ReleaseRoadmap.Area(west, north, east, south);
   }

   public static int current() {
      return view.stage();
   }

   public static boolean bypass() {
      return current() == Integer.MAX_VALUE;
   }

   public static ReleaseRoadmap.Area bounds() {
      return bounds;
   }

   public static List<ReleaseRoadmap.Area> areas() {
      return view.areas();
   }

   public static boolean allows(double x, double z) {
      return bypass() || ReleaseRoadmap.contains(areas(), x, z);
   }
}
