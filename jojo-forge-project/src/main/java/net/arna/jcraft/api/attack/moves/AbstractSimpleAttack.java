package net.arna.jcraft.api.attack.moves;

import com.mojang.datafixers.Products.P11;
import com.mojang.datafixers.kinds.App;
import com.mojang.datafixers.util.Function10;
import com.mojang.datafixers.util.Function11;
import com.mojang.datafixers.util.Function12;
import com.mojang.datafixers.util.Function13;
import com.mojang.datafixers.util.Function14;
import com.mojang.datafixers.util.Function15;
import com.mojang.datafixers.util.Function16;
import com.mojang.datafixers.util.Function3;
import com.mojang.datafixers.util.Function4;
import com.mojang.datafixers.util.Function5;
import com.mojang.datafixers.util.Function6;
import com.mojang.datafixers.util.Function7;
import com.mojang.datafixers.util.Function8;
import com.mojang.datafixers.util.Function9;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import it.unimi.dsi.fastutil.Pair;
import it.unimi.dsi.fastutil.objects.Object2FloatMap;
import it.unimi.dsi.fastutil.objects.Object2FloatOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectFloatPair;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.AttackData;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.core.HitBoxData;
import net.arna.jcraft.api.attack.enums.BlockableType;
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.misc.JBlockBreaker;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.attack.core.data.AttackMoveExtras;
import net.arna.jcraft.common.attack.core.data.BaseMoveExtras;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.gravity.util.RotationUtil;
import net.arna.jcraft.common.util.ExtraProducts;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public abstract class AbstractSimpleAttack<T extends AbstractSimpleAttack<T, A>, A extends IAttacker<? extends A, ?>> extends AbstractMove<T, A> {
   private final Set<HitBoxData> extraHitBoxes = new HashSet<>();
   private float damage;
   @NonNull
   private StunType stunType = StunType.BURSTABLE;
   private int stun;
   private float hitboxSize;
   private float knockback;
   private float offset;
   private boolean overrideStun;
   private boolean lift = true;
   private boolean canBackstab = true;
   private int blockStun = -1;
   private boolean staticY;
   private boolean doShockwaves = false;
   private int ipsId = 0;
   @Nullable
   private CommonHitPropertyComponent.HitAnimation hitAnimation = CommonHitPropertyComponent.HitAnimation.MID;
   @NonNull
   private BlockableType blockableType = BlockableType.BLOCKABLE;
   @Nullable
   protected JParticleType hitSpark = JParticleType.HIT_SPARK_1;

   protected AbstractSimpleAttack(
      int cooldown, int windup, int duration, float moveDistance, float damage, int stun, float hitboxSize, float knockback, float offset
   ) {
      super(cooldown, windup, duration, moveDistance);
      this.damage = damage;
      this.stun = stun;
      this.hitboxSize = hitboxSize;
      this.knockback = knockback;
      this.offset = offset;
   }

   public T withDamage(float damage) {
      this.damage = damage;
      return this.getThis();
   }

   public T withHitboxSize(float hitboxSize) {
      this.hitboxSize = hitboxSize;
      return this.getThis();
   }

   public T withKnockback(float knockback) {
      this.knockback = knockback;
      return this.getThis();
   }

   public T withOffset(float offset) {
      this.offset = offset;
      return this.getThis();
   }

   public T withStun(int stun) {
      this.stun = stun;
      return this.getThis();
   }

   public T withStunType(@NonNull StunType type) {
      if (type == null) {
         throw new NullPointerException("type is marked non-null but is null");
      } else {
         this.stunType = type;
         return this.getThis();
      }
   }

   public T withOverrideStun() {
      return this.withOverrideStun(true);
   }

   public T withOverrideStun(boolean overrideStun) {
      this.overrideStun = overrideStun;
      return this.getThis();
   }

   public T withLift(boolean lift) {
      this.lift = lift;
      return this.getThis();
   }

   public T withBackstab(boolean canBackstab) {
      this.canBackstab = canBackstab;
      return this.getThis();
   }

   public T withBlockStun(int blockStun) {
      this.blockStun = blockStun;
      return this.getThis();
   }

   public T withStaticY() {
      return this.withStaticY(true);
   }

   public T withStaticY(boolean staticHeight) {
      this.staticY = staticHeight;
      return this.getThis();
   }

   public T withBlockableType(@NonNull BlockableType blockableType) {
      if (blockableType == null) {
         throw new NullPointerException("blockableType is marked non-null but is null");
      } else {
         this.blockableType = blockableType;
         return this.getThis();
      }
   }

   public T withHitAnimation(CommonHitPropertyComponent.HitAnimation hitAnimation) {
      this.hitAnimation = hitAnimation;
      return this.getThis();
   }

   public T withExtraHitBox(double size) {
      return this.withExtraHitBox(new HitBoxData(size));
   }

   public T withExtraHitBox(double forwardOffset, double verticalOffset, double size) {
      return this.withExtraHitBox(new HitBoxData(forwardOffset, verticalOffset, size));
   }

   public T withExtraHitBox(HitBoxData hitBox) {
      this.extraHitBoxes.add(hitBox);
      return this.getThis();
   }

   public T withLaunch() {
      this.withLaunchNoShockwave();
      this.withShockwaves();
      return this.getThis();
   }

   public T withLaunchNoShockwave() {
      this.stunType = StunType.LAUNCH;
      this.overrideStun = true;
      this.hitAnimation = CommonHitPropertyComponent.HitAnimation.LAUNCH;
      return this.getThis();
   }

   public T withShockwaves() {
      return this.withShockwaves(true);
   }

   public T withShockwaves(boolean shockwaves) {
      this.doShockwaves = shockwaves;
      return this.getThis();
   }

   public T withIpsId(int id) {
      this.ipsId = id;
      return this.getThis();
   }

   public T withHitSpark(JParticleType particle) {
      this.hitSpark = particle;
      return this.getThis();
   }

   public AttackMoveExtras getAttackExtras() {
      return AttackMoveExtras.fromMove(this.getThis());
   }

   public int getBlockStun() {
      return this.blockStun < 0 ? (int)(this.damage + 4.0F) : this.blockStun;
   }

   public static AABB createBox(Vec3 center, double size) {
      double axisSize = size / 2.0;
      Vec3 min = center.subtract(axisSize, axisSize, axisSize);
      Vec3 max = center.add(axisSize, axisSize, axisSize);
      return new AABB(min, max);
   }

   public static AABB createBox(Vec3 offsetHeightPos, Vec3 rotVec, Vec3 upVec, HitBoxData data) {
      return createBox(offsetHeightPos.add(rotVec.scale(data.forwardOffset())).add(upVec.scale(data.verticalOffset())), data.size());
   }

   public static Set<LivingEntity> findHits(IAttacker<?, ?> attacker, Vec3 boxCenter, double boxSize, @Nullable DamageSource damageSource) {
      return findHits(attacker, createBox(boxCenter, boxSize), damageSource);
   }

   public static Set<LivingEntity> findHits(IAttacker<?, ?> attacker, AABB box, @Nullable DamageSource damageSource) {
      return findHits(attacker, Set.of(box), damageSource);
   }

   public static Set<LivingEntity> findHits(IAttacker<?, ?> attacker, Set<AABB> boxes, @Nullable DamageSource damageSource) {
      return findHits(attacker, boxes, damageSource, LivingEntity.class);
   }

   public static Set<LivingEntity> findHits(IAttacker<?, ?> attacker, Set<AABB> boxes, @Nullable DamageSource damageSource, boolean mayHitUser) {
      return findHits(attacker, boxes, damageSource, LivingEntity.class, mayHitUser);
   }

   @NonNull
   public static <T extends Entity> Set<T> findHits(IAttacker<?, ?> attacker, @NonNull Set<AABB> boxes, @Nullable DamageSource damageSource, Class<T> type) {
      if (boxes == null) {
         throw new NullPointerException("boxes is marked non-null but is null");
      } else {
         return findHits(attacker, boxes, damageSource, type, false);
      }
   }

   @NonNull
   public static <T extends Entity> Set<T> findHits(
      IAttacker<?, ?> attacker, @NonNull Set<AABB> boxes, @Nullable DamageSource damageSource, Class<T> type, boolean mayHitUser
   ) {
      if (boxes == null) {
         throw new NullPointerException("boxes is marked non-null but is null");
      } else {
         LivingEntity user = attacker.getUser();
         Set<T> result = new HashSet<>();
         Predicate<? super Entity> filter = e -> e != attacker && (mayHitUser || e != user && e != user.getVehicle() && e != JUtils.getStand(user));
         Predicate<? super Entity> isCreativeStand = e -> {
            if (e instanceof StandEntity<?, ?> stand && stand.getUser() instanceof Player player && (player.isCreative() || player.isSpectator())) {
               return true;
            }

            return false;
         };

         for (AABB box : boxes) {
            for (T entity : attacker.getEntityWorld().getEntitiesOfClass(type, box, EntitySelector.NO_CREATIVE_OR_SPECTATOR.and(filter).and(isCreativeStand.negate()))) {
               if (damageSource == null || JUtils.canDamage(damageSource, entity)) {
                  result.add(entity);
               }

               if (entity instanceof StandEntity<?, ?> hitStand && !hitStand.isRemote() && hitStand.hasUser() && type.isInstance(hitStand.getUserOrThrow())) {
                  T hitUser = (T)type.cast(hitStand.getUserOrThrow());
                  if (damageSource == null || JUtils.canDamage(damageSource, hitUser)) {
                     result.add(hitUser);
                  }
               }
            }
         }

         return result;
      }
   }

   @NonNull
   @Override
   public Set<LivingEntity> perform(A attacker, LivingEntity user) {
      Vec3 userRotVec = user.getLookAngle();
      Direction gravDir = GravityChangerAPI.getGravityDirection(user);
      if (gravDir == Direction.UP) {
         userRotVec = new Vec3(userRotVec.x, -userRotVec.y, userRotVec.z);
      }

      Vec3 hPos = this.getOffsetHeightPos(attacker);
      Vec3 rotVec = !this.staticY && !attacker.isRemote() ? userRotVec : getRotVec(attacker);
      Vec3 upVec = new Vec3(gravDir.step()).scale(-1.0);
      if (this.staticY) {
         rotVec = rotVec.with(gravDir.getAxis(), 0.0);
      }

      Vec3 fPos = this.getOffsetForwardPos(attacker, hPos, upVec, rotVec);
      Set<AABB> boxes = this.calculateBoxes(attacker, user, rotVec, upVec, hPos, fPos);
      DamageSource damageSource = attacker.getDamageSource();
      Set<LivingEntity> targets = this.attackBoxes(attacker, boxes, damageSource, fPos);
      if (this.doShockwaves && !targets.isEmpty()) {
         this.createShockwaves(attacker, user);
      }

      this.performHook(attacker, targets, boxes, damageSource, fPos, rotVec);
      return targets;
   }

   protected void performHook(A attacker, Set<LivingEntity> targets, Set<AABB> boxes, DamageSource damageSource, Vec3 forwardPos, Vec3 rotationVector) {
   }

   protected float getBlockDestructionMultiplier(A attacker) {
      return this.getDamage() / 2.5F;
   }

   protected void createShockwaves(A attacker, LivingEntity user) {
      LivingEntity attackerEntity = attacker.getBaseEntity();
      Vec3 shockwavePos = attackerEntity.position();
      shockwavePos = shockwavePos.add(attackerEntity.getLookAngle());
      shockwavePos = shockwavePos.add(
         RotationUtil.vecPlayerToWorld(
            new Vec3(0.0, (double)attackerEntity.getBbHeight() / 2.0 - (double)this.offset, 0.0), GravityChangerAPI.getGravityDirection(user)
         )
      );
      JComponentPlatformUtils.getShockwaveHandler(attacker.getEntityWorld()).addShockwave(shockwavePos, attackerEntity.getLookAngle(), this.damage / 2.5F);
   }

   protected Set<AABB> calculateBoxes(A attacker, LivingEntity user, Vec3 rotVec, Vec3 upVec, Vec3 hPos, Vec3 fPos) {
      if (this.hitboxSize <= 0.0F && this.extraHitBoxes.isEmpty()) {
         return Set.of();
      } else {
         Set<AABB> boxes = new HashSet<>();
         boxes.add(createBox(fPos, (double)this.hitboxSize));
         this.extraHitBoxes.forEach(hitBox -> boxes.add(createBox(hPos, rotVec, upVec, hitBox)));
         return boxes;
      }
   }

   protected final Set<LivingEntity> attackBoxes(A attacker, Set<AABB> boxes, DamageSource damageSource, Vec3 center) {
      JUtils.displayHitboxes(attacker.getEntityWorld(), boxes);
      Set<LivingEntity> targets = findHits(attacker, boxes, damageSource, this.mayHitUser);
      if (targets.isEmpty()) {
         this.breakBlocks(attacker, boxes);
         return Set.of();
      } else {
         targets = this.validateTargets(attacker, targets);
         ServerLevel serverWorld = (ServerLevel)attacker.getEntityWorld();
         RandomSource random = RandomSource.create();
         boolean anyHit = false;
         Vec3 rotVec = getRotVec(attacker);
         Vec3 kbVec = rotVec.scale((double)this.knockback).add(new Vec3(0.0, (double)(Math.abs(this.knockback) / 4.0F), 0.0));

         for (LivingEntity target : targets) {
            Vec3 pos = target.position().add(GravityChangerAPI.getEyeOffset(target).scale(0.65)).subtract(rotVec.scale(0.65));
            boolean blocking = JUtils.isBlocking(target);
            if (blocking) {
               JCraft.createHitsparks(serverWorld, pos.x(), pos.y(), pos.z(), JParticleType.BLOCK_SPARK, 3, 0.0);
            } else {
               JCraft.createHitsparks(serverWorld, pos.x(), pos.y(), pos.z(), JParticleType.PIXEL, 2 + (int)this.damage * 2, 0.5);
               JCraft.createParticle(
                  serverWorld,
                  pos.x + random.nextGaussian() * 0.25,
                  pos.y + random.nextGaussian() * 0.25,
                  pos.z + random.nextGaussian() * 0.25,
                  this.hitSpark
               );
            }

            this.processTarget(attacker, target, kbVec, damageSource);
         }

         return targets;
      }
   }

   @Override
   protected boolean shouldPlayWhiffSound(A attacker) {
      return this.hitboxSize > 0.0F || !this.extraHitBoxes.isEmpty();
   }

   private void breakBlocks(A attacker, Set<AABB> boxes) {
      Level level = attacker.getEntityWorld();
      Object2FloatMap<BlockPos> breakages = boxes.stream()
         .flatMap(
            box -> BlockPos.betweenClosedStream(box)
                  .<BlockPos>map(BlockPos::new)
                  .filter(p -> mayBreak(attacker.getUser(), p))
                  .map(p -> ObjectFloatPair.of(new BlockPos(p), this.getBreakage(attacker, level, p, box)))
         )
         .collect(Collectors.toMap(Pair::left, ObjectFloatPair::rightFloat, (f1, f2) -> f1, Object2FloatOpenHashMap::new));
      JBlockBreaker.setBreakState(level, attacker.getUser(), breakages, attacker.getUser().position());
   }

   protected float getBreakage(A attacker, Level level, BlockPos pos, AABB box) {
      double distance = pos.getCenter().distanceTo(box.getCenter());
      double mult = Mth.clamp(1.5 - distance, 0.0, 1.0);
      mult *= mult;
      float strength = this.getBlockDestructionMultiplier(attacker) * JServerConfig.BLOCK_BREAKAGE_MULTIPLIER.getValue();
      return (float)((double)JBlockBreaker.calcBreakage(level, pos, strength) * mult);
   }

   protected void processTarget(A attacker, LivingEntity target, Vec3 kbVec, DamageSource damageSource) {
      Attacks.damageLogic(
         attacker.getEntityWorld(),
         target,
         new AttackData(
            kbVec,
            this.stun,
            this.stunType.ordinal(),
            this.overrideStun,
            this.damage,
            this.lift,
            this.getBlockStun(),
            damageSource,
            attacker.getUserOrThrow(),
            this.hitAnimation,
            attacker.getMoveUsage(),
            this.canBackstab,
            this.blockableType.isNonBlockable(),
            true
         )
      );
   }

   protected Set<LivingEntity> validateTargets(A attacker, Set<LivingEntity> targets) {
      targets.removeIf(target -> !target.isAlive());
      return targets;
   }

   protected Vec3 getOffsetForwardPos(A attacker, Vec3 offsetHeightPos, Vec3 upVec, Vec3 rotVec) {
      return offsetHeightPos.add(rotVec.scale((double)this.getMoveDistance())).add(upVec.scale((double)(-this.offset)));
   }

   @NonNull
   protected T copyExtras(@NonNull T base) {
      if (base == null) {
         throw new NullPointerException("base is marked non-null but is null");
      } else {
         AbstractSimpleAttack<T, A> cast = super.copyExtras(base);
         cast.extraHitBoxes.addAll(this.extraHitBoxes);
         cast.stunType = this.stunType;
         cast.overrideStun = this.overrideStun;
         cast.lift = this.lift;
         cast.canBackstab = this.canBackstab;
         cast.doShockwaves = this.doShockwaves;
         cast.ipsId = this.ipsId;
         cast.blockStun = this.blockStun;
         cast.staticY = this.staticY;
         cast.blockableType = this.blockableType;
         cast.hitSpark = this.hitSpark;
         cast.hitAnimation = this.hitAnimation;
         return base;
      }
   }

   public Set<HitBoxData> getExtraHitBoxes() {
      return this.extraHitBoxes;
   }

   public float getDamage() {
      return this.damage;
   }

   @NonNull
   public StunType getStunType() {
      return this.stunType;
   }

   public int getStun() {
      return this.stun;
   }

   public float getHitboxSize() {
      return this.hitboxSize;
   }

   public float getKnockback() {
      return this.knockback;
   }

   public float getOffset() {
      return this.offset;
   }

   public boolean isOverrideStun() {
      return this.overrideStun;
   }

   public boolean isLift() {
      return this.lift;
   }

   public boolean isCanBackstab() {
      return this.canBackstab;
   }

   public boolean isStaticY() {
      return this.staticY;
   }

   public boolean isDoShockwaves() {
      return this.doShockwaves;
   }

   public int getIpsId() {
      return this.ipsId;
   }

   @Nullable
   public CommonHitPropertyComponent.HitAnimation getHitAnimation() {
      return this.hitAnimation;
   }

   @NonNull
   public BlockableType getBlockableType() {
      return this.blockableType;
   }

   @Nullable
   public JParticleType getHitSpark() {
      return this.hitSpark;
   }

   @FunctionalInterface
   public interface TargetProcessor<A extends IAttacker<? extends A, ?>> {
      void processTarget(A var1, LivingEntity var2, Vec3 var3, DamageSource var4, boolean var5);
   }

   protected abstract static class Type<M extends AbstractSimpleAttack<? extends M, ?>> extends AbstractMove.Type<M> {
      protected RecordCodecBuilder<M, AttackMoveExtras> attackExtras() {
         return AttackMoveExtras.CODEC.fieldOf("attack_extras").forGetter(AbstractSimpleAttack::getAttackExtras);
      }

      protected RecordCodecBuilder<M, Float> damage() {
         return Codec.FLOAT.fieldOf("damage").forGetter(AbstractSimpleAttack::getDamage);
      }

      protected RecordCodecBuilder<M, Integer> stun() {
         return Codec.INT.fieldOf("stun").forGetter(AbstractSimpleAttack::getStun);
      }

      protected RecordCodecBuilder<M, Float> hitboxSize() {
         return Codec.FLOAT.fieldOf("hitbox_size").forGetter(AbstractSimpleAttack::getHitboxSize);
      }

      protected RecordCodecBuilder<M, Float> knockback() {
         return Codec.FLOAT.fieldOf("knockback").forGetter(AbstractSimpleAttack::getKnockback);
      }

      protected RecordCodecBuilder<M, Float> offset() {
         return Codec.FLOAT.fieldOf("offset").forGetter(AbstractSimpleAttack::getOffset);
      }

      protected BiFunction<BaseMoveExtras, AttackMoveExtras, M> applyAttackExtras(Supplier<M> function) {
         return (extras, attackExtras) -> attackExtras.apply(extras.apply(function.get()));
      }

      protected <T1> Function3<BaseMoveExtras, AttackMoveExtras, T1, M> applyAttackExtras(Function<T1, M> function) {
         return (extras, attackExtras, t1) -> attackExtras.apply(extras.apply(function.apply((T1)t1)));
      }

      protected <T1, T2> Function4<BaseMoveExtras, AttackMoveExtras, T1, T2, M> applyAttackExtras(BiFunction<T1, T2, M> function) {
         return (extras, attackExtras, t1, t2) -> attackExtras.apply(extras.apply(function.apply((T1)t1, (T2)t2)));
      }

      protected <T1, T2, T3> Function5<BaseMoveExtras, AttackMoveExtras, T1, T2, T3, M> applyAttackExtras(Function3<T1, T2, T3, M> function) {
         return (extras, attackExtras, t1, t2, t3) -> attackExtras.apply(extras.apply(function.apply(t1, t2, t3)));
      }

      protected <T1, T2, T3, T4> Function6<BaseMoveExtras, AttackMoveExtras, T1, T2, T3, T4, M> applyAttackExtras(Function4<T1, T2, T3, T4, M> function) {
         return (extras, attackExtras, t1, t2, t3, t4) -> attackExtras.apply(extras.apply(function.apply(t1, t2, t3, t4)));
      }

      protected <T1, T2, T3, T4, T5> Function7<BaseMoveExtras, AttackMoveExtras, T1, T2, T3, T4, T5, M> applyAttackExtras(
         Function5<T1, T2, T3, T4, T5, M> function
      ) {
         return (extras, attackExtras, t1, t2, t3, t4, t5) -> attackExtras.apply(extras.apply(function.apply(t1, t2, t3, t4, t5)));
      }

      protected <T1, T2, T3, T4, T5, T6> Function8<BaseMoveExtras, AttackMoveExtras, T1, T2, T3, T4, T5, T6, M> applyAttackExtras(
         Function6<T1, T2, T3, T4, T5, T6, M> function
      ) {
         return (extras, attackExtras, t1, t2, t3, t4, t5, t6) -> attackExtras.apply(extras.apply(function.apply(t1, t2, t3, t4, t5, t6)));
      }

      protected <T1, T2, T3, T4, T5, T6, T7> Function9<BaseMoveExtras, AttackMoveExtras, T1, T2, T3, T4, T5, T6, T7, M> applyAttackExtras(
         Function7<T1, T2, T3, T4, T5, T6, T7, M> function
      ) {
         return (extras, attackExtras, t1, t2, t3, t4, t5, t6, t7) -> attackExtras.apply(
               extras.apply(function.apply(t1, t2, t3, t4, t5, t6, t7))
            );
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8> Function10<BaseMoveExtras, AttackMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, M> applyAttackExtras(
         Function8<T1, T2, T3, T4, T5, T6, T7, T8, M> function
      ) {
         return (extras, attackExtras, t1, t2, t3, t4, t5, t6, t7, t8) -> attackExtras.apply(
               extras.apply(function.apply(t1, t2, t3, t4, t5, t6, t7, t8))
            );
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9> Function11<BaseMoveExtras, AttackMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, M> applyAttackExtras(
         Function9<T1, T2, T3, T4, T5, T6, T7, T8, T9, M> function
      ) {
         return (extras, attackExtras, t1, t2, t3, t4, t5, t6, t7, t8, t9) -> attackExtras.apply(
               extras.apply(function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9))
            );
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> Function12<BaseMoveExtras, AttackMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, M> applyAttackExtras(
         Function10<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, M> function
      ) {
         return (extras, attackExtras, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10) -> attackExtras.apply(
               extras.apply(function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10))
            );
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> Function13<BaseMoveExtras, AttackMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, M> applyAttackExtras(
         Function11<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, M> function
      ) {
         return (extras, attackExtras, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11) -> attackExtras.apply(
               extras.apply(function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11))
            );
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> Function14<BaseMoveExtras, AttackMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, M> applyAttackExtras(
         Function12<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, M> function
      ) {
         return (extras, attackExtras, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12) -> attackExtras.apply(
               extras.apply(function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12))
            );
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13> Function15<BaseMoveExtras, AttackMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, M> applyAttackExtras(
         Function13<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, M> function
      ) {
         return (extras, attackExtras, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13) -> attackExtras.apply(
               extras.apply(function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13))
            );
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14> Function16<BaseMoveExtras, AttackMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, M> applyAttackExtras(
         Function14<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, M> function
      ) {
         return (extras, attackExtras, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14) -> attackExtras.apply(
               extras.apply(function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14))
            );
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15> ExtraProducts.P17.Function17<BaseMoveExtras, AttackMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, M> applyAttackExtras(
         Function15<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, M> function
      ) {
         return (extras, attackExtras, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15) -> attackExtras.apply(
               extras.apply((M)function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15))
            );
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16> ExtraProducts.P18.Function18<BaseMoveExtras, AttackMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, M> applyAttackExtras(
         Function16<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, M> function
      ) {
         return (extras, attackExtras, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16) -> attackExtras.apply(
               extras.apply((M)function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16))
            );
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17> ExtraProducts.P19.Function19<BaseMoveExtras, AttackMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, M> applyAttackExtras(
         ExtraProducts.P17.Function17<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, M> function
      ) {
         return (extras, attackExtras, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16, t17) -> attackExtras.apply(
               extras.apply(function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16, t17))
            );
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18> ExtraProducts.P20.Function20<BaseMoveExtras, AttackMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18, M> applyAttackExtras(
         ExtraProducts.P18.Function18<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18, M> function
      ) {
         return (extras, attackExtras, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16, t17, t18) -> attackExtras.apply(
               extras.apply(function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16, t17, t18))
            );
      }

      protected P11<Mu<M>, BaseMoveExtras, AttackMoveExtras, Integer, Integer, Integer, Float, Float, Integer, Float, Float, Float> attackDefault(
         Instance<M> instance
      ) {
         return instance.group(
            this.extras(),
            this.attackExtras(),
            this.cooldown(),
            this.windup(),
            this.duration(),
            this.moveDistance(),
            this.damage(),
            this.stun(),
            this.hitboxSize(),
            this.knockback(),
            this.offset()
         );
      }

      protected App<Mu<M>, M> attackDefault(Instance<M> instance, Function9<Integer, Integer, Integer, Float, Float, Integer, Float, Float, Float, M> function) {
         return this.attackDefault(instance).apply(instance, this.applyAttackExtras(function));
      }
   }
}
