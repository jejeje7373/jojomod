package net.arna.jcraft.mixin;

import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.List;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin({StructureTemplatePool.class})
public interface StructureTemplatePoolAccessor {
   @Accessor("templates")
   ObjectArrayList<StructurePoolElement> jcraft$getTemplates();

   @Accessor("rawTemplates")
   List<Pair<StructurePoolElement, Integer>> jcraft$getRawTemplates();

   @Accessor("rawTemplates")
   void jcraft$setRawTemplates(List<Pair<StructurePoolElement, Integer>> var1);
}
