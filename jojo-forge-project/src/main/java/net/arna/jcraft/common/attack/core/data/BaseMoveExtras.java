package net.arna.jcraft.common.attack.core.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.Pair;
import it.unimi.dsi.fastutil.ints.IntObjectPair;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Supplier;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.core.MoveAction;
import net.arna.jcraft.api.attack.core.MoveCondition;
import net.arna.jcraft.api.attack.enums.MobilityType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ExtraCodecs;

public class BaseMoveExtras {
   public static final Supplier<Codec<BaseMoveExtras>> CODEC = () -> RecordCodecBuilder.create(
         instance -> instance.group(
                  ExtraCodecs.COMPONENT.optionalFieldOf("name", Component.empty()).forGetter(BaseMoveExtras::getName),
                  ExtraCodecs.COMPONENT.optionalFieldOf("description", Component.empty()).forGetter(BaseMoveExtras::getDescription),
                  JRegistries.MOVE_CONDITION_CODEC.listOf().optionalFieldOf("conditions", new ArrayList<>()).forGetter(BaseMoveExtras::getConditions),
                  JRegistries.MOVE_ACTION_CODEC.listOf().optionalFieldOf("actions", new ArrayList<>()).forGetter(BaseMoveExtras::getActions),
                  ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("armor", 0).forGetter(BaseMoveExtras::getArmor),
                  MobilityType.CODEC.optionalFieldOf("mobility_type").forGetter(BaseMoveExtras::getMobilityType),
                  Codec.BOOL.optionalFieldOf("is_holdable").forGetter(BaseMoveExtras::getIsHoldable),
                  Codec.BOOL.optionalFieldOf("ranged", false).forGetter(BaseMoveExtras::isRanged),
                  Codec.BOOL.optionalFieldOf("may_hit_user", false).forGetter(BaseMoveExtras::isMayHitUser),
                  RecordCodecBuilder.<IntObjectPair<AbstractMove<?, ?>>>create(
                        i1 -> i1.group(
                                 Codec.INT.fieldOf("tick").forGetter(IntObjectPair::leftInt), JRegistries.MOVE_CODEC.fieldOf("move").forGetter(Pair::right)
                              )
                              .apply(i1, IntObjectPair::of)
                     )
                     .optionalFieldOf("finisher")
                     .forGetter(BaseMoveExtras::getFinisher),
                  ExtraCodecs.POSITIVE_INT
                     .optionalFieldOf("followup_frame")
                     .xmap(i -> i.map(OptionalInt::of).orElseGet(OptionalInt::empty), i -> i.isEmpty() ? Optional.empty() : Optional.of(i.getAsInt()))
                     .forGetter(BaseMoveExtras::getFollowupFrame),
                  Codec.BOOL.optionalFieldOf("loop_prevention", true).forGetter(BaseMoveExtras::isLoopPrevention),
                  Codec.BOOL.optionalFieldOf("lingering_sounds", false).forGetter(BaseMoveExtras::isLingeringSounds)
               )
               .apply(instance, BaseMoveExtras::new)
      );
   private Component name = Component.empty();
   private Component description = Component.empty();
   private final List<MoveCondition<?, ?>> conditions = new ArrayList<>();
   private final List<MoveAction<?, ?>> actions = new ArrayList<>();
   private final List<MoveAction<?, ?>> initActions = new ArrayList<>();
   private int armor;
   protected Optional<MobilityType> mobilityType = Optional.empty();
   private Optional<Boolean> isHoldable = Optional.empty();
   protected boolean ranged;
   protected boolean mayHitUser;
   private Optional<IntObjectPair<AbstractMove<?, ?>>> finisher = Optional.empty();
   private OptionalInt followupFrame = OptionalInt.empty();
   private boolean loopPrevention = true;
   private boolean lingeringSounds = false;

   private BaseMoveExtras(
      Component name,
      Component description,
      List<MoveCondition<?, ?>> conditions,
      List<MoveAction<?, ?>> actions,
      int armor,
      Optional<MobilityType> mobilityType,
      Optional<Boolean> isHoldable,
      boolean ranged,
      boolean mayHitUser,
      Optional<IntObjectPair<AbstractMove<?, ?>>> finisher,
      OptionalInt followupFrame,
      boolean loopPrevention,
      boolean lingeringSounds
   ) {
      this.name = name;
      this.description = description;
      this.conditions.addAll(conditions);
      this.actions.addAll(actions);
      this.armor = armor;
      this.mobilityType = mobilityType;
      this.isHoldable = isHoldable;
      this.ranged = ranged;
      this.mayHitUser = mayHitUser;
      this.finisher = finisher;
      this.followupFrame = followupFrame;
      this.loopPrevention = loopPrevention;
      this.lingeringSounds = lingeringSounds;
   }

