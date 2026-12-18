package com.blockclover.client.combat;

import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.combat.WorldInteractRules;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.mixin.TrapDoorBlockAccessor;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestView;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.registry.CloverTreasuryScrollBlock;
import com.blockclover.registry.CloverWideDoorBlock;
import com.blockclover.worldgen.HageWorld;
import com.blockclover.worldgen.KikkaMarketBrick;
import com.blockclover.worldgen.rules.HageRuleEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CartographyTableBlock;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.DaylightDetectorBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.LoomBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.SmithingTableBlock;
import net.minecraft.world.level.block.StonecutterBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.HitResult.Type;
import org.jspecify.annotations.Nullable;

public final class ClientWorldInteract {
   private ClientWorldInteract() {
   }

   public static boolean claimsUse(Minecraft mc) {
      return mc.player != null && mc.level != null && !mc.player.isSpectator() && mc.gui.screen() == null
         ? WorldInteractRules.shouldYieldCombatUse(QuestHud.talking(), ClientFarming.claimsUse(mc), isInteractableHit(mc.level, mc.player, mc.hitResult))
         : false;
   }

   public static boolean isInteractableHit(Level level, Player player, @Nullable HitResult hit) {
      if (hit instanceof EntityHitResult entityHit) {
         return isInteractableEntity(level, entityHit.getEntity());
      } else if (hit instanceof BlockHitResult blockHit && blockHit.getType() == Type.BLOCK) {
         BlockPos pos = blockHit.getBlockPos();
         boolean protectedHage = HageRuleEvents.protectedAt(level, pos);
         return !WorldInteractRules.allowsBlockActivation(
               player.isSecondaryUseActive(), player.getMainHandItem().isEmpty(), player.getOffhandItem().isEmpty(), protectedHage
            )
            ? false
            : isInteractableBlock(level, pos);
      } else {
         return false;
      }
   }

   public static boolean isInteractableEntity(Level level, Entity entity) {
      if (!(entity instanceof CloverPerson person)) {
         if (entity instanceof DrillProp prop) {
            return WorldInteractRules.isInteractiveDrillProp(prop.kind().id);
         } else if (entity instanceof RewardChestEntity chest) {
            return !chest.isOpen();
         } else if (entity instanceof CloverBeast beast) {
            return WorldInteractRules.isInteractiveQuestBeast(beast.npcId());
         } else if (entity instanceof AbstractVillager || entity instanceof AbstractBoat || entity instanceof AbstractMinecart) {
            return true;
         } else {
            return !(entity instanceof ItemFrame) && !(entity instanceof ArmorStand) ? false : !HageRuleEvents.protectedAt(level, entity.blockPosition());
         }
      } else {
         return WorldInteractRules.isTalkingNpc(person.isSilent(), person.npcId()) || WorldInteractRules.isTownResident(person.isSilent(), person.npcId());
      }
   }

   public static boolean isInteractableBlock(Level level, BlockPos pos) {
      BlockState state = level.getBlockState(pos);
      if (state.isAir()) {
         return false;
      } else {
         Block block = state.getBlock();
         if (block instanceof DoorBlock door) {
            return door.type().canOpenByHand();
         } else if (block instanceof CloverWideDoorBlock) {
            return true;
         } else if (block instanceof TrapDoorBlock trapDoor) {
            return ((TrapDoorBlockAccessor)trapDoor).blockclover$type().canOpenByHand();
         } else if (!(block instanceof FenceGateBlock)
            && !(block instanceof ButtonBlock)
            && !(block instanceof LeverBlock)
            && !(block instanceof BedBlock)
            && !(block instanceof BellBlock)
            && !(block instanceof NoteBlock)
            && !(block instanceof DaylightDetectorBlock)
            && !(block instanceof ComparatorBlock)
            && !(block instanceof RepeaterBlock)
            && !(block instanceof JukeboxBlock)
            && !(block instanceof CraftingTableBlock)
            && !(block instanceof AnvilBlock)
            && !(block instanceof EnchantingTableBlock)
            && !(block instanceof GrindstoneBlock)
            && !(block instanceof LoomBlock)
            && !(block instanceof CartographyTableBlock)
            && !(block instanceof SmithingTableBlock)
            && !(block instanceof StonecutterBlock)
            && !(block instanceof EnderChestBlock)) {
            boolean protectedHage = HageRuleEvents.protectedAt(level, pos);
            if (block instanceof LecternBlock) {
               return (Boolean)state.getValue(LecternBlock.HAS_BOOK) || !protectedHage;
            } else if (!(block instanceof ChiseledBookShelfBlock) && !(block instanceof CakeBlock) && !(block instanceof SignBlock)) {
               if (block instanceof KikkaMarketBrick brick && brick.isPanel(level, pos)) {
                  return true;
               } else if (block instanceof CloverTreasuryScrollBlock && CloverTreasuryScrollBlock.atStand(level, pos)) {
                  return true;
               } else {
                  Identifier id = BuiltInRegistries.BLOCK.getKey(block);
                  if (WorldInteractRules.isDungeonGateBlock(id.getNamespace(), id.getPath())) {
                     return true;
                  } else if (state.getMenuProvider(level, pos) != null) {
                     return true;
                  } else {
                     if (level.dimension() == HageWorld.LEVEL) {
                        QuestView.TrackerView tracker = QuestClientModel.view().tracker();
                        if (tracker != null && "rubble".equals(tracker.step())) {
                           return true;
                        }
                     }

                     return false;
                  }
               }
            } else {
               return !protectedHage;
            }
         } else {
            return true;
         }
      }
   }
}
