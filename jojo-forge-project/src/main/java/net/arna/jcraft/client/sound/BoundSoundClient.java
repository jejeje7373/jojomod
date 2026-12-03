package net.arna.jcraft.client.sound;

import dev.architectury.event.EventResult;
import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.event.events.common.EntityEvent;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap.Entry;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.common.events.JEntityEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class BoundSoundClient {
   private static final Long2ObjectMap<BoundSoundInstance> playingSounds = new Long2ObjectOpenHashMap();
   private static final Int2ObjectMap<List<BoundSoundInstance>> byEntity = new Int2ObjectOpenHashMap();
   private static final Int2ObjectMap<BoundSoundClient.EntityRemovalCountdown> removedEntities = new Int2ObjectOpenHashMap();
   private static final Int2ObjectMap<List<BoundSoundClient.QueuedEntitySound>> queuedSounds = new Int2ObjectOpenHashMap();

   public static void init() {
      ClientTickEvent.CLIENT_POST.register(BoundSoundClient::tick);
      JEntityEvents.REMOVE.register(BoundSoundClient::onEntityRemoved);
      EntityEvent.ADD.register(BoundSoundClient::onEntityAdded);
   }

   private static void tick(Minecraft client) {
      SoundManager soundManager = client.getSoundManager();
      LongList toRemove = playingSounds.long2ObjectEntrySet()
         .stream()
         .filter(e -> !soundManager.isActive((SoundInstance)e.getValue()))
         .mapToLong(it.unimi.dsi.fastutil.longs.Long2ObjectMap.Entry::getLongKey)
         .collect(LongArrayList::new, LongArrayList::add, LongList::addAll);
      toRemove.forEach(id -> {
         BoundSoundInstance inst = (BoundSoundInstance)playingSounds.remove(id);
         if (inst != null && inst.getBoundEntity() != null && byEntity.containsKey(inst.getBoundEntity().getId())) {
            List<BoundSoundInstance> entitySounds = (List<BoundSoundInstance>)byEntity.get(inst.getBoundEntity().getId());
            entitySounds.remove(inst);
            if (entitySounds.isEmpty()) {
               byEntity.remove(inst.getBoundEntity().getId());
            }
         }
      });
      IntSet entitiesToRemove = new IntOpenHashSet();
      removedEntities.values().forEach(e -> {
         if (e.tick()) {
            List<BoundSoundInstance> sounds = (List<BoundSoundInstance>)byEntity.remove(e.getEntity().getId());
            if (sounds != null) {
               sounds.forEach(soundManager::stop);
            }

            entitiesToRemove.add(e.getEntity().getId());
         }
      });
      entitiesToRemove.forEach(removedEntities::remove);
      if (client.level == null) {
         queuedSounds.clear();
      }

      IntSet queuedEntitiesToRemove = new IntOpenHashSet();
      ObjectIterator var5 = queuedSounds.int2ObjectEntrySet().iterator();

      while (var5.hasNext()) {
         Entry<List<BoundSoundClient.QueuedEntitySound>> entry = (Entry<List<BoundSoundClient.QueuedEntitySound>>)var5.next();
         Entity entity = client.level.getEntity(entry.getIntKey());
         if (entity == null) {
            entry.getValue().removeIf(BoundSoundClient.QueuedEntitySound::tick);
            if (entry.getValue().isEmpty()) {
               queuedEntitiesToRemove.add(entry.getIntKey());
            }
         } else {
            queuedEntitiesToRemove.add(entry.getIntKey());
            if (entity instanceof LivingEntity le) {
               entry.getValue().stream().map(qes -> qes.createInstance(client.level, le)).forEach(inst -> playSound(client, inst));
            }
         }
      }

      queuedEntitiesToRemove.forEach(queuedSounds::remove);
   }

   private static EventResult onEntityAdded(Entity entity, Level level) {
      removedEntities.remove(entity.getId());
      if (entity instanceof LivingEntity le) {
         byEntity.getOrDefault(entity.getId(), Collections.emptyList()).forEach(i -> i.setBoundEntity(le));
      }

      return EventResult.pass();
   }

   private static void onEntityRemoved(Entity entity, RemovalReason reason) {
      if (byEntity.containsKey(entity.getId())) {
         removedEntities.put(entity.getId(), new BoundSoundClient.EntityRemovalCountdown(entity, 4));
      }
   }

   public static boolean isPendingRemoval(Entity entity) {
      return removedEntities.containsKey(entity.getId());
   }

   private static void stopBoundSound(long id) {
      SoundManager soundManager = Minecraft.getInstance().getSoundManager();
      BoundSoundInstance inst = (BoundSoundInstance)playingSounds.remove(id);
      if (inst != null) {
         inst.cancel();
         soundManager.stop(inst);
         LivingEntity entity = inst.getBoundEntity();
         if (entity != null) {
            List<BoundSoundInstance> entitySounds = (List<BoundSoundInstance>)byEntity.getOrDefault(entity.getId(), Collections.emptyList());
            entitySounds.remove(inst);
            if (entitySounds.isEmpty()) {
               byEntity.remove(entity.getId());
            }
         }
      }
   }

   public static void onBoundSoundPacket(Minecraft client, FriendlyByteBuf buf) {
      Level level = client.level;
      if (level != null) {
         byte type = buf.readByte();
         if (type != 0) {
            long id = buf.readVarLong();
            ResourceKey<SoundEvent> soundKey = buf.readResourceKey(BuiltInRegistries.SOUND_EVENT.key());
            SoundEvent sound = (SoundEvent)BuiltInRegistries.SOUND_EVENT.get(soundKey);
            if (sound == null) {
               JCraft.LOGGER.warn("Got bound sound with invalid sound: {}.", soundKey.location());
            } else {
               SoundSource category = (SoundSource)buf.readEnum(SoundSource.class);
               float volume = buf.readFloat();
               float pitch = buf.readFloat();

               BoundSoundInstance inst = switch (type) {
                  case 1 -> {
                     int entityId = buf.readVarInt();
                     if (level.getEntity(entityId) instanceof LivingEntity le) {
                        yield new BoundSoundInstance(id, le, sound, category, volume, pitch);
                     } else {
                        BoundSoundClient.QueuedEntitySound qes = new BoundSoundClient.QueuedEntitySound(id, sound, category, volume, pitch, entityId);
                        ((List)queuedSounds.computeIfAbsent(entityId, k -> new ArrayList())).add(qes);
                        yield null;
                     }
                  }
                  case 2 -> {
                     Vec3 position = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
                     yield new BoundSoundInstance(id, position, sound, category, volume, pitch);
                  }
                  default -> {
                     JCraft.LOGGER.warn("Got bound sound with invalid type: {}.", type);
                     yield null;
                  }
               };
               if (inst != null) {
                  playSound(client, inst);
               }
            }
         } else {
            LongSet toCancel = new LongOpenHashSet();

            while (buf.readableBytes() > 0) {
               toCancel.add(buf.readVarLong());
            }

            client.execute(() -> toCancel.forEach(BoundSoundClient::stopBoundSound));
         }
      }
   }

   private static void playSound(Minecraft client, BoundSoundInstance inst) {
      playingSounds.put(inst.getId(), inst);
      if (inst.getBoundEntity() != null) {
         ((List)byEntity.computeIfAbsent(inst.getBoundEntity().getId(), e -> new ArrayList())).add(inst);
      }

      client.execute(() -> client.getSoundManager().queueTickingSound(inst));
   }

   private static class EntityRemovalCountdown {
      private final Entity entity;
      private int ticks;

      public EntityRemovalCountdown(Entity entity, int ticks) {
         this.entity = entity;
         this.ticks = ticks;
      }

      public boolean tick() {
         return this.ticks-- == 0;
      }

      public Entity getEntity() {
         return this.entity;
      }
   }

   private static class QueuedEntitySound {
      private final long id;
      private final SoundEvent sound;
      private final SoundSource category;
      private final float volume;
      private final float pitch;
      private final int entityId;
      private int ticksLeft = 20;

      public boolean tick() {
         return this.ticksLeft-- > 0;
      }

      public BoundSoundInstance createInstance(ClientLevel level, LivingEntity entity) {
         return new BoundSoundInstance(this.id, entity, this.sound, this.category, this.volume, this.pitch);
      }

      public QueuedEntitySound(long id, SoundEvent sound, SoundSource category, float volume, float pitch, int entityId) {
         this.id = id;
         this.sound = sound;
         this.category = category;
         this.volume = volume;
         this.pitch = pitch;
         this.entityId = entityId;
      }
   }
}
