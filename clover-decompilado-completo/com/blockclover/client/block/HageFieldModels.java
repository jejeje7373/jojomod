package com.blockclover.client.block;

import com.blockclover.registry.CloverFieldCropBlock;
import com.blockclover.worldgen.HageWorld;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.ModelEvent.ModifyBakingResult;
import net.neoforged.neoforge.client.model.DelegateBlockStateModel;
import net.neoforged.neoforge.common.NeoForge;

public final class HageFieldModels {
   private static volatile HageFieldModels.View view;
   private static volatile HageFieldModels.QaMode qaMode = HageFieldModels.QaMode.NORMAL;
   private static final LongAdder meshedCrops = new LongAdder();
   private static final LongAdder dirtiedSections = new LongAdder();

   private HageFieldModels() {
   }

   public static void register(IEventBus bus) {
      bus.addListener(ModifyBakingResult.class, HageFieldModels::bake);
      NeoForge.EVENT_BUS.addListener(Post.class, event -> update());
   }

   private static void bake(ModifyBakingResult event) {
      Map<BlockState, BlockStateModel> models = event.getBakingResult().blockStateModels();
      IdentityHashMap<BlockState, BlockStateModel> detailed = new IdentityHashMap<>();
      models.forEach((state, model) -> {
         if (state.getBlock() instanceof CloverFieldCropBlock && (Boolean)state.getValue(CloverFieldCropBlock.DETAIL)) {
            detailed.put((BlockState)state.setValue(CloverFieldCropBlock.DETAIL, false), model);
         }
      });
      detailed.forEach((state, close) -> models.put(state, new DelegateBlockStateModel(models.get(state)) {
         public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState statex, RandomSource random, List<BlockStateModelPart> parts) {
            HageFieldModels.View current = HageFieldModels.view;
            BlockStateModel selected = this.delegate;
            HageFieldModels.QaMode mode = HageFieldModels.qaMode;
            HageFieldModels.meshedCrops.increment();
            if (mode != HageFieldModels.QaMode.NONE) {
               if (current != null && level != BlockAndTintGetter.EMPTY) {
                  current.cropSections().add(SectionPos.asLong(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4));
                  double seed = pos.getX() * 0.7548777 + pos.getZ() * 0.5698403;
                  double radius = 6.0 + 4.0 * (seed - Math.floor(seed));
                  if (mode == HageFieldModels.QaMode.NORMAL && current.eye().distSqr(pos) <= radius * radius) {
                     selected = close;
                  }
               }

               selected.collectParts(level, pos, statex, random, parts);
            }
         }
      }));
   }

   private static void update() {
      Minecraft mc = Minecraft.getInstance();
      Entity camera = mc.getCameraEntity();
      if (mc.level != null && mc.level.dimension() == HageWorld.LEVEL && camera != null) {
         BlockPos pos = BlockPos.containing(camera.getEyePosition());
         BlockPos eye = new BlockPos((pos.getX() & -4) + 2, (pos.getY() & -4) + 2, (pos.getZ() & -4) + 2);
         HageFieldModels.View old = view;
         if (old == null || old.level() != mc.level || !old.eye().equals(eye)) {
            boolean sameLevel = old != null && old.level() == mc.level;
            HageFieldModels.View next = new HageFieldModels.View(mc.level, eye, (Set<Long>)(sameLevel ? old.cropSections() : ConcurrentHashMap.newKeySet()));
            view = next;
            if (qaMode == HageFieldModels.QaMode.NORMAL) {
               if (sameLevel) {
                  dirtyNear(next, old.eye(), null);
               }

               dirtyNear(next, eye, sameLevel ? old.eye() : null);
            }
         }
      } else {
         view = null;
      }
   }

   private static void dirtyNear(HageFieldModels.View view, BlockPos eye, BlockPos already) {
      for (int x = eye.getX() - 10 >> 4; x <= eye.getX() + 10 >> 4; x++) {
         for (int y = eye.getY() - 10 >> 4; y <= eye.getY() + 10 >> 4; y++) {
            for (int z = eye.getZ() - 10 >> 4; z <= eye.getZ() + 10 >> 4; z++) {
               if ((
                     already == null
                        || x < already.getX() - 10 >> 4
                        || x > already.getX() + 10 >> 4
                        || y < already.getY() - 10 >> 4
                        || y > already.getY() + 10 >> 4
                        || z < already.getZ() - 10 >> 4
                        || z > already.getZ() + 10 >> 4
                  )
                  && view.cropSections().contains(SectionPos.asLong(x, y, z))) {
                  dirty(view, x, y, z);
               }
            }
         }
      }
   }

   private static void dirty(HageFieldModels.View view, int x, int y, int z) {
      dirtiedSections.increment();
      view.level().setSectionRangeDirty(x, y, z, x, y, z);
   }

   public static void qaMode(HageFieldModels.QaMode mode) {
      qaMode = mode;
      HageFieldModels.View current = view;
      if (current != null) {
         for (long key : current.cropSections()) {
            current.level()
               .setSectionRangeDirty(SectionPos.x(key), SectionPos.y(key), SectionPos.z(key), SectionPos.x(key), SectionPos.y(key), SectionPos.z(key));
         }
      }
   }

   public static long qaMeshedCrops() {
      return meshedCrops.sum();
   }

   public static long qaDirtiedSections() {
      return dirtiedSections.sum();
   }

   public static enum QaMode {
      NORMAL,
      FAR,
      NONE;
   }

   private record View(ClientLevel level, BlockPos eye, Set<Long> cropSections) {
   }
}
