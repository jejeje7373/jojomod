package net.arna.jcraft.common.attack.core.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import lombok.NonNull;
import net.arna.jcraft.api.attack.core.HitBoxData;
import net.arna.jcraft.api.attack.enums.BlockableType;
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.common.util.JParticleType;

public class AttackMoveExtras {
   public static final Codec<AttackMoveExtras> CODEC = RecordCodecBuilder.create(
      instance -> instance.group(
               StunType.CODEC.optionalFieldOf("stun_type", StunType.BURSTABLE).forGetter(AttackMoveExtras::getStunType),
               Codec.BOOL.optionalFieldOf("override_stun", false).forGetter(AttackMoveExtras::isOverrideStun),
               Codec.BOOL.optionalFieldOf("lift", true).forGetter(AttackMoveExtras::isLift),
               Codec.BOOL.optionalFieldOf("backstab", false).forGetter(AttackMoveExtras::isBackstab),
               Codec.INT.optionalFieldOf("block_stun", -1).forGetter(AttackMoveExtras::getBlockStun),
               Codec.BOOL.optionalFieldOf("static_height", false).forGetter(AttackMoveExtras::isStaticHeight),
               Codec.BOOL.optionalFieldOf("shockwaves", false).forGetter(AttackMoveExtras::isShockwaves),
               Codec.INT.optionalFieldOf("ipsId", 0).forGetter(AttackMoveExtras::getIpsId),
               BlockableType.CODEC.optionalFieldOf("blockable_type", BlockableType.BLOCKABLE).forGetter(AttackMoveExtras::getBlockableType),
               CommonHitPropertyComponent.HitAnimation.CODEC.optionalFieldOf("hit_animation").forGetter(AttackMoveExtras::getHitAnimation),
               JParticleType.CODEC.optionalFieldOf("hit_spark").forGetter(AttackMoveExtras::getHitSpark),
               HitBoxData.CODEC
                  .listOf()
                  .<Set<HitBoxData>>xmap(HashSet::new, ArrayList::new)
                  .optionalFieldOf("extra_hit_boxes", new HashSet<>())
                  .forGetter(AttackMoveExtras::getExtraHitBoxes)
            )
            .apply(instance, AttackMoveExtras::new)
   );
   private StunType stunType = StunType.BURSTABLE;
   private boolean overrideStun = false;
   private boolean lift = true;
   private boolean backstab = false;
   private int blockStun = -1;
   private boolean staticHeight = false;
   private boolean shockwaves = false;
   private int ipsId = 0;
   @NonNull
   private BlockableType blockableType = BlockableType.BLOCKABLE;
   private Optional<CommonHitPropertyComponent.HitAnimation> hitAnimation = Optional.of(CommonHitPropertyComponent.HitAnimation.MID);
   private Optional<JParticleType> hitSpark = Optional.of(JParticleType.HIT_SPARK_1);
   private Set<HitBoxData> extraHitBoxes = new HashSet<>();

   public static AttackMoveExtras fromMove(AbstractSimpleAttack<?, ?> move) {
      return new AttackMoveExtras(
         move.getStunType(),
         move.isOverrideStun(),
         move.isLift(),
         move.isCanBackstab(),
         move.getBlockStun(),
         move.isStaticY(),
         move.isDoShockwaves(),
         move.getIpsId(),
         move.getBlockableType(),
         Optional.ofNullable(move.getHitAnimation()),
         Optional.ofNullable(move.getHitSpark()),
         new HashSet<>(move.getExtraHitBoxes())
      );
   }

   public <M extends AbstractSimpleAttack<? extends M, ?>> M apply(M move) {
      move.withStunType(this.stunType)
         .withOverrideStun(this.overrideStun)
         .withLift(this.lift)
         .withBackstab(this.backstab)
         .withBlockStun(this.blockStun)
         .withBlockableType(this.blockableType)
         .withHitAnimation(this.hitAnimation.orElse(null))
         .withHitSpark(this.hitSpark.orElse(null))
         .withShockwaves(this.shockwaves)
         .withIpsId(this.ipsId);
      this.extraHitBoxes.forEach(move::withExtraHitBox);
      return move;
   }

