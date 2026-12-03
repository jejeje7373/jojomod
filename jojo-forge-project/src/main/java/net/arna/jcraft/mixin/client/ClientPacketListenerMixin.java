package net.arna.jcraft.mixin.client;

import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;

@Mixin({ClientPacketListener.class})
public abstract class ClientPacketListenerMixin {
}
