package com.blockclover.mixin;

import com.blockclover.trade.TradeIo;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.spongepowered.asm.mixin.Mixin;

@Mixin({PlayerDataStorage.class})
abstract class TradePlayerSaveMixin {
   @WrapMethod(
      method = {"save"}
   )
   private void blockclover$coordinateTradeSave(Player player, Operation<Void> original) {
      TradeIo.beginVanillaSave(player.getUUID());

      try {
         original.call(new Object[]{player});
      } finally {
         TradeIo.endVanillaSave(player.getUUID());
      }
   }

   @WrapMethod(
      method = {"load(Lnet/minecraft/server/players/NameAndId;)Ljava/util/Optional;"}
   )
   private Optional<CompoundTag> blockclover$coordinateTradeLoad(NameAndId nameAndId, Operation<Optional<CompoundTag>> original) {
      TradeIo.beginVanillaLoad(nameAndId.id());

      Optional var3;
      try {
         var3 = (Optional)original.call(new Object[]{nameAndId});
      } finally {
         TradeIo.endVanillaLoad(nameAndId.id());
      }

      return var3;
   }
}
