package net.arna.jcraft.api.attack;

import com.google.common.collect.Multimap;
import com.google.common.collect.Streams;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import lombok.NonNull;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.attack.core.MoveMapImpl;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.JCodecUtils;
import org.jetbrains.annotations.Nullable;

public interface MoveMap<A extends IAttacker<? extends A, S>, S extends Enum<?>> extends Iterable<MoveMap.Entry<A, S>> {
   @SuppressWarnings("unchecked")
   static <A extends IAttacker<? extends A, S>, S extends Enum<?>> Codec<MoveMap<A, S>> codecFor(Class<S> stateEnum) {
      return RecordCodecBuilder.create(
         instance -> instance.group(
                  ((Codec<MoveMap.Entry<A, S>>)(Codec<?>)MoveMap.Entry.codecFor((Class)stateEnum))
                     .listOf()
                     .fieldOf("moves")
                     .forGetter((MoveMap<A, S> m) -> List.copyOf(m.getEntries().values()))
               )
               .apply(instance, MoveMapImpl::new)
      );
   }

   default MoveMap.Entry<A, S> register(@NonNull MoveClass moveClass, @NonNull AbstractMove<?, ? super A> move) {
      if (moveClass == null) {
         throw new NullPointerException("moveClass is marked non-null but is null");
      } else if (move == null) {
         throw new NullPointerException("move is marked non-null but is null");
      } else {
         return this.register(moveClass, move, null);
      }
   }

   default MoveMap.Entry<A, S> register(@NonNull MoveClass type, @NonNull AbstractMove<?, ? super A> move, @Nullable S animState) {
      if (type == null) {
         throw new NullPointerException("type is marked non-null but is null");
      } else if (move == null) {
         throw new NullPointerException("move is marked non-null but is null");
      } else {
         return this.register(type, move, type.getDefaultCooldownType(), animState);
      }
   }

   MoveMap.Entry<A, S> register(@NonNull MoveClass var1, @NonNull AbstractMove<?, ? super A> var2, @Nullable CooldownType var3, @Nullable S var4);

   void registerImmediate(@NonNull MoveClass var1, @NonNull AbstractMove<?, ? super A> var2, @Nullable S var3);

   void freeze();

   boolean isFrozen();

   default void copyFrom(@NonNull MoveMap<A, S> other) {
      if (other == null) {
         throw new NullPointerException("other is marked non-null but is null");
      } else {
         this.copyFrom(other, false);
      }
   }

   void copyFrom(@NonNull MoveMap<A, S> var1, boolean var2);

   Multimap<MoveClass, MoveMap.Entry<A, S>> getEntries();

   Collection<MoveMap.Entry<A, S>> getEntries(@NonNull MoveClass var1);

   @Nullable
   default MoveMap.Entry<A, S> getEntry(AbstractMove<?, ? super A> move) {
      return Streams.stream(this).filter(entry -> entry.getMove().getOriginalMove() == move).findFirst().orElse(null);
   }

   default <M extends AbstractMove<?, ?>> Optional<M> findMoveByType(Class<M> moveType) {
      return this.asMovesList().stream().filter(moveType::isInstance).map(moveType::cast).findFirst();
   }

   default void initiateFollowup(A attacker, AbstractMove<?, ? super A> move, boolean setMoveStun, int chargeTime) {
      MoveMap.Entry<A, S> entry = this.getEntry(move.getOriginalMove());
      if (entry != null && entry.getFollowup() != null) {
         entry = entry.getFollowup();
         if (entry.getMove().conditionsMet(attacker)) {
            move = entry.getMove();
            move.setChargeTime(chargeTime);
            attacker.setMove(move.isCopyOnUse() ? move.copy() : move, entry.getAnimState());
            if (setMoveStun) {
               attacker.setMoveStun(move.getDuration());
            }
         }
      }
   }

   default void tickMoves(A attacker) {
      this.asMovesList().forEach(move -> move.tick(attacker));
   }

