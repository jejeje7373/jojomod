package net.samuel.softandwet.util;

import dev.architectury.event.EventResult;
import dev.architectury.networking.NetworkManager;
import dev.architectury.networking.NetworkManager.Side;
import io.netty.buffer.Unpooled;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.common.events.JServerPlayerInputEvent;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.samuel.softandwet.SoftAndWetAddon;
import net.samuel.softandwet.common.BubbleKind;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;
import net.samuel.softandwet.common.stand.SoftAndWetStandEntity;

public final class SoftAndWetNetworking {
   public static final ResourceLocation C2S_SET_PLUNDER_KIND = SoftAndWetAddon.id("set_plunder_kind");
   public static final ResourceLocation S2C_PLAYER_ANIMATION = SoftAndWetAddon.id("player_animation");
   public static final ResourceLocation S2C_PLUNDER_SELECTION = SoftAndWetAddon.id("plunder_selection");
   public static final ResourceLocation C2S_CLIENT_OPTIONS = SoftAndWetAddon.id("client_options");
   public static final ResourceLocation C2S_PUNCH_COLLECT_SHELL = SoftAndWetAddon.id("punch_collect_shell");

   private SoftAndWetNetworking() {
   }

   public static void register() {
      JServerPlayerInputEvent.EVENT.register((JServerPlayerInputEvent)(player, type, pressed, initiated) -> {
         if (pressed && type == MoveInputType.SPECIAL1) {
            SoftAndWetBubbleEntity.releaseSelfBubble(player);
         }

         if (pressed && type == MoveInputType.LIGHT && player.isShiftKeyDown() && !initiated && PlunderPlayerState.handlesUnSummoned(player)) {
            SoftAndWetStandEntity.commandCollectBubbles(player);
         }

         return EventResult.pass();
      });
      NetworkManager.registerReceiver(Side.C2S, C2S_SET_PLUNDER_KIND, (buf, context) -> {
         int kindId = buf.readVarInt();
         context.queue(() -> {
            if (context.getPlayer() instanceof ServerPlayer player) {
               PlunderPlayerState.select(player, BubbleKind.byId(kindId));
            }
         });
      });
      NetworkManager.registerReceiver(Side.C2S, C2S_CLIENT_OPTIONS, (buffer, context) -> {
         boolean enabled = buffer.readBoolean();
         context.queue(() -> ((PlunderPlayerData)context.getPlayer()).saw$setUseWithoutStand(enabled));
      });
      NetworkManager.registerReceiver(Side.C2S, C2S_PUNCH_COLLECT_SHELL, (buffer, context) -> context.queue(() -> {
            if (context.getPlayer() instanceof ServerPlayer player) {
               SoftAndWetBubbleEntity.punchCollectShell(player);
            }
         }));
   }

   public static FriendlyByteBuf writePlunderKind(BubbleKind kind) {
      FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
      buf.writeVarInt(kind.ordinal());
      return buf;
   }

   public static void playPlayerAnimation(LivingEntity user, String animation, int duration) {
      if (user instanceof ServerPlayer player) {
         FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
         buf.writeVarInt(player.getId());
         buf.writeUtf(animation);
         buf.writeVarInt(duration);
         NetworkManager.sendToPlayers(JUtils.around(player.serverLevel(), player.position(), 128.0), S2C_PLAYER_ANIMATION, buf);
      }
   }
}
