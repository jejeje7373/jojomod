package com.blockclover.quest.site;

import com.blockclover.BlockClover;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterEvents;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.MoveHits;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.Tells;
import com.blockclover.combat.ai.Action;
import com.blockclover.combat.ai.FighterDef;
import com.blockclover.combat.ai.FighterDefs;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.encounter.FightGroups;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestNoticesPayload;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.people.PeopleDirector;
import com.blockclover.quest.people.SparStandIn;
import com.blockclover.stats.XpAwards;
import com.blockclover.worldgen.HageWorld;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public final class HageFieldEncounters {
   private static final int SPAR_HAND_BACK_TICKS = 40;
   private static final Map<UUID, Map<String, HageFieldEncounters.Bout>> BOUTS = new HashMap<>();
   private static boolean registered;

   public static boolean hasActive(ServerPlayer player) {
      Map<String, HageFieldEncounters.Bout> map = BOUTS.get(player.getUUID());
      if (map == null) {
         return false;
      } else {
         for (HageFieldEncounters.Bout bout : map.values()) {
            if (!bout.over && (bout.tracker.carryingPack() || bout.foe != null && !bout.foe.isRemoved() && bout.foe.isAlive())) {
               return true;
            }
         }

         return false;
      }
   }

   private HageFieldEncounters() {
   }

   static void register() {
      if (!registered) {
         registered = true;
         Tells.observe(HageFieldEncounters::onTell);
         MoveHits.observeFlightEnd(HageFieldEncounters::onSpellEnded);
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, HageFieldEncounters::onDamagePre);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, HageFieldEncounters::onDamagePost);
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, HageFieldEncounters::onDeathPost);
         FighterEvents.onDefeated(HageFieldEncounters::onDefeated);
         FighterEvents.onSparLost(HageFieldEncounters::onSparLost);
      }
   }

   static void tickActive(ServerPlayer player) {
      Map<String, HageFieldEncounters.Bout> map = BOUTS.get(player.getUUID());
      if (map != null && !map.isEmpty() && player.level().dimension() == HageWorld.LEVEL && player.isAlive() && !player.isSpectator()) {
         ServerLevel level = player.level();
         long now = level.getGameTime();

         for (HageFieldEncounters.Bout bout : List.copyOf(map.values())) {
            if (bout.over) {
               if (bout.handBackPending && bout.foe != null && now >= bout.cooldownUntil) {
                  Mob rival = bout.foe;
                  bout.foe = null;
                  bout.handBackPending = false;
                  PeopleDirector.handBack(player, rival);
               }
            } else {
               if (bout.prop != null && !bout.prop.isRemoved() && bout.tracker.carryingPack()) {
                  bout.prop.setPos(player.getX(), player.getY(), player.getZ());
               }

               Mob foe = bout.foe;
               if (foe != null && !foe.isRemoved() && foe.isAlive()) {
                  String option = "";
                  Action.Phase phase = null;
                  if (foe instanceof CloverFighter fighter && fighter.brain() instanceof McBrain brain) {
                     option = brain.kit().option();
                     phase = brain.kit().actionPhase();
                  }

                  boolean interrupted = HitStun.isStunned(foe) || Combat.claimOf(foe).over();
                  HageFieldRules.EventResult result = bout.tracker.tick(now, option, phase, player.getBoundingBox(), player.position(), interrupted);
                  handleResult(player, bout, result);
               }

               if (!bout.over && "ridge".equals(bout.spec.deed())) {
                  Vec3 packAt = SiteGround.anchor("rib_edge", "dropped_pack");
                  Vec3 escapeAt = SiteGround.anchor("rib_edge", "escape_point");
                  if (packAt != null && escapeAt != null) {
                     HageFieldRules.EventResult ridge = bout.tracker.checkRidgePosition(player.position(), packAt, escapeAt);
                     handleResult(player, bout, ridge);
                  }
               }
            }
         }
      }
   }

   static void poll(ServerPlayer player) {
      QuestData data = QuestLoader.data();
      QuestState state = QuestService.state(player);
      if (data != null && state != null && state.started && !state.chapterDone && QuestRules.isDone(state, "prelude/m4")) {
         ServerLevel level = player.level();
         long now = level.getGameTime();
         Map<String, HageFieldEncounters.Bout> bouts = BOUTS.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
         Set<String> eligible = new HashSet<>();
         QuestData.Step trial = QuestRules.currentStep(data, state, "prelude/sep_final_trial");
         boolean examinerAtSkull = trial != null && ("bout".equals(trial.id) || "verdict".equals(trial.id));

         for (QuestData.Quest quest : data.quests) {
            for (QuestData.Step step : quest.steps) {
               if ("field_deed".equals(step.type) && step.deed != null) {
                  HageFieldRules.Spec spec = HageFieldRules.spec(step.deed);
                  if (spec != null
                     && spec.place().equals(step.place)
                     && HageFieldRules.isEligible(data, state, quest, step)
                     && (!examinerAtSkull || !"matriarch".equals(spec.deed()))) {
                     Vec3 anchor = resolveAnchor(level, spec);
                     if (anchor != null) {
                        eligible.add(spec.deed());
                        HageFieldEncounters.Bout bout = bouts.get(spec.deed());
                        if (PartyEncounterSites.hostedByPeer(player, running(bout), (id, actor) -> {
                           HageFieldEncounters.Bout peer = BOUTS.getOrDefault(id, Map.of()).get(spec.deed());
                           return running(peer) && (peer.foe == actor || peer.prop == actor);
                        })) {
                           if (bout != null) {
                              dismiss(player, bout);
                              bouts.remove(spec.deed());
                           }
                        } else if (bout != null) {
                           bout.retreating.removeIf(Entity::isRemoved);
                           if (bout.over) {
                              if (bout.spec.isSpar() && bout.foe != null && !bout.foe.isRemoved() && bout.foe.isAlive() && !bout.handBackPending) {
                                 double away = distanceToEncounter(player.position(), bout);
                                 if (away > 52.0) {
                                    dismiss(player, bout);
                                    bouts.remove(spec.deed());
                                 } else if (now >= bout.cooldownUntil
                                    && state.session == null
                                    && HageFieldRules.horizontalDistance(player.position(), anchor) <= 34.0) {
                                    if (FighterKits.attach(bout.foe, spec.kit(), spec.level(), player.getUUID(), "", null, spec.killXp())) {
                                       bout.roster = FightGroups.roster(bout.foe);
                                       bout.tracker = new HageFieldRules.Tracker(spec);
                                       bout.foughtBeforeRetreat.clear();
                                       bout.over = false;
                                       bout.previousHealth = player.getHealth();
                                       player.setHealth(player.getMaxHealth());
                                    } else {
                                       dismiss(player, bout);
                                       bouts.remove(spec.deed());
                                    }
                                 }
                              } else if (now >= bout.cooldownUntil && !bout.handBackPending) {
                                 bouts.remove(spec.deed());
                              }
                           } else {
                              double away = distanceToEncounter(player.position(), bout);
                              if (away > 52.0) {
                                 bout.awaySince = bout.awaySince < 0L ? now : bout.awaySince;
                                 if (now - bout.awaySince >= 100L
                                    && (bout.foe == null || !PartyEncounterSites.helperPresent(player.getUUID(), List.of(bout.foe)))) {
                                    dismiss(player, bout);
                                    bouts.remove(spec.deed());
                                 }
                              } else {
                                 bout.awaySince = -1L;
                              }

                              if (!bout.over && bout.foe != null && (bout.foe.isRemoved() || !bout.foe.isAlive())) {
                                 bout.foe = null;
                                 if (!bout.tracker.sentryRouted() && !bout.tracker.carryingPack() && !bout.tracker.foeDefeated()) {
                                    dismiss(player, bout);
                                    bouts.remove(spec.deed());
                                 }
                              }
                           }
                        } else if (!spec.isSpar() || state.session == null) {
                           double horizontal = HageFieldRules.horizontalDistance(player.position(), anchor);
                           if (horizontal <= 34.0 && level.isPositionEntityTicking(BlockPos.containing(anchor))) {
                              HageFieldEncounters.Bout created = startBout(player, quest.id, step.id, spec, anchor);
                              if (created != null) {
                                 bouts.put(spec.deed(), created);
                              }
                           }
                        }
                     }
                  }
               }
            }
         }

         bouts.entrySet().removeIf(entry -> {
            HageFieldEncounters.Bout boutx = entry.getValue();
            boutx.retreating.removeIf(Entity::isRemoved);
            if (eligible.contains(entry.getKey())) {
               return false;
            } else if (boutx.handBackPending && boutx.foe != null && now < boutx.cooldownUntil) {
               return false;
            } else {
               dismiss(player, boutx);
               return boutx.retreating.isEmpty();
            }
         });
      } else {
         clear(player, false);
      }
   }

   private static boolean running(@Nullable HageFieldEncounters.Bout bout) {
      return bout != null && !bout.over && (bout.foe != null && PartyEncounterSites.live(bout.foe) || bout.prop != null && PartyEncounterSites.live(bout.prop));
   }

   @Nullable
   private static HageFieldEncounters.Bout startBout(ServerPlayer player, String questId, String stepId, HageFieldRules.Spec spec, Vec3 anchor) {
      ServerLevel level = player.level();
      Vec3 playerGround = SiteGround.groundOf(level, player.position());
      if (playerGround == null) {
         return null;
      } else {
         Vec3 at = SiteGround.nearReachable(level, anchor, 6, FighterKits.dimensions(spec.kit()), anchor, playerGround);
         if (at != null && level.isPositionEntityTicking(BlockPos.containing(at))) {
            float yaw = (float)Math.toDegrees(Math.atan2(at.x - player.getX(), player.getZ() - at.z));
            Mob mob;
            if (!spec.standsIn().isEmpty()) {
               CloverPerson reused = SparStandIn.claimForRematch(player, spec.standsIn(), at, 16.0);
               if (reused != null) {
                  mob = reused;
               } else {
                  Vec3 handed = PeopleDirector.handOver(player, spec.standsIn(), at);
                  CloverPerson person = CloverNpcs.spawnPerson(
                     level,
                     "fighter_" + spec.standsIn(),
                     handed,
                     yaw,
                     true,
                     player.getUUID(),
                     actor -> FightGroups.setClaim(actor, player.getUUID(), FighterKits.isBossKit(spec.kit()))
                  );
                  if (person != null) {
                     person.setLook(spec.standsIn());
                  }

                  mob = person;
               }
            } else {
               mob = FighterKits.spawn(level, spec.kit(), at, yaw, player.getUUID());
               if (mob instanceof CloverBeast beast) {
                  beast.setNpc(spec.kit());
               }

               if (mob instanceof CloverPerson person) {
                  person.setNpc(spec.kit());
               }
            }

            if (mob == null) {
               return null;
            } else if (!FighterKits.attach(mob, spec.kit(), spec.level(), player.getUUID(), "", null, spec.killXp())) {
               mob.discard();
               BlockClover.LOGGER.warn("Field encounters: kit {} could not attach for {}", spec.kit(), spec.deed());
               return null;
            } else {
               FighterDef def = FighterDefs.get().kit(spec.kit());
               if (def != null) {
                  mob.setHomeTo(BlockPos.containing(at), (int)def.home().leash());
               }

               if (spec.standsIn().isEmpty()) {
                  mob.setCustomName(Component.translatable("blockclover.prelude.enemy." + spec.kit()));
               } else {
                  mob.setCustomName(Component.translatable("blockclover.prelude.npc." + spec.standsIn()));
               }

               HageFieldEncounters.Bout bout = new HageFieldEncounters.Bout(player.getUUID(), questId, stepId, spec, at);
               bout.roster = FightGroups.roster(mob);
               bout.foe = mob;
               if (spec.isSpar()) {
                  bout.previousHealth = player.getHealth();
                  player.setHealth(player.getMaxHealth());
               }

               if (spec.packAnchor() != null) {
                  spawnProp(player, bout, DrillProp.Kind.GOODS, spec.place(), spec.packAnchor());
               }

               return bout;
            }
         } else {
            return null;
         }
      }
   }

   private static void spawnProp(ServerPlayer player, HageFieldEncounters.Bout bout, DrillProp.Kind kind, String place, String anchorName) {
      if (bout.prop == null || bout.prop.isRemoved()) {
         Vec3 raw = SiteGround.anchor(place, anchorName);
         if (raw != null) {
            Vec3 floor = SiteGround.near(player.level(), raw, 4);
            if (floor != null) {
               DrillProp prop = new DrillProp((EntityType<? extends DrillProp>)QuestSites.PROPS.get(kind).get(), player.level());
               prop.setOwner(bout.owner);
               FightGroups.withRoster(bout.owner, bout.roster, () -> {
                  FightGroups.setClaim(prop, bout.owner, false);
                  return prop;
               });
               prop.snapTo(floor.x, floor.y, floor.z, 0.0F, 0.0F);
               if (player.level().addFreshEntity(prop)) {
                  bout.prop = prop;
               }
            }
         }
      }
   }

   private static void handleResult(ServerPlayer player, HageFieldEncounters.Bout bout, HageFieldRules.EventResult result) {
      if (result != HageFieldRules.EventResult.NONE && !bout.over) {
         ServerLevel level = player.level();
         switch (result) {
            case WON:
               complete(player, bout, true);
               break;
            case RUNNER_STREAK_1:
               sendNotice(player, bout, "blockclover.prelude.field.runner_1");
               break;
            case CHARGE_COUNTERED:
               sendNotice(player, bout, "blockclover.prelude.field.matriarch_countered");
               break;
            case BOBCAT_INTERCEPT_1:
               sendNotice(player, bout, "blockclover.prelude.field.bobcat_1");
               break;
            case SENTRY_ROUTED:
               if (bout.foe != null && bout.foe.isAlive()) {
                  routeFoe(player, bout);
               } else {
                  bout.foe = null;
               }

               if (bout.spec.collectAnchor() != null) {
                  spawnProp(player, bout, DrillProp.Kind.POUCH, bout.spec.place(), bout.spec.collectAnchor());
               }

               sendNotice(player, bout, "blockclover.prelude.field.waybill_routed");
               QuestService.saveSiteState(player);
               break;
            case PACK_PICKED_UP:
               if (bout.prop != null && !bout.prop.isRemoved()) {
                  bout.prop.setCarrier(player);
               }

               QuestService.activateBankableStep(player, "prelude/jul_ridge_pack", "rescue");
               sendNotice(player, bout, "blockclover.prelude.field.ridge_carrying");
               QuestService.saveSiteState(player);
         }
      }
   }

   private static void complete(ServerPlayer player, HageFieldEncounters.Bout bout, boolean ownerParticipated) {
      ServerLevel level = player.level();
      long now = level.getGameTime();
      boolean hadQuest = HageFieldRules.hadQuestBeforeWin(QuestLoader.data(), QuestService.state(player), bout.questId, bout.stepId);
      List<ServerPlayer> present = bout.foe == null
         ? PartyEncounterSites.present(player.level(), bout.roster, bout.spawnAnchor)
         : FighterEvents.defeatParticipants(bout.foe);
      boolean credited = present.contains(player)
         && QuestService.fieldWin(player, bout.spec.place(), bout.spec.deed(), ownerParticipated && bout.tracker.bonusEarned());

      for (ServerPlayer member : present) {
         boolean fought = bout.foughtBeforeRetreat.contains(member.getUUID()) || bout.foe != null && XpAwards.earnedEncounter(member, bout.foe);
         if (member != player && QuestService.canStartFieldDeed(member, bout.spec.place(), bout.spec.deed())) {
            QuestService.fieldWin(member, bout.spec.place(), bout.spec.deed(), fought && bout.tracker.bonusEarned());
         }
      }

      if (!bout.owner.equals(player.getUUID())) {
         bout.over = true;
         if (bout.spec.isSpar() && bout.foe != null) {
            FighterKits.yieldFight(bout.foe);
         }
      } else if (!credited) {
         if (bout.spec.isSpar()) {
            endSpar(player, bout, now + 80L);
         } else {
            routeFoe(player, bout);
            failBout(player, bout, now + 80L);
         }
      } else {
         bout.over = true;
         if (bout.prop != null) {
            bout.prop.discard();
            bout.prop = null;
         }

         if (bout.spec.isSpar()) {
            if (bout.foe != null && !bout.foe.isRemoved()) {
               FighterKits.yieldFight(bout.foe);
               boolean handedOff = FighterEvents.sparSettled(player, bout.foe, bout.spec.standsIn(), bout.questId, bout.stepId, true);
               if (handedOff) {
                  bout.foe = null;
                  bout.handBackPending = false;
               } else {
                  bout.handBackPending = true;
                  bout.cooldownUntil = now + 40L;
               }
            }

            restoreSparHealth(player, bout);
         } else if (bout.foe != null && !bout.foe.isRemoved() && bout.foe.isAlive()) {
            routeFoe(player, bout);
         }

         String key = HageFieldRules.winNoticeKey(bout.spec.deed(), hadQuest);
         if (key != null) {
            sendNotice(player, bout, key);
         }
      }
   }

   private static void routeFoe(ServerPlayer player, HageFieldEncounters.Bout bout) {
      Mob foe = bout.foe;
      if (foe != null) {
         for (ServerPlayer member : FightGroups.participants(foe)) {
            if (XpAwards.earnedEncounter(member, foe)) {
               bout.foughtBeforeRetreat.add(member.getUUID());
            }
         }

         bout.foe = null;
         if (!foe.isRemoved() && foe.isAlive() && foe instanceof CloverFighter body) {
            bout.retreating.add(foe);
            FighterRetreat.begin(foe, body, player.position());
            XpAwards.routed(player.level(), foe);
         }
      }
   }

   private static void failBout(ServerPlayer player, HageFieldEncounters.Bout bout, long retryAt) {
      bout.over = true;
      bout.cooldownUntil = retryAt;
      if (bout.prop != null) {
         bout.prop.discard();
         bout.prop = null;
      }

      if (bout.foe != null) {
         bout.foe.discard();
         bout.foe = null;
      }
   }

   private static void endSpar(ServerPlayer player, HageFieldEncounters.Bout bout, long retryAt) {
      bout.over = true;
      bout.cooldownUntil = retryAt;
      restoreSparHealth(player, bout);
      if (bout.foe != null && !bout.foe.isRemoved()) {
         FighterKits.yieldFight(bout.foe);
         boolean handedOff = FighterEvents.sparSettled(player, bout.foe, bout.spec.standsIn(), bout.questId, bout.stepId, false);
         if (handedOff) {
            bout.foe = null;
            bout.handBackPending = false;
         } else {
            if (bout.foe instanceof CloverFighter cf) {
               cf.setBrain(null);
            }

            bout.foe.getNavigation().stop();
            bout.foe.setDeltaMovement(Vec3.ZERO);
            bout.foe.setHealth(bout.foe.getMaxHealth());
            bout.handBackPending = false;
         }
      }
   }

   private static void restoreSparHealth(ServerPlayer player, HageFieldEncounters.Bout bout) {
      if (bout.previousHealth >= 0.0F && bout.owner.equals(player.getUUID()) && player.isAlive()) {
         player.setHealth(Math.min(player.getMaxHealth(), bout.previousHealth));
         bout.previousHealth = -1.0F;
      }
   }

   private static void sendNotice(ServerPlayer player, HageFieldEncounters.Bout bout, String langKey) {
      PacketDistributor.sendToPlayer(
         player,
         new QuestNoticesPayload(List.of(new QuestState.Notice("said", langKey, bout.questId, bout.stepId, null, "blockclover.prelude.field.title", 0L, 0))),
         new CustomPacketPayload[0]
      );
   }

   private static void onTell(LivingEntity caster, TellShape shape, long startTick, int ticks, String moveId) {
      if (caster instanceof Mob mob && mob.level() instanceof ServerLevel level) {
         HageFieldEncounters.OwnedBout found = findByFoe(level, mob);
         if (found != null) {
            boolean spell = !moveId.isEmpty();
            String move = moveId;
            if (!spell && mob instanceof CloverFighter fighter && fighter.brain() instanceof McBrain brain) {
               move = brain.kit().option();
            }

            found.bout.tracker.onTell(shape, startTick, ticks, move, spell, found.owner.getBoundingBox(), found.owner.position());
         }
      }
   }

   private static void onSpellEnded(LivingEntity caster, String moveId, long startTick, boolean hitAnyVictim) {
      if (caster instanceof Mob mob && mob.level() instanceof ServerLevel level) {
         HageFieldEncounters.OwnedBout found = findByFoe(level, mob);
         if (found != null) {
            boolean hitOwner = hitAnyVictim && found.bout.lastSpellHitTick >= startTick;
            HageFieldRules.EventResult result = found.bout
               .tracker
               .onSpellEnded(level.getGameTime(), moveId, hitOwner, found.owner.getBoundingBox(), found.owner.position());
            handleResult(found.owner, found.bout, result);
         }
      }
   }

   private static void onDamagePre(Pre event) {
      if (event.getEntity() instanceof Mob mob && mob.level() instanceof ServerLevel level && !(event.getNewDamage() <= 0.0F)) {
         HageFieldEncounters.OwnedBout found = findByFoe(level, mob);
         if (found != null) {
            boolean nonLethalClamp = found.bout.spec.driveOffHalf() || "den_bobcat".equals(found.bout.spec.deed());
            if (nonLethalClamp) {
               if (PartyEncounterSites.creditedBlow(FightGroups.participants(mob), Combat.creditOf(event.getSource().getEntity()))) {
                  float floor = 1.0F;
                  float health = mob.getHealth() + mob.getAbsorptionAmount();
                  if (health - event.getNewDamage() < floor) {
                     event.setNewDamage(Math.max(0.0F, health - floor));
                  }
               }
            }
         }
      }
   }

   private static void onDamagePost(Post event) {
      if (event.getEntity().level() instanceof ServerLevel level) {
         if (event.getEntity() instanceof ServerPlayer victim && event.getSource().getEntity() instanceof Mob attacker) {
            if (!(event.getHealthDamage() <= 0.0F)) {
               HageFieldEncounters.OwnedBout found = findByFoe(level, attacker);
               if (found != null && PartyEncounterSites.creditedBlow(FightGroups.participants(attacker), victim.getUUID())) {
                  boolean spellHit = event.getSource().is(Combat.MOVE);
                  if (spellHit) {
                     found.bout.lastSpellHitTick = level.getGameTime();
                  }

                  found.bout.tracker.onOwnerDamaged(spellHit);
               }
            }
         } else {
            if (event.getEntity() instanceof Mob mob && !mob.isRemoved()) {
               HageFieldEncounters.OwnedBout found = findByFoe(level, mob);
               if (found == null || !PartyEncounterSites.creditedBlow(FightGroups.participants(mob), Combat.creditOf(event.getSource().getEntity()))) {
                  return;
               }

               boolean clampedBobcatFloor = "den_bobcat".equals(found.bout.spec.deed()) && event.getOriginalDamage() > 0.0F && mob.getHealth() <= 1.05F;
               if (event.getHealthDamage() <= 0.0F && !clampedBobcatFloor) {
                  return;
               }

               String option = "";
               Action.Phase phase = null;
               if (mob instanceof CloverFighter fighter && fighter.brain() instanceof McBrain brain) {
                  option = brain.kit().option();
                  phase = brain.kit().actionPhase();
               }

               boolean physicalMelee = Combat.ownHand(event.getSource());
               HageFieldRules.EventResult result = found.bout
                  .tracker
                  .onOwnerHitFoe(level.getGameTime(), physicalMelee, mob.getHealth(), mob.getMaxHealth(), option, phase);
               combatResult(found, mob, result);
            }
         }
      }
   }

   private static void onDeathPost(LivingDeathEvent event) {
      if (event.getEntity() instanceof Mob mob && mob.level() instanceof ServerLevel level) {
         HageFieldEncounters.OwnedBout found = findByFoe(level, mob);
         if (found != null) {
            UUID killer = Combat.creditOf(event.getSource().getEntity());
            boolean byOwner = killer != null
               ? PartyEncounterSites.creditedBlow(FightGroups.participants(mob), killer)
               : found.owner.isAlive() && !found.owner.isSpectator() && found.owner.level() == level && found.owner.distanceToSqr(mob) <= 2304.0;
            HageFieldRules.EventResult result = found.bout.tracker.onFoeDied(byOwner);
            combatResult(found, mob, result);
         }
      }
   }

   private static void onDefeated(ServerLevel level, Mob fighter, @Nullable UUID owner, @Nullable UUID killer, String kit) {
      if (owner != null && Combat.claimOf(fighter).spar()) {
         HageFieldEncounters.OwnedBout found = findByFoe(level, fighter);
         if (found != null) {
            HageFieldRules.EventResult result = found.bout
               .tracker
               .onFoeYielded(PartyEncounterSites.creditedBlow(FighterEvents.defeatParticipants(fighter), killer));
            combatResult(found, fighter, result);
         }
      }
   }

   private static void combatResult(HageFieldEncounters.OwnedBout found, Mob opponent, HageFieldRules.EventResult result) {
      if (result == HageFieldRules.EventResult.WON && !found.bout.over) {
         complete(found.owner, found.bout, XpAwards.earnedEncounter(found.owner, opponent));
      } else {
         handleResult(found.owner, found.bout, result);
      }
   }

   private static void onSparLost(ServerPlayer player, Mob fighter, String kit) {
      Map<String, HageFieldEncounters.Bout> map = BOUTS.get(player.getUUID());
      if (map != null) {
         for (HageFieldEncounters.Bout bout : map.values()) {
            if (bout.foe == fighter && !bout.over) {
               List<ServerPlayer> present = FighterEvents.defeatParticipants(fighter);
               endSpar(player, bout, player.level().getGameTime() + 80L);

               for (ServerPlayer member : present) {
                  QuestService.sparRetry(member, bout.questId, bout.stepId);
               }

               return;
            }
         }
      }
   }

   static boolean useProp(ServerPlayer player, DrillProp prop) {
      Map<String, HageFieldEncounters.Bout> map = BOUTS.get(prop.owner());
      if (map != null && player.isAlive() && !player.isSpectator() && FightGroups.canInteract(player, prop)) {
         for (HageFieldEncounters.Bout bout : map.values()) {
            if (bout.prop == prop && !bout.over) {
               if (player.distanceToSqr(prop) > 25.0) {
                  return true;
               }

               if ("waybill".equals(bout.spec.deed())) {
                  handleResult(player, bout, bout.tracker.collectWaybill());
                  return true;
               }

               if ("ridge".equals(bout.spec.deed())) {
                  handleResult(player, bout, bout.tracker.pickupRidgePack());
                  return true;
               }
            }
         }

         return false;
      } else {
         return false;
      }
   }

   @Nullable
   public static Vec3 guide(ServerPlayer player, String deed) {
      Map<String, HageFieldEncounters.Bout> map = BOUTS.get(player.getUUID());
      HageFieldEncounters.Bout bout = map == null ? null : map.get(deed);
      if (bout == null || bout.over) {
         return null;
      } else if ("waybill".equals(deed) && bout.tracker.sentryRouted()) {
         return bout.prop != null && !bout.prop.isRemoved() ? bout.prop.position() : SiteGround.anchor("bandit_camp", "loot_stand");
      } else if (!"ridge".equals(deed)) {
         return null;
      } else if (bout.tracker.carryingPack()) {
         return SiteGround.anchor("rib_edge", "escape_point");
      } else {
         return bout.prop != null && !bout.prop.isRemoved() ? bout.prop.position() : SiteGround.anchor("rib_edge", "dropped_pack");
      }
   }

   public static double yieldFraction(Mob fighter) {
      return 0.0;
   }

   static boolean standsIn(UUID player, String npc) {
      Map<String, HageFieldEncounters.Bout> map = BOUTS.get(player);
      if (map == null) {
         return false;
      } else {
         for (HageFieldEncounters.Bout bout : map.values()) {
            if (bout.foe != null && !bout.foe.isRemoved() && npc.equals(bout.spec.standsIn())) {
               return true;
            }
         }

         return false;
      }
   }

   @Nullable
   public static Mob activeFoe(ServerPlayer player, String deed) {
      Map<String, HageFieldEncounters.Bout> map = BOUTS.get(player.getUUID());
      HageFieldEncounters.Bout bout = map == null ? null : map.get(deed);
      return bout != null && !bout.over && bout.foe != null && !bout.foe.isRemoved() ? bout.foe : null;
   }

   @Nullable
   public static DrillProp activeProp(ServerPlayer player, String deed) {
      Map<String, HageFieldEncounters.Bout> map = BOUTS.get(player.getUUID());
      HageFieldEncounters.Bout bout = map == null ? null : map.get(deed);
      return bout != null && !bout.over && bout.prop != null && !bout.prop.isRemoved() ? bout.prop : null;
   }

   @Nullable
   public static HageFieldRules.Tracker tracker(ServerPlayer player, String deed) {
      Map<String, HageFieldEncounters.Bout> map = BOUTS.get(player.getUUID());
      HageFieldEncounters.Bout bout = map == null ? null : map.get(deed);
      return bout == null ? null : bout.tracker;
   }

   static void clear(ServerPlayer player, boolean forget) {
      UUID owner = player.getUUID();
      Map<String, HageFieldEncounters.Bout> map = BOUTS.get(owner);
      if (map != null) {
         for (Entry<String, HageFieldEncounters.Bout> entry : List.copyOf(map.entrySet())) {
            HageFieldEncounters.Bout bout = entry.getValue();
            List<Entity> actors = Stream.of(bout.foe, bout.prop).filter(Objects::nonNull).toList();
            if (!PartyEncounterSites.retain(bout, player, actors, () -> {
               if (map.remove(entry.getKey(), bout)) {
                  if (bout.foe != null) {
                     bout.foe.discard();
                  }

                  if (bout.prop != null) {
                     bout.prop.discard();
                  }

                  bout.retreating.forEach(Entity::discard);
               }

               if (map.isEmpty()) {
                  BOUTS.remove(owner, map);
               }
            })) {
               dismiss(player, bout);
               map.remove(entry.getKey(), bout);
            }
         }

         if (map.isEmpty()) {
            BOUTS.remove(owner, map);
         }
      }
   }

   static void stop() {
      for (Map<String, HageFieldEncounters.Bout> map : BOUTS.values()) {
         for (HageFieldEncounters.Bout bout : map.values()) {
            if (bout.foe != null) {
               bout.foe.discard();
            }

            if (bout.prop != null) {
               bout.prop.discard();
            }

            bout.retreating.forEach(Entity::discard);
         }
      }

      BOUTS.clear();
   }

   private static void dismiss(ServerPlayer player, HageFieldEncounters.Bout bout) {
      if (bout.prop != null) {
         bout.prop.discard();
         bout.prop = null;
      }

      if (bout.foe != null) {
         Mob rival = bout.foe;
         bout.foe = null;
         if (bout.spec.isSpar()) {
            restoreSparHealth(player, bout);
            PeopleDirector.handBack(player, rival);
         } else {
            rival.discard();
         }
      }

      bout.retreating.forEach(Entity::discard);
      bout.retreating.clear();
   }

   @Nullable
   private static Vec3 resolveAnchor(ServerLevel level, HageFieldRules.Spec spec) {
      Vec3 named = SiteGround.anchor(spec.place(), spec.spawnAnchor());
      return named != null ? named : SiteGround.place(level, spec.place());
   }

   private static double distanceToEncounter(Vec3 playerPos, HageFieldEncounters.Bout bout) {
      double best = HageFieldRules.horizontalDistance(playerPos, bout.spawnAnchor);
      if (bout.foe != null && !bout.foe.isRemoved() && bout.foe.isAlive() && HageFieldRules.horizontalDistance(bout.foe.position(), bout.spawnAnchor) <= 104.0) {
         best = Math.min(best, HageFieldRules.horizontalDistance(playerPos, bout.foe.position()));
      }

      if (bout.spec.escapeAnchor() != null) {
         Vec3 escape = SiteGround.anchor(bout.spec.place(), bout.spec.escapeAnchor());
         if (escape != null) {
            best = Math.min(best, HageFieldRules.horizontalDistance(playerPos, escape));
         }
      }

      if (bout.spec.collectAnchor() != null) {
         Vec3 collect = SiteGround.anchor(bout.spec.place(), bout.spec.collectAnchor());
         if (collect != null) {
            best = Math.min(best, HageFieldRules.horizontalDistance(playerPos, collect));
         }
      }

      return best;
   }

   @Nullable
   private static HageFieldEncounters.OwnedBout findByFoe(ServerLevel level, Mob mob) {
      UUID ownerId = Combat.claimOf(mob).owner();
      if (ownerId == null && mob instanceof CloverFighter fighter) {
         ownerId = fighter.storyOwner();
      }

      if (ownerId == null) {
         return null;
      } else {
         Map<String, HageFieldEncounters.Bout> map = BOUTS.get(ownerId);
         if (map == null) {
            return null;
         } else {
            for (HageFieldEncounters.Bout bout : map.values()) {
               if (bout.foe == mob && !bout.over) {
                  ServerPlayer player = level.getServer().getPlayerList().getPlayer(ownerId);
                  List<ServerPlayer> present = FighterEvents.defeatParticipants(mob);
                  if (player == null || !present.contains(player)) {
                     player = present.stream().findFirst().orElse(null);
                  }

                  return player == null ? null : new HageFieldEncounters.OwnedBout(player, bout);
               }
            }

            return null;
         }
      }
   }

   private static final class Bout {
      final UUID owner;
      final String questId;
      final String stepId;
      final HageFieldRules.Spec spec;
      HageFieldRules.Tracker tracker;
      final Vec3 spawnAnchor;
      Set<UUID> roster = Set.of();
      @Nullable
      Mob foe;
      @Nullable
      DrillProp prop;
      final List<Mob> retreating = new ArrayList<>();
      final Set<UUID> foughtBeforeRetreat = new HashSet<>();
      boolean over;
      boolean handBackPending;
      float previousHealth = -1.0F;
      long cooldownUntil = -1L;
      long awaySince = -1L;
      long lastSpellHitTick = -4611686018427387904L;

      Bout(UUID owner, String questId, String stepId, HageFieldRules.Spec spec, Vec3 spawnAnchor) {
         this.owner = owner;
         this.questId = questId;
         this.stepId = stepId;
         this.spec = spec;
         this.tracker = new HageFieldRules.Tracker(spec);
         this.spawnAnchor = spawnAnchor;
      }
   }

   private record OwnedBout(ServerPlayer owner, HageFieldEncounters.Bout bout) {
   }
}
