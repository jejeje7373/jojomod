package com.jojo.mod.client.network;

import com.jojo.mod.client.effect.TuskAct4VHitClientState;
import com.jojo.mod.client.stand.TuskClientData;
import com.jojo.mod.network.S2CSyncTuskDataPacket;
import com.jojo.mod.network.S2CTuskAct4VHitSequencePacket;

public final class TuskClientPacketHandlers {
   private TuskClientPacketHandlers() {
   }

   public static void handleSync(S2CSyncTuskDataPacket packet) {
      TuskClientData.set(packet);
   }

   public static void handleAct4VHitSequence(S2CTuskAct4VHitSequencePacket packet) {
      TuskAct4VHitClientState.handle(packet);
   }
}
