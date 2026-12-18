package com.blockclover.registry;

import com.blockclover.combat.MimosaPlantTarget;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.relic.spell.GreatTreeEntity;
import com.blockclover.relic.spell.MirrorMasqueradeCopyEntity;
import com.blockclover.relic.spell.SteelBulwarkPlate;
import java.util.function.Supplier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredRegister.Entities;

public final class CloverEntities {
   public static final Entities ENTITY_TYPES = DeferredRegister.createEntities("blockclover");
   public static final Supplier<EntityType<MimosaPlantTarget>> MIMOSA_PLANT = ENTITY_TYPES.registerEntityType(
      "mimosa_plant", MimosaPlantTarget::new, MobCategory.MISC, b -> b.sized(1.0F, 1.8F).clientTrackingRange(6).noSave().noSummon().noLootTable()
   );
   public static final Supplier<EntityType<RewardChestEntity>> REWARD_CHEST = ENTITY_TYPES.registerEntityType(
      "reward_chest",
      RewardChestEntity::new,
      MobCategory.MISC,
      b -> b.sized(1.0F, 0.85F).clientTrackingRange(6).updateInterval(20).setShouldReceiveVelocityUpdates(false).noSave().noSummon().noLootTable()
   );
   public static final Supplier<EntityType<SteelBulwarkPlate>> STEEL_BULWARK_PLATE = ENTITY_TYPES.registerEntityType(
      "steel_bulwark_plate",
      SteelBulwarkPlate::new,
      MobCategory.MISC,
      b -> b.sized(1.0F, 1.0F).clientTrackingRange(8).updateInterval(20).setShouldReceiveVelocityUpdates(false).noSave().noSummon().noLootTable()
   );
   public static final Supplier<EntityType<MirrorMasqueradeCopyEntity>> MIRROR_MASQUERADE_COPY = ENTITY_TYPES.registerEntityType(
      "mirror_masquerade_copy",
      MirrorMasqueradeCopyEntity::new,
      MobCategory.MISC,
      b -> b.sized(0.6F, 1.8F).clientTrackingRange(8).updateInterval(1).setShouldReceiveVelocityUpdates(false).noSave().noSummon().noLootTable()
   );
   public static final Supplier<EntityType<GreatTreeEntity>> GREAT_TREE = ENTITY_TYPES.registerEntityType(
      "great_tree_sanctuary",
      GreatTreeEntity::new,
      MobCategory.MISC,
      b -> b.sized(1.0F, 1.0F).clientTrackingRange(10).updateInterval(20).setShouldReceiveVelocityUpdates(false).noSave().noSummon().noLootTable()
   );

   private CloverEntities() {
   }
}
