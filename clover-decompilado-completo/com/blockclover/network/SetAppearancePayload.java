package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.appearance.Customization;
import com.blockclover.registry.CloverAttachments;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jspecify.annotations.Nullable;

public record SetAppearancePayload(List<CloverAppearanceRules.Choice> choices) implements CustomPacketPayload {
   public static final int MAX_FIELD_CHARS = 32;
   public static final int MAX_OPTION_CHARS = 48;
   public static final Type<SetAppearancePayload> TYPE = new Type(BlockClover.id("set_appearance"));
   private static final StreamCodec<ByteBuf, CloverAppearanceRules.Choice> CHOICE = StreamCodec.composite(
      ByteBufCodecs.stringUtf8(32),
      CloverAppearanceRules.Choice::field,
      ByteBufCodecs.stringUtf8(48),
      CloverAppearanceRules.Choice::option,
      CloverAppearanceRules.Choice::new
   );
   public static final StreamCodec<ByteBuf, SetAppearancePayload> STREAM_CODEC = CHOICE.apply(ByteBufCodecs.list(16))
      .map(SetAppearancePayload::new, SetAppearancePayload::choices);

   public SetAppearancePayload(List<CloverAppearanceRules.Choice> choices) {
      List<CloverAppearanceRules.Choice> clean = new ArrayList<>();
      if (choices != null) {
         for (CloverAppearanceRules.Choice choice : choices) {
            if (clean.size() == 16) {
               break;
            }

            if (choice != null) {
               clean.add(new CloverAppearanceRules.Choice(cut(choice.field(), 32), cut(choice.option(), 48)));
            }
         }
      }

      choices = List.copyOf(clean);
      this.choices = choices;
   }

   public static SetAppearancePayload of(String field, String option) {
      return new SetAppearancePayload(List.of(new CloverAppearanceRules.Choice(field, option)));
   }

   private static String cut(String id, int max) {
      return id.length() > max ? id.substring(0, max) : id;
   }

   public Type<SetAppearancePayload> type() {
      return TYPE;
   }

   public static void handle(SetAppearancePayload payload, IPayloadContext context) {
      if (context.player() instanceof ServerPlayer player) {
         Customization.Answer answer = evaluate(
            (CloverAppearances.RequestLimit)player.getData(CloverAttachments.APPEARANCE_LIMIT),
            player.level().getServer().getTickCount(),
            player.isAlive(),
            player.isSpectator(),
            player.isRemoved(),
            () -> CloverAppearances.customize(player, payload.choices())
         );
         if (answer != null) {
            if (answer != Customization.Answer.OK) {
               BlockClover.LOGGER.debug("Appearance: refused {}'s request {}: {}", new Object[]{player.getPlainTextName(), payload.choices(), answer});
            }

            PacketDistributor.sendToPlayer(player, new AppearanceAnswerPayload(answer), new CustomPacketPayload[0]);
         }
      }
   }

   @Nullable
   public static Customization.Answer evaluate(
      CloverAppearances.RequestLimit limit, long now, boolean alive, boolean spectator, boolean removed, Supplier<Customization.Answer> customize
   ) {
      if (!limit.allow(now)) {
         return limit.shouldSendBusy() ? Customization.Answer.REFUSED_BUSY : null;
      } else if (alive && !spectator && !removed) {
         return customize.get();
      } else {
         limit.markBusySent();
         return Customization.Answer.REFUSED_BUSY;
      }
   }
}
