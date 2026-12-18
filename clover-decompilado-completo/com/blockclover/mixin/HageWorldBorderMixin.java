package com.blockclover.mixin;

import com.blockclover.worldgen.HageWorld;
import com.blockclover.worldgen.rules.HageBorder;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({WorldBorder.class})
public abstract class HageWorldBorderMixin implements HageBorder {
   @Unique
   private boolean blockclover$hage;
   @Unique
   private static final VoxelShape blockclover$outside = Shapes.join(
      Shapes.INFINITY, Shapes.box(-10226.0, Double.NEGATIVE_INFINITY, -9376.0, 7204.0, Double.POSITIVE_INFINITY, 12223.0), BooleanOp.ONLY_FIRST
   );

   @Shadow
   public abstract double getSize();

   @Shadow
   public abstract double getCenterX();

   @Shadow
   public abstract double getCenterZ();

   @Override
   public void blockclover$enableHageBounds() {
      this.blockclover$hage = true;
   }

   @Unique
   private boolean blockclover$usesBakedBorder() {
      return this.blockclover$hage && this.getSize() == HageWorld.BORDER_SIZE && this.getCenterX() == -1511.0 && this.getCenterZ() == 1423.5;
   }

   @ModifyReturnValue(
      method = {"getMinX(F)D"},
      at = {@At("RETURN")}
   )
   private double blockclover$west(double west) {
      return this.blockclover$usesBakedBorder() ? -10226.0 : west;
   }

   @ModifyReturnValue(
      method = {"getMaxX(F)D"},
      at = {@At("RETURN")}
   )
   private double blockclover$east(double east) {
      return this.blockclover$usesBakedBorder() ? 7204.0 : east;
   }

   @ModifyReturnValue(
      method = {"getMinZ(F)D"},
      at = {@At("RETURN")}
   )
   private double blockclover$north(double north) {
      return this.blockclover$usesBakedBorder() ? -9376.0 : north;
   }

   @ModifyReturnValue(
      method = {"getMaxZ(F)D"},
      at = {@At("RETURN")}
   )
   private double blockclover$south(double south) {
      return this.blockclover$usesBakedBorder() ? 12223.0 : south;
   }

   @ModifyReturnValue(
      method = {"getCollisionShape"},
      at = {@At("RETURN")}
   )
   private VoxelShape blockclover$collision(VoxelShape shape) {
      return this.blockclover$usesBakedBorder() ? blockclover$outside : shape;
   }
}
