package com.blockclover.combat;

import com.blockclover.BlockClover;
import com.blockclover.encounter.FightGroups;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.network.MoveHitFlashPayload;
import com.blockclover.npc.CloverFighter;
import com.blockclover.party.Parties;
import com.blockclover.relic.spell.TomePowersServer;
import com.blockclover.scaling.PartyLevel;
import com.blockclover.worldevent.EventBattle;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class Combat {
   public static final ResourceKey<DamageType> STRIKE = ResourceKey.create(Registries.DAMAGE_TYPE, BlockClover.id("strike"));
   public static final ResourceKey<DamageType> MOVE = ResourceKey.create(Registries.DAMAGE_TYPE, BlockClover.id("move"));
   private static final Identifier PERSON = BlockClover.id("person");
   @Nullable
   static Strike current;
   static String currentMove = "";
   static boolean pathCheckedWall;
   static long currentCastStart = -1L;

   public static String resolvingMove() {
      return currentMove;
   }

   private Combat() {
   }

   public static void claim(LivingEntity fighter, String kit, int level, @Nullable UUID owner) {
      CombatTable.Kit row = CombatTable.get().kit(kit);
      claim(fighter, kit, level, owner, row != null && row.spar());
   }

   public static void claim(LivingEntity fighter, String kit, int level, @Nullable UUID owner, boolean spar) {
      fighter.setData(CloverCombat.FIGHTER, new FighterClaim(kit, level, Optional.ofNullable(owner), spar, false));
      CombatState.forget(fighter);
   }

   public static FighterClaim claimOf(@Nullable Entity entity) {
      if (entity instanceof LivingEntity living) {
         return living.level() instanceof ServerLevel ? ((Combat.FighterLookup)living).blockclover$fighter(living) : readFighter(living);
      } else {
         return FighterClaim.NONE;
      }
   }

   public static FighterClaim readFighter(LivingEntity entity) {
      FighterClaim value = (FighterClaim)entity.getExistingDataOrNull(CloverCombat.FIGHTER);
      return value == null ? FighterClaim.NONE : value;
   }

   @Nullable
   public static String kitOf(@Nullable Entity entity) {
      FighterClaim claim = claimOf(entity);
      return claim.present() ? claim.kit() : null;
   }

   @Nullable
   public static UUID creditOf(@Nullable Entity by) {
      if (by == null) {
         return null;
      } else {
         FighterClaim claim = claimOf(by);
         CombatTable.Kit kit = claim.present() ? CombatTable.get().kit(claim.kit()) : null;
         return kit != null && kit.side().equals("allies") && claim.owner() != null ? claim.owner() : by.getUUID();
      }
   }

   public static double moveScale(LivingEntity caster) {
      String kit = kitOf(caster);
      CombatTable.Kit row = kit == null ? null : CombatTable.get().kit(kit);
      return row == null ? 1.0 : row.moveScale();
   }

   public static boolean storyAllows(@Nullable Entity attacker, LivingEntity victim) {
      if (!EventBattle.allows(attacker, victim)) {
         return false;
      } else if (!(victim instanceof CloverFighter fighter && fighter.storyOwner() != null)) {
         return true;
      } else {
         return attacker != null && !FightGroups.isPublic(victim)
            ? FightGroups.canInteract(attacker, victim)
            : fighter.storyOwner().equals(creditOf(attacker)) || claimOf(attacker).escortId().filter(victim.getUUID()::equals).isPresent();
      }
   }

   public static boolean canHarm(Entity attacker, LivingEntity victim) {
      if (!FightGroups.canInteract(attacker, victim)) {
         return false;
      } else if (attacker instanceof ServerPlayer player && CloverTaskLock.sceneActive(player)) {
         return false;
      } else if (attacker != victim && !Parties.canHarm(attacker, victim)) {
         return false;
      } else if (!(attacker instanceof LivingEntity living && attacker.level() == victim.level() && storyAllows(attacker, victim))) {
         return false;
      } else if (claimOf(attacker).escortId().filter(victim.getUUID()::equals).isPresent()) {
         return victim.isAlive() && !victim.isSpectator();
      } else {
         boolean pvp = attacker instanceof Player a && victim instanceof Player v && a.canHarmPlayer(v);
         boolean sameFight = !FightGroups.isPublic(attacker) || !FightGroups.isPublic(victim);
         return CombatRules.canHarm(who(living), who(victim), pvp, sameFight);
      }
   }

   private static CombatRules.Who who(LivingEntity e) {
      Set<UUID> aggressors = e.level().isClientSide() ? Set.of() : CombatState.aggressors(e);
      if (e instanceof Player player) {
         return new CombatRules.Who(
            CombatRules.Nature.PLAYER, e.getUUID(), player.isCreative() || player.isSpectator(), player.isSpectator(), "", false, false, null, aggressors
         );
      } else {
         FighterClaim claim = claimOf(e);
         if (claim.present()) {
            CombatTable.Kit kit = CombatTable.get().kit(claim.kit());
            return new CombatRules.Who(
               CombatRules.Nature.FIGHTER, e.getUUID(), false, false, kit == null ? "" : kit.side(), claim.spar(), claim.over(), claim.owner(), aggressors
            );
         } else {
            boolean story = e instanceof CloverFighter && BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).equals(PERSON);
            return new CombatRules.Who(
               story ? CombatRules.Nature.STORY : CombatRules.Nature.OTHER, e.getUUID(), e instanceof ArmorStand, false, "", false, false, null, aggressors
            );
         }
      }
   }

   static void remember(LivingEntity attacker, LivingEntity victim) {
      if (claimOf(victim).present() && claimOf(victim).owner() != null) {
         CombatState.aggressor(victim, attacker.getUUID());
      }
   }

   public static boolean strike(LivingEntity attacker, LivingEntity victim, Strike strike) {
      return strike(attacker, victim, strike, "");
   }

   static boolean strike(LivingEntity attacker, LivingEntity victim, Strike strike, String move) {
      return strike(attacker, victim, strike, move, -1L);
   }

   static boolean strike(LivingEntity attacker, LivingEntity victim, Strike strike, String move, long castStart) {
      return strike(attacker, victim, strike, move, castStart, false);
   }

   static boolean strike(LivingEntity attacker, LivingEntity victim, Strike strike, String move, long castStart, boolean pathChecked) {
      HitFeelKey feel = HitFeelKey.take(attacker);
      if (victim.level() instanceof ServerLevel level && victim.isAlive() && canHarm(attacker, victim)) {
         DamageSource source = new DamageSource(
            level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(strike.kind() == Strike.Kind.HAND ? STRIKE : MOVE), attacker, attacker
         );
         if (KnightTransitionPush.applies(move, strike)) {
            return transitionImpulse(level, attacker, victim, strike, source, move, castStart);
         } else {
            String outerMove = currentMove;
            long outerStart = currentCastStart;
            boolean outerPathChecked = pathCheckedWall;
            pathCheckedWall = pathChecked;
            currentCastStart = castStart;
            currentMove = move;
            Strike outer = current;
            current = strike;
            victim.invulnerableTime = 0;

            boolean landed;
            try {
               landed = victim.hurtServer(
                  level, source, strike.kind() == Strike.Kind.MOVE ? RoadTrinkets.spellHit(attacker, move, strike.damage()) : strike.damage()
               );
            } finally {
               current = outer;
               currentMove = outerMove;
               currentCastStart = outerStart;
               pathCheckedWall = outerPathChecked;
               victim.invulnerableTime = 0;
            }

            CombatState state = CombatState.peek(victim);
            long now = level.getGameTime();
            boolean armoured = state != null && state.clock.armoured(now) || CloverMagnaCombat.flightArmoured(victim);
            boolean guarded = state != null && state.clock.guardedAt == now;
            if (landed && strike.kind() == Strike.Kind.HAND) {
               CloverComboService.confirmedContact(attacker, victim, guarded);
            }

            if (landed && strike.kind() == Strike.Kind.MOVE && victim instanceof ServerPlayer hit && victim != attacker) {
               confirmFlashHit(attacker, hit, move, castStart, now);
            }

            if (landed) {
               HitFeelSend.landed(level, attacker, victim, strike, move, castStart, feel, guarded, now);
            }

            if (landed && victim.isAlive() && !armoured) {
               push(attacker, victim, strike, source, guarded ? 0.4 : 1.0, guarded);
            }

            return landed;
         }
      } else {
         return false;
      }
   }

   private static boolean transitionImpulse(
      ServerLevel level, LivingEntity attacker, LivingEntity victim, Strike strike, DamageSource source, String move, long castStart
   ) {
      if (!victim.isInvulnerableTo(level, source)
         && !FighterKits.invulnerable(victim)
         && !HitStun.armoured(victim)
         && !CloverLuckCombat.inFlicker(victim)
         && !PartyLevel.blockedOutOfRange(attacker, victim)) {
         CombatState state = CombatState.peek(victim);
         long now = level.getGameTime();
         if (state != null && WardRules.live(state.ward, now) && !"bandit_rock_wall".equals(state.ward.move)) {
            return false;
         } else {
            Vec3 base = strike.from() == null ? attacker.position() : strike.from();
            Vec3 from = base.add(0.0, 1.2, 0.0);
            Vec3 to = victim.getBoundingBox().getCenter();
            if (!CloverHeathCombat.nearWall(attacker, level, from, to)
               && BanditRockWalls.contact(attacker, from, to, 0.0, move, castStart) == null
               && !TomePowersServer.blocksLine(attacker, from, to)) {
               for (NoelleNest dome : CloverNoelleCombat.nests(attacker)) {
                  double t = NoelleNest.entry(from, to, dome.centre, dome.radius);
                  if (Double.isFinite(t) && !dome.open(from.lerp(to, t), now) && PartyLevel.allowsSupport(dome.owner, victim, attacker)) {
                     return false;
                  }
               }

               double dx = base.x - victim.getX();
               double dz = base.z - victim.getZ();
               boolean front = CombatRules.faces(victim.getYHeadRot(), dx, dz, CombatTable.get().guard().arc());
               boolean guarded = state != null && HitStun.shielded(victim) && CombatRules.faces(victim.getYHeadRot(), dx, dz, state.shieldArc)
                  || front && (HitStun.guarding(victim) || victim instanceof ServerPlayer p && CloverSwordGuard.canDefend(p, source));
               AABB body = victim.getBoundingBox().deflate(0.002);
               if (!victim.isPassenger() && !victim.isFallFlying() && !victim.isInWater() && !victim.isInLava() && pulseSpace(level, body)) {
                  push(attacker, victim, strike, source, guarded ? 0.4 : 1.0, guarded);
                  victim.setDeltaMovement(KnightTransitionPush.safeVelocity(victim.getDeltaMovement(), offset -> pulseSpace(level, body.move(offset))));
                  return true;
               } else {
                  return false;
               }
            } else {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   private static boolean pulseSpace(ServerLevel level, AABB body) {
      int minX = Mth.floor(body.minX) >> 4;
      int maxX = Mth.floor(body.maxX) >> 4;
      int minZ = Mth.floor(body.minZ) >> 4;
      int maxZ = Mth.floor(body.maxZ) >> 4;

      for (int x = minX; x <= maxX; x++) {
         for (int z = minZ; z <= maxZ; z++) {
            if (!level.hasChunk(x, z)) {
               return false;
            }
         }
      }

      int supported = 0;
      AABB span = body.expandTowards(0.0, -0.45, 0.0);

      for (VoxelShape shape : level.getBlockCollisions(null, span)) {
         for (AABB box : shape.toAabbs()) {
            if (box.intersects(body)) {
               return false;
            }

            if (!(box.maxY < span.minY) && !(box.minY > body.minY - 0.003)) {
               for (int x = 0; x < 2; x++) {
                  for (int zx = 0; zx < 2; zx++) {
                     double px = x == 0 ? body.minX + 0.015 : body.maxX - 0.015;
                     double pz = zx == 0 ? body.minZ + 0.015 : body.maxZ - 0.015;
                     if (px + 0.01 > box.minX && px - 0.01 < box.maxX && pz + 0.01 > box.minZ && pz - 0.01 < box.maxZ) {
                        supported |= 1 << 2 * x + zx;
                     }
                  }
               }
            }
         }
      }

      return supported == 15;
   }

   private static void confirmFlashHit(LivingEntity attacker, ServerPlayer hit, String move, long start, long now) {
      if (start < 0L) {
         CloverCastService.Running cast = CloverCastService.casting(attacker);
         if (cast == null || !move.isEmpty() && !move.equals(cast.moveId())) {
            return;
         }

         move = cast.moveId();
         start = cast.startTick();
      }

      if (!move.isEmpty()) {
         CombatState state = CombatState.of(hit);
         MoveHitFlashPayload last = state.lastFlashHit;
         if (last == null || !last.sameCast(attacker.getId(), move, start) || now < last.hitTick() || now - last.hitTick() >= 4L) {
            MoveHitFlashPayload receipt = new MoveHitFlashPayload(attacker.getId(), move, start, now);
            state.lastFlashHit = receipt;
            PacketDistributor.sendToPlayer(hit, receipt, new CustomPacketPayload[0]);
         }
      }
   }

   private static void push(LivingEntity attacker, LivingEntity victim, Strike strike, DamageSource source, double scale, boolean guarded) {
      Vec3 from = strike.from() == null ? attacker.position() : strike.from();
      if (strike.knockback() > 0.0) {
         victim.knockback(strike.knockback() * scale, from.x - victim.getX(), from.z - victim.getZ(), source, strike.damage());
      }

      if (strike.lift() > 0.0 && !guarded) {
         Vec3 v = victim.getDeltaMovement();
         victim.setDeltaMovement(v.x, Math.max(v.y, strike.lift()), v.z);
      }

      victim.hurtMarked = true;
   }

   public static boolean ownHand(DamageSource source) {
      return source.getEntity() != null
         && source.getEntity() == source.getDirectEntity()
         && !source.is(MOVE)
         && !source.is(CloverSekkeCombat.VENOM)
         && !source.is(CloverNoelleCombat.DROWN)
         && !source.is(CloverMagnaCombat.BURN)
         && !source.is(CloverLotusCombat.SMOKE)
         && !source.is(CloverRevchiCombat.REND);
   }

   public static boolean cancelsSpells(LivingEntity entity) {
      return SpellCancel.active(entity);
   }

   public static void forgetKits(LivingEntity e) {
      CombatEvents.forget(e);
   }

   public static long guardedBlows(LivingEntity victim) {
      return CombatState.guardedBlows(victim);
   }

   public static boolean striking() {
      return current != null;
   }

   public interface FighterLookup {
      FighterClaim blockclover$fighter(LivingEntity var1);
   }
}
