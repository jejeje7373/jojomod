package com.blockclover.mixin;

import com.blockclover.encounter.FightGhostIndex;
import com.blockclover.encounter.FightVisibility;
import com.blockclover.party.Parties;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin({ServerPlayer.class})
abstract class FightMemberFieldsMixin implements FightVisibility.MemberFields, FightGhostIndex.Holder {
   @Unique
   @Nullable
   private UUID blockclover$rosterBitId;
   @Unique
   private long blockclover$bit;
   @Unique
   @Nullable
   private FightGhostIndex blockclover$ghostIndex;
   @Unique
   @Nullable
   private UUID blockclover$partyId;
   @Unique
   private boolean blockclover$partyKnown;
   @Unique
   @Nullable
   private Entity blockclover$boss;
   @Unique
   @Nullable
   private FightVisibility.Audience blockclover$fightAudience;
   @Unique
   @Nullable
   private Set<Entity> blockclover$overlapping;
   @Unique
   private boolean blockclover$cooking;
   @Unique
   private boolean blockclover$scene;

   @Override
   public long blockclover$rosterBit(UUID currentId) {
      if (this.blockclover$rosterBitId != currentId) {
         this.blockclover$rosterBitId = currentId;
         this.blockclover$bit = FightVisibility.Audience.bit(currentId);
      }

      return this.blockclover$bit;
   }

   @Nullable
   @Override
   public FightGhostIndex blockclover$ghostIndex() {
      return this.blockclover$ghostIndex;
   }

   @Override
   public FightGhostIndex blockclover$ensureGhostIndex() {
      if (this.blockclover$ghostIndex == null) {
         this.blockclover$ghostIndex = new FightGhostIndex();
      }

      return this.blockclover$ghostIndex;
   }

   @Nullable
   @Override
   public UUID blockclover$party(ServerPlayer player) {
      if (!this.blockclover$partyKnown) {
         this.blockclover$setParty(Parties.partyId(player).orElse(null));
      }

      return this.blockclover$partyId;
   }

   @Override
   public void blockclover$setParty(@Nullable UUID party) {
      this.blockclover$partyId = party;
      this.blockclover$partyKnown = true;
   }

   @Override
   public boolean blockclover$cooking() {
      return this.blockclover$cooking;
   }

   @Override
   public void blockclover$setCooking(boolean cooking) {
      this.blockclover$cooking = cooking;
   }

   @Override
   public boolean blockclover$scene() {
      return this.blockclover$scene;
   }

   @Override
   public void blockclover$setScene(boolean scene) {
      this.blockclover$scene = scene;
   }

   @Nullable
   @Override
   public Entity blockclover$admittedBoss() {
      return this.blockclover$boss;
   }

   @Nullable
   @Override
   public FightVisibility.Audience blockclover$audience() {
      return this.blockclover$fightAudience;
   }

   @Nullable
   @Override
   public Set<Entity> blockclover$overlappingBosses() {
      return this.blockclover$overlapping;
   }

   @Override
   public void blockclover$setAdmission(@Nullable Entity boss, @Nullable FightVisibility.Audience audience, @Nullable Set<Entity> overlapping) {
      this.blockclover$boss = boss;
      this.blockclover$fightAudience = audience;
      this.blockclover$overlapping = overlapping;
   }
}
