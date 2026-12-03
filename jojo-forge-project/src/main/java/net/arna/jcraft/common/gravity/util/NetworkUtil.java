package net.arna.jcraft.common.gravity.util;

import dev.architectury.networking.NetworkManager;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.NonNull;
import net.arna.jcraft.api.component.entity.CommonGravityComponent;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.api.RotationParameters;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

public class NetworkUtil {
   public static Optional<CommonGravityComponent> getGravityComponent(Entity entity) {
      CommonGravityComponent gc = GravityChangerAPI.getGravityComponent(entity);
      return gc == null ? Optional.empty() : Optional.of(gc);
   }

   public static void sendToTracking(@NonNull Entity entity, ResourceLocation channel, FriendlyByteBuf buf, NetworkUtil.PacketMode mode) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else {
         if (mode != NetworkUtil.PacketMode.EVERYONE_BUT_SELF && entity instanceof ServerPlayer player) {
            NetworkManager.sendToPlayer(player, channel, new FriendlyByteBuf(buf.copy()));
         }

         if (mode != NetworkUtil.PacketMode.ONLY_SELF) {
            Set<ServerPlayer> recipients = JUtils.tracking(entity)
               .stream()
               .filter(serverPlayer -> serverPlayer != entity)
               .collect(Collectors.toUnmodifiableSet());
            NetworkManager.sendToPlayers(recipients, channel, buf);
         }
      }
   }

   public static void writeDirection(FriendlyByteBuf buf, Direction direction) {
      buf.writeByte(direction == null ? -1 : direction.get3DDataValue());
   }

   public static void writeRotationParameters(FriendlyByteBuf buf, RotationParameters rotationParameters) {
      buf.writeBoolean(rotationParameters.rotateVelocity());
      buf.writeBoolean(rotationParameters.rotateView());
      buf.writeBoolean(rotationParameters.alternateCenter());
      buf.writeInt(rotationParameters.rotationTime());
   }

   public static void writeGravity(FriendlyByteBuf buf, Gravity gravity) {
      writeDirection(buf, gravity.direction());
      buf.writeInt(gravity.priority());
      buf.writeInt(gravity.duration());
      buf.writeUtf(gravity.source());
      writeRotationParameters(buf, gravity.rotationParameters());
   }

   public static RotationParameters readRotationParameters(FriendlyByteBuf buf) {
      return new RotationParameters(buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), buf.readInt());
   }

   public static Direction readDirection(FriendlyByteBuf buf) {
      int rawDirection = buf.readByte();
      return 0 <= rawDirection && rawDirection < Direction.values().length ? Direction.from3DDataValue(rawDirection) : null;
   }

   public static Gravity readGravity(FriendlyByteBuf buf) {
      return new Gravity(readDirection(buf), buf.readInt(), buf.readInt(), buf.readUtf(), readRotationParameters(buf));
   }

   public static enum PacketMode {
      EVERYONE,
      EVERYONE_BUT_SELF,
      ONLY_SELF;
   }
}
