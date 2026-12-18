package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.PageLocks;
import com.blockclover.stats.CloverStats;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;

public record GrimoireRevealPayload(PageLocks pages, int level, double chance, boolean roll) implements CustomPacketPayload {
   public static final Type<GrimoireRevealPayload> TYPE = new Type(BlockClover.id("grimoire_reveal"));
   public static final StreamCodec<FriendlyByteBuf, GrimoireRevealPayload> STREAM_CODEC = CustomPacketPayload.codec((p, buf) -> {
      PageLocks.STREAM_CODEC.encode(buf, p.pages);
      buf.writeVarInt(p.level);
      buf.writeDouble(p.chance);
      buf.writeBoolean(p.roll);
   }, buf -> new GrimoireRevealPayload((PageLocks)PageLocks.STREAM_CODEC.decode(buf), buf.readVarInt(), buf.readDouble(), buf.readBoolean()));

   public static GrimoireRevealPayload forPlayer(ServerPlayer player, String bookId, double chance) {
      return forPlayer(player, bookId, chance, false);
   }

   public static GrimoireRevealPayload forPlayer(ServerPlayer player, String bookId, double chance, boolean roll) {
      CloverGrimoires.Book book = Objects.requireNonNull(CloverGrimoires.book(bookId), bookId);
      return new GrimoireRevealPayload(CloverPages.snapshot(player, book), CloverStats.stats(player).level(), chance, roll);
   }

   public String book() {
      return this.pages.book();
   }

   public Type<GrimoireRevealPayload> type() {
      return TYPE;
   }
}