   public AttackMoveExtras withStunType(StunType stunType) {
      return this.stunType == stunType
         ? this
         : new AttackMoveExtras(
            stunType,
            this.overrideStun,
            this.lift,
            this.backstab,
            this.blockStun,
            this.staticHeight,
            this.shockwaves,
            this.ipsId,
            this.blockableType,
            this.hitAnimation,
            this.hitSpark,
            this.extraHitBoxes
         );
   }

   public AttackMoveExtras withOverrideStun(boolean overrideStun) {
      return this.overrideStun == overrideStun
         ? this
         : new AttackMoveExtras(
            this.stunType,
            overrideStun,
            this.lift,
            this.backstab,
            this.blockStun,
            this.staticHeight,
            this.shockwaves,
            this.ipsId,
            this.blockableType,
            this.hitAnimation,
            this.hitSpark,
            this.extraHitBoxes
         );
   }

   public AttackMoveExtras withLift(boolean lift) {
      return this.lift == lift
         ? this
         : new AttackMoveExtras(
            this.stunType,
            this.overrideStun,
            lift,
            this.backstab,
            this.blockStun,
            this.staticHeight,
            this.shockwaves,
            this.ipsId,
            this.blockableType,
            this.hitAnimation,
            this.hitSpark,
            this.extraHitBoxes
         );
   }

   public AttackMoveExtras withBackstab(boolean backstab) {
      return this.backstab == backstab
         ? this
         : new AttackMoveExtras(
            this.stunType,
            this.overrideStun,
            this.lift,
            backstab,
            this.blockStun,
            this.staticHeight,
            this.shockwaves,
            this.ipsId,
            this.blockableType,
            this.hitAnimation,
            this.hitSpark,
            this.extraHitBoxes
         );
   }

   public AttackMoveExtras withBlockStun(int blockStun) {
      return this.blockStun == blockStun
         ? this
         : new AttackMoveExtras(
            this.stunType,
            this.overrideStun,
            this.lift,
            this.backstab,
            blockStun,
            this.staticHeight,
            this.shockwaves,
            this.ipsId,
            this.blockableType,
            this.hitAnimation,
            this.hitSpark,
            this.extraHitBoxes
         );
   }

   public AttackMoveExtras withStaticHeight(boolean staticHeight) {
      return this.staticHeight == staticHeight
         ? this
         : new AttackMoveExtras(
            this.stunType,
            this.overrideStun,
            this.lift,
            this.backstab,
            this.blockStun,
            staticHeight,
            this.shockwaves,
            this.ipsId,
            this.blockableType,
            this.hitAnimation,
            this.hitSpark,
            this.extraHitBoxes
         );
   }

   public AttackMoveExtras withShockwaves(boolean shockwaves) {
      return this.shockwaves == shockwaves
         ? this
         : new AttackMoveExtras(
            this.stunType,
            this.overrideStun,
            this.lift,
            this.backstab,
            this.blockStun,
            this.staticHeight,
            shockwaves,
            this.ipsId,
            this.blockableType,
            this.hitAnimation,
            this.hitSpark,
            this.extraHitBoxes
         );
   }

   public AttackMoveExtras withIpsId(int ipsId) {
      return this.ipsId == ipsId
         ? this
         : new AttackMoveExtras(
            this.stunType,
            this.overrideStun,
            this.lift,
            this.backstab,
            this.blockStun,
            this.staticHeight,
            this.shockwaves,
            ipsId,
            this.blockableType,
            this.hitAnimation,
            this.hitSpark,
            this.extraHitBoxes
         );
   }

   public AttackMoveExtras withBlockableType(@NonNull BlockableType blockableType) {
      if (blockableType == null) {
         throw new NullPointerException("blockableType is marked non-null but is null");
      } else {
         return this.blockableType == blockableType
            ? this
            : new AttackMoveExtras(
               this.stunType,
               this.overrideStun,
               this.lift,
               this.backstab,
               this.blockStun,
               this.staticHeight,
               this.shockwaves,
               this.ipsId,
               blockableType,
               this.hitAnimation,
               this.hitSpark,
               this.extraHitBoxes
            );
      }
   }

   public AttackMoveExtras withHitAnimation(Optional<CommonHitPropertyComponent.HitAnimation> hitAnimation) {
      return this.hitAnimation == hitAnimation
         ? this
         : new AttackMoveExtras(
            this.stunType,
            this.overrideStun,
            this.lift,
            this.backstab,
            this.blockStun,
            this.staticHeight,
            this.shockwaves,
            this.ipsId,
            this.blockableType,
            hitAnimation,
            this.hitSpark,
            this.extraHitBoxes
         );
   }

