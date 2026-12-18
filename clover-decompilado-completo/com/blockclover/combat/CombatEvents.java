package com.blockclover.combat;

import com.blockclover.combat.ai.KitBrain;
import com.blockclover.combat.ai.KnightTrialRecovery;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.combat.ai.RoadFighterAudio;
import com.blockclover.combat.clash.ClashContacts;
import com.blockclover.combat.clash.ClashIndex;
import com.blockclover.combat.telemetry.CombatTelemetry;
import com.blockclover.encounter.FightGroups;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.magic.AstaSkillRules;
import com.blockclover.magic.CloverAstaKit;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverHeathGeometry;
import com.blockclover.magic.CloverHeathKit;
import com.blockclover.magic.CloverMarsGeometry;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverFighter;
import com.blockclover.relic.spell.FallingBellSpell;
import com.blockclover.relic.spell.TomePowersServer;
import com.blockclover.relic.spell.VeilOfNightSpell;
import com.blockclover.scaling.GroupScaling;
import com.blockclover.scaling.PartyLevel;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.HealthCombatActivity;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer.Reduction;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jspecify.annotations.Nullable;

final class CombatEvents {
   private static final List<Runnable> AFTER = new ArrayList<>();
   private static final boolean QA_WILD_STUN_OLD = Boolean.getBoolean("blockclover.serverAudit")
      && Boolean.parseBoolean(System.getenv("CLOVER_QA_WILD_STUN_OLD"));

   private CombatEvents() {
   }

