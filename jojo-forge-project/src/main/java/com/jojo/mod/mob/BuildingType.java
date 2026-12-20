package com.jojo.mod.mob;

import javax.annotation.Nullable;

/**
 * Building type for fixed counter/workstation attendants in Wild West villages.
 */
public enum BuildingType {
   SALOON("saloon"),
   SBR_REGISTRATION("sbr_registration"),
   STORE("store"),
   HOTEL("hotel"),
   BANK("bank"),
   JAIL("sheriff"),
   STABLE("stable"),
   SMITHY("smithy");

   private final String stationKey;

   BuildingType(String stationKey) {
      this.stationKey = stationKey;
   }

   public String toStationKey() {
      return this.stationKey;
   }

   @Nullable
   public static BuildingType fromName(@Nullable String name) {
      if (name == null || name.isBlank()) {
         return null;
      }
      String norm = name.trim().toUpperCase();
      for (BuildingType type : values()) {
         if (type.name().equals(norm) || type.stationKey.equalsIgnoreCase(name.trim())) {
            return type;
         }
      }
      return null;
   }
}
