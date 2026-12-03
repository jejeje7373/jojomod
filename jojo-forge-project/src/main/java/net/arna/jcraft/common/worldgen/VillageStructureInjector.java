package net.arna.jcraft.common.worldgen;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.List;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.mixin.StructureTemplatePoolAccessor;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool.Projection;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;

public final class VillageStructureInjector {
   private static final int BOXING_ARENA_WEIGHT = 1;
   private static final ResourceLocation BOXING_ARENA_LOCATION = JCraft.id("boxing_arena/boxing_arena");
   private static final List<String> VILLAGE_TYPES = List.of("plains", "desert", "savanna", "snowy", "taiga");

   private VillageStructureInjector() {
   }

   public static void onServerBeforeStart(MinecraftServer server) {
      Registry<StructureTemplatePool> poolRegistry = (Registry<StructureTemplatePool>)server.registryAccess().registry(Registries.TEMPLATE_POOL).orElse(null);
      if (poolRegistry == null) {
         JCraft.LOGGER.warn("[VillageStructureInjector] Template pool registry not available - boxing arena will not generate in villages.");
      } else {
         Registry<StructureProcessorList> processorRegistry = (Registry<StructureProcessorList>)server.registryAccess().registry(Registries.PROCESSOR_LIST).orElse(null);
         if (processorRegistry == null) {
            JCraft.LOGGER.warn("[VillageStructureInjector] Processor list registry not available - boxing arena will not generate in villages.");
         } else {
            Holder<StructureProcessorList> emptyProcessors = processorRegistry.getHolderOrThrow(
               ResourceKey.create(Registries.PROCESSOR_LIST, new ResourceLocation("minecraft", "empty"))
            );
            StructurePoolElement element = (StructurePoolElement)StructurePoolElement.single(BOXING_ARENA_LOCATION.toString(), emptyProcessors)
               .apply(Projection.RIGID);
            int injected = 0;

            for (String type : VILLAGE_TYPES) {
               ResourceLocation poolLocation = new ResourceLocation("minecraft", "village/" + type + "/houses");
               StructureTemplatePool pool = (StructureTemplatePool)poolRegistry.get(poolLocation);
               if (pool == null) {
                  JCraft.LOGGER.warn("[VillageStructureInjector] Missing village pool: {}", poolLocation);
               } else {
                  inject(pool, element, 1);
                  injected++;
               }
            }

            JCraft.LOGGER.info("[VillageStructureInjector] Boxing arena injected into {} village pool(s).", injected);
         }
      }
   }

   private static void inject(StructureTemplatePool pool, StructurePoolElement element, int weight) {
      StructureTemplatePoolAccessor accessor = (StructureTemplatePoolAccessor)pool;
      List<StructurePoolElement> templates = accessor.jcraft$getTemplates();

      for (int i = 0; i < weight; i++) {
         templates.add(element);
      }

      ArrayList<Pair<StructurePoolElement, Integer>> rawTemplates = new ArrayList<>(accessor.jcraft$getRawTemplates());
      rawTemplates.add(Pair.of(element, weight));
      accessor.jcraft$setRawTemplates(rawTemplates);
   }
}