   public AttackMoveExtras withHitSpark(Optional<JParticleType> hitSpark) {
      return this.hitSpark == hitSpark
         ? this
         : new AttackMoveExtras(
            this.stunType,
            this.overrideStun,
            this.lift,
            this.backstab,
            this.blockStun,
            this.staticHeight,
            this.shockwaves,
            this.ipsId,
            this.blockableType,
            this.hitAnimation,
            hitSpark,
            this.extraHitBoxes
         );
   }

   public AttackMoveExtras withExtraHitBoxes(Set<HitBoxData> extraHitBoxes) {
      return this.extraHitBoxes == extraHitBoxes
         ? this
         : new AttackMoveExtras(
            this.stunType,
            this.overrideStun,
            this.lift,
            this.backstab,
            this.blockStun,
            this.staticHeight,
            this.shockwaves,
            this.ipsId,
            this.blockableType,
            this.hitAnimation,
            this.hitSpark,
            extraHitBoxes
         );
   }

   public StunType getStunType() {
      return this.stunType;
   }

   public boolean isOverrideStun() {
      return this.overrideStun;
   }

   public boolean isLift() {
      return this.lift;
   }

   public boolean isBackstab() {
      return this.backstab;
   }

   public int getBlockStun() {
      return this.blockStun;
   }

   public boolean isStaticHeight() {
      return this.staticHeight;
   }

   public boolean isShockwaves() {
      return this.shockwaves;
   }

   public int getIpsId() {
      return this.ipsId;
   }

   @NonNull
   public BlockableType getBlockableType() {
      return this.blockableType;
   }

   public Optional<CommonHitPropertyComponent.HitAnimation> getHitAnimation() {
      return this.hitAnimation;
   }

   public Optional<JParticleType> getHitSpark() {
      return this.hitSpark;
   }

   public Set<HitBoxData> getExtraHitBoxes() {
      return this.extraHitBoxes;
   }

   public void setStunType(StunType stunType) {
      this.stunType = stunType;
   }

   public void setOverrideStun(boolean overrideStun) {
      this.overrideStun = overrideStun;
   }

   public void setLift(boolean lift) {
      this.lift = lift;
   }

   public void setBackstab(boolean backstab) {
      this.backstab = backstab;
   }

   public void setBlockStun(int blockStun) {
      this.blockStun = blockStun;
   }

   public void setStaticHeight(boolean staticHeight) {
      this.staticHeight = staticHeight;
   }

   public void setShockwaves(boolean shockwaves) {
      this.shockwaves = shockwaves;
   }

   public void setIpsId(int ipsId) {
      this.ipsId = ipsId;
   }

   public void setBlockableType(@NonNull BlockableType blockableType) {
      if (blockableType == null) {
         throw new NullPointerException("blockableType is marked non-null but is null");
      } else {
         this.blockableType = blockableType;
      }
   }

   public void setHitAnimation(Optional<CommonHitPropertyComponent.HitAnimation> hitAnimation) {
      this.hitAnimation = hitAnimation;
   }

   public void setHitSpark(Optional<JParticleType> hitSpark) {
      this.hitSpark = hitSpark;
   }

   public void setExtraHitBoxes(Set<HitBoxData> extraHitBoxes) {
      this.extraHitBoxes = extraHitBoxes;
   }

