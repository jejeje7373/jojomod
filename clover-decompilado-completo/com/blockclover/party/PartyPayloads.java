package com.blockclover.party;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public final class PartyPayloads {
   private static final StreamCodec<ByteBuf, String> NAME = ByteBufCodecs.stringUtf8(16);

   private PartyPayloads() {
   }

   public static enum Action {
      INVITE,
      CANCEL,
      ACCEPT,
      DECLINE,
      LEAVE,
      KICK,
      PROMOTE,
      DISBAND,
      BLOCK,
      UNBLOCK,
      ROSTER;
   }

   public record ActionPayload(int action, UUID target) implements CustomPacketPayload {
      public static final Type<PartyPayloads.ActionPayload> TYPE = new Type(BlockClover.id("party_action"));
      public static final StreamCodec<ByteBuf, PartyPayloads.ActionPayload> CODEC = StreamCodec.composite(
         ByteBufCodecs.VAR_INT,
         PartyPayloads.ActionPayload::action,
         UUIDUtil.STREAM_CODEC,
         PartyPayloads.ActionPayload::target,
         PartyPayloads.ActionPayload::new
      );

      public static PartyPayloads.ActionPayload of(PartyPayloads.Action a, UUID target) {
         return new PartyPayloads.ActionPayload(a.ordinal(), target);
      }

      public Type<PartyPayloads.ActionPayload> type() {
         return TYPE;
      }
   }

   public record Frame(UUID id, float health, float maxHealth, float mana, float maxMana, int level, int flags) {
      public static final int DOWNED = 1;
      public static final int OFFLINE = 2;
      static final StreamCodec<ByteBuf, PartyPayloads.Frame> CODEC = StreamCodec.composite(
         UUIDUtil.STREAM_CODEC,
         PartyPayloads.Frame::id,
         ByteBufCodecs.FLOAT,
         PartyPayloads.Frame::health,
         ByteBufCodecs.FLOAT,
         PartyPayloads.Frame::maxHealth,
         ByteBufCodecs.FLOAT,
         PartyPayloads.Frame::mana,
         ByteBufCodecs.FLOAT,
         PartyPayloads.Frame::maxMana,
         ByteBufCodecs.VAR_INT,
         PartyPayloads.Frame::level,
         ByteBufCodecs.VAR_INT,
         PartyPayloads.Frame::flags,
         PartyPayloads.Frame::new
      );
   }

   public record FramesPayload(List<PartyPayloads.Frame> frames) implements CustomPacketPayload {
      public static final Type<PartyPayloads.FramesPayload> TYPE = new Type(BlockClover.id("party_frames"));
      public static final StreamCodec<ByteBuf, PartyPayloads.FramesPayload> CODEC = PartyPayloads.Frame.CODEC
         .apply(ByteBufCodecs.list(16))
         .map(PartyPayloads.FramesPayload::new, PartyPayloads.FramesPayload::frames);

      public Type<PartyPayloads.FramesPayload> type() {
         return TYPE;
      }
   }

   public record InviteView(UUID id, String name, boolean incoming, int secondsLeft) {
      static final StreamCodec<ByteBuf, PartyPayloads.InviteView> CODEC = StreamCodec.composite(
         UUIDUtil.STREAM_CODEC,
         PartyPayloads.InviteView::id,
         PartyPayloads.NAME,
         PartyPayloads.InviteView::name,
         ByteBufCodecs.BOOL,
         PartyPayloads.InviteView::incoming,
         ByteBufCodecs.VAR_INT,
         PartyPayloads.InviteView::secondsLeft,
         PartyPayloads.InviteView::new
      );
   }

   public record Member(UUID id, String name, boolean online) {
      static final StreamCodec<ByteBuf, PartyPayloads.Member> CODEC = StreamCodec.composite(
         UUIDUtil.STREAM_CODEC,
         PartyPayloads.Member::id,
         PartyPayloads.NAME,
         PartyPayloads.Member::name,
         ByteBufCodecs.BOOL,
         PartyPayloads.Member::online,
         PartyPayloads.Member::new
      );
   }

   public record RosterPayload(List<PartyPayloads.RosterRow> rows) implements CustomPacketPayload {
      public static final Type<PartyPayloads.RosterPayload> TYPE = new Type(BlockClover.id("party_roster"));
      public static final StreamCodec<ByteBuf, PartyPayloads.RosterPayload> CODEC = PartyPayloads.RosterRow.CODEC
         .apply(ByteBufCodecs.list(4096))
         .map(PartyPayloads.RosterPayload::new, PartyPayloads.RosterPayload::rows);

      public Type<PartyPayloads.RosterPayload> type() {
         return TYPE;
      }
   }

   public record RosterRow(UUID id, String name, int level, int party) {
      static final StreamCodec<ByteBuf, PartyPayloads.RosterRow> CODEC = StreamCodec.composite(
         UUIDUtil.STREAM_CODEC,
         PartyPayloads.RosterRow::id,
         PartyPayloads.NAME,
         PartyPayloads.RosterRow::name,
         ByteBufCodecs.VAR_INT,
         PartyPayloads.RosterRow::level,
         ByteBufCodecs.VAR_INT,
         PartyPayloads.RosterRow::party,
         PartyPayloads.RosterRow::new
      );
   }

   public record StatePayload(
      UUID leader, List<PartyPayloads.Member> members, List<PartyPayloads.InviteView> invites, List<PartyPayloads.Member> blocked, int size
   ) implements CustomPacketPayload {
      public static final Type<PartyPayloads.StatePayload> TYPE = new Type(BlockClover.id("party_state"));
      public static final StreamCodec<ByteBuf, PartyPayloads.StatePayload> CODEC = StreamCodec.composite(
         UUIDUtil.STREAM_CODEC,
         PartyPayloads.StatePayload::leader,
         PartyPayloads.Member.CODEC.apply(ByteBufCodecs.list(16)),
         PartyPayloads.StatePayload::members,
         PartyPayloads.InviteView.CODEC.apply(ByteBufCodecs.list(64)),
         PartyPayloads.StatePayload::invites,
         PartyPayloads.Member.CODEC.apply(ByteBufCodecs.list(64)),
         PartyPayloads.StatePayload::blocked,
         ByteBufCodecs.VAR_INT,
         PartyPayloads.StatePayload::size,
         PartyPayloads.StatePayload::new
      );

      public Type<PartyPayloads.StatePayload> type() {
         return TYPE;
      }
   }
}