   @SuppressWarnings("unchecked")
   public static <A extends IAttacker<? extends A, ?>> BaseMoveExtras fromMove(AbstractMove<?, A> move) {
      return new BaseMoveExtras(
         move.getName(),
         move.getDescription(),
         (List<MoveCondition<?, ?>>)(List<?>)move.getConditions(),
         (List<MoveAction<?, ?>>)(List<?>)move.getActions(),
         move.getArmor(),
         Optional.ofNullable(move.getMobilityType()),
         Optional.ofNullable(move.getIsHoldable()),
         move.isRanged(),
         move.isMayHitUser(),
         Optional.ofNullable((IntObjectPair<AbstractMove<?, ?>>)(IntObjectPair<?>)move.getFinisher()),
         move.getFollowupFrame(),
         move.isLoopPrevention(),
         move.isLingeringSounds()
      );
   }

   public <M extends AbstractMove<? extends M, ?>> M apply(M move) {
      move.withInfo(this.name, this.description)
         .withArmor(this.armor)
         .withMobilityType(this.mobilityType.orElse(null))
         .withHoldable(this.isHoldable.orElse(null))
         .withConditionsRaw(this.conditions)
         .withActionsRaw(this.actions)
         .withInitActionsRaw(this.initActions)
         .withFollowupFrame(this.followupFrame);
      if (this.ranged) {
         move.markRanged();
      }

      if (this.mayHitUser) {
         move.allowHitUser();
      }

      if (!this.loopPrevention) {
         move.noLoopPrevention();
      }

      this.finisher.ifPresent(f -> move.withFinisher(f.leftInt(), (AbstractMove)f.right()));
      return move;
   }

   public Component getName() {
      return this.name;
   }

   public Component getDescription() {
      return this.description;
   }

   public List<MoveCondition<?, ?>> getConditions() {
      return this.conditions;
   }

   public List<MoveAction<?, ?>> getActions() {
      return this.actions;
   }

   public List<MoveAction<?, ?>> getInitActions() {
      return this.initActions;
   }

   public int getArmor() {
      return this.armor;
   }

   public Optional<MobilityType> getMobilityType() {
      return this.mobilityType;
   }

   public Optional<Boolean> getIsHoldable() {
      return this.isHoldable;
   }

   public boolean isRanged() {
      return this.ranged;
   }

   public boolean isMayHitUser() {
      return this.mayHitUser;
   }

   public Optional<IntObjectPair<AbstractMove<?, ?>>> getFinisher() {
      return this.finisher;
   }

   public OptionalInt getFollowupFrame() {
      return this.followupFrame;
   }

   public boolean isLoopPrevention() {
      return this.loopPrevention;
   }

   public boolean isLingeringSounds() {
      return this.lingeringSounds;
   }

   public void setName(Component name) {
      this.name = name;
   }

   public void setDescription(Component description) {
      this.description = description;
   }

   public void setArmor(int armor) {
      this.armor = armor;
   }

   public void setMobilityType(Optional<MobilityType> mobilityType) {
      this.mobilityType = mobilityType;
   }

   public void setIsHoldable(Optional<Boolean> isHoldable) {
      this.isHoldable = isHoldable;
   }

   public void setRanged(boolean ranged) {
      this.ranged = ranged;
   }

   public void setMayHitUser(boolean mayHitUser) {
      this.mayHitUser = mayHitUser;
   }

   public void setFinisher(Optional<IntObjectPair<AbstractMove<?, ?>>> finisher) {
      this.finisher = finisher;
   }

   public void setFollowupFrame(OptionalInt followupFrame) {
      this.followupFrame = followupFrame;
   }

   public void setLoopPrevention(boolean loopPrevention) {
      this.loopPrevention = loopPrevention;
   }

   public void setLingeringSounds(boolean lingeringSounds) {
      this.lingeringSounds = lingeringSounds;
   }

