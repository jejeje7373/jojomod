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
   private static final String KEY_RACE_START_DONE = "race_start_done";
   private static final String KEY_VILLAGE_ARRIVAL_DONE = "village_arrival_done";
   private static final String KEY_GYRO_MEET_DONE = "gyro_meet_done";
   private static final String KEY_SILAS_BETRAYAL_DONE = "silas_betrayal_done";
   private static final String KEY_START_VILLAGE_DISCOVERY_DONE = "start_village_discovery_done";
   private static final String KEY_TUSK_ACT1_EVO_DONE = "tusk_act1_evo_done";
   private static final String KEY_TUSK_ACT2_EVO_DONE = "tusk_act2_evo_done";
   private static final String KEY_TUSK_ACT3_EVO_DONE = "tusk_act3_evo_done";
   private static final String KEY_RACE_FINISH_DONE = "race_finish_done";

   private boolean scene1GlobalDone;
   private boolean scene2GlobalDone;
   private boolean raceStartGlobalDone;
   private boolean villageArrivalGlobalDone;
   private boolean gyroMeetGlobalDone;
   private boolean silasBetrayalGlobalDone;
   private boolean startVillageDiscoveryGlobalDone;
   private boolean tuskAct1EvoGlobalDone;
   private boolean tuskAct2EvoGlobalDone;
   private boolean tuskAct3EvoGlobalDone;
   private boolean raceFinishGlobalDone;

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
      data.raceStartGlobalDone = tag.getBoolean(KEY_RACE_START_DONE);
      data.villageArrivalGlobalDone = tag.getBoolean(KEY_VILLAGE_ARRIVAL_DONE);
      data.gyroMeetGlobalDone = tag.getBoolean(KEY_GYRO_MEET_DONE);
      data.silasBetrayalGlobalDone = tag.getBoolean(KEY_SILAS_BETRAYAL_DONE);
      data.startVillageDiscoveryGlobalDone = tag.getBoolean(KEY_START_VILLAGE_DISCOVERY_DONE);
      data.tuskAct1EvoGlobalDone = tag.getBoolean(KEY_TUSK_ACT1_EVO_DONE);
      data.tuskAct2EvoGlobalDone = tag.getBoolean(KEY_TUSK_ACT2_EVO_DONE);
      data.tuskAct3EvoGlobalDone = tag.getBoolean(KEY_TUSK_ACT3_EVO_DONE);
      data.raceFinishGlobalDone = tag.getBoolean(KEY_RACE_FINISH_DONE);
      return data;
   }

   @Override
   public CompoundTag save(CompoundTag tag) {
      tag.putBoolean(KEY_SCENE1_DONE, this.scene1GlobalDone);
      tag.putBoolean(KEY_SCENE2_DONE, this.scene2GlobalDone);
      tag.putBoolean(KEY_RACE_START_DONE, this.raceStartGlobalDone);
      tag.putBoolean(KEY_VILLAGE_ARRIVAL_DONE, this.villageArrivalGlobalDone);
      tag.putBoolean(KEY_GYRO_MEET_DONE, this.gyroMeetGlobalDone);
      tag.putBoolean(KEY_SILAS_BETRAYAL_DONE, this.silasBetrayalGlobalDone);
      tag.putBoolean(KEY_START_VILLAGE_DISCOVERY_DONE, this.startVillageDiscoveryGlobalDone);
      tag.putBoolean(KEY_TUSK_ACT1_EVO_DONE, this.tuskAct1EvoGlobalDone);
      tag.putBoolean(KEY_TUSK_ACT2_EVO_DONE, this.tuskAct2EvoGlobalDone);
      tag.putBoolean(KEY_TUSK_ACT3_EVO_DONE, this.tuskAct3EvoGlobalDone);
      tag.putBoolean(KEY_RACE_FINISH_DONE, this.raceFinishGlobalDone);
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

   public boolean isRaceStartGlobalDone() {
      return this.raceStartGlobalDone;
   }

   public void setRaceStartGlobalDone(boolean done) {
      if (this.raceStartGlobalDone != done) {
         this.raceStartGlobalDone = done;
         this.setDirty();
      }
   }

   public boolean isVillageArrivalGlobalDone() {
      return this.villageArrivalGlobalDone;
   }

   public void setVillageArrivalGlobalDone(boolean done) {
      if (this.villageArrivalGlobalDone != done) {
         this.villageArrivalGlobalDone = done;
         this.setDirty();
      }
   }

   public boolean isGyroMeetGlobalDone() {
      return this.gyroMeetGlobalDone;
   }

   public void setGyroMeetGlobalDone(boolean done) {
      if (this.gyroMeetGlobalDone != done) {
         this.gyroMeetGlobalDone = done;
         this.setDirty();
      }
   }

   public boolean isSilasBetrayalGlobalDone() {
      return this.silasBetrayalGlobalDone;
   }

   public void setSilasBetrayalGlobalDone(boolean done) {
      if (this.silasBetrayalGlobalDone != done) {
         this.silasBetrayalGlobalDone = done;
         this.setDirty();
      }
   }

   public boolean isStartVillageDiscoveryGlobalDone() {
      return this.startVillageDiscoveryGlobalDone;
   }

   public void setStartVillageDiscoveryGlobalDone(boolean done) {
      if (this.startVillageDiscoveryGlobalDone != done) {
         this.startVillageDiscoveryGlobalDone = done;
         this.setDirty();
      }
   }

   public boolean isTuskAct1EvoGlobalDone() {
      return this.tuskAct1EvoGlobalDone;
   }

   public void setTuskAct1EvoGlobalDone(boolean done) {
      if (this.tuskAct1EvoGlobalDone != done) {
         this.tuskAct1EvoGlobalDone = done;
         this.setDirty();
      }
   }

   public boolean isTuskAct2EvoGlobalDone() {
      return this.tuskAct2EvoGlobalDone;
   }

   public void setTuskAct2EvoGlobalDone(boolean done) {
      if (this.tuskAct2EvoGlobalDone != done) {
         this.tuskAct2EvoGlobalDone = done;
         this.setDirty();
      }
   }

   public boolean isTuskAct3EvoGlobalDone() {
      return this.tuskAct3EvoGlobalDone;
   }

   public void setTuskAct3EvoGlobalDone(boolean done) {
      if (this.tuskAct3EvoGlobalDone != done) {
         this.tuskAct3EvoGlobalDone = done;
         this.setDirty();
      }
   }

   public boolean isRaceFinishGlobalDone() {
      return this.raceFinishGlobalDone;
   }

   public void setRaceFinishGlobalDone(boolean done) {
      if (this.raceFinishGlobalDone != done) {
         this.raceFinishGlobalDone = done;
         this.setDirty();
      }
   }
}
