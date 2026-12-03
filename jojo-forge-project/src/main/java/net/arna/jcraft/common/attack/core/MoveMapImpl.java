package net.arna.jcraft.common.attack.core;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.ListMultimap;
import com.google.common.collect.Multimap;
import com.google.common.collect.MultimapBuilder;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.stream.Stream;
import java.util.stream.Stream.Builder;
import lombok.NonNull;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.common.util.CooldownType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class MoveMapImpl<A extends IAttacker<? extends A, S>, S extends Enum<?>> implements MoveMap<A, S> {
   private final ListMultimap<MoveClass, MoveMap.Entry<A, S>> entries = MultimapBuilder.enumKeys(MoveClass.class).arrayListValues().build();
   private List<AbstractMove<?, ? super A>> allMoves;
   private boolean frozen = false;

   public MoveMapImpl(Collection<MoveMap.Entry<A, S>> entries) {
      entries.forEach(entry -> this.entries.put(entry.getMoveClass(), entry));
      this.freeze();
   }

   public MoveMapImpl.EntryImpl<A, S> register(@NonNull MoveClass type, @NonNull AbstractMove<?, ? super A> move) {
      if (type == null) {
         throw new NullPointerException("type is marked non-null but is null");
      } else if (move == null) {
         throw new NullPointerException("move is marked non-null but is null");
      } else {
         return this.register(type, move, null);
      }
   }

   public MoveMapImpl.EntryImpl<A, S> register(@NonNull MoveClass type, @NonNull AbstractMove<?, ? super A> move, @Nullable S animState) {
      if (type == null) {
         throw new NullPointerException("type is marked non-null but is null");
      } else if (move == null) {
         throw new NullPointerException("move is marked non-null but is null");
      } else {
         return this.register(type, move, type.getDefaultCooldownType(), animState);
      }
   }

   @Override
   public void registerImmediate(@NonNull MoveClass type, @NonNull AbstractMove<?, ? super A> move, @Nullable S animState) {
      if (type == null) {
         throw new NullPointerException("type is marked non-null but is null");
      } else if (move == null) {
         throw new NullPointerException("move is marked non-null but is null");
      } else {
         MoveMapImpl.EntryImpl<A, S> entry = this.register(type, move, animState);
         this.copyAnims(entry);
      }
   }

   private void copyAnims(MoveMap.Entry<A, S> entry) {
      AbstractMove<?, ? super A> move = entry.getMove();
      if (move.getCrouchingVariant() != null) {
         MoveMap.Entry<A, S> cr = entry.withCrouchingVariant((S)move.getCrouchingVariant().getAnimation());
         this.copyAnims(cr);
      }

      if (move.getAerialVariant() != null) {
         MoveMap.Entry<A, S> ae = entry.withAerialVariant((S)move.getAerialVariant().getAnimation());
         this.copyAnims(ae);
      }

      if (move.getFollowup() != null) {
         MoveMap.Entry<A, S> fw = entry.withFollowup((S)move.getFollowup().getAnimation());
         this.copyAnims(fw);
      }
   }

   public MoveMapImpl.EntryImpl<A, S> register(
      @NonNull MoveClass type, @NonNull AbstractMove<?, ? super A> move, @Nullable CooldownType cooldownType, @Nullable S animState
   ) {
      if (type == null) {
         throw new NullPointerException("type is marked non-null but is null");
      } else if (move == null) {
         throw new NullPointerException("move is marked non-null but is null");
      } else {
         this.checkFrozen();
         AbstractMove<?, ? super A> copy = move.copy();
         if (copy == null) {
            throw new IllegalStateException(move.getClass().getSimpleName() + "#copy() returned null.");
         } else {
            copy.onRegister(type);
            MoveMapImpl.EntryImpl<A, S> entry = new MoveMapImpl.EntryImpl<A, S>(type, copy, cooldownType, animState);
            this.entries.put(type, entry);
            return entry;
         }
      }
   }

   private void register(MoveMap.Entry<A, S> entry) {
      if (entry != null) {
         this.checkFrozen();
         this.entries.put(entry.getMoveClass(), entry.copy());
      }
   }

   @Override
   public void freeze() {
      this.checkFrozen();
      this.frozen = true;
      this.allMoves = this.toList();
   }

   @Override
   public void copyFrom(@NotNull MoveMap<A, S> other, boolean force) {
      if (!force) {
         this.checkFrozen();
      }

      this.entries.clear();
      other.getEntries().values().forEach(this::register);
   }

   @NonNull
   @Override
   public Collection<MoveMap.Entry<A, S>> getEntries(@NotNull MoveClass type) {
      return Collections.unmodifiableList(this.entries.get(type));
   }

   private void checkFrozen() {
      if (this.frozen) {
         throw new IllegalStateException("MoveMap is already frozen.");
      }
   }

   @NonNull
   @Override
   public Iterator<MoveMap.Entry<A, S>> iterator() {
      return this.entries.values().stream().flatMap(this::streamEntryAndChildren).iterator();
   }

   private List<AbstractMove<?, ? super A>> toList() {
      return ImmutableList.copyOf(this).stream().map(MoveMap.Entry::getMove).collect(ImmutableList.toImmutableList());
   }

   @Override
   public List<AbstractMove<?, ? super A>> asMovesList() {
      return this.frozen && this.allMoves != null ? this.allMoves : this.toList();
   }

   private Stream<MoveMap.Entry<A, S>> streamEntryAndChildren(MoveMap.Entry<A, S> entry) {
      Builder<MoveMap.Entry<A, S>> builder = Stream.builder();
      builder.add(entry);
      if (entry.getCrouchingVariant() != null) {
         this.streamEntryAndChildren(entry.getCrouchingVariant()).forEach(builder::add);
      }

      if (entry.getAerialVariant() != null) {
         this.streamEntryAndChildren(entry.getAerialVariant()).forEach(builder::add);
      }

      if (entry.getFollowup() != null) {
         this.streamEntryAndChildren(entry.getFollowup()).forEach(builder::add);
      }

      return builder.build();
   }

   @Override
   public Multimap<MoveClass, MoveMap.Entry<A, S>> getEntries() {
      return ImmutableListMultimap.copyOf(this.entries);
   }

   public MoveMapImpl() {
   }

   @Override
   public boolean isFrozen() {
      return this.frozen;
   }

   public static class EntryImpl<A extends IAttacker<? extends A, S>, S extends Enum<?>> implements MoveMap.Entry<A, S> {
      private final MoveClass moveClass;
      private final AbstractMove<?, ? super A> move;
      private final CooldownType cooldownType;
      @Nullable
      private final S animState;
      @Nullable
      private MoveMap.Entry<A, S> crouchingVariant;
      @Nullable
      private MoveMap.Entry<A, S> aerialVariant;
      @Nullable
      private MoveMap.Entry<A, S> followup;

      public EntryImpl(MoveClass moveClass, AbstractMove<?, ? super A> move, CooldownType cooldownType, @Nullable S animState) {
         this.moveClass = moveClass;
         this.move = move;
         this.cooldownType = cooldownType;
         this.animState = animState;
         if (move.getCrouchingVariant() != null) {
            this.crouchingVariant = new MoveMapImpl.EntryImpl<A, S>(moveClass, move.getCrouchingVariant(), cooldownType, animState);
         }

         if (move.getAerialVariant() != null) {
            this.aerialVariant = new MoveMapImpl.EntryImpl<A, S>(moveClass, move.getAerialVariant(), cooldownType, animState);
         }

         if (move.getFollowup() != null) {
            this.followup = new MoveMapImpl.EntryImpl<A, S>(moveClass, move.getFollowup(), cooldownType, animState);
         }
      }

      public EntryImpl(
         @NonNull MoveClass moveClass,
         @NonNull AbstractMove<?, ?> move,
         @NonNull CooldownType cooldownType,
         @Nullable S animState,
         @Nullable MoveMap.Entry<A, S> crouchingVariant,
         @Nullable MoveMap.Entry<A, S> aerialVariant,
         @Nullable MoveMap.Entry<A, S> followup
      ) {
         if (moveClass == null) {
            throw new NullPointerException("moveClass is marked non-null but is null");
         } else if (move == null) {
            throw new NullPointerException("move is marked non-null but is null");
         } else if (cooldownType == null) {
            throw new NullPointerException("cooldownType is marked non-null but is null");
         } else {
            this.moveClass = moveClass;
            this.move = (AbstractMove<?, ? super A>)move;
            this.move.withAnim(animState);
            this.cooldownType = cooldownType;
            this.animState = animState;
            this.crouchingVariant = crouchingVariant;
            this.aerialVariant = aerialVariant;
            this.followup = followup;
            if (this.crouchingVariant != null) {
               this.move.withCrouchingVariant((AbstractMove)this.crouchingVariant.getMove().markCrouchingVariant());
            }

            if (this.aerialVariant != null) {
               this.move.withAerialVariant((AbstractMove)this.aerialVariant.getMove().markAerialVariant());
            }

            if (this.followup != null) {
               this.move.withFollowup((AbstractMove)this.followup.getMove().markFollowup());
            }

            this.move.onRegister(moveClass);
         }
      }

      @Override
      public MoveMap.Entry<A, S> withCrouchingVariant(CooldownType cooldownType, S animState) {
         if (this.move.getCrouchingVariant() == null) {
            throw new IllegalArgumentException("The move of this entry has no crouching variant.");
         } else {
            this.crouchingVariant = new MoveMapImpl.EntryImpl<A, S>(this.moveClass, this.move.getCrouchingVariant(), cooldownType, animState);
            return this.crouchingVariant;
         }
      }

      @Override
      public MoveMap.Entry<A, S> withAerialVariant(CooldownType cooldownType, S animState) {
         if (this.move.getAerialVariant() == null) {
            throw new IllegalArgumentException("The move of this entry has no aerial variant.");
         } else {
            this.aerialVariant = new MoveMapImpl.EntryImpl<A, S>(this.moveClass, this.move.getAerialVariant(), cooldownType, animState);
            return this.aerialVariant;
         }
      }

      @Override
      public MoveMap.Entry<A, S> withFollowup(CooldownType cooldownType, S animState) {
         if (this.move.getFollowup() == null) {
            throw new IllegalArgumentException("The move of this entry has no follow-up.");
         } else {
            this.followup = new MoveMapImpl.EntryImpl<A, S>(this.moveClass, this.move.getFollowup(), cooldownType, animState);
            return this.followup;
         }
      }

      public MoveMapImpl.EntryImpl<A, S> copy() {
         return new MoveMapImpl.EntryImpl<A, S>(
            this.moveClass,
            this.move.copy(),
            this.cooldownType,
            this.animState,
            this.crouchingVariant != null ? this.crouchingVariant.copy() : null,
            this.aerialVariant != null ? this.aerialVariant.copy() : null,
            this.followup != null ? this.followup.copy() : null
         );
      }

      @Override
      public String toString() {
         return "Type: " + this.moveClass + ", Move name: " + this.move.getName() + ", Move desc: " + this.move.getDescription();
      }

      @Override
      public MoveClass getMoveClass() {
         return this.moveClass;
      }

      @Override
      public AbstractMove<?, ? super A> getMove() {
         return this.move;
      }

      @Override
      public CooldownType getCooldownType() {
         return this.cooldownType;
      }

      @Nullable
      @Override
      public S getAnimState() {
         return this.animState;
      }

      @Nullable
      @Override
      public MoveMap.Entry<A, S> getCrouchingVariant() {
         return this.crouchingVariant;
      }

      @Nullable
      @Override
      public MoveMap.Entry<A, S> getAerialVariant() {
         return this.aerialVariant;
      }

      @Nullable
      @Override
      public MoveMap.Entry<A, S> getFollowup() {
         return this.followup;
      }

      public void setCrouchingVariant(@Nullable MoveMap.Entry<A, S> crouchingVariant) {
         this.crouchingVariant = crouchingVariant;
      }

      public void setAerialVariant(@Nullable MoveMap.Entry<A, S> aerialVariant) {
         this.aerialVariant = aerialVariant;
      }

      public void setFollowup(@Nullable MoveMap.Entry<A, S> followup) {
         this.followup = followup;
      }

      @Override
      public boolean equals(Object o) {
         if (o == this) {
            return true;
         } else if (!(o instanceof MoveMapImpl.EntryImpl<?, ?> other)) {
            return false;
         } else if (!other.canEqual(this)) {
            return false;
         } else {
            Object this$moveClass = this.getMoveClass();
            Object other$moveClass = other.getMoveClass();
            if (this$moveClass == null ? other$moveClass == null : this$moveClass.equals(other$moveClass)) {
               Object this$move = this.getMove();
               Object other$move = other.getMove();
               if (this$move == null ? other$move == null : this$move.equals(other$move)) {
                  Object this$cooldownType = this.getCooldownType();
                  Object other$cooldownType = other.getCooldownType();
                  if (this$cooldownType == null ? other$cooldownType == null : this$cooldownType.equals(other$cooldownType)) {
                     Object this$animState = this.getAnimState();
                     Object other$animState = other.getAnimState();
                     if (this$animState == null ? other$animState == null : this$animState.equals(other$animState)) {
                        Object this$crouchingVariant = this.getCrouchingVariant();
                        Object other$crouchingVariant = other.getCrouchingVariant();
                        if (this$crouchingVariant == null ? other$crouchingVariant == null : this$crouchingVariant.equals(other$crouchingVariant)) {
                           Object this$aerialVariant = this.getAerialVariant();
                           Object other$aerialVariant = other.getAerialVariant();
                           if (this$aerialVariant == null ? other$aerialVariant == null : this$aerialVariant.equals(other$aerialVariant)) {
                              Object this$followup = this.getFollowup();
                              Object other$followup = other.getFollowup();
                              return this$followup == null ? other$followup == null : this$followup.equals(other$followup);
                           } else {
                              return false;
                           }
                        } else {
                           return false;
                        }
                     } else {
                        return false;
                     }
                  } else {
                     return false;
                  }
               } else {
                  return false;
               }
            } else {
               return false;
            }
         }
      }

      protected boolean canEqual(Object other) {
         return other instanceof MoveMapImpl.EntryImpl;
      }

      @Override
      public int hashCode() {
         int PRIME = 59;
         int result = 1;
         Object $moveClass = this.getMoveClass();
         result = result * 59 + ($moveClass == null ? 43 : $moveClass.hashCode());
         Object $move = this.getMove();
         result = result * 59 + ($move == null ? 43 : $move.hashCode());
         Object $cooldownType = this.getCooldownType();
         result = result * 59 + ($cooldownType == null ? 43 : $cooldownType.hashCode());
         Object $animState = this.getAnimState();
         result = result * 59 + ($animState == null ? 43 : $animState.hashCode());
         Object $crouchingVariant = this.getCrouchingVariant();
         result = result * 59 + ($crouchingVariant == null ? 43 : $crouchingVariant.hashCode());
         Object $aerialVariant = this.getAerialVariant();
         result = result * 59 + ($aerialVariant == null ? 43 : $aerialVariant.hashCode());
         Object $followup = this.getFollowup();
         return result * 59 + ($followup == null ? 43 : $followup.hashCode());
      }
   }
}
