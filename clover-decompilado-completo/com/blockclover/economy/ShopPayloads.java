package com.blockclover.economy;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public final class ShopPayloads {
   private ShopPayloads() {
   }

   public record Answer(String id, OutfitShop.Result result) implements CustomPacketPayload {
      public static final Type<ShopPayloads.Answer> TYPE = new Type(BlockClover.id("shop_answer"));
      public static final StreamCodec<ByteBuf, ShopPayloads.Answer> CODEC = StreamCodec.composite(
         ByteBufCodecs.stringUtf8(64),
         ShopPayloads.Answer::id,
         ByteBufCodecs.VAR_INT.map(i -> OutfitShop.Result.values()[Math.clamp((long)i.intValue(), 0, OutfitShop.Result.values().length - 1)], Enum::ordinal),
         ShopPayloads.Answer::result,
         ShopPayloads.Answer::new
      );

      public Type<ShopPayloads.Answer> type() {
         return TYPE;
      }
   }

   public record Buy(String id, int price) implements CustomPacketPayload {
      public static final Type<ShopPayloads.Buy> TYPE = new Type(BlockClover.id("shop_buy"));
      public static final StreamCodec<ByteBuf, ShopPayloads.Buy> CODEC = StreamCodec.composite(
         ByteBufCodecs.stringUtf8(64), ShopPayloads.Buy::id, ByteBufCodecs.VAR_INT, ShopPayloads.Buy::price, ShopPayloads.Buy::new
      );

      public Type<ShopPayloads.Buy> type() {
         return TYPE;
      }
   }

   public record Request() implements CustomPacketPayload {
      public static final Type<ShopPayloads.Request> TYPE = new Type(BlockClover.id("shop_request"));
      public static final StreamCodec<ByteBuf, ShopPayloads.Request> CODEC = StreamCodec.unit(new ShopPayloads.Request());

      public Type<ShopPayloads.Request> type() {
         return TYPE;
      }
   }

   public record State(List<OutfitShop.Item> offers, int secondsLeft, WalletState wallet) implements CustomPacketPayload {
      public static final Type<ShopPayloads.State> TYPE = new Type(BlockClover.id("shop_state"));
      public static final StreamCodec<ByteBuf, ShopPayloads.State> CODEC = StreamCodec.composite(
         OutfitShop.Item.STREAM_CODEC.apply(ByteBufCodecs.list(64)),
         ShopPayloads.State::offers,
         ByteBufCodecs.VAR_INT,
         ShopPayloads.State::secondsLeft,
         WalletState.STREAM_CODEC,
         ShopPayloads.State::wallet,
         ShopPayloads.State::new
      );

      public Type<ShopPayloads.State> type() {
         return TYPE;
      }
   }
}