   List<AbstractMove<?, ? super A>> asMovesList();

   @Nullable
   default MoveMap.Entry<A, S> getFirstValidEntry(MoveClass type, A attacker, boolean crouching, boolean aerial) {
      return this.getEntries(type).stream().map(entry -> {
         if (crouching && entry.getCrouchingVariant() != null) {
            entry = entry.getCrouchingVariant();
            return aerial && entry.getAerialVariant() != null ? entry.getAerialVariant() : entry;
         } else if (aerial && entry.getAerialVariant() != null) {
            entry = entry.getAerialVariant();
            return crouching && entry.getCrouchingVariant() != null ? entry.getCrouchingVariant() : entry;
         } else {
            return entry;
         }
      }).filter(entry -> entry.getMove().conditionsMet(attacker)).findFirst().orElse(null);
   }

   public interface Entry<A extends IAttacker<? extends A, S>, S extends Enum<?>> {
      static <A extends IAttacker<? extends A, S>, S extends Enum<? extends S>> Codec<MoveMap.Entry<A, S>> codecFor(Class<S> stateEnum) {
         Codec<S> stateCodec = JCodecUtils.createEnumCodec(stateEnum);
         return JCodecUtils.recursive(
            "MoveMap.Entry",
            self -> RecordCodecBuilder.create(
                  instance -> instance.group(
                           MoveClass.CODEC.fieldOf("class").forGetter(MoveMap.Entry::getMoveClass),
                           JRegistries.MOVE_CODEC.fieldOf("move").forGetter(MoveMap.Entry::getMove),
                           CooldownType.CODEC.fieldOf("cooldown_type").forGetter(MoveMap.Entry::getCooldownType),
                           stateCodec.optionalFieldOf("anim_state").forGetter(e -> Optional.ofNullable(e.getAnimState())),
                           self.optionalFieldOf("crouching_variant").forGetter(e -> Optional.ofNullable(e.getCrouchingVariant())),
                           self.optionalFieldOf("aerial_variant").forGetter(e -> Optional.ofNullable(e.getAerialVariant())),
                           self.optionalFieldOf("followup").forGetter(e -> Optional.ofNullable(e.getFollowup()))
                        )
                        .apply(
                           instance,
                           (moveClass, move, cooldownType, animState, crouchingVariant, aerialVariant, followup) -> new MoveMapImpl.EntryImpl(
                                 moveClass,
                                 move,
                                 cooldownType,
                                 (S)animState.orElse(null),
                                 (MoveMap.Entry<A, S>)crouchingVariant.orElse(null),
                                 (MoveMap.Entry<A, S>)aerialVariant.orElse(null),
                                 (MoveMap.Entry<A, S>)followup.orElse(null)
                              )
                        )
               )
         );
      }

      MoveClass getMoveClass();

      AbstractMove<?, ? super A> getMove();

      CooldownType getCooldownType();

      S getAnimState();

      @Nullable
      MoveMap.Entry<A, S> getCrouchingVariant();

      @Nullable
      MoveMap.Entry<A, S> getAerialVariant();

      @Nullable
      MoveMap.Entry<A, S> getFollowup();

      default MoveMap.Entry<A, S> withCrouchingVariant(S animState) {
         return this.withCrouchingVariant(this.getCooldownType(), animState);
      }

      MoveMap.Entry<A, S> withCrouchingVariant(CooldownType var1, S var2);

      default MoveMap.Entry<A, S> withAerialVariant(S animState) {
         return this.withAerialVariant(this.getCooldownType(), animState);
      }

      MoveMap.Entry<A, S> withAerialVariant(CooldownType var1, S var2);

      default MoveMap.Entry<A, S> withFollowup(S animState) {
         return this.withFollowup(this.getCooldownType(), animState);
      }

      MoveMap.Entry<A, S> withFollowup(CooldownType var1, S var2);

      MoveMap.Entry<A, S> copy();
   }
}