   static void register() {
      GroupScaling.preload();
      RoadFighterAudio.register();
      MoveHits.observeFlightEnd((caster, moveId, startTick, hitAny) -> CombatTelemetry.onSpellFlightEnded(caster, moveId, hitAny));
      FighterEvents.onDefeated(
         (level, fighter, owner, killer, kit) -> CombatTelemetry.onFightEnded(fighter.getUUID(), Combat.claimOf(fighter).spar() ? "spar_won" : "player_won")
      );
      FighterEvents.onSparLost((player, fighter, kit) -> CombatTelemetry.onFightEnded(fighter.getUUID(), "spar_lost"));
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, CombatEvents::onIncoming);
      NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, event -> {
         if (event.getEntity().level() instanceof ServerLevel && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setNewDamage(PartyLevel.damage(event.getSource().getEntity(), event.getEntity(), event.getNewDamage()));
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CombatEvents::onDamagePre);
      NeoForge.EVENT_BUS.addListener(CombatEvents::onDamagePost);
      NeoForge.EVENT_BUS.addListener(CloverNoelleCombat::projectileTick);
      NeoForge.EVENT_BUS.addListener(event -> {
         if (!event.getEntity().level().isClientSide()) {
            LivingEntity entity = event.getEntity();
            event.setStrength((float)(event.getStrength() * CloverNoelleCombat.knockScale(entity)));
         }
      });
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CombatEvents::onDeath);
      NeoForge.EVENT_BUS.addListener(CombatEvents::onAttack);
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, event -> {
         if (event.getEntity() instanceof ServerPlayer player) {
            HealthCombatActivity.attacked(player, event.getTarget());
            if (event.getTarget() instanceof LivingEntity living) {
               CombatTelemetry.onPlayerAttack(player, living);
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(CombatEvents::onUseItem);
      NeoForge.EVENT_BUS.addListener(e -> {
         LivingEntity target = e.getNewAboutToBeSetTarget();
         if (target != null && !e.getEntity().level().isClientSide() && !CloverLotusCombat.canTarget(e.getEntity(), target)) {
            e.setNewAboutToBeSetTarget(null);
         }
      });
      NeoForge.EVENT_BUS.addListener(CombatEvents::onJoin);
      NeoForge.EVENT_BUS
         .addListener(
            event -> {
               if (!event.getProjectile().level().isClientSide()
                  && event.getRayTraceResult() instanceof EntityHitResult hit
                  && hit.getEntity() instanceof MimosaPlantTarget plant
                  && !CloverMimosaCombat.acceptsProjectile(plant, event.getProjectile().getOwner())) {
                  event.setCanceled(true);
               }
            }
         );
      NeoForge.EVENT_BUS.addListener(CombatEvents::onLeave);
      NeoForge.EVENT_BUS.addListener(CombatEvents::onPlayerLogout);
      NeoForge.EVENT_BUS.addListener(CombatEvents::onPlayerChangedDimension);
      NeoForge.EVENT_BUS.addListener(CombatEvents::onPlayerRespawn);
      NeoForge.EVENT_BUS.addListener(CombatEvents::onServerTick);
      NeoForge.EVENT_BUS.addListener(CombatEvents::onServerStopped);
      CloverMarsGeometry.preload();
      CloverHeathGeometry.preload();
      NeoForge.EVENT_BUS.addListener(CloverMarsCombat::tracking);
      NeoForge.EVENT_BUS.addListener(CloverLuckCombat::tracking);
      NeoForge.EVENT_BUS.addListener(CloverHeathCombat::tracking);
      NeoForge.EVENT_BUS.addListener(ClashIndex::tracking);
      NeoForge.EVENT_BUS.addListener(CloverReturnedSpells::tracking);
      NeoForge.EVENT_BUS.addListener(CloverMarsCombat::dimensions);
      NeoForge.EVENT_BUS.addListener(Tells::onStartTracking);
      NeoForge.EVENT_BUS.addListener(EnemyFights::onStartTracking);
      NeoForge.EVENT_BUS.addListener(EnemyFights::onStopTracking);
      FighterEvents.onSpawned(EnemyFights::onSpawned);
   }

   private static void onIncoming(LivingIncomingDamageEvent event) {
      LivingEntity victim = event.getEntity();
      DamageSource source = event.getSource();
      if (!victim.level().isClientSide() && FighterKits.invulnerable(victim)) {
         event.setCanceled(true);
      } else {
         if (!victim.level().isClientSide()) {
            if (PartyLevel.blockedOutOfRange(source.getEntity(), victim)) {
               event.setCanceled(true);
               return;
            }

            PartyLevel.contact(source.getEntity(), victim);
            if (victim instanceof ServerPlayer player && source.getEntity() instanceof LivingEntity foe && PartyLevel.content(foe) > 0) {
               double strength = PartyLevel.bonusStrength(player);
               if (strength < 1.0) {
                  event.addReductionModifier(Reduction.ENCHANTMENTS, (container, reduction) -> (float)(reduction * strength));
               }
            }
         }

         if (!source.is(CloverSekkeCombat.VENOM)
            && !source.is(CloverNoelleCombat.DROWN)
            && !source.is(CloverMagnaCombat.BURN)
            && !source.is(CloverLotusCombat.SMOKE)
            && !source.is(CloverRevchiCombat.REND)) {
            if (source.getEntity() instanceof LivingEntity attacker && attacker != victim && !victim.level().isClientSide()) {
               boolean hand = Combat.ownHand(source);
               boolean involved = Combat.claimOf(attacker).present() || Combat.claimOf(victim).present() || source.is(Combat.STRIKE) || source.is(Combat.MOVE);
               if (involved && !Combat.canHarm(attacker, victim) || hand && (!HitStun.canAct(attacker) || FallingBellSpell.isStaggered(attacker))) {
                  event.setCanceled(true);
               } else if (CloverLuckCombat.tryFlickerEvade(victim, attacker, source)) {
                  event.setCanceled(true);
               } else {
                  if (!source.is(DamageTypes.THORNS)) {
                     boolean heavy = "magna_grand_slam".equals(Combat.currentMove)
                        || "magna_prison_kill_buckshot".equals(Combat.currentMove)
                        || CloverNoelleCombat.boss(attacker);
                     String cost = heavy ? "heavy" : (source.is(DamageTypeTags.IS_PROJECTILE) ? "light" : (hand ? "melee" : "spell"));
                     if (!"asta_returned_spell".equals(Combat.currentMove)
                        && !(source.getDirectEntity() instanceof Projectile)
                        && CloverNoelleCombat.blockDamage(attacker, victim, cost)) {
                        event.setCanceled(true);
                        return;
                     }

                     boolean fire = source.is(DamageTypeTags.IS_FIRE) || Combat.currentMove.startsWith("magna_");
                     boolean lightning = source.is(DamageTypes.LIGHTNING_BOLT) || Combat.currentMove.startsWith("luck_");
                     event.setAmount(CloverNoelleCombat.elemental(victim, fire, lightning, event.getAmount()));
                  }

                  Combat.remember(attacker, victim);
                  if (hand && source.is(DamageTypes.PLAYER_ATTACK) && attacker.getMainHandItem().isEmpty()) {
                     event.setAmount(
                        CombatRules.unarmed(event.getAmount(), attacker.getAttributeValue(Attributes.ATTACK_DAMAGE), CombatTable.get().unarmedBonus())
                     );
                  }

                  if (!source.is(DamageTypes.THORNS)) {
                     event.setAmount((float)(event.getAmount() * (1.0 - CloverLotusCombat.weakness(attacker))));
                     double tauntScale = MarsThreat.pvpDamageScale(attacker, victim);
                     if (tauntScale < 1.0) {
                        event.setAmount((float)(event.getAmount() * tauntScale));
                     }
                  }

                  if (hand && !source.is(DamageTypes.THORNS)) {
                     event.setAmount(CloverNoelleCombat.meleeIncoming(attacker, victim, event.getAmount()));
                  }

                  double dx = attacker.getX() - victim.getX();
                  double dz = attacker.getZ() - victim.getZ();
                  if (Combat.current != null
                     && Combat.current.from() != null
                     && (CloverHeathKit.isPage(Combat.currentMove) || "asta_returned_spell".equals(Combat.currentMove))) {
                     dx = Combat.current.from().x - victim.getX();
                     dz = Combat.current.from().z - victim.getZ();
                  }

                  CombatTable table = CombatTable.get();
                  if (!source.is(DamageTypes.THORNS)
                     && hand
                     && HitStun.parrying(victim)
                     && CombatRules.faces(victim.getYHeadRot(), dx, dz, table.parry().arc())) {
                     HitStun.parry(victim, 0L);
                     RoadFighterAudio.eventAt(victim, "parry");
                     HitStun.parried(attacker);
                     event.setCanceled(true);
                  } else {
                     CombatState state = CombatState.peek(victim);
                     if (!source.is(DamageTypes.THORNS) && !Combat.pathCheckedWall && (BanditRockWalls.inPlay() || TomePowersServer.confinementInPlay())) {
                        Vec3 approach = !hand && Combat.current != null && Combat.current.from() != null
                           ? Combat.current.from().add(0.0, 1.0, 0.0)
                           : attacker.getEyePosition();
                        if (TomePowersServer.confinementInPlay()
                           && TomePowersServer.interceptWall(attacker, approach, victim.getBoundingBox().getCenter(), event.getAmount())) {
                           event.setCanceled(true);
                           return;
                        }

                        BanditRockWalls.Contact wall = BanditRockWalls.contact(
                           attacker, approach, victim.getBoundingBox().getCenter(), 0.0, Combat.currentMove, Combat.currentCastStart, hand
                        );
                        if (wall != null && BanditRockWalls.absorb(wall, event.getAmount(), hand && Combat.cancelsSpells(attacker))) {
                           event.setCanceled(true);
                           return;
                        }
                     }

                     if (!hand && !source.is(DamageTypes.THORNS) && !(source.getDirectEntity() instanceof Projectile)) {
                        Vec3 approachx = Combat.current != null && Combat.current.from() != null
                           ? Combat.current.from().add(0.0, 1.0, 0.0)
                           : attacker.getEyePosition();
                        float veilScale = VeilOfNightSpell.rangedSpellScale(victim, attacker, approachx, Combat.currentMove, Combat.currentCastStart);
                        if (veilScale < 1.0F) {
                           event.setAmount(event.getAmount() * veilScale);
                        }
                     }

                     if (!source.is(DamageTypes.THORNS)
                        && state != null
                        && WardRules.live(state.ward, HitStun.now(victim))
                        && !"bandit_rock_wall".equals(state.ward.move)) {
                        WardRules.Ward ward = state.ward;
                        boolean antiMagic = false;
                        if (hand
                           && Combat.cancelsSpells(attacker)
                           && victim.level() instanceof ServerLevel level
                           && level.getEntity(ward.caster) instanceof LivingEntity caster
                           && ClashIndex.hostile(caster, attacker)) {
                           ClashContacts.Key key = new ClashContacts.Key(caster.getId(), ward.move, ward.until, victim.getId());
                           antiMagic = SpellCancel.cut(level, caster, attacker, key, victim.getBoundingBox().getCenter(), true, true);
                        }

                        WardRules.Taken taken = WardRules.take(ward, HitStun.now(victim), event.getAmount(), antiMagic);
                        if (taken.absorbed()) {
                           RoadFighterAudio.eventAt(victim, taken.broke() ? "ward_broken" : "warded");
                           FighterWardView.update(victim, ward);
                           if (taken.broke()
                              && victim.level() instanceof ServerLevel level
                              && level.getEntity(ward.caster) instanceof LivingEntity caster
                              && caster.isAlive()) {
                              if (!ward.move.isEmpty()) {
                                 CloverCastService.breakWard(caster, ward.move);
                                 MoveHits.cancelWard(caster, ward.move);
                                 Tells.drop(caster);
                              }

                              if (!ward.burst.isEmpty() && caster instanceof CloverFighter f && f.brain() instanceof McBrain b) {
                                 b.kit().wardBroken(ward.burst);
                              } else if (ward.stagger > 0) {
                                 HitStun.stagger(caster, ward.stagger);
                              }
                           }

                           event.setCanceled(true);
                           return;
                        }
                     }

                     boolean physical = !source.is(Combat.MOVE)
                        && !source.is(DamageTypeTags.WITCH_RESISTANT_TO)
                        && !source.is(DamageTypes.MAGIC)
                        && !source.is(DamageTypes.INDIRECT_MAGIC);
                     boolean breaks = Combat.current != null && Combat.current.breaksGuard();
                     boolean shield = state != null && HitStun.shielded(victim) && CombatRules.faces(victim.getYHeadRot(), dx, dz, state.shieldArc);
                     boolean front = CombatRules.faces(victim.getYHeadRot(), dx, dz, table.guard().arc());
                     boolean swordFront = victim instanceof ServerPlayer p && physical
                        ? CombatRules.faces(victim.getYHeadRot(), dx, dz, CloverSwordGuard.physicalGuardArc(p, table.guard().arc()))
                        : front;
                     boolean sword = swordFront && victim instanceof ServerPlayer playerx && CloverSwordGuard.canDefend(playerx, source);
                     boolean guarded = false;
                     if (!source.is(DamageTypes.THORNS) && shield && breaks) {
                        CombatTable.Kit kit = table.kit(Combat.kitOf(victim));
                        RoadFighterAudio.eventAt(victim, "guard_broken");
                        HitStun.stagger(victim, kit == null ? table.poise().stagger() : PoiseRules.staggerTicks(kit, table.poise()));
                     } else if (!source.is(DamageTypes.THORNS)
                        && breaks
                        && victim instanceof ServerPlayer playerxx
                        && (sword || front && HitStun.guarding(victim))) {
                        HitStun.guard(playerxx, 0L);
                        if (sword) {
                           CloverSwordGuard.breakGuard(playerxx);
                        }
                     } else if (!source.is(DamageTypes.THORNS) && (shield || sword || front && HitStun.guarding(victim))) {
                        guarded = true;
                        float strength = event.getAmount();
                        double guardFraction = shield ? state.shieldDamage : table.guard().damage();
                        if (sword && victim instanceof ServerPlayer playerxxx && strength > 0.0F) {
                           CloverAstaKit.GuardHitPlan plan = CloverAstaKit.previewGuard(playerxxx, physical, swordFront);
                           if (plan.chipPoints() > 0.0) {
                              double skill = AstaSkillRules.guardChipFraction(plan.chipPoints(), guardFraction);
                              guardFraction += (skill - guardFraction) * PartyLevel.bonusStrength(playerxxx);
                           }
                        }

                        event.setAmount((float)(strength * guardFraction));
                        CombatState guard = CombatState.of(victim);
                        guard.clock.guardedAt = HitStun.now(victim);
                        guard.guardedBlows++;
                        RoadFighterAudio.guarded(attacker, victim, source);
                        if (shield && victim instanceof CloverFighter f && f.brain() instanceof McBrain b) {
                           b.kit().blocked();
                           if (strength > 0.0F && event.getAmount() == 0.0F) {
                              HitStun.poise(victim, b.kit().poise(), Combat.current, true);
                           }
                        }

                        if (sword && strength > 0.0F) {
                           CloverSwordGuard.incoming((ServerPlayer)victim, event.getContainer(), physical, swordFront);
                        }
                     }

                     if (!event.isCanceled()) {
                        if (!guarded && !source.is(DamageTypes.THORNS) && Combat.current != null && Combat.current.cleanBonusHp() > 0.0F) {
                           event.setAmount(event.getAmount() + Combat.current.cleanBonusHp());
                        }

                        float left = CloverMarsCombat.absorb(victim, attacker, source, event.getAmount(), guarded);
                        if (left <= 0.0F) {
                           event.setCanceled(true);
                           return;
                        }

                        event.setAmount(left);
                        applyPlantDamage(event, victim, attacker);
                     }
                  }
               }
            } else {
               if (!victim.level().isClientSide()) {
                  event.setAmount(
                     CloverNoelleCombat.elemental(victim, source.is(DamageTypeTags.IS_FIRE), source.is(DamageTypes.LIGHTNING_BOLT), event.getAmount())
                  );
                  applyPlantDamage(event, victim, null);
               }
            }
         } else {
            Entity caster = source.getEntity();
            if (victim.level().isClientSide()
               || !Combat.claimOf(victim).spar() && !Combat.claimOf(caster).spar()
               || caster != null && Combat.canHarm(caster, victim)) {
               event.getContainer().setShouldCauseSideEffects(false);
               event.getContainer().setPostAttackInvulnerabilityTicks(victim.invulnerableTime);
               if (!victim.level().isClientSide() && source.getEntity() instanceof LivingEntity attackerx) {
                  applyPlantDamage(event, victim, attackerx);
               }
            } else {
               event.setCanceled(true);
            }
         }
      }
   }

   private static void applyPlantDamage(LivingIncomingDamageEvent event, LivingEntity victim, @Nullable LivingEntity attacker) {
      if (!(event.getAmount() <= 0.0F)) {
         float damage = CloverMimosaCombat.incoming(victim, attacker, event.getSource(), event.getAmount());
         if (damage <= 0.0F) {
            event.setCanceled(true);
         } else if (damage != event.getAmount()) {
            event.setAmount(damage);
         }
      }
   }

   @Nullable
   private static KitBrain trialOpponent(LivingEntity target, DamageSource source) {
      if (target instanceof CloverFighter knight
         && knight.brain() instanceof McBrain brain
         && source.getEntity() instanceof ServerPlayer player
         && KnightTrialRecovery.knight(Combat.kitOf(target))) {
         boolean attack = source.is(Combat.STRIKE) || source.is(Combat.MOVE) || source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypeTags.IS_PROJECTILE);
         return attack && FightGroups.participants(target).contains(player) ? brain.kit() : null;
      } else {
         return null;
      }
   }

   private static void onDamagePre(Pre event) {
      LivingEntity victim = event.getEntity();
      DamageSource source = event.getSource();
      if (!victim.level().isClientSide() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
         event.setNewDamage(CloverNoelleCombat.absorb(victim, source, CloverSekkeCombat.absorbShell(victim, source, event.getNewDamage())));
         if (victim instanceof ServerPlayer player && event.getNewDamage() > 0.0F) {
            event.setNewDamage(warded(player, source, event.getNewDamage()));
         }

         if (event.getNewDamage() > 0.0F) {
            event.setNewDamage(
               PartyLevel.skillReduction(victim, event.getNewDamage(), CloverSekkeCombat.absorbSkillWards(victim, source, event.getNewDamage()))
            );
         }

         FighterClaim own = Combat.claimOf(victim);
         KitBrain opponent = trialOpponent(victim, source);
         if (event.getNewDamage() > 0.0F && opponent != null) {
            boolean melee = KnightTrialRecovery.melee(Combat.ownHand(source), Combat.resolvingMove());
            event.setNewDamage(opponent.trialHitDamage(event.getNewDamage(), melee));
         }

         if (event.getNewDamage() > 0.0F && victim instanceof CloverFighter fighter && fighter.brain() instanceof McBrain brain) {
            event.setNewDamage(brain.kit().limitTrialDamage(event.getNewDamage()));
         }

         if (own.present() && own.spar() && victim instanceof Mob mob) {
            float floor = 1.0F;
            float health = victim.getHealth() + victim.getAbsorptionAmount();
            if (event.getNewDamage() > 0.0F && health - event.getNewDamage() <= floor) {
               float kept = CombatRules.sparDamage(health, floor, event.getNewDamage());
               event.setNewDamage(kept);
               UUID killer = Combat.creditOf(source.getEntity());
               List<ServerPlayer> atBlow = FightGroups.participants(mob);
               if (!own.over()
                  && source.getEntity() instanceof LivingEntity attacker
                  && (own.owner() == null || killer != null && atBlow.stream().anyMatch(member -> killer.equals(member.getUUID())))
                  && FightGroups.canInteract(attacker, mob)) {
                  FighterKits.yieldFight(mob);
                  AFTER.add(FighterEvents.sparVictory((ServerLevel)mob.level(), mob, own.owner(), killer, own.kit(), atBlow));
               }
            }
         }

         if (victim instanceof ServerPlayer player) {
            CloverSwordGuard.impact(player, event.getContainer(), event.getNewDamage());
         }
      }
   }

   private static float warded(ServerPlayer player, DamageSource source, float damage) {
      if (!source.is(Combat.STRIKE) && !source.is(DamageTypes.MOB_ATTACK) && !source.is(DamageTypes.MOB_ATTACK_NO_AGGRO)) {
         String element;
         if (source.is(Combat.MOVE)) {
            element = RoadTrinkets.moveElement(Combat.resolvingMove());
         } else if (source.is(CloverMagnaCombat.BURN)) {
            element = "fire";
         } else if (source.is(CloverNoelleCombat.DROWN)) {
            element = "water";
         } else if (source.is(CloverSekkeCombat.VENOM)) {
            element = "bronze";
         } else if (source.is(CloverLotusCombat.SMOKE)) {
            element = "smoke";
         } else {
            if (!source.is(CloverRevchiCombat.REND)) {
               return damage;
            }

            element = "chain";
         }

         return (float)(damage * PartyLevel.ward(player, RoadTrinkets.takenMultiplier(player, false, element)));
      } else {
         return (float)(damage * PartyLevel.ward(player, RoadTrinkets.takenMultiplier(player, true, "")));
      }
   }

   private static void onDamagePost(Post event) {
      LivingEntity victim = event.getEntity();
      Entity rawSource = event.getSource().getEntity();
      if (!victim.level().isClientSide()
         && victim.isAlive()
         && rawSource instanceof LivingEntity livingAttacker
         && livingAttacker != victim
         && !event.getSource().is(DamageTypes.THORNS)) {
         EnemyFights.blow(livingAttacker, victim, Math.max(0.0F, event.getInflictedDamage()));
      }

      if (!victim.level().isClientSide() && victim.isAlive() && event.getHealthDamage() > 0.0F && rawSource instanceof LivingEntity source) {
         CloverHeathCombat.damage(source, victim, event.getHealthDamage());
      }

      if (!victim.level().isClientSide()
         && !(event.getInflictedDamage() <= 0.0F)
         && !event.getSource().is(CloverNoelleCombat.DROWN)
         && !event.getSource().is(CloverMagnaCombat.BURN)
         && !event.getSource().is(CloverLotusCombat.SMOKE)
         && !event.getSource().is(CloverSekkeCombat.VENOM)
         && !event.getSource().is(CloverRevchiCombat.REND)) {
         Entity source = event.getSource().getEntity();
         if (source instanceof ServerPlayer player && event.getHealthDamage() > 0.0F) {
            KitBrain opponent = trialOpponent(victim, event.getSource());
            if (opponent != null) {
               if (KnightTrialRecovery.melee(Combat.ownHand(event.getSource()), Combat.resolvingMove())) {
                  opponent.trialMeleeLanded(event.getHealthDamage());
               }

               if (opponent.claimPunish(player.getUUID())) {
                  CloverMana.returnTrialMana(player, 0.08);
                  player.heal(4.0F);
               }
            }
         }

         if (victim instanceof CloverBeast || source instanceof CloverBeast) {
            CombatState state = CombatState.peek(victim);
            boolean guarded = state != null && state.clock.guardedAt == HitStun.now(victim);
            if (source instanceof CloverBeast beast && source != victim && event.getSource().is(Combat.STRIKE)) {
               beast.boarImpact(victim, guarded);
            }

            if (victim instanceof CloverBeast beast && beast.boarSounds() != null) {
               beast.boarSounds().damaged(victim.level().getGameTime(), source instanceof LivingEntity && source != victim, guarded, victim.isAlive());
            }
         }

         if (source instanceof LivingEntity attacker && attacker != victim && !event.getSource().is(DamageTypes.THORNS) && victim.isAlive()) {
            if (event.getHealthDamage() > 0.0F && Combat.canHarm(attacker, victim) && !CloverLotusCombat.ally(attacker, victim)) {
               CloverLotusCombat.directDamage(victim);
            }

            CloverRevchiCombat.onDirectHit(attacker, victim, event.getInflictedDamage(), event.getSource());
            if (!(attacker instanceof ServerPlayer) && Combat.ownHand(event.getSource())) {
               CloverRevchiCombat.onMeleeHit(attacker, victim, false);
            }

            CloverMarsCombat.damage(attacker, victim, event.getInflictedDamage());
            CombatState telState = CombatState.peek(victim);
            boolean telGuarded = telState != null && telState.clock.guardedAt == HitStun.now(victim);
            CombatTelemetry.onDamage(attacker, victim, event.getInflictedDamage(), telGuarded, Combat.resolvingMove());
            if (victim instanceof CloverFighter fighter && fighter.brain() instanceof McBrain brain && brain.kit().poise() > 0.0) {
               CombatState had = CombatState.peek(victim);
               HitStun.poise(victim, brain.kit().poise(), Combat.current, had != null && had.clock.guardedAt == HitStun.now(victim));
            }

            if (!CloverMarsCombat.suppressedStun(victim, event.getSource()) && !CloverHeathCombat.inStance(victim)) {
               long now = HitStun.now(victim);
               CombatTable table = CombatTable.get();
               if (Combat.current == null || Combat.current.stunTicks() >= 0) {
                  if (QA_WILD_STUN_OLD
                     || StunRules.hitStuns(victim instanceof Player, Combat.current != null, Combat.claimOf(attacker).present() || attacker instanceof Player)) {
                     if (Combat.claimOf(victim).present()) {
                        StunRules.blow(CombatState.of(victim).clock, now, table.breakout().blows());
                     }

                     CombatState statex = CombatState.peek(victim);
                     String kit = Combat.kitOf(victim);
                     CombatTable.Kit row = kit == null ? null : table.kit(kit);
                     if ((statex == null || statex.clock.guardedAt != now)
                        && !CloverMagnaCombat.flightArmoured(victim)
                        && StunRules.flinches(row != null && row.flag("bossStun"), statex != null && statex.clock.opening(now))) {
                        Strike strike = Combat.current;
                        HitStun.stun(victim, strike != null && strike.stunTicks() > 0 ? strike.stunTicks() : table.hitStun().base());
                     }
                  }
               }
            }
         }
      }
   }

   private static void onDeath(LivingDeathEvent event) {
      LivingEntity dead = event.getEntity();
      if (dead.level() instanceof ServerLevel level) {
         FighterClaim claim = Combat.claimOf(dead);
         if (claim.present() && !claim.over() && dead instanceof Mob mob) {
            Entity by = (Entity)(event.getSource().getEntity() != null ? event.getSource().getEntity() : dead.getKillCredit());
            FighterEvents.fire(level, mob, claim.owner(), Combat.creditOf(by), claim.kit());
         }

         if (dead instanceof ServerPlayer player) {
            CombatTelemetry.onPlayerEnded(player.getUUID(), "player_lost");
         }

         CloverHeathCombat.death(dead);
         FighterPhase.clear(dead);
         CloverRevchiCombat.death(dead);
         forget(dead);
      }
   }

   private static void onAttack(AttackEntityEvent event) {
      if (!event.getEntity().level().isClientSide()) {
         if (HitStun.canAct(event.getEntity())
            && !CloverLotusCombat.busy(event.getEntity())
            && !CloverSekkeCombat.busy(event.getEntity())
            && !CloverMarsCombat.busy(event.getEntity())
            && !CloverHeathCombat.busy(event.getEntity())
            && !CloverLuckCombat.busy(event.getEntity())
            && !CloverRevchiCombat.busy(event.getEntity())
            && !CloverMagnaCombat.dashBusy(event.getEntity())
            && !CloverAstaKit.busy(event.getEntity())) {
            CloverLotusCombat.action(event.getEntity());
         } else {
            event.setCanceled(true);
         }
      }
   }

   private static void onUseItem(RightClickItem event) {
      if (!event.getLevel().isClientSide() && !HitStun.canAct(event.getEntity())) {
         event.setCanceled(true);
      }
   }

   private static void onJoin(EntityJoinLevelEvent event) {
      if (event.loadedFromDisk()
         && !event.getLevel().isClientSide()
         && event.getEntity() instanceof Mob mob
         && mob instanceof CloverFighter fighter
         && fighter.brain() == null) {
         FighterClaim claim = Combat.claimOf(mob);
         if (claim.present() && !claim.over()) {
            float health = mob.getHealth();
            if (claim.owner() != null) {
               FightGroups.restoreClaim(mob, claim.owner(), FighterKits.isBossKit(claim.kit()));
            }

            if (FighterKits.attach(mob, claim.kit(), claim.level(), claim.owner(), claim.role(), claim.escortId().orElse(null), claim.killXp(), claim.groupId())
               )
             {
               mob.setHealth(Math.min(health, mob.getMaxHealth()));
            }
         }
      }
   }

   private static void onLeave(EntityLeaveLevelEvent event) {
      if (!event.getLevel().isClientSide() && event.getEntity() instanceof LivingEntity living) {
         forget(living);
      }
   }

   private static void onPlayerLogout(PlayerLoggedOutEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         forget(player);
      }
   }

