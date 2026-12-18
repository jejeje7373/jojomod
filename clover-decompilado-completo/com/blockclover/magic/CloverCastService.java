package com.blockclover.magic;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimMath;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.aim.SpellClip;
import com.blockclover.combat.BanditRockWalls;
import com.blockclover.combat.BanditSpellMotion;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMagnaCombat;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.CloverMimosaCombat;
import com.blockclover.combat.CloverNoelleCombat;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.CloverSekkeCombat;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.combat.CloverYunoCast;
import com.blockclover.combat.Combat;
import com.blockclover.combat.CombatSwings;
import com.blockclover.combat.CombatTable;
import com.blockclover.combat.DodgeLog;
import com.blockclover.combat.FlankTrackRules;
import com.blockclover.combat.HitFeelKey;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.Strike;
import com.blockclover.combat.SwordInputRules;
import com.blockclover.combat.Tells;
import com.blockclover.combat.ai.FootworkRules;
import com.blockclover.combat.hideout.HideoutFightService;
import com.blockclover.combat.hideout.HideoutScrollRules;
import com.blockclover.encounter.ArenaRules;
import com.blockclover.encounter.FightGroups;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.motion.RevchiEncounterChains;
import com.blockclover.magic.motion.YunoCrescentKamaitachiMotion;
import com.blockclover.network.CastAimPayload;
import com.blockclover.network.CastLiveAimPayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CastTrackingPayload;
import com.blockclover.network.CastWavePayload;
import com.blockclover.network.SlamLandingPayload;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.registry.CloverItems;
import com.blockclover.relic.EndReason;
import com.blockclover.relic.RelicCast;
import com.blockclover.relic.RelicData;
import com.blockclover.relic.RelicDefs;
import com.blockclover.relic.RelicRules;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicSpell;
import com.blockclover.relic.RelicSpells;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.Slot;
import com.blockclover.relic.TomeDef;
import com.blockclover.relic.spell.FallingBellSpell;
import com.blockclover.relic.spell.ScrollControlServer;
import com.blockclover.relic.spell.TomePowersServer;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillEvent;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.HealthCombatActivity;
import com.blockclover.worldevent.EventBattle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class CloverCastService {
   private static final int MAX_ACTIVE = 256;
   private static final double NPC_SHORT = 0.1;
   private static final Map<UUID, Long> READY_AT = new HashMap<>();
   private static final Map<UUID, CloverCastService.Cast> CASTS = new HashMap<>();
   private static final List<CloverCastService.Landing> LANDINGS = new ArrayList<>();
   private static final Map<LivingEntity, List<CloverCastService.ReleasedEffect>> RELEASED_EFFECTS = new HashMap<>();
   private static final double TARGET_REACH = 0.35;

   private CloverCastService() {
   }

   public static void register() {
      MoveSoundTimeline.preload();

      for (String id : List.of("sekke_mana_blast", "sekke_mana_whip", "sekke_poison_lizard")) {
         CloverSekkePaths.preload(id);
      }

      NeoForge.EVENT_BUS.addListener(CloverCastService::onServerTick);
      NeoForge.EVENT_BUS.addListener(CloverCastService::onStartTracking);
      NeoForge.EVENT_BUS.addListener(CloverCastService::onLogout);
      NeoForge.EVENT_BUS.addListener(CloverCastService::onChangedDimension);
      NeoForge.EVENT_BUS.addListener(CloverCastService::onLeaveLevel);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CloverCastService::onDeath);
      NeoForge.EVENT_BUS.addListener(CloverCastService::onServerStopped);
      CloverPages.register();
      CloverComboService.register();
      CombatSwings.register();
   }

   public static boolean tryCast(ServerPlayer player, ServerLevel level, InteractionHand hand, CloverGrimoires.Book book) {
      CloverGrimoires.Move move = CloverPages.move(player, book);
      boolean cast = tryCast(player, level, hand, book, move);
      if (cast) {
         CloverPages.used(player, move.id());
      }

      return cast;
   }

   static boolean tryCast(ServerPlayer player, ServerLevel level, InteractionHand hand, CloverGrimoires.Book book, @Nullable CloverGrimoires.Move move) {
      boolean started = beginPlayerCast(player, level, hand, book, move);
      if (started && move != null) {
         HealthCombatActivity.cast(player, move.id());
      }

      return started;
   }

   public static boolean tryCastSkillMove(ServerPlayer player, CloverGrimoires.Book book, String moveId) {
      CloverGrimoires.Move move = CloverGrimoires.move(moveId);
      return move != null && tryCast(player, player.level(), InteractionHand.MAIN_HAND, book, move);
   }

   public static boolean modeReadyForSkillMove(ServerPlayer player, String requiredMode) {
      return CloverModeService.held(player, requiredMode) && !CloverComboService.committed(player) && !CloverUnrealSword.blocksPage(player);
   }

   private static boolean beginPlayerCast(
      ServerPlayer player, ServerLevel level, InteractionHand hand, CloverGrimoires.Book book, @Nullable CloverGrimoires.Move move
   ) {
      if (CloverTaskLock.active(player)) {
         return false;
      } else {
         long now = level.getGameTime();
         CloverNoelleCombat.settle(player);
         CloverSekkeCombat.settle(player);
         CloverRevchiCombat.settle(player);
         if (CloverNoelleCombat.cannotCast(player)
            || CloverRevchiCombat.cannotCast(player)
            || HideoutFightService.cannotCast(player)
            || ScrollControlServer.isSilenced(player)
            || FallingBellSpell.isStaggered(player)) {
            return false;
         } else if (move != null && CloverHeathKit.isPage(move.id())) {
            return hand == InteractionHand.MAIN_HAND && now >= readyAt(player.getUUID()) && CloverHeathCombat.cast(player, move.id());
         } else if (CloverHeathCombat.busy(player)) {
            return false;
         } else if (move != null && CloverMarsKit.isPage(move.id())) {
            return hand == InteractionHand.MAIN_HAND
               && now >= readyAt(player.getUUID())
               && !"mars_heavy_armored_titan".equals(move.id())
               && CloverMarsCombat.cast(player, move.id());
         } else if (CloverMarsCombat.busy(player)) {
            return false;
         } else if (move != null && CloverLuckKit.isPage(move.id())) {
            return hand == InteractionHand.MAIN_HAND && now >= readyAt(player.getUUID()) && CloverLuckCombat.cast(player, move.id());
         } else if (CloverLuckCombat.busy(player)) {
            return false;
         } else if (move != null
            && move.id().equals("lotus_degenerate_kings_smoke_prison")
            && hand == InteractionHand.MAIN_HAND
            && player.isAlive()
            && !player.isSpectator()
            && CloverLotusCombat.releaseDome(player)) {
            return true;
         } else {
            CloverCastRules.Refusal refusal = CloverCastRules.check(
               move != null,
               hand == InteractionHand.MAIN_HAND,
               player.isAlive(),
               player.isSpectator(),
               now,
               CloverSekkeCombat.canCancelWhip(player) ? now : readyAt(player.getUUID())
            );
            if (refusal == CloverCastRules.Refusal.NONE
               && move != null
               && !full(player)
               && !CloverMagnaCombat.isCaged(player)
               && !CloverMagnaCombat.dashBusy(player)
               && !CloverAstaKit.busy(player)
               && !CloverMimosaCombat.handsBusy(player)
               && !CloverRevchiCombat.busy(player)
               && !CloverLotusCombat.riding(player)
               && (!CloverSekkeCombat.busy(player) || CloverSekkeCombat.canCancelWhip(player))
               && CloverModeService.allowsCast(player.getUUID(), book, now)
               && swordReady(player, move)) {
               CloverSwordAbility ability = CloverSwordAbility.of(move.id());
               boolean flank = ability != null && ability.flank();
               int flankSide = flank && player.getLastClientInput().left() && !player.getLastClientInput().right() ? -1 : 1;
               LivingEntity flanked = flank ? flankTarget(player, level, ability, flankSide) : null;
               Vec3 point = flank ? (flanked == null ? null : flanked.position()) : aim(player, level, move);
               CloverMagnaKit.Page page = CloverMagnaKit.page(move.id());
               CloverLotusKit.Page smoke = CloverLotusKit.page(move.id());
               CloverSekkeKit.Page bronze = CloverSekkeKit.page(move.id());
               CloverNoelleKit.Page water = CloverNoelleKit.page(move.id());
               CloverRevchiKit.MoveSpec chain = CloverRevchiKit.isPage(move.id()) ? CloverRevchiKit.page(move.id()) : null;
               if (move.id().equals("noelle_sea_dragons_nest") && CloverNoelleCombat.nestGround(player) == null) {
                  return false;
               } else if (point != null
                  && CloverMana.refusal(player, move.id()) == CloverCastRules.Refusal.NONE
                  && (!CloverMimosaKit.isPage(move.id()) || CloverMimosaCombat.allows(player, move.id(), point))
                  && (water == null || !(CloverNoelleKit.cooldownLeft(player, move.id(), 0.0F) > 0.0F) && HitStun.canAct(player))
                  && (bronze == null || HitStun.canAct(player) && !(CloverSekkeKit.cooldownLeft(player, move.id(), 0.0F) > 0.0F))
                  && (chain == null || HitStun.canAct(player) && !(CloverRevchiKit.cooldownLeft(player, move.id(), 0.0F) > 0.0F))
                  && (smoke == null || HitStun.canAct(player))
                  && (smoke == null || !(CloverLotusKit.cooldownLeft(player, move.id(), 0.0F) > 0.0F))
                  && (!move.id().equals("lotus_bustling_lazy_vehicle") || CloverLotusCombat.routeSafe(player, point))
                  && (page == null || !(CloverMagnaKit.cooldownLeft(player, move.id(), 0.0F) > 0.0F))) {
                  CloverCastService.Cast previous = CASTS.get(player.getUUID());
                  CloverLotusCombat.settle(player);
                  if (previous != null
                     && !previous.launched
                     && (CloverMagnaKit.isPage(previous.move.id()) || CloverNoelleKit.isPage(previous.move.id()))
                     && now >= previous.start() + previous.move.launchTick()) {
                     tick(player, previous);
                  }

                  float[] look = look(player, move, point);
                  float yaw = flank ? CloverAimMath.rotation(point.subtract(player.position()))[0] : look[0];
                  if (CloverSekkeCombat.canCancelWhip(player) && previous != null) {
                     CloverSekkeCombat.input(player, previous.start(), "sprint");
                  }

                  int lead = water != null ? CloverNoelleCombat.waterballLead(player, move.id(), now) : 0;
                  READY_AT.put(
                     player.getUUID(),
                     now
                        - lead
                        + (
                           chain != null
                              ? chain.busyTo()
                              : (
                                 bronze != null
                                    ? bronze.busyTo()
                                    : (
                                       water != null
                                          ? water.busyTo()
                                          : (
                                             CloverMimosaKit.isPage(move.id())
                                                ? recovery(move)
                                                : (smoke != null ? smoke.busyTo() : (page == null ? CloverCastRules.cooldownTicks(move) : page.busyTo()))
                                          )
                                    )
                              )
                        )
                  );
                  if (chain != null) {
                     player.getCooldowns().addCooldown(BlockClover.id(move.id()), CloverRevchiKit.cooldown(player, move.id()));
                  }

                  if (bronze != null) {
                     player.getCooldowns().addCooldown(BlockClover.id(move.id()), CloverSekkeKit.cooldown(player, move.id()));
                  }

                  if (water != null) {
                     player.getCooldowns().addCooldown(BlockClover.id(move.id()), CloverNoelleKit.cooldown(player, move.id()));
                  }

                  if (smoke != null) {
                     player.getCooldowns().addCooldown(BlockClover.id(move.id()), CloverLotusKit.cooldown(player, move.id()));
                  }

                  if (page != null) {
                     player.getCooldowns().addCooldown(BlockClover.id(move.id()), CloverMagnaKit.cooldown(player, move.id()));
                  }

                  CloverComboService.stop(player);
                  if (ability != null) {
                     CloverUnrealSword.stopSwing(player);
                  }

                  double cost = CloverMimosaKit.isPage(move.id()) ? 0.0 : CloverMana.cost(player, move.id());
                  double paid = cost > 0.0 ? CloverMana.drain(player, cost) : 0.0;
                  FlankTrackRules.FlankDash preDash = null;
                  int forcedSide = 0;
                  if (flank && flanked != null) {
                     FlankTrackRules.Track track = ability.track() != null ? ability.track() : FlankTrackRules.Track.DEFAULT;
                     preDash = new FlankTrackRules.FlankDash(
                        track, player.position(), flanked.position(), flankSide, flankWorld(level, player), !(flanked instanceof Player)
                     );
                     forcedSide = preDash.committedSide();
                  }

                  start(player, level, move, point, yaw, look[1], null, paid, forcedSide, lead);
                  if (preDash != null) {
                     CloverCastService.Cast started = CASTS.get(player.getUUID());
                     if (started != null) {
                        started.flankDash = preDash;
                        started.flankVictim = flanked;
                        started.flankLastAimSent = flanked.position();
                     }
                  }

                  if (ability != null) {
                     CloverDemonSlayerRpg.page(player, flanked, flank ? SwordInputRules.flankFollowUp(now, ability.arrival()) : now + recovery(move));
                  }

                  return true;
               } else {
                  return false;
               }
            } else {
               return false;
            }
         }
      }
   }

   public static boolean tryCastNpc(LivingEntity caster, String moveId, Supplier<Vec3> aim) {
      RelicDefs relics = RelicData.defs();
      RelicDefs.ByMove relic = relics == null ? null : relics.byMove(moveId);
      RelicSpell relicSpell = relic == null ? null : RelicSpells.get(moveId);
      if (relic == null
         || relicSpell != null && RelicSwitch.on(caster.level().getServer()) && RelicRules.npcMayCast(relics, moveId) && relicSpell.canStart(caster)) {
         if ("tome_confinement".equals(moveId) && TomePowersServer.hasStandingConfinement(caster.getUUID())) {
            return false;
         } else if (CloverRevchiCombat.cannotCast(caster)
            || HideoutFightService.cannotCast(caster)
            || ScrollControlServer.isSilenced(caster)
            || FallingBellSpell.isStaggered(caster)) {
            return false;
         } else if (CloverHeathKit.isPage(moveId)) {
            return CloverHeathCombat.npcCast(caster, moveId, aim);
         } else if (CloverHeathCombat.busy(caster)) {
            return false;
         } else if (CloverMarsKit.isPage(moveId)) {
            return CloverMarsCombat.npcCast(caster, moveId, aim);
         } else if (CloverMarsCombat.busy(caster)) {
            return false;
         } else if (CloverLuckKit.isPage(moveId)) {
            return CloverLuckCombat.npcCast(caster, moveId, aim);
         } else if (CloverLuckCombat.busy(caster)) {
            return false;
         } else {
            CloverNoelleCombat.settle(caster);
            CloverSekkeCombat.settle(caster);
            CloverRevchiCombat.settle(caster);
            if (!(caster instanceof ServerPlayer)
               && caster.level() instanceof ServerLevel level
               && !CloverNoelleCombat.cannotCast(caster)
               && !CloverMagnaCombat.isCaged(caster)
               && !CloverRevchiCombat.busy(caster)
               && !CloverLotusCombat.riding(caster)
               && (!CloverSekkeCombat.busy(caster) || CloverSekkeCombat.canCancelWhip(caster))) {
               CloverGrimoires.Move move = CloverGrimoires.move(moveId);
               CloverCastService.Cast last = CASTS.get(caster.getUUID());
               CloverCastRules.Refusal refusal = CloverCastRules.checkNpc(
                  move != null,
                  caster.isAlive() && !caster.isRemoved(),
                  level.getGameTime(),
                  last == null || CloverSekkeCombat.canCancelWhip(caster)
                     ? Long.MIN_VALUE
                     : (
                        CloverSekkeKit.isPage(last.move.id())
                           ? CloverSekkeCombat.readyAt(caster)
                           : (
                              "revchi_iron_chain_binding".equals(last.move.id())
                                 ? last.start() + CloverRevchiKit.binding().encounterBusyTo()
                                 : last.start() + recovery(last.move)
                           )
                     )
               );
               if (refusal != CloverCastRules.Refusal.NONE || move == null || full(caster) || !swordReady(caster, move)) {
                  return false;
               } else if ((CloverLotusKit.isPage(moveId) || CloverNoelleKit.isPage(moveId) || CloverSekkeKit.isPage(moveId) || CloverRevchiKit.isPage(moveId))
                  && !HitStun.canAct(caster)) {
                  return false;
               } else {
                  if (CloverRevchiKit.isPage(moveId) && caster instanceof CloverPerson && "chain_bandit".equals(Combat.kitOf(caster))) {
                     aim = () -> RevchiEncounterChains.limitAim(moveId, caster.position(), npcAim(caster, aim));
                  }

                  Vec3 point = npcAim(caster, aim);
                  if (BanditSpellMotion.isStep(moveId) && !BanditSpellMotion.safe(caster, moveId, point)) {
                     return false;
                  } else if (moveId.equals("noelle_sea_dragons_nest") && CloverNoelleCombat.nestGround(caster) == null) {
                     return false;
                  } else if (CloverMimosaCombat.handsBusy(caster) || CloverMimosaKit.isPage(moveId) && !CloverMimosaCombat.allows(caster, moveId, point)) {
                     return false;
                  } else if (moveId.equals("lotus_bustling_lazy_vehicle") && !CloverLotusCombat.routeSafe(caster, point)) {
                     return false;
                  } else {
                     CloverLotusCombat.settle(caster);
                     CloverSwordAbility ability = CloverSwordAbility.of(move.id());
                     if (ability != null && ability.flank()) {
                        if (!(caster instanceof Mob mob)
                           || mob.getTarget() == null
                           || !mob.getTarget().isAlive()
                           || !SpellClip.sees(mob, mob.getTarget())
                           || !ability.inFlankRange(caster.position(), mob.getTarget().position())) {
                           return false;
                        }

                        point = mob.getTarget().position();
                     }

                     CloverComboService.stop(caster);
                     float[] look = CloverAimMath.rotation(point.subtract(caster.getEyePosition()));
                     start(
                        caster,
                        level,
                        move,
                        swordAim(caster, move, look[0], point),
                        look[0],
                        look[1],
                        aim,
                        0.0,
                        0,
                        0,
                        relic == null ? 0 : relic.slot().ordinal()
                     );
                     if (relic != null) {
                        attachRelic(caster, relic, true, Long.MIN_VALUE);
                     }

                     return true;
                  }
               }
            } else {
               return false;
            }
         }
      } else {
         return false;
      }
   }

   public static boolean tryCastRelic(ServerPlayer player, Slot slot, String moveId) {
      return startRelic(player, slot, moveId).isEmpty();
   }

   public static Optional<RelicRules.Refusal> startRelic(ServerPlayer player, Slot slot, String moveId) {
      ServerLevel move = player.level();
      if (move instanceof ServerLevel && RelicSwitch.on(move.getServer())) {
         CloverGrimoires.Move movex = CloverGrimoires.move(moveId);
         RelicDefs defs = RelicData.defs();
         RelicDefs.ByMove relic = defs == null ? null : defs.byMove(moveId);
         RelicSpell relicSpell = RelicSpells.get(moveId);
         if (movex != null && relic != null && relic.slot() == slot && relicSpell != null) {
            CloverNoelleCombat.settle(player);
            CloverSekkeCombat.settle(player);
            CloverRevchiCombat.settle(player);
            if (CloverTaskLock.sceneActive(player)) {
               return Optional.of(RelicRules.Refusal.CUTSCENE);
            } else if (casting(player) != null) {
               return Optional.of(RelicRules.Refusal.CASTING);
            } else if (CloverNoelleCombat.cannotCast(player)
               || CloverRevchiCombat.cannotCast(player)
               || HideoutFightService.cannotCast(player)
               || CloverMagnaCombat.isCaged(player)
               || RelicSpells.blocksRelicCast(player)) {
               return Optional.of(RelicRules.Refusal.SPELL_BLOCKED);
            } else if (CloverTaskLock.active(player)
               || CloverMagnaCombat.dashBusy(player)
               || CloverAstaKit.busy(player)
               || CloverMimosaCombat.handsBusy(player)
               || CloverRevchiCombat.busy(player)
               || CloverLotusCombat.riding(player)
               || CloverSekkeCombat.busy(player)
               || CloverHeathCombat.busy(player)
               || CloverMarsCombat.busy(player)
               || CloverLuckCombat.busy(player)) {
               return Optional.of(RelicRules.Refusal.BUSY);
            } else if ("tome_confinement".equals(moveId) && TomePowersServer.hasStandingConfinement(player.getUUID())) {
               return Optional.of(RelicRules.Refusal.ALREADY_ACTIVE);
            } else if (full(player)) {
               return Optional.of(RelicRules.Refusal.CAST_LIMIT);
            } else if (!relicSpell.canStart(player)) {
               return Optional.of(RelicRules.Refusal.NO_ROOM);
            } else {
               Vec3 point = aim(player, move, movex);
               float[] look = look(player, movex, point);
               CloverComboService.stop(player);
               long readyBefore = readyAt(player.getUUID());
               start(player, move, movex, point, look[0], look[1], null, 0.0, 0, 0, slot.ordinal());
               READY_AT.put(player.getUUID(), Math.max(readyBefore, move.getGameTime() + recovery(movex)));
               attachRelic(player, relic, false, readyBefore);
               return Optional.empty();
            }
         } else {
            return Optional.of(RelicRules.Refusal.UNREADABLE);
         }
      } else {
         return Optional.of(RelicRules.Refusal.UNREADABLE);
      }
   }

   private static void attachRelic(LivingEntity caster, RelicDefs.ByMove relic, boolean npc, long readyBefore) {
      CloverCastService.Cast cast = CASTS.get(caster.getUUID());
      RelicSpell spell = RelicSpells.get(cast.move.id());
      cast.sweep = false;
      cast.relic = new CloverCastService.Relic(
         spell, relic.id(), relic.interruptible(), readyBefore, new RelicCast(caster, cast.move.id(), relic.slot(), cast.start(), null, npc)
      );
      spell.start(cast.relic.cast);
      if (!npc && caster instanceof ServerPlayer player) {
         RelicService.castStarted(player, relic.slot(), relic.id(), cast.start(), cast.start() + recovery(cast.move));
      }
   }

   public static void pressRelic(ServerPlayer player, Slot slot) {
      CloverCastService.Cast cast = CASTS.get(player.getUUID());
      if (cast != null && cast.relic != null && cast.relic.cast.slot() == slot) {
         cast.relic.spell.press(cast.relic.cast);
      }
   }

   public static void finishRelic(LivingEntity caster) {
      CloverCastService.Cast cast = CASTS.get(caster.getUUID());
      if (cast != null && cast.relic != null) {
         drop(caster.getUUID(), EndReason.FINISHED);
         if (caster instanceof ServerPlayer && caster.isAlive()) {
            READY_AT.remove(caster.getUUID());
         }

         PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, CastAimPayload.cancel(caster.getId(), cast.start()), new CustomPacketPayload[0]);
      }
   }

   public static void dodged(ServerPlayer player) {
      CloverCastService.Cast cast = CASTS.get(player.getUUID());
      if (cast != null && cast.relic != null) {
         cancel(player);
      }
   }

   private static boolean swordReady(LivingEntity caster, CloverGrimoires.Move move) {
      CloverSwordAbility sword = CloverSwordAbility.of(move.id());
      return sword == null
         || CloverModeService.held(caster, sword.requiresMode())
            && !CloverComboService.committed(caster)
            && !(caster instanceof ServerPlayer player && CloverUnrealSword.blocksPage(player));
   }

   private static Vec3 swordAim(LivingEntity caster, CloverGrimoires.Move move, float yaw, Vec3 aim) {
      CloverSwordAbility sword = CloverSwordAbility.of(move.id());
      return sword != null && !sword.flank() ? sword.aim(caster.position(), yaw) : aim;
   }

   private static FlankTrackRules.World flankWorld(final ServerLevel level, final LivingEntity caster) {
      return new FlankTrackRules.World() {
         @Nullable
         @Override
         public Double ground(double x, double y, double z) {
            BlockPos col = BlockPos.containing(x, y, z);
            if (!level.isLoaded(col)) {
               return null;
            } else {
               Vec3 from = new Vec3(x, y + 1.25, z);
               Vec3 to = new Vec3(x, y - 3.0, z);
               BlockHitResult hit = SpellClip.ground(level, from, to);
               if (hit.getType() == Type.BLOCK && level.getFluidState(hit.getBlockPos()).isEmpty()) {
                  double floorY = hit.getLocation().y;
                  if (!(floorY > y + 1.25) && !(floorY < y - 3.0)) {
                     AABB stand = new AABB(x - 0.28, floorY + 0.02, z - 0.28, x + 0.28, floorY + 1.78, z + 0.28);
                     if (level.getBlockCollisions(caster, stand).iterator().hasNext()) {
                        return null;
                     } else {
                        return !level.getFluidState(BlockPos.containing(x, floorY + 0.1, z)).isEmpty() ? null : floorY;
                     }
                  } else {
                     return null;
                  }
               } else {
                  return null;
               }
            }
         }

         @Override
         public double clearTo(Vec3 a, Vec3 b) {
            double dist = a.distanceTo(b);
            if (dist < 1.0E-6) {
               return 1.0;
            } else {
               double best = 1.0;

               for (double h : new double[]{0.35, 1.0, 1.55}) {
                  Vec3 s = new Vec3(a.x, a.y + h, a.z);
                  Vec3 e = new Vec3(b.x, b.y + h, b.z);
                  BlockHitResult hit = level.clip(new ClipContext(s, e, Block.COLLIDER, Fluid.NONE, caster));
                  if (hit.getType() == Type.BLOCK) {
                     double frac = hit.getLocation().distanceTo(s) / Math.max(1.0E-6, s.distanceTo(e));
                     if (frac < best) {
                        best = frac;
                     }
                  }
               }

               return Math.clamp(best, 0.0, 1.0);
            }
         }

         @Override
         public double lineClear(Vec3 from, Vec3 to) {
            double dist = from.distanceTo(to);
            if (dist < 1.0E-6) {
               return 1.0;
            } else {
               BlockHitResult hit = level.clip(new ClipContext(from, to, Block.COLLIDER, Fluid.NONE, caster));
               return hit.getType() == Type.BLOCK ? Math.clamp(hit.getLocation().distanceTo(from) / dist, 0.0, 1.0) : 1.0;
            }
         }

         @Override
         public boolean allowed(Vec3 point) {
            if (!level.getWorldBorder().isWithinBounds(point.x, point.z)) {
               return false;
            } else {
               if (caster instanceof ServerPlayer sp && !FightGroups.inPrivateArena(sp)) {
                  AABB arenaSearch = new AABB(point, point).inflate(56.0);

                  for (ServerPlayer other : level.getEntitiesOfClass(ServerPlayer.class, arenaSearch)) {
                     if (other != sp && other.isAlive() && FightGroups.inPrivateArena(other) && !FightGroups.alliedInArena(sp, other)) {
                        Vec3 center = FightGroups.admittedArenaCenter(other);
                        if (center != null && ArenaRules.inside(point.x - center.x, point.y - center.y, point.z - center.z, false)) {
                           return false;
                        }
                     }
                  }
               }

               return true;
            }
         }
      };
   }

   @Nullable
   private static LivingEntity flankTarget(ServerPlayer player, ServerLevel level, CloverSwordAbility ability, int side) {
      FlankTrackRules.Track track = ability.track() != null ? ability.track() : FlankTrackRules.Track.DEFAULT;
      Vec3[] ray = CloverAimServer.ray(player);
      Vec3 eye = ray == null ? player.getEyePosition() : ray[0];
      Vec3 direction = ray == null ? player.getLookAngle() : ray[1].subtract(eye).normalize();
      AABB search = player.getBoundingBox().inflate(track.range() + 1.0, track.heightBand() + 2.0, track.range() + 1.0);
      List<FlankTrackRules.Candidate<LivingEntity>> candidates = new ArrayList<>();

      for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, search)) {
         if (living != player
            && living.isAlive()
            && living.isPickable()
            && !living.isSpectator()
            && Combat.canHarm(player, living)
            && FightGroups.canTrack(player, living)) {
            boolean sees = SpellClip.sees(player, living);
            candidates.add(new FlankTrackRules.Candidate<>(living, living.position(), sees));
         }
      }

      FlankTrackRules.Candidate<LivingEntity> chosen = FlankTrackRules.lockTarget(
         track, eye, direction, player.position(), candidates, flankWorld(level, player), side
      );
      return chosen == null ? null : chosen.value();
   }

   private static Vec3 aim(ServerPlayer player, ServerLevel level, CloverGrimoires.Move move) {
      return swordAim(player, move, player.getYRot(), aim(player, level, move.id()));
   }

   private static float[] look(ServerPlayer player, CloverGrimoires.Move move, Vec3 aim) {
      return !CombatTable.get().closeAim().contains(move.id()) && CloverSwordAbility.of(move.id()) == null
         ? CloverAimMath.rotation(aim.subtract(player.getEyePosition()))
         : new float[]{player.getYRot(), player.getXRot()};
   }

   public static Vec3 aim(ServerPlayer player, ServerLevel level, String moveId) {
      return aimed(player, level, moveId, false).goal();
   }

   public static CloverCastService.Aimed aimed(ServerPlayer player, ServerLevel level, String moveId, boolean withTarget) {
      Vec3 point = aim(player, level);
      if (CombatTable.get().closeAim().contains(moveId)) {
         return new CloverCastService.Aimed(point, null);
      } else {
         boolean stopOnStraw = "heath_ice_block".equals(moveId) && point.distanceTo(player.getEyePosition()) < 3.0;
         CloverAimMath.Under under = under(player, level, point, stopOnStraw);
         LivingEntity target = null;
         if (!"yuno_crescent_kamaitachi".equals(moveId) && (under == CloverAimMath.Under.NOTHING || withTarget && under == CloverAimMath.Under.TARGET)) {
            CloverAimServer.Seen seen = CloverAimServer.seen(player, point, 0.35, e -> !CloverLotusCombat.ally(player, e) && Combat.canHarm(player, e));
            if (seen != null) {
               under = CloverAimMath.Under.TARGET;
               point = seen.point();
               target = seen.entity();
            }
         }

         Vec3 goal = CloverAimMath.shotGoal(player.getEyePosition(), CloverAimServer.rayStart(player), point, 16.0, under);
         return new CloverCastService.Aimed(goal, withTarget ? target : null);
      }
   }

   private static CloverAimMath.Under under(ServerPlayer player, ServerLevel level, Vec3 point, boolean stopOnStraw) {
      if (QuestTargets.practiceTarget(player, point, stopOnStraw) != null) {
         return CloverAimMath.Under.TARGET;
      } else {
         CloverAimMath.Under under = CloverAimMath.Under.NOTHING;

         for (LivingEntity e : level.getEntitiesOfClass(
            LivingEntity.class,
            new AABB(point, point).inflate(1.0),
            ex -> ex != player && ex.isAlive() && !ex.isSpectator() && ex.getBoundingBox().inflate(0.35).contains(point)
         )) {
            if (!CloverLotusCombat.ally(player, e) && Combat.canHarm(player, e)) {
               return CloverAimMath.Under.TARGET;
            }

            under = CloverAimMath.Under.PASS;
         }

         return under;
      }
   }

   public static boolean locksWindJump(LivingEntity caster) {
      if (caster.level().isClientSide()) {
         return false;
      } else {
         CloverCastService.Cast cast = CASTS.get(caster.getUUID());
         return cast != null && cast.caster == caster && cast.wind != null && cast.wind.locksJump(caster.level().getGameTime() - cast.start());
      }
   }

   public static int activeCastCount() {
      return CASTS.size();
   }

   private static void drop(UUID id) {
      drop(id, EndReason.INTERRUPTED);
   }

   private static void drop(UUID id, EndReason reason) {
      CloverCastService.Cast removed = CASTS.remove(id);
      if (removed != null && removed.wind != null) {
         removed.wind.close();
      }

      if (removed != null && removed.relic != null) {
         removed.relic.spell.end(removed.relic.cast, reason);
         if (!removed.relic.cast.npc() && removed.caster instanceof ServerPlayer player) {
            RelicService.castEnded(player);
         }
      }
   }

   private static boolean full(LivingEntity caster) {
      return CASTS.size() >= 256 && !CASTS.containsKey(caster.getUUID());
   }

   private static void start(
      LivingEntity caster, ServerLevel level, CloverGrimoires.Move move, Vec3 aim, float yaw, float pitch, @Nullable Supplier<Vec3> supplier, double paid
   ) {
      start(caster, level, move, aim, yaw, pitch, supplier, paid, 0, 0);
   }

   private static void start(
      LivingEntity caster,
      ServerLevel level,
      CloverGrimoires.Move move,
      Vec3 aim,
      float yaw,
      float pitch,
      @Nullable Supplier<Vec3> supplier,
      double paid,
      int forcedFlankSide,
      int lead
   ) {
      start(caster, level, move, aim, yaw, pitch, supplier, paid, forcedFlankSide, lead, 0);
   }

   private static void start(
      LivingEntity caster,
      ServerLevel level,
      CloverGrimoires.Move move,
      Vec3 aim,
      float yaw,
      float pitch,
      @Nullable Supplier<Vec3> supplier,
      double paid,
      int forcedFlankSide,
      int lead,
      int slot
   ) {
      int seed = caster.getRandom().nextInt();
      Entity waterTarget = (Entity)(move.id().equals("noelle_water_shield") ? CloverNoelleCombat.shieldTarget(caster, aim) : caster);
      if (move.id().equals("noelle_water_shield")) {
         aim = CloverNoelleCombat.shieldPoint(waterTarget);
      } else if (move.id().equals("noelle_sea_dragons_nest")) {
         aim = caster.position();
      }

      if (CloverYunoKit.isPage(move.id())
         || CloverSekkeKit.isPage(move.id())
         || CloverNoelleKit.isPage(move.id())
         || CloverMagnaKit.isPage(move.id())
         || CloverLotusKit.isPage(move.id())
         || CloverRevchiKit.isPage(move.id())) {
         yaw = magnaYaw(caster.position(), aim, yaw);
      }

      CloverSwordAbility ability = CloverSwordAbility.of(move.id());
      if (ability != null && ability.flank()) {
         boolean left = forcedFlankSide != 0
            ? forcedFlankSide < 0
            : caster instanceof ServerPlayer p && p.getLastClientInput().left() && !p.getLastClientInput().right();
         seed = seed & -2 | (left ? 1 : 0);
      }

      CastStartPayload payload = new CastStartPayload(
         caster.getId(), move.id(), level.getGameTime() - lead, caster.position(), yaw, pitch, aim, ground(level, aim), seed, slot
      );
      if (caster instanceof ServerPlayer player) {
         int cid = CloverSkills.castId(payload.startTick());
         CloverSkills.snapshotCast(player, cid, move.id());
         CloverSkills.fireCast(
            new SkillEvent.Cast(player, CloverSkills.ofCast(player, cid), move.id(), cid, payload.origin(), payload.aim(), paid, payload.startTick())
         );
      }

      CloverMagnaCombat.newCast(caster, move.id(), payload.startTick());
      CloverNoelleCombat.start(caster, move.id(), payload.startTick(), waterTarget);
      drop(caster.getUUID(), EndReason.FINISHED);
      CASTS.put(caster.getUUID(), new CloverCastService.Cast(caster, move, payload, supplier));
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, payload, new CustomPacketPayload[0]);
      if (CloverMimosaKit.isPage(move.id())) {
         CloverMimosaCombat.start(
            caster, move.id(), payload.startTick(), aim, () -> supplier == null ? aim((ServerPlayer)caster, level, move) : npcAim(caster, supplier)
         );
      }

      CloverSekkeCombat.start(caster, payload, () -> supplier == null ? aim((ServerPlayer)caster, level, move) : npcAim(caster, supplier), move.lastTick());
      CloverLotusCombat.start(
         caster, payload, () -> supplier == null ? aim((ServerPlayer)caster, level, move) : npcAim(caster, supplier), paid, move.lastTick()
      );
      if (CloverRevchiKit.isPage(move.id())) {
         CloverRevchiCombat.start(caster, payload, () -> supplier == null ? aim((ServerPlayer)caster, level, move) : npcAim(caster, supplier));
      }

      CloverMoveSounds.timed(caster, move.id(), -1L, 0L);
   }

   public static boolean cancel(LivingEntity caster) {
      CloverCastService.Cast cast = CASTS.get(caster.getUUID());
      if (cast != null && cast.relic != null) {
         if (!RelicRules.ends(cast.relic.interruptible, cast.launched, EndReason.INTERRUPTED)) {
            return false;
         } else {
            drop(caster.getUUID(), EndReason.INTERRUPTED);
            if (caster instanceof ServerPlayer && caster.isAlive()) {
               READY_AT.put(caster.getUUID(), cast.relic.readyBefore);
            }

            PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, CastAimPayload.cancel(caster.getId(), cast.start()), new CustomPacketPayload[0]);
            return true;
         }
      } else if (EventBattle.interruptCast(caster)) {
         return true;
      } else if (cast != null && CloverSekkeKit.isPage(cast.move.id())) {
         return CloverSekkeCombat.interrupt(caster, cast.start());
      } else if (cast != null && CloverRevchiKit.isPage(cast.move.id())) {
         return CloverRevchiCombat.interrupt(caster, cast.start());
      } else if (cast != null && CloverMimosaKit.isPage(cast.move.id())) {
         if (!CloverMimosaCombat.interrupt(caster, cast.start())) {
            return false;
         } else {
            cancelMimosa(caster, cast.start());
            return true;
         }
      } else if (cast != null && CloverNoelleKit.isPage(cast.move.id())) {
         CloverNoelleKit.Page page = CloverNoelleKit.page(cast.move.id());
         CloverNoelleCombat.settle(caster);
         boolean landed = caster.level().getGameTime() >= cast.start() + page.lands();
         if (landed && !page.move().equals("noelle_sea_dragons_nest")) {
            return false;
         } else {
            CloverNoelleCombat.cancel(caster);
            if (!landed && caster instanceof ServerPlayer p) {
               int left = (int)Math.max(
                  0L, cast.start() + Math.round(CloverNoelleKit.cooldown(p, page.move()) * CloverNoelleKit.dropCooldown()) - p.level().getGameTime()
               );
               if (left == 0) {
                  p.getCooldowns().removeCooldown(BlockClover.id(page.move()));
               } else {
                  p.getCooldowns().addCooldown(BlockClover.id(page.move()), left);
               }

               CloverItems.GRIMOIRE_COOLDOWN.ifPresent(group -> p.getCooldowns().removeCooldown(group));
               READY_AT.remove(p.getUUID());
            }

            CASTS.remove(caster.getUUID(), cast);
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, CastAimPayload.cancel(caster.getId(), cast.start()), new CustomPacketPayload[0]);
            return true;
         }
      } else if (cast != null && CloverLotusKit.isPage(cast.move.id())) {
         if (!CloverLotusCombat.interrupt(caster, cast.start())) {
            return false;
         } else {
            dropLotus(caster, cast.start(), false);
            return true;
         }
      } else if (cast != null
         && !cast.launched
         && (!CloverMagnaKit.isPage(cast.move.id()) || caster.level().getGameTime() < cast.start() + cast.move.launchTick())) {
         drop(caster.getUUID());
         if (caster instanceof ServerPlayer player && cast.move.id().equals("asta_demon_slayer_flank_lunge")) {
            CloverDemonSlayerRpg.page(player, null, 0L);
         }

         if (CloverMagnaKit.isPage(cast.move.id())) {
            CloverMagnaCombat.drop(caster);
            if (caster instanceof ServerPlayer p) {
               int full = CloverMagnaKit.cooldown(p, cast.move.id());
               int left = (int)Math.max(0L, cast.start() + Math.round(full * CloverMagnaKit.dropCooldown()) - p.level().getGameTime());
               p.getCooldowns().addCooldown(BlockClover.id(cast.move.id()), left);
               CloverItems.GRIMOIRE_COOLDOWN.ifPresent(group -> p.getCooldowns().removeCooldown(group));
               READY_AT.remove(p.getUUID());
            }
         }

         PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, CastAimPayload.cancel(cast.payload.entityId(), cast.start()), new CustomPacketPayload[0]);
         return true;
      } else {
         return false;
      }
   }

   public static void breakWard(LivingEntity caster, String moveId) {
      CloverCastService.Cast cast = CASTS.get(caster.getUUID());
      if (cast != null && cast.move.id().equals(moveId)) {
         drop(caster.getUUID());
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, CastAimPayload.cancel(caster.getId(), cast.start()), new CustomPacketPayload[0]);
      }
   }

   public static void releaseRope(LivingEntity caster, long start) {
      CloverCastService.Cast cast = CASTS.get(caster.getUUID());
      if (cast != null && cast.start() == start && cast.move.id().equals("magna_flame_rope_binding")) {
         if (caster instanceof ServerPlayer p && p.level().getGameTime() < start + CloverMagnaKit.page("magna_flame_rope_binding").busyTo()) {
            READY_AT.remove(p.getUUID());
            CloverItems.GRIMOIRE_COOLDOWN.ifPresent(group -> p.getCooldowns().removeCooldown(group));
         }
      }
   }

   public static void releaseLotusRecovery(LivingEntity caster, long start) {
      CloverCastService.Cast cast = CASTS.get(caster.getUUID());
      if (cast != null && cast.start() == start && caster instanceof ServerPlayer p) {
         READY_AT.remove(p.getUUID());
         CloverItems.GRIMOIRE_COOLDOWN.ifPresent(group -> p.getCooldowns().removeCooldown(group));
      }
   }

   public static void releaseSekkeRecovery(LivingEntity caster, long start) {
      CloverCastService.Cast cast = CASTS.get(caster.getUUID());
      if (cast != null && cast.start() == start && CloverSekkeKit.isPage(cast.move.id()) && caster instanceof ServerPlayer p) {
         READY_AT.remove(p.getUUID());
         CloverItems.GRIMOIRE_COOLDOWN.ifPresent(group -> p.getCooldowns().removeCooldown(group));
      }
   }

   public static void dropSekke(LivingEntity caster, long start, boolean early) {
      CloverCastService.Cast cast = CASTS.get(caster.getUUID());
      if (cast != null && cast.start() == start && CloverSekkeKit.isPage(cast.move.id())) {
         releaseSekkeRecovery(caster, start);
         if (early && caster instanceof ServerPlayer p) {
            int left = (int)Math.max(0L, start + Math.round(CloverSekkeKit.cooldown(p, cast.move.id()) * 0.5) - p.level().getGameTime());
            if (left == 0) {
               p.getCooldowns().removeCooldown(BlockClover.id(cast.move.id()));
            } else {
               p.getCooldowns().addCooldown(BlockClover.id(cast.move.id()), left);
            }
         }

         CASTS.remove(caster.getUUID(), cast);
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, CastAimPayload.cancel(caster.getId(), start), new CustomPacketPayload[0]);
      }
   }

   public static void releaseMimosaRecovery(LivingEntity caster, long start) {
      CloverCastService.Cast cast = CASTS.get(caster.getUUID());
      if (cast != null && cast.start() == start && CloverMimosaKit.isPage(cast.move.id()) && caster instanceof ServerPlayer player) {
         if (readyAt(player.getUUID()) > player.level().getGameTime()) {
            READY_AT.remove(player.getUUID());
            CloverItems.GRIMOIRE_COOLDOWN.ifPresent(group -> player.getCooldowns().removeCooldown(group));
         }
      }
   }

   public static void cancelMimosa(LivingEntity caster, long start) {
      CloverCastService.Cast cast = CASTS.get(caster.getUUID());
      if (cast != null && cast.start() == start && CloverMimosaKit.isPage(cast.move.id())) {
         releaseMimosaRecovery(caster, start);
         CASTS.remove(caster.getUUID(), cast);
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, CastAimPayload.cancel(caster.getId(), start), new CustomPacketPayload[0]);
      }
   }

   public static void dropLotus(LivingEntity caster, long start, boolean invalidRoute) {
      CloverCastService.Cast cast = CASTS.get(caster.getUUID());
      if (cast != null && cast.start() == start && CloverLotusKit.isPage(cast.move.id())) {
         releaseLotusRecovery(caster, start);
         if (caster instanceof ServerPlayer p) {
            Identifier group = BlockClover.id(cast.move.id());
            int remaining = (int)Math.max(
               0L, start + Math.round(CloverLotusKit.cooldown(p, cast.move.id()) * CloverLotusKit.dropCooldown()) - p.level().getGameTime()
            );
            if (!invalidRoute && remaining != 0) {
               p.getCooldowns().addCooldown(group, remaining);
            } else {
               p.getCooldowns().removeCooldown(group);
            }
         }

         CASTS.remove(caster.getUUID(), cast);
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, CastAimPayload.cancel(caster.getId(), start), new CustomPacketPayload[0]);
      }
   }

   public static void dropRevchi(LivingEntity caster, long start, boolean early) {
      CloverCastService.Cast cast = CASTS.get(caster.getUUID());
      if (cast != null && cast.start() == start && CloverRevchiKit.isPage(cast.move.id())) {
         if (caster instanceof ServerPlayer p) {
            READY_AT.remove(p.getUUID());
            CloverItems.GRIMOIRE_COOLDOWN.ifPresent(group -> p.getCooldowns().removeCooldown(group));
            if (early) {
               int left = (int)Math.max(
                  0L, start + Math.round(CloverRevchiKit.cooldown(p, cast.move.id()) * CloverRevchiKit.dropCooldown()) - p.level().getGameTime()
               );
               if (left == 0) {
                  p.getCooldowns().removeCooldown(BlockClover.id(cast.move.id()));
               } else {
                  p.getCooldowns().addCooldown(BlockClover.id(cast.move.id()), left);
               }
            }
         }

         CASTS.remove(caster.getUUID(), cast);
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, CastAimPayload.cancel(caster.getId(), start), new CustomPacketPayload[0]);
      }
   }

   public static void clearReady(ServerPlayer player) {
      READY_AT.remove(player.getUUID());
      CloverItems.GRIMOIRE_COOLDOWN.ifPresent(group -> player.getCooldowns().removeCooldown(group));
   }

   public static boolean showNpcStep(LivingEntity caster, String id, Vec3 landing, int age) {
      if ("knight_flash_step".equals(id) && caster.level() instanceof ServerLevel level && !full(caster)) {
         CloverGrimoires.Move move = CloverGrimoires.move(id);
         if (move == null) {
            return false;
         } else {
            long start = level.getGameTime() - age;
            float yaw = FootworkRules.yaw(caster.position(), landing);
            CastStartPayload payload = new CastStartPayload(
               caster.getId(), id, start, caster.position(), yaw, 0.0F, landing, Math.min(landing.y, caster.getY()), caster.getRandom().nextInt()
            );
            CloverCastService.Cast cast = new CloverCastService.Cast(caster, move, payload, () -> landing);
            cast.lock = new CastAimPayload(caster.getId(), start, yaw, 0.0F, payload.aim(), payload.groundY(), false);
            cast.soundTick = -1L;
            drop(caster.getUUID());
            CASTS.put(caster.getUUID(), cast);
            PacketDistributor.sendToPlayersTrackingEntity(caster, payload, new CustomPacketPayload[0]);
            PacketDistributor.sendToPlayersTrackingEntity(caster, cast.lock, new CustomPacketPayload[0]);
            return true;
         }
      } else {
         return false;
      }
   }

   private static int recovery(CloverGrimoires.Move move) {
      if (move.id().equals("knight_flash_step")) {
         return move.impactTick();
      } else if (move.id().equals("scroll_skyward_gale")) {
         return 21;
      } else if (move.id().equals("scroll_sky_spear_thunderfall")) {
         return 40;
      } else if (move.id().equals("scroll_mirror_masquerade")) {
         return 20;
      } else if (CloverMagnaKit.isPage(move.id())) {
         return CloverMagnaKit.page(move.id()).busyTo();
      } else if (CloverRevchiKit.isPage(move.id())) {
         return CloverRevchiKit.page(move.id()).busyTo();
      } else if (CloverSekkeKit.isPage(move.id())) {
         return CloverSekkeKit.page(move.id()).busyTo();
      } else if (CloverNoelleKit.isPage(move.id())) {
         return CloverNoelleKit.page(move.id()).busyTo();
      } else if (CloverMimosaKit.isPage(move.id())) {
         CloverMimosaKit.Page p = CloverMimosaKit.page(move.id());
         return !move.id().equals("mimosa_healing_flower_touch") && !move.id().equals("mimosa_dream_healing_flower_basket")
            ? p.castAt() + (move.id().equals("mimosa_flower_of_truth") ? p.tellTicks() : p.growTicks())
            : p.castAt() + 1;
      } else {
         CloverLotusKit.Page p = CloverLotusKit.page(move.id());
         if (p != null) {
            return p.busyTo();
         } else {
            return CombatTable.get().groundTells().contains(move.id())
               ? CombatTable.get().groundRelease(move.id(), move.launchTick(), move.impactTick(), move.endTick())
               : move.endTick();
         }
      }
   }

   @Nullable
   public static CastStartPayload placed(LivingEntity caster) {
      CloverCastService.Cast cast = CASTS.get(caster.getUUID());
      return cast == null ? null : (cast.lock == null ? cast.payload : cast.lock.applyTo(cast.payload));
   }

   private static int revchiBindTick(LivingEntity caster, CloverGrimoires.Move move, int fallback, boolean impact) {
      if (!(caster instanceof ServerPlayer) && "revchi_iron_chain_binding".equals(move.id())) {
         return impact ? CloverRevchiKit.binding().encounterImpact() : CloverRevchiKit.binding().encounterCommit();
      } else {
         return fallback;
      }
   }

   @Nullable
   public static CloverCastService.Running casting(LivingEntity caster) {
      CloverCastService.Cast cast = CASTS.get(caster.getUUID());
      if (cast == null) {
         return null;
      } else {
         long ready = CloverSekkeKit.isPage(cast.move.id())
            ? CloverSekkeCombat.readyAt(caster)
            : (
               cast.move.id().equals("magna_flame_rope_binding") && caster instanceof ServerPlayer
                  ? Math.min(cast.start() + recovery(cast.move), readyAt(caster.getUUID()))
                  : (
                     "revchi_iron_chain_binding".equals(cast.move.id()) && !(caster instanceof ServerPlayer)
                        ? cast.start() + CloverRevchiKit.binding().encounterBusyTo()
                        : cast.start() + recovery(cast.move)
                  )
            );
         if (caster.level().getGameTime() < ready && (!cast.move.id().equals("lotus_bustling_lazy_vehicle") || CloverLotusCombat.busy(caster))) {
            int launch = revchiBindTick(caster, cast.move, cast.move.launchTick(), false);
            if (cast.wind != null) {
               launch = cast.wind.launchTick(launch);
            }

            int impact = revchiBindTick(caster, cast.move, cast.move.impactTick(), true);
            return new CloverCastService.Running(
               cast.move.id(), cast.start(), cast.start() + launch, cast.start() + impact, ready, cast.relic == null ? Slot.GRIMOIRE : cast.relic.cast.slot()
            );
         } else {
            return null;
         }
      }
   }

   public static boolean meleeFree(LivingEntity caster) {
      return caster.level().getGameTime() >= meleeFreeAt(caster);
   }

   public static long meleeFreeAt(LivingEntity caster) {
      CloverCastService.Running running = casting(caster);
      if (running == null) {
         return Long.MIN_VALUE;
      } else {
         String id = running.moveId();
         CloverSekkeKit.Page sekke = CloverSekkeKit.page(id);
         if (!id.equals("lotus_bustling_lazy_vehicle") && (sekke == null || sekke.ride() == null)) {
            CloverCastRigCore rig;
            try {
               rig = CloverCastRigCore.forMove(id);
            } catch (RuntimeException var6) {
               rig = null;
            }

            return Math.min(running.endTick(), running.startTick() + (long)Math.ceil(CloverCastCommit.meleeFrom(id, rig)));
         } else {
            return running.endTick();
         }
      }
   }

   static float followUpYaw(LivingEntity fighter, float lookYaw) {
      CloverCastService.Cast cast = CASTS.get(fighter.getUUID());
      if (cast != null && cast.move.id().equals("asta_demon_slayer_flank_lunge")) {
         long sinceEnd = fighter.level().getGameTime() - (cast.start() + cast.move.endTick());
         if (flankPlanted(fighter) || sinceEnd >= 0L && sinceEnd <= 1L) {
            Vec3 goal = cast.flankDash != null ? cast.flankDash.faceTo() : cast.payload.aim();
            Vec3 toTarget = goal.subtract(fighter.position());
            return toTarget.horizontalDistanceSqr() > 1.0E-6 ? CloverAimMath.rotation(toTarget)[0] : lookYaw;
         } else {
            return lookYaw;
         }
      } else {
         return lookYaw;
      }
   }

   public static boolean flankPlanted(LivingEntity caster) {
      CloverCastService.Cast cast = CASTS.get(caster.getUUID());
      CloverSwordAbility sword = cast == null ? null : CloverSwordAbility.of(cast.move.id());
      return sword != null && sword.flank() && cast.impacted && caster.level().getGameTime() >= SwordInputRules.flankFollowUp(cast.start(), sword.arrival());
   }

   static void yieldFlank(LivingEntity caster) {
      if (flankPlanted(caster)) {
         drop(caster.getUUID());
      }
   }

   public static boolean anyCasting(Set<String> moves) {
      return !CASTS.isEmpty() && CASTS.values().stream().anyMatch(cast -> moves.contains(cast.move.id()));
   }

   public static boolean drawing(UUID caster, long now) {
      CloverCastService.Cast cast = CASTS.get(caster);
      if (cast != null && cast.relic != null && cast.caster instanceof ServerPlayer) {
         return false;
      } else if (cast != null && CloverMagnaKit.isPage(cast.move.id())) {
         return cast.caster instanceof ServerPlayer ? readyAt(caster) > now : now < cast.start() + CloverMagnaKit.page(cast.move.id()).busyTo();
      } else if (cast != null && CloverRevchiKit.isPage(cast.move.id())) {
         return CloverRevchiCombat.busy(cast.caster);
      } else if (cast != null && CloverSekkeKit.isPage(cast.move.id())) {
         return CloverSekkeCombat.busy(cast.caster);
      } else if (cast != null && CloverMimosaKit.isPage(cast.move.id())) {
         return CloverMimosaCombat.handsBusy(cast.caster) || readyAt(caster) > now;
      } else {
         return cast != null && cast.wind != null ? now < cast.start() + cast.move.endTick() : cast != null && now <= cast.expiresAt();
      }
   }

   public static long readyAt(UUID player) {
      return READY_AT.getOrDefault(player, Long.MIN_VALUE);
   }

   public static Vec3 aim(ServerPlayer player, ServerLevel level) {
      Vec3 crosshair = CloverAimServer.castTarget(player, 16.0);
      if (crosshair != null) {
         return crosshair;
      } else {
         Vec3 eye = player.getEyePosition();
         Vec3 look = CloverCastRules.lookVector(player.getYRot(), player.getXRot());
         Vec3 end = CloverCastRules.aimEnd(eye, look);
         BlockHitResult block = SpellClip.clip(level, eye, end, player);
         Vec3 blockHit = block.getType() == Type.MISS ? null : block.getLocation();
         Vec3 to = blockHit != null ? blockHit : end;
         AABB box = player.getBoundingBox().expandTowards(to.subtract(eye)).inflate(1.0);
         EntityHitResult entity = ProjectileUtil.getEntityHitResult(
            player,
            eye,
            to,
            box,
            e -> !e.isSpectator() && e.isPickable() && e.isAlive() && !(e instanceof LivingEntity living && !CloverLotusCombat.canTarget(player, living)),
            eye.distanceToSqr(to)
         );
         return CloverCastRules.pickAim(eye, look, blockHit, entity == null ? null : entity.getLocation());
      }
   }

   private static Vec3 npcAim(LivingEntity caster, Supplier<Vec3> aim) {
      Vec3 point = aim.get();
      return point != null && CloverCastRules.finite(point) && point.distanceToSqr(caster.getEyePosition()) > 1.0E-4
         ? point
         : CloverCastRules.aimEnd(caster.getEyePosition(), caster.getLookAngle());
   }

   private static void turn(LivingEntity caster, Vec3 aim) {
      float[] look = CloverAimMath.rotation(aim.subtract(caster.getEyePosition()));
      float yaw = Mth.approachDegrees(caster.getYHeadRot(), look[0], 18.0F);
      caster.setYRot(yaw);
      caster.setYBodyRot(yaw);
      caster.setYHeadRot(yaw);
      caster.setXRot(Mth.approachDegrees(caster.getXRot(), look[1], 18.0F));
      if (caster instanceof Mob mob) {
         mob.getLookControl().setLookAt(aim.x, aim.y, aim.z, 18.0F, 90.0F);
      }
   }

   public static CastStartPayload reaim(LivingEntity caster, CastStartPayload locked, long start) {
      CloverCastService.Cast cast = CASTS.get(caster.getUUID());
      if (cast != null && cast.start() == start && cast.aim != null && caster.isAlive()) {
         Vec3 aim = npcAim(caster, cast.aim);
         return new CastStartPayload(
            locked.entityId(),
            locked.moveId(),
            locked.startTick(),
            locked.origin(),
            locked.yaw(),
            locked.pitch(),
            aim,
            ground(caster.level(), aim),
            locked.seed(),
            locked.slot()
         );
      } else {
         return locked;
      }
   }

   public static CastStartPayload waveAim(LivingEntity caster, CastStartPayload locked, long start, int tell) {
      CloverCastService.Cast cast = CASTS.get(caster.getUUID());
      if (cast != null && cast.start() == start) {
         if (cast.waves == null) {
            cast.waves = new HashMap<>();
         }

         return cast.waves.computeIfAbsent(tell, tick -> {
            CastStartPayload aim = reaim(caster, locked, start);
            PacketDistributor.sendToPlayersTrackingEntity(caster, wavePayload(aim, tick), new CustomPacketPayload[0]);
            return aim;
         });
      } else {
         return locked;
      }
   }

   private static CastWavePayload wavePayload(CastStartPayload aim, int tell) {
      return new CastWavePayload(aim.entityId(), aim.startTick(), tell, new Vec3(aim.aim().x, aim.groundY(), aim.aim().z));
   }

   private static void lock(LivingEntity caster, CloverCastService.Cast cast) {
      CloverSwordAbility ability = CloverSwordAbility.of(cast.move.id());
      boolean smokeCart = cast.move.id().equals("lotus_bustling_lazy_vehicle");
      Vec3 aim;
      float yaw;
      float pitch;
      if (!smokeCart && !BanditSpellMotion.isStep(cast.move.id()) && (ability == null || !ability.flank())) {
         if (cast.aim == null) {
            aim = aim((ServerPlayer)caster, (ServerLevel)caster.level(), cast.move);
            float[] look = look((ServerPlayer)caster, cast.move, aim);
            yaw = look[0];
            pitch = look[1];
         } else {
            aim = npcAim(caster, cast.aim);
            float[] look = CloverAimMath.rotation(aim.subtract(caster.getEyePosition()));
            yaw = look[0];
            pitch = look[1];
            aim = swordAim(caster, cast.move, yaw, aim);
            if (cast.move.aimPoint()) {
               aim = aim.subtract(aim.subtract(caster.getEyePosition()).normalize().scale(0.1));
            }
         }
      } else {
         aim = cast.payload.aim();
         yaw = cast.payload.yaw();
         pitch = cast.payload.pitch();
      }

      String revchiLock = cast.move.id();

      double groundRange = switch (revchiLock) {
         case "bandit_frost_patch", "bandit_water_fist" -> 8.0;
         case "bandit_thunder_ball" -> 9.0;
         case "scroll_crimson_meteor" -> HideoutScrollRules.usesScroll(Combat.kitOf(caster), cast.move.id()) ? 24.0 : 0.0;
         default -> 0.0;
      };
      if (groundRange > 0.0) {
         Vec3 origin = cast.payload.origin();
         Vec3 horizontal = aim.subtract(origin).multiply(1.0, 0.0, 1.0);
         if (horizontal.lengthSqr() > groundRange * groundRange) {
            Vec3 edge = origin.add(horizontal.normalize().scale(groundRange));
            aim = new Vec3(edge.x, aim.y, edge.z);
         }
      }

      if (cast.move.upper()) {
         cast.lockOrigin = caster.position();
      }

      if ("mimosa_flower_of_truth".equals(cast.move.id())) {
         aim = CloverMimosaCombat.lockTruthAim(caster, cast.start(), aim);
      }

      if (CloverLotusKit.isPage(cast.move.id())) {
         Vec3 fixed = CloverLotusCombat.lock(caster, cast.start(), aim);
         if (fixed != null) {
            aim = fixed;
         }

         cast.lockOrigin = caster.position();
      }

      if (CloverNoelleKit.isPage(cast.move.id())) {
         aim = CloverNoelleCombat.aim(caster, cast.move.id(), aim);
         cast.lockOrigin = caster.position();
      }

      if (CloverSekkeKit.isPage(cast.move.id())) {
         cast.lockOrigin = caster.position();
      }

      if (CloverRevchiKit.isPage(cast.move.id())) {
         cast.lockOrigin = caster.position();
         int revchiLock = revchiBindTick(caster, cast.move, cast.move.lockTick(), false);
         aim = CloverRevchiCombat.lockAim(caster, cast.move.id(), revchiLock, aim);
      }

      if (cast.move.id().equals("yuno_towering_tornado")) {
         cast.lockOrigin = caster.position();
      }

      if (cast.move.id().equals("yuno_swift_white_hawk")) {
         cast.lockOrigin = cast.payload.origin();
      }

      if (!smokeCart
         && (
            cast.wind != null
               || CloverSekkeKit.isPage(cast.move.id())
               || CloverNoelleKit.isPage(cast.move.id())
               || CloverMagnaKit.isPage(cast.move.id())
               || CloverLotusKit.isPage(cast.move.id())
               || CloverRevchiKit.isPage(cast.move.id())
         )) {
         yaw = magnaYaw(cast.lockOrigin == null ? cast.payload.origin() : cast.lockOrigin, aim, yaw);
      }

      cast.lock = new CastAimPayload(
         caster.getId(),
         cast.start(),
         yaw,
         pitch,
         aim,
         ground(caster.level(), aim),
         false,
         !cast.move.id().equals("yuno_towering_tornado") && !CloverRevchiKit.isPage(cast.move.id()) ? null : cast.lockOrigin
      );
      if (CloverLotusKit.isPage(cast.move.id())) {
         CloverLotusCombat.locked(caster, cast.lock);
      }

      PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, cast.lock, new CustomPacketPayload[0]);
   }

   public static void relock(LivingEntity caster, CastAimPayload lock) {
      CloverCastService.Cast cast = CASTS.get(caster.getUUID());
      if (cast != null && cast.start() == lock.startTick() && cast.lock != null) {
         cast.lock = lock;
      }

      PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, lock, new CustomPacketPayload[0]);
   }

   private static void liveAim(LivingEntity caster, CloverCastService.Cast cast, Vec3 goal) {
      if (CloverAimMath.liveAimMoved(caster.getEyePosition(), cast.liveSent, goal)) {
         cast.liveSent = goal;
         PacketDistributor.sendToPlayersTrackingEntity(caster, new CastLiveAimPayload(caster.getId(), cast.start(), goal), new CustomPacketPayload[0]);
      }
   }

   static float magnaYaw(Vec3 origin, Vec3 aim, float fallback) {
      Vec3 direction = aim.subtract(origin);
      return direction.horizontalDistanceSqr() < 1.0E-8 ? fallback : CloverAimMath.rotation(direction)[0];
   }

   public static double ground(Level level, Vec3 aim) {
      if (!level.isLoaded(BlockPos.containing(aim))) {
         return aim.y;
      } else {
         Vec3 from = aim.add(0.0, 0.001, 0.0);
         Vec3 to = aim.subtract(0.0, 24.0, 0.0);
         BlockHitResult hit = SpellClip.ground(level, from, to);
         boolean solid = hit.getType() == Type.BLOCK && level.getFluidState(hit.getBlockPos()).isEmpty();
         return CloverCastRules.groundY(aim.y, hit.getLocation().y, solid);
      }
   }

   private static void onServerTick(Post event) {
      RELEASED_EFFECTS.entrySet().removeIf(entry -> {
         if (entry.getKey().isRemoved()) {
            return true;
         } else {
            long now = entry.getKey().level().getGameTime();
            entry.getValue().removeIf(effect -> now > effect.expires());
            return entry.getValue().isEmpty();
         }
      });
      LANDINGS.removeIf(l -> l.caster().isRemoved() || l.caster().level().getGameTime() > l.expires());
      if (!CASTS.isEmpty()) {
         for (CloverCastService.Cast cast : List.copyOf(CASTS.values())) {
            LivingEntity caster = cast.caster(event.getServer());
            if (caster == null) {
               drop(cast.caster.getUUID(), EndReason.CASTER_GONE);
            } else if (CASTS.get(caster.getUUID()) == cast) {
               CloverStats.recordSpell(caster);
               tick(caster, cast);
            }
         }
      }
   }

   private static void tick(LivingEntity caster, CloverCastService.Cast cast) {
      long now = caster.level().getGameTime();
      long age = now - cast.start();
      if (cast.wind != null && caster.isAlive()) {
         cast.wind.move((int)age);
         if (cast.wind.barrage != null) {
            cast.wind
               .barrage
               .tick((int)age, () -> cast.aim == null ? aim((ServerPlayer)caster, (ServerLevel)caster.level(), cast.move) : npcAim(caster, cast.aim));
         }

         if (cast.wind.crescents != null) {
            Vec3 goal = null;
            if (age <= cast.move.launchTick() + YunoCrescentKamaitachiMotion.AIM_UNTIL) {
               goal = cast.aim == null ? aim((ServerPlayer)caster, (ServerLevel)caster.level(), cast.move.id()) : npcAim(caster, cast.aim);
               liveAim(caster, cast, goal);
            }

            cast.wind.crescents.tick((int)age, goal);
         }
      }

      if (cast.sweep && caster instanceof ServerPlayer player) {
         cast.sweep = false;
         CloverMagnaKit.Page page = CloverMagnaKit.page(cast.move.id());
         int duration = !CloverRevchiKit.isPage(cast.move.id())
               && !CloverSekkeKit.isPage(cast.move.id())
               && !CloverNoelleKit.isPage(cast.move.id())
               && !CloverLotusKit.isPage(cast.move.id())
               && !CloverMimosaKit.isPage(cast.move.id())
            ? (page == null ? CloverCastRules.cooldownTicks(cast.move) : page.busyTo())
            : recovery(cast.move);
         CloverItems.GRIMOIRE_COOLDOWN.ifPresent(group -> player.getCooldowns().addCooldown(group, (int)Math.max(1L, duration - age)));
      }

      if (cast.aim != null
         && caster instanceof Mob mob
         && cast.wind == null
         && !CloverNoelleKit.isPage(cast.move.id())
         && age < recovery(cast.move)
         && !CloverLotusKit.isPage(cast.move.id())
         && !CloverSekkeKit.isPage(cast.move.id())
         && !CloverRevchiKit.isPage(cast.move.id())) {
         mob.getNavigation().stop();
      }

      int lockTick = revchiBindTick(caster, cast.move, cast.move.lockTick(), false);
      if (cast.lock == null && cast.relic != null && cast.relic.cast.npc()) {
         lockTick = HideoutScrollRules.aimLock(Combat.kitOf(caster), cast.move.id(), lockTick);
      }

      if (cast.wind != null) {
         lockTick = cast.wind.launchTick(lockTick);
      }

      int launchTick = revchiBindTick(caster, cast.move, cast.move.launchTick(), false);
      if (cast.wind != null) {
         launchTick = cast.wind.launchTick(launchTick);
      }

      int impactTick = revchiBindTick(caster, cast.move, cast.move.impactTick(), true);
      if (cast.lock == null && caster.isAlive()) {
         if (age >= lockTick) {
            lock(caster, cast);
            if (cast.relic != null) {
               cast.relic.cast = cast.relic.cast.withAim(cast.lock.aim());
               cast.relic.spell.lock(cast.relic.cast);
            }
         } else if (cast.aim != null) {
            turn(caster, npcAim(caster, cast.aim));
         }
      }

      if (cast.lock != null && caster.isAlive() && cast.relic == null && CombatTable.get().groundTells().contains(cast.move.id())) {
         Tells.spellTick(caster, cast.lock.applyTo(cast.payload), age, lockTick, cast.move);
      }

      if (caster.isAlive() && BanditSpellMotion.isStep(cast.move.id()) && age >= launchTick && age <= impactTick && age > cast.dashPose) {
         BanditSpellMotion.step(caster, cast.payload, cast.move, (int)age);
         cast.dashPose = (int)age;
      }

      if (!cast.launched && cast.lock != null && age >= launchTick && caster.isAlive()) {
         if (cast.relic != null && !cast.relic.spell.canRelease(cast.relic.cast)) {
            drop(caster.getUUID(), EndReason.INTERRUPTED);
            if (caster instanceof ServerPlayer && caster.isAlive()) {
               READY_AT.put(caster.getUUID(), cast.relic.readyBefore);
            }

            PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, CastAimPayload.cancel(caster.getId(), cast.start()), new CustomPacketPayload[0]);
            return;
         }

         if (cast.relic != null
            && !cast.relic.cast.npc()
            && caster instanceof ServerPlayer player
            && !RelicService.release(player, cast.relic.cast.slot(), cast.relic.relicId)) {
            drop(caster.getUUID(), EndReason.INTERRUPTED);
            READY_AT.put(caster.getUUID(), cast.relic.readyBefore);
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, CastAimPayload.cancel(caster.getId(), cast.start()), new CustomPacketPayload[0]);
            return;
         }

         cast.launched = true;
         if (cast.relic != null) {
            cast.relic.spell.release(cast.relic.cast);
         }

         CastStartPayload p = cast.lock.applyTo(cast.payload);
         if (p.moveId().equals("bandit_rock_wall")) {
            BanditRockWalls.raise(caster, p);
         }

         if (cast.relic == null) {
            CloverMoveImpact.onLaunch(
               cast.move.id(),
               caster,
               cast.lockOrigin == null
                  ? p
                  : new CastStartPayload(p.entityId(), p.moveId(), p.startTick(), cast.lockOrigin, p.yaw(), p.pitch(), p.aim(), p.groundY(), p.seed(), p.slot()),
               cast.start()
            );
         }
      }

      if (cast.move.id().equals("magna_prison_kill_buckshot") && age == CloverMagnaKit.page("magna_prison_kill_buckshot").punch() && caster.isAlive()) {
         lock(caster, cast);
         CloverMagnaCombat.punch(caster, cast.start(), cast.lock.applyTo(cast.payload));
      }

      CloverSwordAbility rawSword = CloverSwordAbility.of(cast.move.id());
      CloverSwordAbility sword = cast.lock == null ? null : rawSword;
      if (cast.flankDash != null && rawSword != null && caster.isAlive()) {
         tickTrackedFlank(caster, cast, rawSword, age);
      } else if (sword != null && !(caster instanceof ServerPlayer) && caster.isAlive()) {
         double[] at = sword.travel(age, cast.lock.aim().subtract(cast.payload.origin()).horizontalDistance(), CloverSwordAbility.side(cast.payload.seed()));
         cast.motion.carry(caster, cast.lock.yaw(), -at[2], at[1], at[0]);
      }

      if (caster.isAlive() && CASTS.get(caster.getUUID()) == cast && age > cast.soundTick) {
         CloverMoveSounds.timed(caster, cast.move.id(), cast.soundTick, age);
         if (sword != null && sword.kind().equals("dash") && age >= sword.launch() && cast.dashPose < sword.arrival()) {
            dash(caster, cast, sword, age);
         }

         cast.soundTick = age;
      }

      boolean slam = sword != null && sword.kind().equals("slam");
      if (!slam
         || cast.impacted
         || now <= cast.expiresAt()
            && !caster.isSpectator()
            && !caster.isInWater()
            && !caster.isPassenger()
            && !caster.isFallFlying()
            && !(caster instanceof ServerPlayer px && px.getAbilities().flying)
            && !(caster.position().subtract(cast.payload.origin()).horizontalDistance() > sword.distance() + 2.0)) {
         if (!cast.impacted && cast.launched && age >= impactTick && CASTS.get(caster.getUUID()) == cast && (!slam || supported(caster))) {
            cast.impacted = true;
            if (caster.isAlive()) {
               if (hasReleasedEffect(cast.move.id())) {
                  CastStartPayload locked = cast.lock.applyTo(cast.payload);
                  RELEASED_EFFECTS.computeIfAbsent(caster, ignored -> new ArrayList<>()).add(new CloverCastService.ReleasedEffect(locked, cast.expiresAt()));
                  PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, new CastTrackingPayload(locked, true), new CustomPacketPayload[0]);
               }

               if (slam) {
                  SlamLandingPayload landing = new SlamLandingPayload(cast.lock.applyTo(cast.payload), now, caster.position());
                  if (LANDINGS.size() >= 256) {
                     LANDINGS.removeFirst();
                  }

                  LANDINGS.add(new CloverCastService.Landing(caster, landing, now + cast.move.lastTick() - cast.move.impactTick()));
                  PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, landing, new CustomPacketPayload[0]);
                  CloverMoveSounds.landed(caster, cast.move.id());
               }

               CombatSwings.impact(cast.move.id(), caster, cast.lock.yaw());
               Vec3 point = slam ? sword.impactPoint(caster.position(), cast.lock.yaw()) : cast.lock.applyTo(cast.payload).aim();
               CloverMoveImpact.onImpact(cast.move.id(), caster, point, now);
            }
         }

         if (cast.relic != null && CASTS.get(caster.getUUID()) == cast) {
            cast.relic.spell.tick(cast.relic.cast, (int)age);
         }

         if (now > cast.expiresAt()) {
            drop(caster.getUUID(), EndReason.FINISHED);
         }
      } else {
         CASTS.remove(caster.getUUID(), cast);
      }
   }

   private static boolean supported(LivingEntity caster) {
      AABB box = caster.getBoundingBox();
      AABB soles = new AABB(box.minX + 0.02, box.minY - 0.015, box.minZ + 0.02, box.maxX - 0.02, box.minY + 0.001, box.maxZ - 0.02);
      return caster.level().getBlockCollisions(caster, soles).iterator().hasNext();
   }

   public static boolean controlsTravel(ServerPlayer player) {
      CloverCastService.Cast cast = CASTS.get(player.getUUID());
      if (cast != null && cast.flankDash != null) {
         CloverSwordAbility sword = CloverSwordAbility.of(cast.move.id());
         if (sword == null) {
            return false;
         } else {
            FlankTrackRules.Track track = sword.track() != null ? sword.track() : FlankTrackRules.Track.DEFAULT;
            long age = player.level().getGameTime() - cast.start();
            return age >= 0L && age <= (long)Math.ceil(track.arrival());
         }
      } else {
         return false;
      }
   }

   @Nullable
   public static String flankProbe(LivingEntity caster) {
      CloverCastService.Cast cast = CASTS.get(caster.getUUID());
      if (cast != null && cast.flankDash != null) {
         FlankTrackRules.Landing landing = cast.flankDash.landing();
         return String.format(
            Locale.ROOT,
            "age=%d land=%s face=%.2f,%.2f broken=%s dodged=%s cut=%s%s",
            caster.level().getGameTime() - cast.start(),
            landing == null ? "none" : String.format(Locale.ROOT, "%.2f,%.2f,%.2f/%s", landing.point().x, landing.point().y, landing.point().z, landing.mode()),
            cast.flankDash.faceTo().x,
            cast.flankDash.faceTo().z,
            cast.flankDash.broken(),
            cast.flankDash.dodged(),
            cast.flankCutDone,
            cast.flankCutWhy.isEmpty() ? "" : " why=" + cast.flankCutWhy
         );
      } else {
         return null;
      }
   }

   private static void tickTrackedFlank(LivingEntity caster, CloverCastService.Cast cast, CloverSwordAbility sword, long age) {
      if (caster.isAlive()
         && !caster.isRemoved()
         && !caster.isSpectator()
         && !caster.isPassenger()
         && CloverModeService.held(caster, sword.requiresMode())
         && !(caster instanceof ServerPlayer sp && sp.getAbilities().flying)) {
         FlankTrackRules.Track track = sword.track() != null ? sword.track() : FlankTrackRules.Track.DEFAULT;
         LivingEntity victim = cast.flankVictim;
         boolean victimLive = victim != null && victim.isAlive() && !victim.isRemoved() && victim.level() == caster.level();
         Vec3 targetPos = victimLive ? victim.position() : cast.flankDash.faceTo();
         Vec3 feet = cast.flankDash.step((int)age, targetPos, victimLive && DodgeLog.since(victim, cast.start()));
         if (age <= cast.flankDash.homingEnd() && cast.flankDash.landing() != null) {
            Vec3 faceTo = cast.flankDash.faceTo();
            if (cast.flankLastAimSent == null || cast.flankLastAimSent.distanceToSqr(faceTo) > 0.0025) {
               cast.flankLastAimSent = faceTo;
               Vec3 dir = faceTo.subtract(cast.payload.origin());
               float yaw = dir.horizontalDistanceSqr() > 1.0E-6 ? CloverAimMath.rotation(dir)[0] : cast.payload.yaw();
               CastAimPayload updated = new CastAimPayload(
                  caster.getId(), cast.start(), yaw, cast.payload.pitch(), faceTo, ground(caster.level(), faceTo), false
               );
               if (cast.lock != null) {
                  relock(caster, updated);
               } else {
                  cast.lock = updated;
                  PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, updated, new CustomPacketPayload[0]);
               }
            }
         }

         if (age >= (long)Math.floor(track.launch()) && age <= (long)Math.ceil(track.arrival())) {
            caster.setDeltaMovement(Vec3.ZERO);
            caster.setPos(feet.x, feet.y, feet.z);
            caster.resetFallDistance();
            caster.setOnGround(age >= (long)Math.ceil(track.arrival()));
            if (caster instanceof ServerPlayer spx) {
               CloverUnrealSword.syncTravelEndpointWithY(spx);
            }
         }

         if (!cast.flankCutDone && age >= track.hitTick()) {
            cast.flankCutDone = true;
            cast.flankCutWhy = !victimLive
               ? "gone"
               : (
                  !Combat.canHarm(caster, victim)
                     ? "noHarm"
                     : (
                        !cast.flankDash.hits(victim.position())
                           ? String.format(Locale.ROOT, "geom@%.2f,%.2f,%.2f", victim.getX(), victim.getY(), victim.getZ())
                           : "strike"
                     )
               );
            if (victimLive && Combat.canHarm(caster, victim) && cast.flankDash.hits(victim.position())) {
               boolean strained = caster instanceof ServerPlayer p
                  && (CloverUnrealSword.held(p) ? CloverDemonSlayerRpg.refreshHeld(p) : CloverDemonSlayerRpg.active(p));
               double dmg = 6.0 * CloverDemonSlayerRules.damage(strained, 0) * Combat.moveScale(caster);
               if (caster instanceof ServerPlayer spx) {
                  dmg = RoadTrinkets.meleeHit(spx, dmg);
               }

               float before = victim.getHealth() + victim.getAbsorptionAmount();
               long guards = Combat.guardedBlows(victim);
               int marksBefore = caster instanceof ServerPlayer mp ? CloverDemonSlayerRpg.fractures(mp, victim) : 0;
               double branded = caster instanceof ServerPlayer bp ? CloverAstaKit.peekFlankLungeBonus(bp, victim) : 0.0;
               HitFeelKey.next(caster, "asta_demon_slayer_flank_lunge", 0, true);
               boolean landed = Combat.strike(
                  caster, victim, new Strike((float)dmg, 6, 0.25, Strike.Kind.HAND, 0.0, caster.position(), -1.0, false, (float)branded)
               );
               cast.flankCutWhy = String.format(
                  Locale.ROOT,
                  "landed=%s dmg=%.2f hp=%.1f->%.1f guards+%d",
                  landed,
                  dmg,
                  before,
                  victim.getHealth() + victim.getAbsorptionAmount(),
                  Combat.guardedBlows(victim) - guards
               );
               if (landed) {
                  CloverMoveSounds.contact(caster, cast.move.id(), victim.getBoundingBox().getCenter());
                  if (caster instanceof ServerPlayer spx && victim.getHealth() + victim.getAbsorptionAmount() < before && Combat.guardedBlows(victim) == guards
                     )
                   {
                     CloverAstaKit.onNonStandingSwordHit(spx, victim, false);
                     if (CloverUnrealSword.held(spx)) {
                        CloverDemonSlayerRpg.gain(spx, victim, 1);
                     }

                     CloverAstaKit.onFlankLungeConnected(spx, victim, marksBefore);
                  }
               }
            }
         }
      } else {
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(caster, CastAimPayload.cancel(caster.getId(), cast.start()), new CustomPacketPayload[0]);
         drop(caster.getUUID());
      }
   }

   private static void dash(LivingEntity caster, CloverCastService.Cast cast, CloverSwordAbility sword, long age) {
      CloverBladeSweep sweep = CloverBladeSweep.dash();
      int from = cast.dashPose < 0 ? (int)sword.launch() : cast.dashPose;
      int to = Math.min((int)age, (int)sword.arrival());
      Vec3 feet = caster.position();
      if (feet.distanceTo(cast.payload.origin()) > sword.distance() + 2.0) {
         cast.dashPose = (int)sword.arrival();
      } else {
         if (caster instanceof ServerPlayer && age < cast.move.endTick()) {
            double yaw = Math.toRadians(cast.lock.yaw());
            Vec3 direction = new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
            double progress = feet.subtract(cast.payload.origin()).dot(direction);
            int reported = sweep.poseAt(progress);
            if (reported < to) {
               Vec3 step = direction.scale(0.16);
               AABB ahead = caster.getBoundingBox().deflate(0.015).expandTowards(step);
               if (!caster.level().getBlockCollisions(caster, ahead).iterator().hasNext()) {
                  to = Math.max(from, reported);
               }
            }
         }

         if (cast.dashPose != to) {
            CloverBladeSweep.Window window = sweep.window(from, to, cast.previousFeet, feet, cast.lock.yaw());
            CombatSwings.dash(cast.move.id(), caster, window, cast.passed);
            cast.previousFeet = feet;
            cast.dashPose = to;
         }
      }
   }

   private static void onStartTracking(StartTracking event) {
      if (event.getTarget() instanceof LivingEntity caster && event.getEntity() instanceof ServerPlayer tracker) {
         for (CloverCastService.ReleasedEffect effect : RELEASED_EFFECTS.getOrDefault(caster, List.of())) {
            if (caster.level().getGameTime() <= effect.expires()) {
               PacketDistributor.sendToPlayer(tracker, new CastTrackingPayload(effect.locked(), true), new CustomPacketPayload[0]);
            }
         }

         CloverCastService.Cast cast = CASTS.get(caster.getUUID());
         CloverSekkeCombat.track(tracker, caster, cast == null ? -1L : cast.start(), false);
         CloverLotusCombat.track(tracker, caster, cast == null ? -1L : cast.start(), false);
         if (cast != null && caster.level().getGameTime() <= cast.expiresAt()) {
            PacketDistributor.sendToPlayer(tracker, new CastTrackingPayload(cast.payload), new CustomPacketPayload[0]);
            if (cast.lock != null) {
               PacketDistributor.sendToPlayer(tracker, cast.lock, new CustomPacketPayload[0]);
            }

            if (cast.waves != null) {
               cast.waves.forEach((tick, aim) -> PacketDistributor.sendToPlayer(tracker, wavePayload(aim, tick), new CustomPacketPayload[0]));
            }

            if (cast.wind != null && cast.wind.barrage != null) {
               cast.wind.barrage.track(tracker);
            }

            if (cast.wind != null && cast.wind.crescents != null) {
               cast.wind.crescents.track(tracker);
            }

            if (cast.liveSent != null) {
               PacketDistributor.sendToPlayer(tracker, new CastLiveAimPayload(caster.getId(), cast.start(), cast.liveSent), new CustomPacketPayload[0]);
            }

            CloverLotusCombat.track(tracker, caster, cast.start(), true);
            CloverSekkeCombat.track(tracker, caster, cast.start(), true);
         }

         CloverMimosaCombat.track(tracker, caster);
         CloverMagnaCombat.track(tracker, caster, cast == null ? -1L : cast.start());
         CloverNoelleCombat.track(tracker, caster);

         for (CloverCastService.Landing landed : LANDINGS) {
            if (landed.caster() == caster && landed.expires() >= caster.level().getGameTime()) {
               PacketDistributor.sendToPlayer(tracker, landed.packet(), new CustomPacketPayload[0]);
            }
         }
      }
   }

   private static void onLogout(PlayerLoggedOutEvent event) {
      LANDINGS.removeIf(l -> l.caster() == event.getEntity());
      drop(event.getEntity().getUUID(), EndReason.CASTER_GONE);
      READY_AT.remove(event.getEntity().getUUID());
   }

   private static void onChangedDimension(PlayerChangedDimensionEvent event) {
      LANDINGS.removeIf(l -> l.caster() == event.getEntity());
      drop(event.getEntity().getUUID(), EndReason.CASTER_GONE);
   }

   private static void onLeaveLevel(EntityLeaveLevelEvent event) {
      if (!CASTS.isEmpty() && !event.getLevel().isClientSide() && !(event.getEntity() instanceof ServerPlayer)) {
         drop(event.getEntity().getUUID(), EndReason.CASTER_GONE);
      }
   }

   private static void onDeath(LivingDeathEvent event) {
      if (!event.getEntity().level().isClientSide()) {
         READY_AT.remove(event.getEntity().getUUID());
         if (!CASTS.isEmpty()) {
            cancel(event.getEntity());
            drop(event.getEntity().getUUID(), EndReason.CASTER_GONE);
         }
      }
   }

   private static void onServerStopped(ServerStoppedEvent event) {
      RELEASED_EFFECTS.clear();
      LANDINGS.clear();
      READY_AT.clear();

      for (CloverCastService.Cast cast : CASTS.values()) {
         if (cast.wind != null) {
            cast.wind.close();
         }

         if (cast.relic != null) {
            cast.relic.spell.end(cast.relic.cast, EndReason.CASTER_GONE);
         }
      }

      CASTS.clear();
   }

   public static boolean hasReleasedEffect(String move) {
      return "bandit_frost_patch".equals(move) || "bandit_flame_rope".equals(move);
   }

   public record Aimed(Vec3 goal, @Nullable LivingEntity target) {
   }

   private static final class Cast {
      final LivingEntity caster;
      final CloverGrimoires.Move move;
      final CastStartPayload payload;
      @Nullable
      final Supplier<Vec3> aim;
      @Nullable
      CastAimPayload lock;
      @Nullable
      Map<Integer, CastStartPayload> waves;
      boolean sweep;
      @Nullable
      final CloverYunoCast wind;
      boolean launched;
      boolean impacted;
      long soundTick;
      Vec3 previousFeet;
      int dashPose = -1;
      final Set<UUID> passed;
      final CloverRootMotion motion = new CloverRootMotion();
      @Nullable
      Vec3 lockOrigin;
      @Nullable
      Vec3 liveSent;
      @Nullable
      FlankTrackRules.FlankDash flankDash;
      @Nullable
      LivingEntity flankVictim;
      boolean flankCutDone;
      String flankCutWhy = "";
      @Nullable
      Vec3 flankLastAimSent;
      @Nullable
      CloverCastService.Relic relic;

      Cast(LivingEntity caster, CloverGrimoires.Move move, CastStartPayload payload, @Nullable Supplier<Vec3> aim) {
         this.caster = caster;
         this.move = move;
         this.payload = payload;
         this.aim = aim;
         this.wind = CloverYunoKit.isPage(move.id()) ? new CloverYunoCast(caster, payload, move.launchTick()) : null;
         this.sweep = aim == null;
         this.previousFeet = caster.position();
         this.passed = (Set<UUID>)(move.id().equals("asta_demon_slayer_dash_slash") ? new HashSet<>() : Set.of());
      }

      long start() {
         return this.payload.startTick();
      }

      long expiresAt() {
         int extra = "revchi_iron_chain_binding".equals(this.move.id()) && !(this.caster instanceof ServerPlayer)
            ? CloverRevchiKit.binding().encounterImpact() - CloverRevchiKit.binding().impact()
            : 0;
         return this.start() + this.move.lastTick() + extra;
      }

      @Nullable
      LivingEntity caster(MinecraftServer server) {
         return (LivingEntity)(this.caster instanceof ServerPlayer player
            ? server.getPlayerList().getPlayer(player.getUUID())
            : (this.caster.isRemoved() ? null : this.caster));
      }
   }

   private record Landing(LivingEntity caster, SlamLandingPayload packet, long expires) {
   }

   private record ReleasedEffect(CastStartPayload locked, long expires) {
   }

   private static final class Relic {
      final RelicSpell spell;
      final String relicId;
      final TomeDef.Interruptible interruptible;
      final long readyBefore;
      RelicCast cast;

      Relic(RelicSpell spell, String relicId, TomeDef.Interruptible interruptible, long readyBefore, RelicCast cast) {
         this.spell = spell;
         this.relicId = relicId;
         this.interruptible = interruptible;
         this.readyBefore = readyBefore;
         this.cast = cast;
      }
   }

   public record Running(String moveId, long startTick, long launchTick, long impactTick, long endTick, Slot slot) {
   }
}
