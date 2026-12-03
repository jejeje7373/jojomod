package com.jojo.mod.cinematic;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Persistencia global por mundo para controlar si cada cinemática de la carrera
 * ya se ejecuto cuando {@link RaceCinematicConfig#GLOBAL_ONCE_PER_WORLD} es true.
 */
public final class RaceCinematicSavedData extends SavedData {
   private static final String DATA_NAME = "jojo_race_cinematics";
   private static final String KEY_SCENE1_DONE = "scene1_done";
   private static final String KEY_SCENE2_DONE = "scene2_done";

   private boolean scene1GlobalDone;
   private boolean scene2GlobalDone;

   public RaceCinematicSavedData() {
   }

   public static RaceCinematicSavedData get(ServerLevel level) {
      ServerLevel overworld = level.getServer().overworld();
      return overworld.getDataStorage().computeIfAbsent(RaceCinematicSavedData::load, RaceCinematicSavedData::new, DATA_NAME);
   }

   private static RaceCinematicSavedData load(CompoundTag tag) {
      RaceCinematicSavedData data = new RaceCinematicSavedData();
      data.scene1GlobalDone = tag.getBoolean(KEY_SCENE1_DONE);
      data.scene2GlobalDone = tag.getBoolean(KEY_SCENE2_DONE);
      return data;
   }

   @Override
   public CompoundTag save(CompoundTag tag) {
      tag.putBoolean(KEY_SCENE1_DONE, this.scene1GlobalDone);
      tag.putBoolean(KEY_SCENE2_DONE, this.scene2GlobalDone);
      return tag;
   }

   public boolean isScene1GlobalDone() {
      return this.scene1GlobalDone;
   }

   public void setScene1GlobalDone(boolean done) {
      if (this.scene1GlobalDone != done) {
         this.scene1GlobalDone = done;
         this.setDirty();
      }
   }

   public boolean isScene2GlobalDone() {
      return this.scene2GlobalDone;
   }

   public void setScene2GlobalDone(boolean done) {
      if (this.scene2GlobalDone != done) {
         this.scene2GlobalDone = done;
         this.setDirty();
      }
   }
}
