package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.combat.CloverDefaultDodge;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.combat.DefaultDodgeRules;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.CloverMarsKit;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.stats.CloverMana;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record MarsDefensePayload(int action, int strafe, int forward, float yaw) implements CustomPacketPayload {
   public static final int GUARD_OFF = 0;
   public static final int GUARD_ON = 1;
   public static final int DODGE = 2;
   public static final int HINT_SEEN = 3;
   public static final Type<MarsDefensePayload> TYPE = new Type(BlockClover.id("mars_defense"));
   public static final StreamCodec<ByteBuf, MarsDefensePayload> CODEC = StreamCodec.of((b, p) -> {
      b.writeByte(p.action);
      b.writeByte(p.strafe);
      b.writeByte(p.forward);
      b.writeFloat(p.yaw);
   }, b -> new MarsDefensePayload(b.readByte(), b.readByte(), b.readByte(), b.readFloat()));

   public MarsDefensePayload(int action, int strafe, int forward) {
      this(action, strafe, forward, Float.NaN);
   }

   public static void handle(MarsDefensePayload p, IPayloadContext context) {
      context.enqueueWork(() -> {
         if (context.player() instanceof ServerPlayer player) {
            if (p.action == 3) {
               CloverDefaultDodge.markHintSeen(player);
            } else if (p.action == 0) {
               CloverMarsCombat.defend(player, 0, 0, 0);
               CloverHeathCombat.defend(player, 0, 0, 0);
               CloverLuckCombat.defend(player, 0, 0, 0);
            } else {
               if (CloverTaskLock.active(player)) {
                  return;
               }

               if (p.action == 2) {
                  if (!CloverDefaultDodge.sharedReady(player)) {
                     return;
                  }

                  CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
                  String id = book == null ? "" : book.id();
                  if (DefaultDodgeRules.isEnhancedBook(id)) {
                     if (!CloverMana.canDodge(player)) {
                        return;
                     }
                     boolean taken = switch (id) {
                        case "heath" -> CloverHeathCombat.defend(player, p.action, p.strafe, p.forward, p.yaw);
                        case "luck" -> CloverLuckCombat.defend(player, p.action, p.strafe, p.forward, p.yaw);
                        default -> CloverMarsCombat.defend(player, p.action, p.strafe, p.forward, p.yaw);
                     };
                     if (taken) {
                        CloverMana.drain(player, CloverMana.dodgeCost(player));

                        long readyAt = switch (id) {
                           case "heath" -> CloverHeathCombat.dodgeReadyAt(player);
                           case "luck" -> CloverLuckCombat.dodgeReadyAt(player);
                           default -> CloverMarsCombat.dodgeReadyAt(player);
                        };
                        String source = "luck".equals(id) && CloverLuckStatus.of(player).boots() ? "luck_boots" : id;

                        int travelTicks = switch (id) {
                           case "heath" -> 5;
                           case "luck" -> CloverLuckKit.DATA.combat().dodgeTicks();
                           default -> CloverMarsKit.DATA.combat().dodgeTicks();
                        };
                        CloverDefaultDodge.recordEnhancedDodge(player, source, readyAt, travelTicks);
                     }
                  } else {
                     CloverDefaultDodge.dodge(player, p.strafe, p.forward, p.yaw);
                  }
               } else if (CloverPlayerGrimoire.is(player, "heath")) {
                  CloverHeathCombat.defend(player, p.action, p.strafe, p.forward);
               } else if (CloverPlayerGrimoire.is(player, "luck")) {
                  CloverLuckCombat.defend(player, p.action, p.strafe, p.forward);
               } else {
                  CloverMarsCombat.defend(player, p.action, p.strafe, p.forward);
               }
            }
         }
      });
   }

   public Type<MarsDefensePayload> type() {
      return TYPE;
   }
}
