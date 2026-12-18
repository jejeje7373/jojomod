package com.blockclover.mixin;

import com.blockclover.combat.MimosaPlantTarget;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({AbstractArrow.class})
abstract class MimosaArrowContactMixin {
   @WrapOperation(
      method = {"stepMoveAndHit"},
      at = {@At(
         value = "INVOKE",
         target = "Ljava/util/ArrayList;sort(Ljava/util/Comparator;)V"
      )}
   )
   private void blockclover$plantContact(ArrayList<EntityHitResult> contacts, Comparator<? super EntityHitResult> vanilla, Operation<Void> original) {
      AbstractArrow arrow = (AbstractArrow)this;
      original.call(new Object[]{contacts, MimosaPlantTarget.arrowOrder(arrow, contacts, vanilla)});
   }
}
