package net.arna.jcraft.common.util;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;

public class EntityInterest {
   private EntityInterest.ItemInterestType type = EntityInterest.ItemInterestType.NONE;
   private Vec3 attractionPos;
   private Item attractionItem;
   private BlockPos attractionBlockPos;

   public EntityInterest() {
   }

   public EntityInterest(EntityInterest.ItemInterestType type) {
      this();
      this.type = type;
   }

   public static EntityInterest blockAttractionInterest(BlockPos attractionBlockPos) {
      EntityInterest interest = new EntityInterest(EntityInterest.ItemInterestType.BLOCK_ATTRACTION);
      interest.attractionBlockPos = attractionBlockPos;
      return interest;
   }

   public static EntityInterest itemAttractionInterest(Item attractionItem) {
      EntityInterest interest = new EntityInterest(EntityInterest.ItemInterestType.ITEM_ATTRACTION);
      interest.attractionItem = attractionItem;
      return interest;
   }

   public EntityInterest.ItemInterestType getType() {
      return this.type;
   }

   public Vec3 getAttractionPos() {
      return this.attractionPos;
   }

   public Item getAttractionItem() {
      return this.attractionItem;
   }

   public BlockPos getAttractionBlockPos() {
      return this.attractionBlockPos;
   }

   public static enum ItemInterestType {
      NONE,
      BLOCK_ATTRACTION,
      ITEM_ATTRACTION,
      ENTITY_ATTRACTION,
      STAND_USER;
   }
}
