package com.blockclover.mixin;

import com.blockclover.release.ReleaseGate;
import com.blockclover.release.ReleaseMapMask;
import com.blockclover.release.ReleaseRoadmap;
import com.blockclover.release.ReleaseSyncPayload;
import com.blockclover.worldgen.HageWorld;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundMapItemDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData.HoldingPlayer;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData.MapPatch;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({MapItemSavedData.class})
abstract class ReleaseMapItemMixin {
   @Shadow
   @Final
   private Map<Player, HoldingPlayer> carriedByPlayers;
   @Unique
   private final Map<Player, ReleaseSyncPayload> blockclover$views = new WeakHashMap<>();

   @Inject(
      method = {"getUpdatePacket"},
      at = {@At("RETURN")},
      cancellable = true
   )
   private void blockclover$releasedChart(MapId id, Player player, CallbackInfoReturnable<Packet<?>> ci) {
      MapItemSavedData map = (MapItemSavedData)this;
      if (player instanceof ServerPlayer viewer && map.dimension == HageWorld.LEVEL && this.carriedByPlayers.containsKey(player)) {
         ReleaseSyncPayload view = ReleaseGate.view(viewer);
         ReleaseSyncPayload last = this.blockclover$views.get(player);
         if (last != view) {
            this.blockclover$views.put(player, view);
         }

         boolean refresh = last != null && last != view;
         boolean restrict = view.stage() != Integer.MAX_VALUE;
         MapPatch patch;
         Collection<MapDecoration> marks;
         if (refresh) {
            patch = new MapPatch(0, 0, 128, 128, (byte[])map.colors.clone());
            ArrayList<MapDecoration> all = new ArrayList<>();
            map.getDecorations().forEach(all::add);
            marks = all;
         } else {
            if (!restrict || !(ci.getReturnValue() instanceof ClientboundMapItemDataPacket packet)) {
               return;
            }

            patch = (MapPatch)packet.colorPatch().orElse(null);
            marks = (Collection<MapDecoration>)packet.decorations().orElse(null);
         }

         if (restrict) {
            int unit = 1 << map.scale;
            if (patch != null) {
               int x = map.centerX + (patch.startX() - 64) * unit;
               int z = map.centerZ + (patch.startY() - 64) * unit;
               byte[] colors = ReleaseMapMask.chart(view.areas(), x, z, map.scale, patch.width(), patch.height(), patch.mapColors());
               if (colors != patch.mapColors()) {
                  patch = new MapPatch(patch.startX(), patch.startY(), patch.width(), patch.height(), colors);
               }
            }

            if (marks != null) {
               marks = marks.stream()
                  .filter(mark -> ReleaseRoadmap.contains(view.areas(), map.centerX + mark.x() * unit * 0.5, map.centerZ + mark.y() * unit * 0.5))
                  .toList();
            }
         }

         ci.setReturnValue(new ClientboundMapItemDataPacket(id, map.scale, map.locked, marks, patch));
      }
   }
}