   @Override
   public boolean equals(Object o) {
      if (o == this) {
         return true;
      } else if (!(o instanceof BaseMoveExtras other)) {
         return false;
      } else if (!other.canEqual(this)) {
         return false;
      } else if (this.getArmor() != other.getArmor()) {
         return false;
      } else if (this.isRanged() != other.isRanged()) {
         return false;
      } else if (this.isMayHitUser() != other.isMayHitUser()) {
         return false;
      } else if (this.isLoopPrevention() != other.isLoopPrevention()) {
         return false;
      } else if (this.isLingeringSounds() != other.isLingeringSounds()) {
         return false;
      } else {
         Object this$name = this.getName();
         Object other$name = other.getName();
         if (this$name == null ? other$name == null : this$name.equals(other$name)) {
            Object this$description = this.getDescription();
            Object other$description = other.getDescription();
            if (this$description == null ? other$description == null : this$description.equals(other$description)) {
               Object this$conditions = this.getConditions();
               Object other$conditions = other.getConditions();
               if (this$conditions == null ? other$conditions == null : this$conditions.equals(other$conditions)) {
                  Object this$actions = this.getActions();
                  Object other$actions = other.getActions();
                  if (this$actions == null ? other$actions == null : this$actions.equals(other$actions)) {
                     Object this$initActions = this.getInitActions();
                     Object other$initActions = other.getInitActions();
                     if (this$initActions == null ? other$initActions == null : this$initActions.equals(other$initActions)) {
                        Object this$mobilityType = this.getMobilityType();
                        Object other$mobilityType = other.getMobilityType();
                        if (this$mobilityType == null ? other$mobilityType == null : this$mobilityType.equals(other$mobilityType)) {
                           Object this$isHoldable = this.getIsHoldable();
                           Object other$isHoldable = other.getIsHoldable();
                           if (this$isHoldable == null ? other$isHoldable == null : this$isHoldable.equals(other$isHoldable)) {
                              Object this$finisher = this.getFinisher();
                              Object other$finisher = other.getFinisher();
                              if (this$finisher == null ? other$finisher == null : this$finisher.equals(other$finisher)) {
                                 Object this$followupFrame = this.getFollowupFrame();
                                 Object other$followupFrame = other.getFollowupFrame();
                                 return this$followupFrame == null ? other$followupFrame == null : this$followupFrame.equals(other$followupFrame);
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
            } else {
               return false;
            }
         } else {
            return false;
         }
      }
   }

   protected boolean canEqual(Object other) {
      return other instanceof BaseMoveExtras;
   }

   @Override
   public int hashCode() {
      int PRIME = 59;
      int result = 1;
      result = result * 59 + this.getArmor();
      result = result * 59 + (this.isRanged() ? 79 : 97);
      result = result * 59 + (this.isMayHitUser() ? 79 : 97);
      result = result * 59 + (this.isLoopPrevention() ? 79 : 97);
      result = result * 59 + (this.isLingeringSounds() ? 79 : 97);
      Object $name = this.getName();
      result = result * 59 + ($name == null ? 43 : $name.hashCode());
      Object $description = this.getDescription();
      result = result * 59 + ($description == null ? 43 : $description.hashCode());
      Object $conditions = this.getConditions();
      result = result * 59 + ($conditions == null ? 43 : $conditions.hashCode());
      Object $actions = this.getActions();
      result = result * 59 + ($actions == null ? 43 : $actions.hashCode());
      Object $initActions = this.getInitActions();
      result = result * 59 + ($initActions == null ? 43 : $initActions.hashCode());
      Object $mobilityType = this.getMobilityType();
      result = result * 59 + ($mobilityType == null ? 43 : $mobilityType.hashCode());
      Object $isHoldable = this.getIsHoldable();
      result = result * 59 + ($isHoldable == null ? 43 : $isHoldable.hashCode());
      Object $finisher = this.getFinisher();
      result = result * 59 + ($finisher == null ? 43 : $finisher.hashCode());
      Object $followupFrame = this.getFollowupFrame();
      return result * 59 + ($followupFrame == null ? 43 : $followupFrame.hashCode());
   }

   @Override
   public String toString() {
      return "BaseMoveExtras(name="
         + this.getName()
         + ", description="
         + this.getDescription()
         + ", conditions="
         + this.getConditions()
         + ", actions="
         + this.getActions()
         + ", initActions="
         + this.getInitActions()
         + ", armor="
         + this.getArmor()
         + ", mobilityType="
         + this.getMobilityType()
         + ", isHoldable="
         + this.getIsHoldable()
         + ", ranged="
         + this.isRanged()
         + ", mayHitUser="
         + this.isMayHitUser()
         + ", finisher="
         + this.getFinisher()
         + ", followupFrame="
         + this.getFollowupFrame()
         + ", loopPrevention="
         + this.isLoopPrevention()
         + ", lingeringSounds="
         + this.isLingeringSounds()
         + ")";
   }

   public BaseMoveExtras() {
   }
}