   @Override
   public boolean equals(Object o) {
      if (o == this) {
         return true;
      } else if (!(o instanceof AttackMoveExtras other)) {
         return false;
      } else if (!other.canEqual(this)) {
         return false;
      } else if (this.isOverrideStun() != other.isOverrideStun()) {
         return false;
      } else if (this.isLift() != other.isLift()) {
         return false;
      } else if (this.isBackstab() != other.isBackstab()) {
         return false;
      } else if (this.getBlockStun() != other.getBlockStun()) {
         return false;
      } else if (this.isStaticHeight() != other.isStaticHeight()) {
         return false;
      } else if (this.isShockwaves() != other.isShockwaves()) {
         return false;
      } else if (this.getIpsId() != other.getIpsId()) {
         return false;
      } else {
         Object this$stunType = this.getStunType();
         Object other$stunType = other.getStunType();
         if (this$stunType == null ? other$stunType == null : this$stunType.equals(other$stunType)) {
            Object this$blockableType = this.getBlockableType();
            Object other$blockableType = other.getBlockableType();
            if (this$blockableType == null ? other$blockableType == null : this$blockableType.equals(other$blockableType)) {
               Object this$hitAnimation = this.getHitAnimation();
               Object other$hitAnimation = other.getHitAnimation();
               if (this$hitAnimation == null ? other$hitAnimation == null : this$hitAnimation.equals(other$hitAnimation)) {
                  Object this$hitSpark = this.getHitSpark();
                  Object other$hitSpark = other.getHitSpark();
                  if (this$hitSpark == null ? other$hitSpark == null : this$hitSpark.equals(other$hitSpark)) {
                     Object this$extraHitBoxes = this.getExtraHitBoxes();
                     Object other$extraHitBoxes = other.getExtraHitBoxes();
                     return this$extraHitBoxes == null ? other$extraHitBoxes == null : this$extraHitBoxes.equals(other$extraHitBoxes);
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
      return other instanceof AttackMoveExtras;
   }

   @Override
   public int hashCode() {
      int PRIME = 59;
      int result = 1;
      result = result * 59 + (this.isOverrideStun() ? 79 : 97);
      result = result * 59 + (this.isLift() ? 79 : 97);
      result = result * 59 + (this.isBackstab() ? 79 : 97);
      result = result * 59 + this.getBlockStun();
      result = result * 59 + (this.isStaticHeight() ? 79 : 97);
      result = result * 59 + (this.isShockwaves() ? 79 : 97);
      result = result * 59 + this.getIpsId();
      Object $stunType = this.getStunType();
      result = result * 59 + ($stunType == null ? 43 : $stunType.hashCode());
      Object $blockableType = this.getBlockableType();
      result = result * 59 + ($blockableType == null ? 43 : $blockableType.hashCode());
      Object $hitAnimation = this.getHitAnimation();
      result = result * 59 + ($hitAnimation == null ? 43 : $hitAnimation.hashCode());
      Object $hitSpark = this.getHitSpark();
      result = result * 59 + ($hitSpark == null ? 43 : $hitSpark.hashCode());
      Object $extraHitBoxes = this.getExtraHitBoxes();
      return result * 59 + ($extraHitBoxes == null ? 43 : $extraHitBoxes.hashCode());
   }

   @Override
   public String toString() {
      return "AttackMoveExtras(stunType="
         + this.getStunType()
         + ", overrideStun="
         + this.isOverrideStun()
         + ", lift="
         + this.isLift()
         + ", backstab="
         + this.isBackstab()
         + ", blockStun="
         + this.getBlockStun()
         + ", staticHeight="
         + this.isStaticHeight()
         + ", shockwaves="
         + this.isShockwaves()
         + ", ipsId="
         + this.getIpsId()
         + ", blockableType="
         + this.getBlockableType()
         + ", hitAnimation="
         + this.getHitAnimation()
         + ", hitSpark="
         + this.getHitSpark()
         + ", extraHitBoxes="
         + this.getExtraHitBoxes()
         + ")";
   }

   public AttackMoveExtras(
      StunType stunType,
      boolean overrideStun,
      boolean lift,
      boolean backstab,
      int blockStun,
      boolean staticHeight,
      boolean shockwaves,
      int ipsId,
      @NonNull BlockableType blockableType,
      Optional<CommonHitPropertyComponent.HitAnimation> hitAnimation,
      Optional<JParticleType> hitSpark,
      Set<HitBoxData> extraHitBoxes
   ) {
      if (blockableType == null) {
         throw new NullPointerException("blockableType is marked non-null but is null");
      } else {
         this.stunType = stunType;
         this.overrideStun = overrideStun;
         this.lift = lift;
         this.backstab = backstab;
         this.blockStun = blockStun;
         this.staticHeight = staticHeight;
         this.shockwaves = shockwaves;
         this.ipsId = ipsId;
         this.blockableType = blockableType;
         this.hitAnimation = hitAnimation;
         this.hitSpark = hitSpark;
         this.extraHitBoxes = extraHitBoxes;
      }
   }

   public AttackMoveExtras() {
   }
}
