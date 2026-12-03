package net.arna.jcraft.common.minigame.card.texasholdem;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.NonNull;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityLookup;

public final class TexasHoldEm {
   private static final EntityLookup<LivingEntity> ENTITY_LOOKUP = new EntityLookup();
   private final Set<LivingEntity> players;
   private final Set<String> playersUuid = new HashSet<>();
   private Engine engine;

   public TexasHoldEm() {
      this.players = new HashSet<>();
   }

   public TexasHoldEm(@NonNull Set<LivingEntity> players) {
      if (players == null) {
         throw new NullPointerException("players is marked non-null but is null");
      } else {
         this.players = new HashSet<>(players);
         this.engine = new Engine(players.size());
         Level world = this.players.iterator().next().level();

         for (LivingEntity entity : this.players) {
            if (!entity.level().equals(world)) {
               throw new IllegalStateException(String.format("All players must belong to the same world, but %s doesn't!", entity));
            }
         }

         for (LivingEntity player : players) {
            this.playersUuid.add(player.getStringUUID());
         }
      }
   }

   public Set<String> getPlayersUuid() {
      return this.playersUuid;
   }

   public boolean reloadPlayers(@NonNull Level world) {
      if (world == null) {
         throw new NullPointerException("world is marked non-null but is null");
      } else if (!this.players.isEmpty()) {
         return false;
      } else {
         for (String playerUuid : this.playersUuid) {
            LivingEntity player = (LivingEntity)ENTITY_LOOKUP.getEntity(UUID.fromString(playerUuid));
            if (player == null) {
               this.players.clear();
               return false;
            }

            this.players.add(player);
         }

         return true;
      }
   }

   public void readFromNbt(CompoundTag tag) {
      this.players.clear();
      this.playersUuid.clear();

      for (Tag playerTag : tag.getList("players", 8)) {
         this.playersUuid.add(((StringTag)playerTag).getAsString());
      }

      CompoundTag engineTag = tag.getCompound("game");
      this.engine = new Engine(this.playersUuid.size());
      this.engine.readFromNbt(engineTag);
   }

   public void writeToNbt(CompoundTag tag) {
      ListTag playersTag = new ListTag();

      for (LivingEntity player : this.players) {
         playersTag.add(StringTag.valueOf(player.getStringUUID()));
      }

      tag.put("players", playersTag);
      CompoundTag engineTag = new CompoundTag();
      this.engine.writeToNbt(engineTag);
      tag.put("game", engineTag);
   }
}
