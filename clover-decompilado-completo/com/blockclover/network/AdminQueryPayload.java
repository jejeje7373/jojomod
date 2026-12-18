package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.admin.AdminEconomyAccess;
import com.blockclover.admin.AdminReports;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record AdminQueryPayload(int request, int page, int index, String query, int sort, boolean descending, String uuid) implements CustomPacketPayload {
   public static final Type<AdminQueryPayload> TYPE = new Type(BlockClover.id("admin_query"));
   public static final StreamCodec<FriendlyByteBuf, AdminQueryPayload> CODEC = CustomPacketPayload.codec((msg, buf) -> {
      buf.writeVarInt(msg.request);
      buf.writeVarInt(msg.page);
      buf.writeVarInt(msg.index);
      buf.writeUtf(msg.query, 16);
      buf.writeVarInt(msg.sort);
      buf.writeBoolean(msg.descending);
      buf.writeUtf(msg.uuid, 36);
   }, buf -> new AdminQueryPayload(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(16), buf.readVarInt(), buf.readBoolean(), buf.readUtf(36)));
   private static final Map<ServerPlayer, AdminQueryPayload.Limits> LIMITS = new WeakHashMap<>();

   public Type<AdminQueryPayload> type() {
      return TYPE;
   }

   boolean valid() {
      if (this.page < 0
         || this.page > 7
         || this.index < 0
         || this.index > 1000000
         || this.sort < 0
         || this.sort > 7
         || this.query.length() > 16
         || this.query.chars().anyMatch(Character::isISOControl)) {
         return false;
      } else if (this.page != 5) {
         return this.uuid.isEmpty();
      } else if (this.uuid.length() != 36) {
         return false;
      } else {
         try {
            return UUID.fromString(this.uuid).toString().equalsIgnoreCase(this.uuid);
         } catch (IllegalArgumentException var2) {
            return false;
         }
      }
   }

   public static boolean operator(ServerPlayer player) {
      MinecraftServer server = player.level().getServer();
      return server.getPlayerList().getOps().get(player.nameAndId()) != null
         || server.isSingleplayerOwner(player.nameAndId()) && server.getWorldData().isAllowCommands();
   }

   public static void handle(AdminQueryPayload msg, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player) {
         if (operator(player) && msg.valid()) {
            boolean export = msg.page >= 6;
            AdminQueryPayload.Limits limits = LIMITS.computeIfAbsent(player, ignored -> new AdminQueryPayload.Limits());
            if (!limits.take(Util.getMillis(), export)) {
               PacketDistributor.sendToPlayer(player, new AdminReplyPayload(msg.request, true, ""), new CustomPacketPayload[0]);
            } else {
               MinecraftServer server = player.level().getServer();
               boolean economy = AdminEconomyAccess.allowed(player);
               if (export) {
                  AdminReports.export(server, msg.page, economy, json -> msg.answer(player, json, economy));
               } else {
                  msg.answer(player, AdminReports.json(server, msg.page, msg.index, msg.query, msg.sort, msg.descending, msg.uuid, economy), economy);
               }
            }
         } else {
            PacketDistributor.sendToPlayer(player, new AdminReplyPayload(msg.request, false, ""), new CustomPacketPayload[0]);
         }
      }
   }

   private void answer(ServerPlayer player, String json, boolean economy) {
      if (!player.hasDisconnected() && player.level().getServer().getPlayerList().getPlayer(player.getUUID()) == player) {
         boolean allowed = operator(player) && (!economy || AdminEconomyAccess.allowed(player));
         boolean invalid = json == null || json.isEmpty() || json.length() > 32000;
         PacketDistributor.sendToPlayer(
            player, new AdminReplyPayload(this.request, allowed && invalid, allowed && !invalid ? json : ""), new CustomPacketPayload[0]
         );
      }
   }

   static final class Limits {
      private long last;
      private long pages = 600L;
      private long exports = 10000L;

      boolean take(long now, boolean export) {
         long elapsed = Math.max(0L, now - this.last);
         this.last = now;
         this.pages = Math.min(600L, this.pages + elapsed);
         this.exports = Math.min(10000L, this.exports + elapsed);
         if (export) {
            if (this.exports < 5000L) {
               return false;
            }

            this.exports -= 5000L;
         } else {
            if (this.pages < 100L) {
               return false;
            }

            this.pages -= 100L;
         }

         return true;
      }
   }
}
