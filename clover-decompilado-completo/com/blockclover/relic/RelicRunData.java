package com.blockclover.relic;

import com.blockclover.BlockClover;
import com.blockclover.admin.AdminEvents;
import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class RelicRunData extends SavedData {
   static final Codec<RelicRunData> CODEC = RelicRuns.CODEC.xmap(RelicRunData::loaded, RelicRunData::runs);
   static final SavedDataType<RelicRunData> TYPE = new SavedDataType(BlockClover.id("relic_runs"), RelicRunData::new, CODEC);
   private RelicRuns runs;
   private List<RelicRun> failedOnLoad = List.of();

   RelicRunData() {
      this.runs = RelicRuns.EMPTY;
   }

   private static RelicRunData loaded(RelicRuns saved) {
      RelicRunData data = new RelicRunData();
      RelicRunRules.Expiry expiry = RelicRunRules.onLoad(saved);
      data.runs = expiry.runs();
      data.failedOnLoad = expiry.failed();
      if (!expiry.failed().isEmpty()) {
         data.setDirty();
      }

      return data;
   }

   public static RelicRunData of(MinecraftServer server) {
      return (RelicRunData)server.overworld().getDataStorage().computeIfAbsent(TYPE);
   }

   public RelicRuns runs() {
      return this.runs;
   }

   public void set(RelicRuns next) {
      if (!next.equals(this.runs)) {
         this.runs = next;
         this.setDirty();
      }
   }

   void set(MinecraftServer server, RelicRuns next) {
      this.set(server, next, Set.of());
   }

   void set(MinecraftServer server, RelicRuns next, Set<UUID> winners) {
      RelicRuns previous = this.runs;
      this.set(next);
      if (previous != this.runs) {
         AdminEvents.dungeons(server, previous, this.runs, winners);
      }
   }

   public List<RelicRun> takeFailedOnLoad() {
      List<RelicRun> out = this.failedOnLoad;
      this.failedOnLoad = List.of();
      return out;
   }
}
