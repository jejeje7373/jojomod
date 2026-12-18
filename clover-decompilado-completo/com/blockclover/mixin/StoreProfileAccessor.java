package com.blockclover.mixin;

import java.util.Date;
import net.minecraft.server.players.NameAndId;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(
   targets = {"net.minecraft.server.players.CachedUserNameToIdResolver$GameProfileInfo"}
)
public interface StoreProfileAccessor {
   @Accessor("nameAndId")
   NameAndId blockclover$nameAndId();

   @Accessor("expirationDate")
   Date blockclover$expirationDate();
}
