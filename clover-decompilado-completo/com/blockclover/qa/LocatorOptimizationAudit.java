package com.blockclover.qa;

import com.blockclover.party.Parties;
import com.blockclover.party.PartyPayloads;
import com.blockclover.party.PartyService;
import com.blockclover.performance.LocatorOptimization;
import com.blockclover.registry.CloverAttachments;
import com.mojang.authlib.GameProfile;
import java.lang.reflect.Proxy;
import java.nio.channels.ServerSocketChannel;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.waypoints.ServerWaypointManager;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.handling.IPayloadContext;

final class LocatorOptimizationAudit {
   private LocatorOptimizationAudit() {
   }

   static Map<String, Boolean> run(MinecraftServer server) {
      ServerLevel level = server.overworld();
      ServerWaypointManager mgr = level.getWaypointManager();
      LocatorOptimization.FastWaypoints fast = (LocatorOptimization.FastWaypoints)mgr;
      boolean prevRule = (Boolean)server.getGameRules().get(GameRules.LOCATOR_BAR);
      Map<String, Boolean> checks = new LinkedHashMap<>();
      ServerSocketChannel listener = null;
      LocatorOptimizationAudit.Joined ja = null;
      LocatorOptimizationAudit.Joined jb = null;
      LocatorOptimizationAudit.Joined js = null;

      try {
         server.getGameRules().set(GameRules.LOCATOR_BAR, true, server);
         listener = LoadClientConnection.listen();
         ClientInformation info = ClientInformation.createDefault();
         ja = join(server, level, listener, info, 101, 0.0);
         jb = join(server, level, listener, info, 102, 4.0);
         js = join(server, level, listener, info, 103, 8.0);
         ServerPlayer a = ja.player();
         ServerPlayer b = jb.player();
         ServerPlayer stranger = js.player();
         a.doTick();
         b.doTick();
         stranger.doTick();
         checks.put("solo_zero_connections", fast.blockclover$connectionCount() == 0);
         checks.put("solo_skips_waypoint_move", !fast.blockclover$shouldTrackWaypointMove(a));
         checks.put("solo_skips_player_move", !fast.blockclover$shouldTrackPlayerMove(a));
         partyAction(a, PartyPayloads.Action.INVITE, b.getUUID());
         partyAction(b, PartyPayloads.Action.ACCEPT, a.getUUID());
         if (!Parties.together(a, b)) {
            throw new IllegalStateException("Could not form test party");
         }

         checks.put("party_pair_connected", fast.blockclover$connectionCount() == 2);
         checks.put("party_member_tracks_move", fast.blockclover$shouldTrackWaypointMove(a) && fast.blockclover$shouldTrackPlayerMove(a));
         checks.put("stranger_still_skips_move", !fast.blockclover$shouldTrackWaypointMove(stranger) && !fast.blockclover$shouldTrackPlayerMove(stranger));
         a.setPosRaw(24.0, 100.0, 0.0);
         fast.blockclover$flushDirty(level, 0L);
         checks.put("post_move_flush_keeps_party_pair", fast.blockclover$connectionCount() == 2);
         server.getGameRules().set(GameRules.LOCATOR_BAR, false, server);
         checks.put("rule_off_zero_connections", fast.blockclover$connectionCount() == 0);
         checks.put("rule_off_skips_party_move", !fast.blockclover$shouldTrackWaypointMove(a) && !fast.blockclover$shouldTrackPlayerMove(a));
         server.getGameRules().set(GameRules.LOCATOR_BAR, true, server);
         checks.put("rule_on_restores_party_pair", fast.blockclover$connectionCount() == 2);
         partyAction(a, PartyPayloads.Action.DISBAND, a.getUUID());
         checks.put("disband_zero_connections", fast.blockclover$connectionCount() == 0);
         checks.put("disband_skips_move", !fast.blockclover$shouldTrackWaypointMove(a));
      } catch (Exception var21) {
         throw new IllegalStateException("Locator optimization audit crashed", var21);
      } finally {
         disconnect(server, ja);
         disconnect(server, jb);
         disconnect(server, js);
         if (listener != null) {
            try {
               listener.close();
            } catch (Exception var20) {
            }
         }

         server.getGameRules().set(GameRules.LOCATOR_BAR, prevRule, server);
      }

      if (checks.containsValue(false)) {
         throw new IllegalStateException("Locator optimization audit failed: " + checks);
      } else {
         return checks;
      }
   }

   private static void partyAction(ServerPlayer player, PartyPayloads.Action action, UUID target) {
      IPayloadContext ctx = (IPayloadContext)Proxy.newProxyInstance(
         IPayloadContext.class.getClassLoader(), new Class[]{IPayloadContext.class}, (proxy, method, args) -> "player".equals(method.getName()) ? player : null
      );
      PartyService.handle(PartyPayloads.ActionPayload.of(action, target), ctx);
   }

   private static LocatorOptimizationAudit.Joined join(
      MinecraftServer server, ServerLevel level, ServerSocketChannel listener, ClientInformation info, int id, double x
   ) throws Exception {
      GameProfile profile = new GameProfile(new UUID(5498687617909084672L, id), "LocOpt" + id);
      ServerPlayer player = new ServerPlayer(server, level, profile, info) {};
      player.setData(CloverAttachments.HAGE_PLACED, true);
      player.snapTo(x, 100.0, 0.0, 0.0F, 0.0F);
      LoadClientConnection link = LoadClientConnection.open(server, listener);
      server.getPlayerList().placeNewPlayer(link, player, new CommonListenerCookie(profile, 0, info, false, ConnectionType.NEOFORGE));
      player.connection.markClientLoaded();
      return new LocatorOptimizationAudit.Joined(player, link);
   }

   private static void disconnect(MinecraftServer server, LocatorOptimizationAudit.Joined joined) {
      if (joined != null) {
         if (server.getPlayerList().getPlayer(joined.player().getUUID()) == joined.player()) {
            server.getPlayerList().remove(joined.player());
         }

         try {
            joined.link().closePair();
         } catch (Exception var3) {
         }
      }
   }

   private record Joined(ServerPlayer player, LoadClientConnection link) {
   }
}
