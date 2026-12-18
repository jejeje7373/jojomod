package com.blockclover.client.qa.scenario;

import com.blockclover.combat.Binds;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.HitStun;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

final class NpcAudioReactions {
   private NpcAudioReactions() {
   }

   static Mob setupRescue(ServerPlayer player, Mob asta) {
      Vec3 beside = asta.position().add(1.25, 0.0, 0.0);
      Mob ally = FighterKits.spawn(player.level(), "yuno_ally", beside, asta.getYRot(), player.getUUID());
      if (ally == null) {
         throw new IllegalStateException("Could not spawn Yuno for the chain rescue");
      } else if (FighterKits.attach(ally, "yuno_ally", Combat.claimOf(asta).level(), player.getUUID(), "", null, false) && Binds.bind(ally, beside, 1.0, 100)) {
         ally.setNoAi(true);
         return ally;
      } else {
         ally.discard();
         throw new IllegalStateException("Could not bind the player's allied Yuno");
      }
   }

   static void tryParry(ServerPlayer player, Mob revchi) {
      if (!HitStun.parrying(revchi)) {
         throw new IllegalStateException("Revchi's chain parry is not open");
      } else {
         double yaw = Math.toRadians(revchi.getYHeadRot());
         Vec3 front = revchi.position().add(-Math.sin(yaw) * 1.35, 0.0, Math.cos(yaw) * 1.35);
         player.teleportTo(front.x, front.y, front.z);
         player.attack(revchi);
      }
   }
}
