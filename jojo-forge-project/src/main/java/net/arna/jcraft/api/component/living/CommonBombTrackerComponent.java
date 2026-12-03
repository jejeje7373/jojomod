package net.arna.jcraft.api.component.living;

import net.arna.jcraft.api.component.JComponent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public interface CommonBombTrackerComponent extends JComponent {
   CommonBombTrackerComponent.BombData getMainBomb();

   CommonBombTrackerComponent.BombData getBTD();

   public static class BombData {
      public boolean dirty = false;
      public boolean isEntity = false;
      public boolean isBlock = false;
      public boolean isItem = false;
      public Entity bombEntity;
      public BlockPos bombBlock;
      public ItemStack bombItem;
      public int bombEntityID = -1;

      public void reset() {
         this.isEntity = this.isBlock = this.isItem = false;
         this.bombEntity = null;
         this.bombEntityID = -1;
         this.bombBlock = null;
         this.bombItem = null;
         this.dirty = true;
      }

      @Nullable
      public Vec3 getBombPos() {
         if (this.bombEntity == null) {
            this.isEntity = false;
         }

         if (this.isEntity) {
            return this.bombEntity.position();
         } else if (this.isBlock) {
            return Vec3.atLowerCornerOf(this.bombBlock);
         } else {
            return this.isItem && this.bombItem.getEntityRepresentation() != null ? this.bombItem.getEntityRepresentation().position() : null;
         }
      }

      public void setBomb(@Nullable Entity entity) {
         this.isEntity = this.isBlock = this.isItem = false;
         if (entity != null) {
            this.isEntity = true;
            this.bombEntityID = entity.getId();
            this.bombEntity = entity;
         }

         this.dirty = true;
      }

      public void setBomb(BlockPos blockPos) {
         this.isEntity = this.isItem = false;
         this.isBlock = true;
         this.bombBlock = blockPos;
         this.bombEntityID = -1;
         this.dirty = true;
      }

      public void setBomb(@Nullable ItemStack itemStack) {
         this.isEntity = this.isBlock = this.isItem = false;
         if (itemStack != null) {
            this.isItem = true;
            this.bombItem = itemStack;
         }

         this.bombEntityID = -1;
         this.dirty = true;
      }
   }
}
