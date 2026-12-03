package net.arna.jcraft.common.attack.core;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.DataResult.PartialResult;
import dev.architectury.registry.registries.RegistrySupplier;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.IAttackerType;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.StateContainerHolder;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

public class MoveSetImpl<A extends IAttacker<? extends A, S>, S extends Enum<S>> implements MoveSet<A, S> {
   private final RegistrySupplier<? extends IAttackerType> type;
   private final String name;
   private final Consumer<MoveMap<A, S>> register;
   private final Class<A> attackerClass;
   private final Class<S> stateClass;
   private final Codec<MoveMap<A, S>> codec;
   private final Codec<MoveMap.Entry<A, S>> entryCodec;
   private final Set<MoveSet.ReloadListener<A, S>> listeners = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
   private final MoveMap<A, S> moveMap = new MoveMapImpl<>();
   private boolean initialized = false;

   public MoveSetImpl(
      @NonNull RegistrySupplier<? extends IAttackerType> type,
      @NonNull String name,
      @NonNull Consumer<MoveMap<A, S>> register,
      Class<A> attackerClass,
      @NonNull Class<S> stateClass
   ) {
      if (type == null) {
         throw new NullPointerException("type is marked non-null but is null");
      } else if (name == null) {
         throw new NullPointerException("name is marked non-null but is null");
      } else if (register == null) {
         throw new NullPointerException("register is marked non-null but is null");
      } else if (stateClass == null) {
         throw new NullPointerException("stateClass is marked non-null but is null");
      } else {
         this.type = type;
         this.name = name;
         this.register = register;
         this.attackerClass = attackerClass;
         this.stateClass = stateClass;
         this.codec = MoveMap.codecFor(stateClass);
         this.entryCodec = MoveMap.Entry.codecFor(stateClass);
         if (attackerClass == null) {
            JCraft.LOGGER.warn("Move set '{}' for attacker {} did not specify an attacker class. This is deprecated behaviour.", name, type.getId());
         }
      }
   }

   @Override
   public IAttackerType getType() {
      return (IAttackerType)this.type.get();
   }

   @Override
   public ResourceLocation getTypeId() {
      return this.type.getId();
   }

   @Override
   public <T> DataResult<Pair<MoveMap<A, S>, T>> load(DynamicOps<T> ops, T t, Executor gameExecutor) {
      DataResult<Pair<MoveMap<A, S>, T>> res = this.codec.decode(ops, t);
      if (res.result().isEmpty()) {
         return res;
      } else {
         this.onLoad((MoveMap<A, S>)((Pair)res.result().get()).getFirst(), gameExecutor);
         return res;
      }
   }

   @Override
   public <T> MoveMap<A, S> load(DynamicOps<? super T> ops, Collection<Pair<ResourceLocation, T>> ts, Executor gameExecutor) {
      List<MoveMap.Entry<A, S>> entries = ts.stream()
         .map(p -> p.mapSecond(t -> this.entryCodec.decode(ops, t).map(Pair::getFirst)))
         .map(
            p -> {
               Optional<MoveMap.Entry<A, S>> result = ((DataResult)p.getSecond()).result();
               if (result.isEmpty()) {
                  JCraft.LOGGER
                     .error(
                        "Failed to decode move set entry {}: {}",
                        p.getFirst(),
                        ((DataResult<?>)p.getSecond()).error().<String>map(PartialResult::message).orElse("Unknown error")
                     );
                  return null;
               } else {
                  MoveMap.Entry<A, S> entry = result.get();
                  if (this.attackerClass != null) {
                     entry.getMove().verifyCompatibility((ResourceLocation)p.getFirst(), this.type.getId(), this.attackerClass);
                  }

                  return entry;
               }
            }
         )
         .filter(Objects::nonNull)
         .toList();
      MoveMap<A, S> moveMap = new MoveMapImpl<>(entries);
      this.onLoad(moveMap, gameExecutor);
      return moveMap;
   }

   private void onLoad(MoveMap<A, S> moveMap, @Nullable Executor gameExecutor) {
      moveMap.asMovesList()
         .stream()
         .filter(m -> m instanceof StateContainerHolder)
         .map(m -> (StateContainerHolder)m)
         .forEach(holder -> holder.configureStateContainers(this.stateClass));
      this.moveMap.copyFrom(moveMap);
      this.initialized = true;
      if (gameExecutor != null) {
         gameExecutor.execute(() -> this.listeners.forEach(listener -> listener.onMoveSetReload(this)));
      }
   }

   @Override
   public MoveMap<A, S> save() {
      MoveMap<A, S> moveMap = new MoveMapImpl<>();
      this.register.accept(moveMap);
      return moveMap;
   }

   @Override
   public <T> DataResult<T> write(DynamicOps<T> ops) {
      MoveMap<A, S> moveMap = this.save();
      return this.codec.encodeStart(ops, moveMap);
   }

   @Override
   public <T> DataResult<T> writeModified(DynamicOps<T> ops) {
      return this.codec.encodeStart(ops, this.moveMap);
   }

   @Override
   public void registerListener(MoveSet.ReloadListener<A, S> listener) {
      if (this.listeners.add(listener)) {
         if (this.initialized) {
            listener.onMoveSetReload(this);
         }
      }
   }

   @Override
   public String getName() {
      return this.name;
   }

   public Class<A> getAttackerClass() {
      return this.attackerClass;
   }

   @Override
   public Class<S> getStateClass() {
      return this.stateClass;
   }

   @Override
   public Codec<MoveMap<A, S>> getCodec() {
      return this.codec;
   }

   @Override
   public MoveMap<A, S> getMoveMap() {
      return this.moveMap;
   }

   public boolean isInitialized() {
      return this.initialized;
   }
}
