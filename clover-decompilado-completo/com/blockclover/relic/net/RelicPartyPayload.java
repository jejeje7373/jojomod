package com.blockclover.relic.net;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record RelicPartyPayload(String kind, String placeId, List<RelicPartyPayload.GateMember> gateMembers, List<RelicPartyPayload.ChoiceMember> choiceMembers)
   implements CustomPacketPayload {
   public static final String KIND_GATE = "gate";
   public static final String KIND_CHOICE = "choice";
   public static final String KIND_CHOICE_CLEAR = "choice_clear";
   public static final int MAX_MEMBERS = 16;
   public static final int MAX_STRING = 64;
   public static final Type<RelicPartyPayload> TYPE = new Type(BlockClover.id("relic_party"));
   public static final StreamCodec<ByteBuf, RelicPartyPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.stringUtf8(64),
      RelicPartyPayload::kind,
      ByteBufCodecs.stringUtf8(64),
      RelicPartyPayload::placeId,
      RelicPartyPayload.GateMember.STREAM_CODEC.apply(ByteBufCodecs.list(16)),
      RelicPartyPayload::gateMembers,
      RelicPartyPayload.ChoiceMember.STREAM_CODEC.apply(ByteBufCodecs.list(16)),
      RelicPartyPayload::choiceMembers,
      RelicPartyPayload::new
   );

   public RelicPartyPayload(String kind, String placeId, List<RelicPartyPayload.GateMember> gateMembers, List<RelicPartyPayload.ChoiceMember> choiceMembers) {
      kind = clamp(kind);
      placeId = clamp(placeId);
      gateMembers = List.copyOf(gateMembers.size() > 16 ? gateMembers.subList(0, 16) : gateMembers);
      choiceMembers = List.copyOf(choiceMembers.size() > 16 ? choiceMembers.subList(0, 16) : choiceMembers);
      this.kind = kind;
      this.placeId = placeId;
      this.gateMembers = gateMembers;
      this.choiceMembers = choiceMembers;
   }

   public static RelicPartyPayload gate(String placeId, List<RelicPartyPayload.GateMember> members) {
      return new RelicPartyPayload("gate", placeId, members, List.of());
   }

   public static RelicPartyPayload choice(String placeId, List<RelicPartyPayload.ChoiceMember> members) {
      return new RelicPartyPayload("choice", placeId, List.of(), members);
   }

   public static RelicPartyPayload clearChoice() {
      return new RelicPartyPayload("choice_clear", "", List.of(), List.of());
   }

   private static String clamp(String s) {
      if (s == null) {
         return "";
      } else {
         return s.length() > 64 ? s.substring(0, 64) : s;
      }
   }

   public Type<RelicPartyPayload> type() {
      return TYPE;
   }

   public record ChoiceMember(String name, boolean chosen) {
      public static final StreamCodec<ByteBuf, RelicPartyPayload.ChoiceMember> STREAM_CODEC = StreamCodec.composite(
         ByteBufCodecs.stringUtf8(64),
         RelicPartyPayload.ChoiceMember::name,
         ByteBufCodecs.BOOL,
         RelicPartyPayload.ChoiceMember::chosen,
         RelicPartyPayload.ChoiceMember::new
      );

      public ChoiceMember(String name, boolean chosen) {
         name = RelicPartyPayload.clamp(name);
         this.name = name;
         this.chosen = chosen;
      }
   }

   public record GateMember(String name, String book, long lockoutUntilMs, boolean death) {
      public static final StreamCodec<ByteBuf, RelicPartyPayload.GateMember> STREAM_CODEC = StreamCodec.composite(
         ByteBufCodecs.stringUtf8(64),
         RelicPartyPayload.GateMember::name,
         ByteBufCodecs.stringUtf8(64),
         RelicPartyPayload.GateMember::book,
         ByteBufCodecs.VAR_LONG,
         RelicPartyPayload.GateMember::lockoutUntilMs,
         ByteBufCodecs.BOOL,
         RelicPartyPayload.GateMember::death,
         RelicPartyPayload.GateMember::new
      );

      public GateMember(String name, String book, long lockoutUntilMs, boolean death) {
         name = RelicPartyPayload.clamp(name);
         book = RelicPartyPayload.clamp(book);
         lockoutUntilMs = Math.max(0L, lockoutUntilMs);
         this.name = name;
         this.book = book;
         this.lockoutUntilMs = lockoutUntilMs;
         this.death = death;
      }
   }
}
