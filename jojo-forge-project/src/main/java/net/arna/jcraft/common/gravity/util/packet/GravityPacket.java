package net.arna.jcraft.common.gravity.util.packet;

import net.arna.jcraft.api.component.entity.CommonGravityComponent;
import net.arna.jcraft.common.gravity.api.RotationParameters;
import net.minecraft.network.FriendlyByteBuf;

public abstract class GravityPacket {
   public abstract void write(FriendlyByteBuf var1);

   public abstract void run(CommonGravityComponent var1);

   public abstract RotationParameters getRotationParameters();
}
