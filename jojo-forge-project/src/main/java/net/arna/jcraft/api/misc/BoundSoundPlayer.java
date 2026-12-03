package net.arna.jcraft.api.misc;

import dev.architectury.networking.NetworkManager;
import io.netty.buffer.Unpooled;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import net.arna.jcraft.api.registry.JPacketRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.client.sound.BoundSoundClient;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class BoundSoundPlayer {
   public static BoundSoundPlayer.EntitySoundHandle playSoundFrom(LivingEntity entity, SoundEvent sound, SoundSource category, float volume, float pitch) {
      Collection<? extends Player> listeners = getListeners(entity.level(), entity.position());
      return playSoundFrom(entity, sound, category, volume, pitch, listeners);
   }

   public static BoundSoundPlayer.EntitySoundHandle playSoundFrom(
      LivingEntity entity, SoundEvent sound, SoundSource category, float volume, float pitch, Collection<? extends Player> listeners
   ) {
      BoundSoundPlayer.EntitySoundHandle handle = new BoundSoundPlayer.EntitySoundHandle(entity, sound, category, volume, pitch, listeners);
      startSoundHandle(entity.level(), handle);
      return handle;
   }

   public static BoundSoundPlayer.PosSoundHandle playSoundAt(Level level, Vec3 pos, SoundEvent sound, SoundSource category, float volume, float pitch) {
      Collection<? extends Player> listeners = getListeners(level, pos);
      return playSoundAt(level, pos, sound, category, volume, pitch, listeners);
   }

   public static BoundSoundPlayer.PosSoundHandle playSoundAt(
      Level level, Vec3 pos, SoundEvent sound, SoundSource category, float volume, float pitch, Collection<? extends Player> listeners
   ) {
      BoundSoundPlayer.PosSoundHandle handle = new BoundSoundPlayer.PosSoundHandle(level, pos, sound, category, volume, pitch, listeners);
      startSoundHandle(level, handle);
      return handle;
   }

   public static void stopAll(Collection<? extends BoundSoundPlayer.SoundHandle> sounds) {
      FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
      buf.writeByte(0);
      sounds.stream().mapToLong(BoundSoundPlayer.SoundHandle::getId).distinct().forEach(buf::writeVarLong);
      Set<ServerPlayer> listeners = sounds.stream()
         .flatMap(s -> s.getListeners().stream())
         .filter(p -> p instanceof ServerPlayer)
         .map(p -> (ServerPlayer)p)
         .collect(Collectors.toSet());
      NetworkManager.sendToPlayers(listeners, JPacketRegistry.S2C_BOUND_SOUND, buf);
   }

   private static Collection<? extends Player> getListeners(Level level, Vec3 position) {
      AABB box = AABB.ofSize(position, 50.0, 50.0, 50.0);
      return level.players().stream().filter(p -> {
         if (box.contains(p.position())) {
            return true;
         } else {
            StandEntity<?, ?> stand = JUtils.getStand(p);
            return stand != null && box.contains(stand.position());
         }
      }).toList();
   }

   private static void startSoundHandle(Level level, BoundSoundPlayer.SoundHandle handle) {
      if (level.isClientSide()) {
         startSoundHandleClient(handle);
      } else {
         handle.play();
      }
   }

   private static void startSoundHandleClient(BoundSoundPlayer.SoundHandle handle) {
      FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
      handle.write(buf);
      BoundSoundClient.onBoundSoundPacket(Minecraft.getInstance(), buf);
   }

   private BoundSoundPlayer() {
      throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
   }

   public static final class EntitySoundHandle extends BoundSoundPlayer.SoundHandle {
      private final LivingEntity boundEntity;

      EntitySoundHandle(LivingEntity boundEntity, SoundEvent sound, SoundSource category, float volume, float pitch, Collection<? extends Player> listeners) {
         super(sound, category, volume, pitch, listeners);
         this.boundEntity = boundEntity;
      }

      @Override
      protected void write(FriendlyByteBuf buf) {
         buf.writeByte(1);
         super.write(buf);
         buf.writeVarInt(this.boundEntity.getId());
      }

      public LivingEntity getBoundEntity() {
         return this.boundEntity;
      }
   }

   public static final class PosSoundHandle extends BoundSoundPlayer.SoundHandle {
      private final Level level;
      private final Vec3 position;

      PosSoundHandle(Level level, Vec3 position, SoundEvent sound, SoundSource category, float volume, float pitch, Collection<? extends Player> listeners) {
         super(sound, category, volume, pitch, listeners);
         this.level = level;
         this.position = position;
      }

      @Override
      protected void write(FriendlyByteBuf buf) {
         buf.writeByte(2);
         super.write(buf);
         buf.writeDouble(this.position.x);
         buf.writeDouble(this.position.y);
         buf.writeDouble(this.position.z);
      }

      public Level getLevel() {
         return this.level;
      }

      public Vec3 getPosition() {
         return this.position;
      }
   }

   public static sealed class SoundHandle permits BoundSoundPlayer.EntitySoundHandle, BoundSoundPlayer.PosSoundHandle {
      private static final Object $LOCK = new Object[0];
      public static final byte TYPE_STOP = 0;
      public static final byte TYPE_ENTITY = 1;
      public static final byte TYPE_POSITION = 2;
      private static long nextId = 1L;
      private final long id = getNextId();
      private final SoundEvent sound;
      private final SoundSource category;
      private final float volume;
      private final float pitch;
      private final Set<Player> listeners;

      protected SoundHandle(SoundEvent sound, SoundSource category, float volume, float pitch, Collection<? extends Player> listeners) {
         this.sound = sound;
         this.category = category;
         this.volume = volume;
         this.pitch = pitch;
         Set<Player> set = Collections.newSetFromMap(new WeakHashMap<>());
         set.addAll(listeners);
         this.listeners = Collections.unmodifiableSet(set);
      }

      private static long getNextId() {
         synchronized ($LOCK) {
            return nextId++;
         }
      }

      protected void write(FriendlyByteBuf buf) {
         buf.writeVarLong(this.id);
         ResourceKey<SoundEvent> soundKey = ResourceKey.create(Registries.SOUND_EVENT, this.sound.getLocation());
         buf.writeResourceKey(soundKey);
         buf.writeEnum(this.category);
         buf.writeFloat(this.volume);
         buf.writeFloat(this.pitch);
      }

      private void play() {
         FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
         this.write(buf);
         this.sendToListeners(buf);
      }

      public void stop() {
         FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
         buf.writeByte(0);
         buf.writeVarLong(this.id);
         this.sendToListeners(buf);
      }

      private void sendToListeners(FriendlyByteBuf packet) {
         List<ServerPlayer> serverListeners = this.listeners.stream().filter(p -> p instanceof ServerPlayer).map(p -> (ServerPlayer)p).toList();
         NetworkManager.sendToPlayers(serverListeners, JPacketRegistry.S2C_BOUND_SOUND, packet);
      }

      public long getId() {
         return this.id;
      }

      public SoundEvent getSound() {
         return this.sound;
      }

      public SoundSource getCategory() {
         return this.category;
      }

      public float getVolume() {
         return this.volume;
      }

      public float getPitch() {
         return this.pitch;
      }

      public Set<Player> getListeners() {
         return this.listeners;
      }
   }
}
