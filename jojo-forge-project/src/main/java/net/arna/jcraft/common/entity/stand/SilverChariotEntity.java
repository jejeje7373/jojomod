package net.arna.jcraft.common.entity.stand;

import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.ArrayList;
import java.util.List;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.dispatch.command.action.AzAction;
import mod.azure.azurelib.animation.dispatch.command.action.impl.controller.AzControllerSetAnimationSpeedAction;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.conditions.HoldingAnubisCondition;
import net.arna.jcraft.common.attack.moves.shared.BarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.MainBarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleHoldableMove;
import net.arna.jcraft.common.attack.moves.shared.SimpleMultiHitAttack;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.attack.moves.silverchariot.ArmorOffAttack;
import net.arna.jcraft.common.attack.moves.silverchariot.CircleSlashAttack;
import net.arna.jcraft.common.attack.moves.silverchariot.CleaveAttack;
import net.arna.jcraft.common.attack.moves.silverchariot.GodOfDeathAttack;
import net.arna.jcraft.common.attack.moves.silverchariot.GodOfDeathHitAttack;
import net.arna.jcraft.common.attack.moves.silverchariot.LastShotAttack;
import net.arna.jcraft.common.attack.moves.silverchariot.RayDartAttack;
import net.arna.jcraft.common.attack.moves.silverchariot.SCChargeAttack;
import net.arna.jcraft.common.attack.moves.silverchariot.SCCounterAttack;
import net.arna.jcraft.common.attack.moves.silverchariot.SilverChariotTossMove;
import net.arna.jcraft.common.attack.moves.silverchariot.SpinBarrageAttack;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class SilverChariotEntity extends StandEntity<SilverChariotEntity, SilverChariotEntity.State> {
   public static final MoveSet<SilverChariotEntity, SilverChariotEntity.State> DEFAULT_MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.SILVER_CHARIOT, SilverChariotEntity::registerDefaultMoves, SilverChariotEntity.class, SilverChariotEntity.State.class
   );
   public static final MoveSet<SilverChariotEntity, SilverChariotEntity.State> POSSESSED_MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.SILVER_CHARIOT, "possessed", SilverChariotEntity::registerPossessedMoves, SilverChariotEntity.class, SilverChariotEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleRotation(225.0F)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.silverchariot"))
            .proCount(4)
            .conCount(3)
            .freeSpace(
               Component.literal(
                  "BNBs:\n    (Armor ON) Stab>Barrage>Cleave>Spinning Blade>Shooting Star>Stab\n    (Armor ON) Shooting Star>Stab>Barrage>Impaling Thrust\n    (Armor OFF) Shooting Star>Stab>Spinning Blade>Barrage>Stab>Cleave>Impaling Thrust\n    (Armor OFF) Stab>Spinning Blade>Barrage>Shooting Star>Cleave>Stab\n    (Armor OFF) Impaling Thrust>dash>Barrage>...\n"
               )
            )
            .skinName(Component.literal("Gold Chariot"))
            .skinName(Component.literal("OVA"))
            .skinName(Component.literal("Vento"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.SC_SUMMON))
      .build();
   public static final StandData POSSESSED_DATA = DATA.withInfo(
      info -> info.freeSpace(Component.literal("BNBs:\n    Charge>Stab>Barrage>Stab>Spinning Blade>Divine Blade>Stab~Stab\n    Barrage>God of Death"))
   );
   public static final SimpleAttack<SilverChariotEntity> THRUST = (SimpleAttack<SilverChariotEntity>)((SimpleAttack<SilverChariotEntity>)((SimpleAttack<SilverChariotEntity>)((SimpleAttack<SilverChariotEntity>)((SimpleAttack<SilverChariotEntity>)((SimpleAttack<SilverChariotEntity>)new SimpleAttack<>(
                        0, 9, 20, 0.75F, 6.0F, 22, 1.5F, 1.4F, -0.1F
                     )
                     .withAnim(SilverChariotEntity.State.THRUST))
                  .withSound(JSoundRegistry.SC_THRUST))
               .withBlockStun(5))
            .withExtraHitBox(2.0, 0.1, 1.0))
         .withImpactSound(JSoundRegistry.IMPACT_9))
      .withInfo(Component.literal("Thrust"), Component.literal("Longer range combo starter. Good stun and bad blockstun."));
   public static final SimpleAttack<SilverChariotEntity> LIGHT_FOLLOWUP = (SimpleAttack<SilverChariotEntity>)((SimpleAttack<SilverChariotEntity>)((SimpleAttack<SilverChariotEntity>)((SimpleAttack<SilverChariotEntity>)((SimpleAttack<SilverChariotEntity>)((SimpleAttack<SilverChariotEntity>)new SimpleAttack<>(
                        0, 6, 14, 0.65F, 6.0F, 12, 1.5F, 1.2F, -0.1F
                     )
                     .withAnim(SilverChariotEntity.State.LIGHT_FOLLOWUP))
                  .withImpactSound(JSoundRegistry.IMPACT_1))
               .withLaunch())
            .withBlockStun(4))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Slash"), Component.literal("Quick combo finisher."));
   public static final SimpleAttack<SilverChariotEntity> LIGHT = SimpleAttack.<SilverChariotEntity>lightAttack(5, 9, 0.65F, 5.0F, 11, 0.15F, -0.1F)
      .withCrouchingVariant(THRUST)
      .withFollowup(LIGHT_FOLLOWUP)
      .withSound(JSoundRegistry.SC_POKE)
      .withInfo(Component.literal("Stab"), Component.literal("Quick combo starter, links into Spinning Blade while armor is off."));
   public static final MainBarrageAttack<SilverChariotEntity> BARRAGE = (MainBarrageAttack<SilverChariotEntity>)((MainBarrageAttack<SilverChariotEntity>)new MainBarrageAttack<>(
            240, 0, 40, 0.65F, 0.9F, 25, 2.25F, 0.1F, 0.0F, 3, 1.25F
         )
         .withSound(JSoundRegistry.SC_BARRAGE))
      .withInfo(Component.literal("Barrage"), Component.literal("fast reliable combo starter/extender, high stun"));
   public static final SimpleAttack<SilverChariotEntity> HEAVY = (SimpleAttack<SilverChariotEntity>)((SimpleAttack<SilverChariotEntity>)((SimpleAttack<SilverChariotEntity>)((SimpleAttack<SilverChariotEntity>)((SimpleAttack<SilverChariotEntity>)((SimpleAttack<SilverChariotEntity>)((SimpleAttack<SilverChariotEntity>)new SimpleAttack<>(
                           28, 20, 28, 0.65F, 8.0F, 10, 2.0F, 1.5F, 0.0F
                        )
                        .withExtraHitBox(2.0, 0.1, 1.0))
                     .withSound(JSoundRegistry.SC_HEAVY))
                  .withHitSpark(JParticleType.HIT_SPARK_3))
               .withHyperArmor())
            .withLaunch())
         .withImpactSound(JSoundRegistry.IMPACT_8))
      .withInfo(Component.literal("Impaling Thrust"), Component.literal("Slow, uninterruptible launcher."));
   public static final SpinBarrageAttack<SilverChariotEntity> ANUBIS_SPIN_BARRAGE = ((SpinBarrageAttack<SilverChariotEntity>)new SpinBarrageAttack<>(
            0, 7, 24, 0.65F, 1.0F, 10, 2.0F, 0.15F, -0.2F, 2
         )
         .withAnim(SilverChariotEntity.State.SPIN_2))
      .withCondition(HoldingAnubisCondition.holdingAnubis())
      .withSound(JSoundRegistry.SC_SPIN)
      .withInfo(Component.literal("Divine Blade"), Component.literal("Fast reliable combo starter/extender, low stun."));
   public static final LastShotAttack LAST_SHOT = new LastShotAttack(100, 12, 15, 1.0F)
      .withAnim(SilverChariotEntity.State.LAST_SHOT)
      .withInfo(
         Component.literal("Last Shot"),
         Component.literal("Silver Chariot fires his rapier, which can bounce 5 times off walls, nerfs all hitboxes and damage by 25% until returned.")
      );
   public static final BarrageAttack<SilverChariotEntity> SPIN_BARRAGE = new BarrageAttack<SilverChariotEntity>(
         100, 10, 24, 0.65F, 1.0F, 10, 2.0F, 0.1F, -0.2F, 2
      )
      .withCrouchingVariant(LAST_SHOT)
      .withFollowup(ANUBIS_SPIN_BARRAGE)
      .withFollowupFrame(6)
      .withSound(JSoundRegistry.SC_SPIN)
      .withInfo(Component.literal("Spinning Blade"), Component.literal("Fast reliable combo starter/extender, low stun."));
   public static final RayDartAttack<SilverChariotEntity> RAY_DART_LOW = (RayDartAttack<SilverChariotEntity>)((RayDartAttack<SilverChariotEntity>)((RayDartAttack<SilverChariotEntity>)((RayDartAttack<SilverChariotEntity>)((RayDartAttack<SilverChariotEntity>)new RayDartAttack<>(
                     100, 10, 18, 0.65F, 6.0F, 20, 1.75F, 0.25F, 0.2F
                  )
                  .withSound(JSoundRegistry.SC_CHARGE))
               .withSound(SoundEvents.PLAYER_ATTACK_SWEEP))
            .withBlockStun(9))
         .withImpactSound(JSoundRegistry.IMPACT_9))
      .withInfo(Component.literal("Lacerate"), Component.literal("Anubis Chariot and the user charge forward, high stun, low blockstun."));
   public static final RayDartAttack<SilverChariotEntity> RAY_DART_HIGH = new RayDartAttack<SilverChariotEntity>(
         100, 12, 20, 0.65F, 6.0F, 15, 2.0F, 0.25F, 0.2F
      )
      .withCrouchingVariant(RAY_DART_LOW)
      .withSound(JSoundRegistry.SC_CHARGE)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withBlockStun(16)
      .withExtraHitBox(1.0, 1.0, 1.0)
      .withInfo(Component.literal("Split"), Component.literal("Anubis Chariot and the user charge forward, low stun, high blockstun."));
   public static final CleaveAttack<SilverChariotEntity> CLEAVE = (CleaveAttack<SilverChariotEntity>)((CleaveAttack<SilverChariotEntity>)((CleaveAttack<SilverChariotEntity>)((CleaveAttack<SilverChariotEntity>)new CleaveAttack<>(
                  0, 12, 21, 0.75F, 9.0F, 20, 2.5F, 0.8F, 0.0F
               )
               .withSound(JSoundRegistry.SC_CLEAVE))
            .withImpactSound(SoundEvents.PLAYER_ATTACK_SWEEP))
         .withArmor(1))
      .withInfo(Component.literal("Cleave"), Component.literal("Silver Chariot detaches from the user, delivering an armored, combo-starting slice."));
   public static final SCChargeAttack CHARGE = new SCChargeAttack(280, 5, 19, 8.0F, 6.0F, 18, 1.5F, 0.25F, 0.0F)
      .withSound(JSoundRegistry.SC_SUMMON)
      .withBackstab(false)
      .withInfo(
         Component.literal("Shooting Star"),
         Component.literal("Silver Chariot detaches from the user and charges in the looked direction, combo starter/extender.")
      );
   public static final SCCounterAttack COUNTER = new SCCounterAttack(480, 4, 34, 0.5F)
      .withInfo(Component.literal("Counter"), Component.literal("0.2s windup, 1.5s duration, stuns when hit."));
   public static final SimpleMultiHitAttack<SilverChariotEntity> GOD_OF_DEATH_FINAL = (SimpleMultiHitAttack<SilverChariotEntity>)((SimpleMultiHitAttack<SilverChariotEntity>)((SimpleMultiHitAttack<SilverChariotEntity>)((SimpleMultiHitAttack<SilverChariotEntity>)new SimpleMultiHitAttack<>(
                  0, 59, 0.65F, 6.0F, 20, 2.5F, 1.25F, 0.0F, IntSet.of(54)
               )
               .withImpactSound(JSoundRegistry.IMPACT_7))
            .withLaunch())
         .withHitSpark(JParticleType.HIT_SPARK_3))
      .withInfo(Component.literal("God of Death (Final Hit)"), Component.empty());
   public static final GodOfDeathHitAttack<SilverChariotEntity> GOD_OF_DEATH_HIT = new GodOfDeathHitAttack<SilverChariotEntity>(
         0, 59, 0.65F, 4.5F, 32, 2.0F, 0.25F, 0.0F, IntSet.of(13, 23)
      )
      .withFollowup(GOD_OF_DEATH_FINAL)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withStunType(StunType.UNBURSTABLE)
      .withInfo(Component.literal("God of Death (Hit)"), Component.empty());
   public static final GodOfDeathAttack GOD_OF_DEATH = new GodOfDeathAttack(1000, 23, 28, 0.65F, 4.0F, 40, 1.75F, 0.0F, 0.0F)
      .withFollowup(GOD_OF_DEATH_HIT)
      .withStunType(StunType.UNBURSTABLE)
      .withInfo(Component.literal("God of Death"), Component.literal("High-damage beatdown, 1.5s stun on whiff, cannot be combo broken."));
   public static final ArmorOffAttack ARMOR_OFF = new ArmorOffAttack(1200, 6, 15, 0.65F, 4.0F, 7, 1.75F, 0.75F, 0.0F)
      .withSound(JSoundRegistry.SC_ARMOROFF)
      .withLaunch()
      .withInfo(Component.literal("Armor Off"), Component.literal("25s of faster moves."));
   public static final CircleSlashAttack<SilverChariotEntity> CIRCLE_SLASH = (CircleSlashAttack<SilverChariotEntity>)((CircleSlashAttack<SilverChariotEntity>)((CircleSlashAttack<SilverChariotEntity>)((CircleSlashAttack<SilverChariotEntity>)new CircleSlashAttack<>(
                  0, 2, 20, 0.65F, 5.0F, 20, 1.75F, 0.0F, 0.0F
               )
               .withExtraHitBox(-0.65, 0.0, 2.0))
            .withLaunch())
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Circle Slash (Hit)"), Component.empty());
   public static final SimpleHoldableMove<SilverChariotEntity> CIRCLE_CHARGE = new SimpleHoldableMove<SilverChariotEntity>(0, 101, 100, 0.65F, 15)
      .withFollowup(CIRCLE_SLASH.withAnim(SilverChariotEntity.State.CIRCLE_SLASH))
      .withArmor(2)
      .withInfo(
         Component.literal("Circle Slash"),
         Component.literal("2 armor points.\nCan be held, and released 0.75s in.\nDepending on how much you hold, the damage and launch height increase.")
      );
   public static final SilverChariotTossMove TOSS = new SilverChariotTossMove(0, 1, 1, 0.75F, 0.08F).withAnim(SilverChariotEntity.State.ITEM_TOSS);
   public static final TossChargeMove<SilverChariotEntity> TOSS_CHARGE = new TossChargeMove<SilverChariotEntity>(40, 21, 20, 1.0F, 5).withFollowup(TOSS);
   private static final EntityDataAccessor<Boolean> HAS_RAPIER = SynchedEntityData.defineId(SilverChariotEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Integer> MODE = SynchedEntityData.defineId(SilverChariotEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Integer> ARMOR_TIME = SynchedEntityData.defineId(SilverChariotEntity.class, EntityDataSerializers.INT);
   public static final double ARMORLESS_WINDUP_FACTOR = 0.67;
   private static final AzCommand POSSESSED_SUMMON = AzCommand.create("base_controller", "summon_possessed");

   public SilverChariotEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.SILVER_CHARIOT.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(0.4F, 0.5F, 1.0F), new Vector3f(0.9F, 0.6F, 0.3F), new Vector3f(0.6F, 0.7F, 1.0F), new Vector3f(0.8F, 0.8F, 0.8F)
      };
   }

   @Override
   public Vector3f getAuraColor() {
      return this.isPossessed() ? new Vector3f(1.0F, 0.0F, 0.0F) : super.getAuraColor();
   }

   @Override
   public void playSummonAnimation() {
      if (this.isPossessed()) {
         POSSESSED_SUMMON.sendForEntity(this);
      } else {
         super.playSummonAnimation();
      }
   }

   @Override
   protected void switchMoveSet(String name) {
      Vec3 lookDir = this.getMoveMap().findMoveByType(SCChargeAttack.class).map(SCChargeAttack::getLookDir).orElse(null);
      super.switchMoveSet(name);
      this.getMoveMap().findMoveByType(SCChargeAttack.class).ifPresent(m -> m.setLookDir(lookDir));
   }

   @Override
   public StandData getStandData() {
      return this.isPossessed() ? StandTypeUtil.getStandData(JCraft.id("silver_chariot_possessed")) : super.getStandData();
   }

   @Override
   public int getModeOrdinal() {
      return this.getMode().ordinal();
   }

   public int getArmorTime() {
      return (Integer)this.entityData.get(ARMOR_TIME);
   }

   public void setArmorTime(int armorTime) {
      this.entityData.set(ARMOR_TIME, armorTime);
   }

   public int decrementArmorTime() {
      this.setArmorTime(this.getArmorTime() - 1);
      return this.getArmorTime();
   }

   private static void registerDefaultMoves(MoveMap<SilverChariotEntity, SilverChariotEntity.State> moves) {
      moves.registerImmediate(MoveClass.LIGHT, LIGHT, SilverChariotEntity.State.STAB);
      moves.register(MoveClass.HEAVY, HEAVY, SilverChariotEntity.State.HEAVY);
      moves.register(MoveClass.BARRAGE, BARRAGE, SilverChariotEntity.State.BARRAGE);
      moves.registerImmediate(MoveClass.SPECIAL1, SPIN_BARRAGE, SilverChariotEntity.State.SPIN);
      moves.register(MoveClass.SPECIAL2, CHARGE, SilverChariotEntity.State.P_CHARGE);
      moves.register(MoveClass.SPECIAL3, CLEAVE, SilverChariotEntity.State.CLEAVE);
      moves.register(MoveClass.ULTIMATE, ARMOR_OFF, SilverChariotEntity.State.ARMOR_OFF);
      moves.register(MoveClass.UTILITY, CIRCLE_CHARGE, SilverChariotEntity.State.CIRCLE_CHARGE).withFollowup(SilverChariotEntity.State.CIRCLE_SLASH);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, SilverChariotEntity.State.ITEM_TOSS_CHARGE).withFollowup(SilverChariotEntity.State.ITEM_TOSS);
   }

   private static void registerPossessedMoves(MoveMap<SilverChariotEntity, SilverChariotEntity.State> moves) {
      moves.registerImmediate(MoveClass.LIGHT, LIGHT, SilverChariotEntity.State.STAB);
      moves.register(MoveClass.HEAVY, HEAVY, SilverChariotEntity.State.HEAVY);
      moves.register(MoveClass.BARRAGE, BARRAGE, SilverChariotEntity.State.BARRAGE);
      moves.registerImmediate(MoveClass.SPECIAL1, SPIN_BARRAGE, SilverChariotEntity.State.SPIN);
      moves.register(MoveClass.SPECIAL2, RAY_DART_HIGH, SilverChariotEntity.State.CHARGE_HIGH).withCrouchingVariant(SilverChariotEntity.State.CHARGE_LOW);
      moves.register(MoveClass.SPECIAL3, COUNTER, SilverChariotEntity.State.COUNTER);
      moves.register(MoveClass.ULTIMATE, GOD_OF_DEATH, SilverChariotEntity.State.BEAT_DOWN_START);
      moves.register(MoveClass.UTILITY, CIRCLE_CHARGE, SilverChariotEntity.State.CIRCLE_CHARGE).withFollowup(SilverChariotEntity.State.CIRCLE_SLASH);
   }

   public SilverChariotEntity.Mode getMode() {
      return SilverChariotEntity.Mode.values()[this.entityData.get(MODE)];
   }

   public void setMode(SilverChariotEntity.Mode mode) {
      this.entityData.set(MODE, mode.ordinal());
   }

   public boolean hasRapier() {
      return (Boolean)this.entityData.get(HAS_RAPIER);
   }

   public void setHasRapier(boolean hasRapier) {
      this.entityData.set(HAS_RAPIER, hasRapier);
   }

   @Override
   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(HAS_RAPIER, true);
      this.entityData.define(MODE, SilverChariotEntity.Mode.REGULAR.ordinal());
      this.entityData.define(ARMOR_TIME, 0);
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      return this.tryFollowUp(moveClass, MoveClass.LIGHT) || super.initMove(moveClass);
   }

   public boolean handleMove(AbstractMove<?, ? super SilverChariotEntity> move, CooldownType cooldownType, SilverChariotEntity.State animState) {
      if (!move.canBeInitiated(this)) {
         return false;
      } else {
         LivingEntity user = this.getUserOrThrow();
         CommonCooldownsComponent cooldowns = JComponentPlatformUtils.getCooldowns(user);
         int cooldown = cooldowns.getCooldown(cooldownType);
         if (cooldown > 0) {
            return false;
         } else {
            AbstractMove<?, ? super SilverChariotEntity> attackRef = move.copy();
            if (this.getMode() == SilverChariotEntity.Mode.ARMORLESS) {
               attackRef.withWindup((int)((double)attackRef.getWindup() * 0.67));
               attackRef.withDuration((int)((double)attackRef.getDuration() * 0.67));
            }

            if (!this.hasRapier() && attackRef instanceof AbstractSimpleAttack<?, ?> simpleAttackRef) {
               simpleAttackRef.withHitboxSize(simpleAttackRef.getHitboxSize() * 0.75F);
               simpleAttackRef.withDamage(simpleAttackRef.getDamage() * 0.75F);
            }

            this.setMove(attackRef, animState);
            cooldowns.setCooldown(cooldownType, move.getCooldown());
            return true;
         }
      }
   }

   public boolean isPossessed() {
      return this.getMode() == SilverChariotEntity.Mode.POSSESSED;
   }

   @Override
   public void tick() {
      super.tick();
      if (this.hasUser()) {
         LivingEntity user = this.getUserOrThrow();
         SilverChariotEntity.Mode mode = this.getMode();
         if (this.level().isClientSide) {
            if (mode == SilverChariotEntity.Mode.POSSESSED) {
               for (int i = 0; i < 16; i++) {
                  this.level()
                     .addParticle(
                        ParticleTypes.ASH,
                        this.getX() + this.random.nextDouble() - 0.5,
                        this.getY() + this.random.nextDouble() * 0.25 + 0.5,
                        this.getZ() + this.random.nextDouble() - 0.5,
                        0.0,
                        0.0,
                        0.0
                     );
               }
            }
         } else {
            boolean hasAnubis = this.getOffhandItem().is((Item)JItemRegistry.ANUBIS.get()) || user.getMainHandItem().getItem() == JItemRegistry.ANUBIS.get();
            if (user instanceof Player player) {
               hasAnubis |= player.getInventory().contains(((Item)JItemRegistry.ANUBIS.get()).getDefaultInstance());
               if (this.getCurrentMove() == null) {
                  player.addItem(this.getOffhandItem());
                  this.getOffhandItem().shrink(1);
               }
            } else if (!this.hasRapier() && this.random.nextFloat() < 0.1F) {
               this.desummon();
            }

            if (hasAnubis && mode != SilverChariotEntity.Mode.POSSESSED) {
               this.setMode(SilverChariotEntity.Mode.POSSESSED);
               this.switchMoveSet(POSSESSED_MOVE_SET.getName());
            } else if (!hasAnubis && mode == SilverChariotEntity.Mode.POSSESSED) {
               this.setMode(SilverChariotEntity.Mode.REGULAR);
               this.switchMoveSet(DEFAULT_MOVE_SET.getName());
            }
         }
      }
   }

   @NonNull
   public SilverChariotEntity getThis() {
      return this;
   }

   protected SilverChariotEntity.State[] getStateValues() {
      return SilverChariotEntity.State.values();
   }

   public SilverChariotEntity.State getBlockState() {
      return SilverChariotEntity.State.BLOCK;
   }

   public static enum Mode {
      REGULAR,
      ARMORLESS,
      POSSESSED;
   }

   public static enum State implements StandAnimationState<SilverChariotEntity> {
      IDLE(AzCommand.create("base_controller", "animation.silverchariot.idle", AzPlayBehaviors.LOOP)),
      STAB(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.stab", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      THRUST(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.thrust", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.silverchariot.block", AzPlayBehaviors.LOOP)),
      HEAVY(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.heavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.barrage", AzPlayBehaviors.LOOP)),
      SPIN(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.spin", AzPlayBehaviors.LOOP)),
      SPIN_2(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.spin_2", AzPlayBehaviors.LOOP)),
      CHARGE_LOW(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.charge_low", AzPlayBehaviors.LOOP)),
      CHARGE_HIGH(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.charge_high", AzPlayBehaviors.LOOP)),
      P_CHARGE(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.pcharge", AzPlayBehaviors.LOOP)),
      P_CHARGE_HIT(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.pchargehit", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      COUNTER(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.counter", AzPlayBehaviors.LOOP)),
      BEAT_DOWN_START(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.beatdownstart", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BEAT_DOWN(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.beatdown", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CLEAVE(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.cleave", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ARMOR_OFF(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.armor_off", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      COUNTER_MISS(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.counter_miss", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LAST_SHOT(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.lastshot", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CIRCLE_CHARGE(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.circle_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CIRCLE_SLASH(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.circle_slash", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.silverchariot.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      POSSESSED_IDLE(AzCommand.create("base_controller", "animation.silverchariot.idle_possessed", AzPlayBehaviors.LOOP)),
      ARMORLESS_IDLE(AzCommand.create("base_controller", "animation.silverchariot.idle_armorless", AzPlayBehaviors.LOOP)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;
      private static final SilverChariotEntity.State[] allStates = values();
      private static final AzCommand[] doubleSpeedAnimations = new AzCommand[allStates.length];

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(SilverChariotEntity attacker) {
         SilverChariotEntity.Mode mode = attacker.getMode();
         if (this == IDLE) {
            switch (mode) {
               case REGULAR:
                  IDLE.animator.sendForEntity(attacker);
                  break;
               case ARMORLESS:
                  ARMORLESS_IDLE.animator.sendForEntity(attacker);
                  break;
               case POSSESSED:
                  POSSESSED_IDLE.animator.sendForEntity(attacker);
            }
         } else if (mode == SilverChariotEntity.Mode.ARMORLESS) {
            doubleSpeedAnimations[this.ordinal()].sendForEntity(attacker);
         } else {
            this.animator.sendForEntity(attacker);
         }
      }

      static {
         for (int i = 0; i < allStates.length; i++) {
            AzCommand original = allStates[i].animator;
            List<AzAction> modifiedActions = new ArrayList<>();

            for (AzAction action : original.actions()) {
               if (action instanceof AzControllerSetAnimationSpeedAction speedAction) {
                  AzControllerSetAnimationSpeedAction adjustedSpeedAction = new AzControllerSetAnimationSpeedAction(
                     speedAction.controllerName(), speedAction.animationSpeed() * 1.33
                  );
                  modifiedActions.add(adjustedSpeedAction);
               } else {
                  modifiedActions.add(action);
               }
            }

            doubleSpeedAnimations[i] = new AzCommand(modifiedActions);
         }
      }
   }
}