   private static void onPlayerChangedDimension(PlayerChangedDimensionEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         forget(player);
      }
   }

   private static void onPlayerRespawn(PlayerRespawnEvent event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         forget(player);
         CloverModeService.forceStop(player);
      }
   }

   static void forget(LivingEntity e) {
      if (e instanceof ServerPlayer player) {
         CombatTelemetry.onPlayerEnded(player.getUUID(), "player_left");
      } else if (e instanceof Mob mob) {
         CombatTelemetry.onFightEnded(mob.getUUID(), "despawned");
      }

      CloverMarsCombat.forget(e);
      CloverLuckCombat.forget(e);
      CloverHeathCombat.forget(e);
      CloverMimosaCombat.forget(e);
      CloverLotusCombat.forget(e);
      CloverSekkeCombat.forget(e);
      CloverMagnaCombat.forget(e);
      CloverNoelleCombat.forget(e);
      CloverRevchiCombat.forget(e);
      CloverYunoCombat.forget(e);
      TomePowersServer.forget(e);
      FighterThrows.forget(e);
      CombatState.forget(e);
      Tells.forget(e.getUUID());
      EnemyFights.forget(e.getUUID());
   }

   private static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
      ClashIndex.tick();
      CloverReturnedSpells.tick();
      CloverMarsCombat.tick();
      CloverLuckCombat.tick();
      CloverHeathCombat.tick();
      CloverMimosaCombat.tick();
      MoveHits.tick();
      FighterThrows.tick();
      CloverLotusCombat.tick();
      CloverSekkeCombat.tick();
      CloverMagnaCombat.tick();
      CloverNoelleCombat.tick();
      CloverRevchiCombat.tick();
      TomePowersServer.tick(event.getServer());
      EnemyFights.tick();
      if (!CombatState.none()) {
         for (CombatState s : CombatState.all()) {
            long now = HitStun.now(s.entity);
            if (s.entity instanceof Mob mob
               && (s.clock.stunned(now) || s.clock.bound(now) && !CloverMagnaCombat.isCaged(mob) && !CloverNoelleCombat.drowning(mob))) {
               mob.getNavigation().stop();
               mob.setZza(0.0F);
               mob.setXxa(0.0F);
            }

            Binds.hold(s, now);
            s.dropIdle(now);
         }
      }

      if (!AFTER.isEmpty()) {
         List<Runnable> due = List.copyOf(AFTER);
         AFTER.clear();
         due.forEach(Runnable::run);
      }
   }

   private static void onServerStopped(ServerStoppedEvent event) {
      CombatTelemetry.onServerStopped();
      CloverMarsCombat.clear();
      CloverLuckCombat.clear();
      CloverHeathCombat.clear();
      CloverMimosaCombat.clear();
      CloverLotusCombat.clear();
      CloverSekkeCombat.clear();
      CloverMagnaCombat.clear();
      CloverNoelleCombat.clear();
      CloverRevchiCombat.clear();
      CloverYunoCombat.clear();
      TomePowersServer.clear();
      ClashIndex.clear();
      CloverReturnedSpells.clear();
      CombatState.clear();
      MoveHits.clear();
      FighterThrows.clear();
      Tells.clear();
      EnemyFights.clear();
      AFTER.clear();
   }
}
