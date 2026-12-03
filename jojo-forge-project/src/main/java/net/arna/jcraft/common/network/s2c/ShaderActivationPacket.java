package net.arna.jcraft.common.network.s2c;

import dev.architectury.networking.NetworkManager;
import io.netty.buffer.Unpooled;
import net.arna.jcraft.api.registry.JPacketRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

public class ShaderActivationPacket {
   public static void send(ServerPlayer serverPlayerEntity, @Nullable Entity sourceShader, int tickDelay, int duration, ShaderActivationPacket.Type type) {
      if (type != ShaderActivationPacket.Type.ZA_WARUDO) {
         FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
         buf.writeInt(tickDelay);
         buf.writeInt(duration);
         buf.writeUtf(type.getSerializedName());
         if (sourceShader != null) {
            buf.writeInt(sourceShader.getId());
         }

         NetworkManager.sendToPlayer(serverPlayerEntity, JPacketRegistry.S2C_SHADER_ACTIVATION, buf);
      }
   }

   public static void sendMandomRewind(ServerPlayer target, int duration, Vector3f color) {
      FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
      buf.writeInt(0);
      buf.writeInt(duration);
      buf.writeUtf(ShaderActivationPacket.Type.MANDOM_REWIND.getSerializedName());
      buf.writeFloat(color.x());
      buf.writeFloat(color.y());
      buf.writeFloat(color.z());
      NetworkManager.sendToPlayer(target, JPacketRegistry.S2C_SHADER_ACTIVATION, buf);
   }

   public static enum Type implements StringRepresentable {
      NONE("none"),
      ZA_WARUDO("za_warudo"),
      CRIMSON("crimson"),
      MANDOM_REWIND("mandom_rewind");

      private final String name;

      private Type(String name) {
         this.name = name;
      }

      public String getSerializedName() {
         return this.name;
      }

      public String getName() {
         return this.name;
      }

      public static ShaderActivationPacket.Type byName(String name) {
         return byName(name, NONE);
      }

      public static ShaderActivationPacket.Type byName(String name, @Nullable ShaderActivationPacket.Type defaultType) {
         ShaderActivationPacket.Type[] var2 = values();

         for (ShaderActivationPacket.Type type : var2) {
            if (type.name.equals(name)) {
               return type;
            }
         }

         return defaultType;
      }
   }
}
