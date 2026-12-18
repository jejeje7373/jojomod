package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverMimosaCombat;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.combat.HitStun;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record MimosaActionPayload(MimosaActionPayload.Action action) implements CustomPacketPayload {
   public static final Type<MimosaActionPayload> TYPE = new Type(BlockClover.id("mimosa_action"));
   public static final StreamCodec<FriendlyByteBuf, MimosaActionPayload> CODEC = CustomPacketPayload.codec(
      (p, buf) -> buf.writeEnum(p.action), buf -> new MimosaActionPayload((MimosaActionPayload.Action)buf.readEnum(MimosaActionPayload.Action.class))
   );

   public static void handle(MimosaActionPayload request, IPayloadContext context) {
      context.enqueueWork(
         () -> {
            if (context.player() instanceof ServerPlayer player && player.isAlive() && !player.isSpectator()) {
               if (request.action == MimosaActionPayload.Action.RELEASE) {
                  CloverMimosaCombat.releaseTouch(player);
               } else if (HitStun.canAct(player)
                  && !player.isSleeping()
                  && !player.isUsingItem()
                  && !CloverTaskLock.active(player)
                  && player.containerMenu == player.inventoryMenu
                  && !CloverMimosaCombat.occupied(player)) {
                  if (request.action == MimosaActionPayload.Action.ENTER) {
                     CloverMimosaCombat.enter(player);
                  } else {
                     float strength = player.getAttackStrengthScale(0.5F);
                     double damage = player.getAttributeValue(Attributes.ATTACK_DAMAGE) * (0.2 + strength * strength * 0.8);
                     if (CloverMimosaCombat.strikePlant(player, damage)) {
                        player.resetAttackStrengthTicker();
                     }
                  }
               }
            }
         }
      );
   }

   public Type<MimosaActionPayload> type() {
      return TYPE;
   }

   public static enum Action {
      RELEASE,
      ENTER,
      STRIKE;
   }
}
