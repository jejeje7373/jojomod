package net.arna.jcraft.api.attack;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import java.util.Collection;
import java.util.concurrent.Executor;
import net.arna.jcraft.api.IAttackerType;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public interface MoveSet<A extends IAttacker<? extends A, S>, S extends Enum<S>> {
   IAttackerType getType();

   ResourceLocation getTypeId();

   <T> DataResult<Pair<MoveMap<A, S>, T>> load(DynamicOps<T> var1, T var2, @Nullable Executor var3);

   <T> MoveMap<A, S> load(DynamicOps<? super T> var1, Collection<Pair<ResourceLocation, T>> var2, @Nullable Executor var3);

   MoveMap<A, S> save();

   <T> DataResult<T> write(DynamicOps<T> var1);

   <T> DataResult<T> writeModified(DynamicOps<T> var1);

   void registerListener(MoveSet.ReloadListener<A, S> var1);

   String getName();

   Class<S> getStateClass();

   Codec<MoveMap<A, S>> getCodec();

   MoveMap<A, S> getMoveMap();

   public interface ReloadListener<A extends IAttacker<? extends A, S>, S extends Enum<S>> {
      void onMoveSetReload(MoveSet<A, S> var1);
   }
}
