package com.blockclover.quest.site;

import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterClaim;
import com.blockclover.combat.FighterEvents;
import com.blockclover.combat.FighterKits;
import com.blockclover.combat.TellShape;
import com.blockclover.combat.TellShape.Kind;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.encounter.FightGroups;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverFighter;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestService;
import com.blockclover.quest.QuestState;
import com.blockclover.quest.RoadDays;
import com.blockclover.quest.people.NpcExit;
import com.blockclover.quest.people.PeopleDirector;
import com.google.gson.JsonArray;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.jspecify.annotations.Nullable;

public final class RoadEncounters {
   private static final Map<UUID, RoadEncounters.Visit> VISITS = new HashMap<>();
   private static final String ESCORT = "journey/overlook_escort";

   private RoadEncounters() {
   }

   public static List<Mob> foes(ServerPlayer player) {
      RoadEncounters.Visit v = VISITS.get(player.getUUID());
      return v == null ? List.of() : List.copyOf(v.foes.values());
   }

   @Nullable
   public static Mob companion(ServerPlayer player) {
      RoadEncounters.Visit v = VISITS.get(player.getUUID());
      return v == null ? null : v.companion;
   }

   static void tick(ServerPlayer p) {
      QuestState state = QuestService.state(p);
      QuestData data = QuestLoader.data();
      if (state != null && data != null) {
         QuestData.Quest q = null;

         for (QuestData.Quest def : data.quests) {
            if (def.roadFlag != null && QuestRules.isActive(state, def.id)) {
               q = def;
               break;
            }
         }

         if (q == null) {
            RoadEncounters.Visit done = VISITS.get(p.getUUID());
            if (done != null) {
               releaseCompanion(p, done);
            }

            clear(p, false);
         } else {
            QuestData.Step step = QuestRules.currentStep(data, state, q.id);
            if (step != null && !RoadDays.waiting(state, q, step)) {
               QuestState.Progress progress = state.quests.get(q.id);
               RoadEncounters.Visit visit = VISITS.computeIfAbsent(p.getUUID(), k -> new RoadEncounters.Visit());
               temple(p, visit, q, step);
               boolean seller = q.id.equals("journey/overlook_escort") && !List.of("approach", "offer", "thanks").contains(step.id);
               boolean guide = q.id.equals("journey/forest_kin") && List.of("meeting", "escort", "boar", "search").contains(step.id);
               if (!visit.step.equals(step.id) || !visit.quest.equals(q.id)) {
                  removeFoes(visit);
                  if (!seller && !guide || !visit.quest.equals(q.id)) {
                     releaseCompanion(p, visit);
                  }

                  visit.step = step.id;
                  visit.quest = q.id;
                  visit.retry = 0L;
                  visit.sceneAt = -1L;
                  visit.heard = false;
                  visit.pauseUntil = 0L;
                  visit.stalled = 0L;
                  visit.swatted = false;
                  visit.recovering = false;
                  visit.preparingSwat = null;
               }

               QuestLoader.Site anchor = QuestLoader.sites().get(step.place);
               if (anchor != null) {
                  Vec3 site = new Vec3(anchor.x(), anchor.y(), anchor.z());
                  visit.anchor = site;
                  if (step.roster.isEmpty() || !retireDuplicate(p, visit)) {
                     if (seller && step.type.equals("road_escort")) {
                        if (progress.retryEscort) {
                           Vec3 at = SiteGround.near(p.level(), point(step.route.getFirst()), 3);
                           if (at != null) {
                              p.teleportTo(at.x, at.y, at.z);
                           }

                           if (progress.checkpointTravelerHealth > 0.0F) {
                              p.setHealth(Math.min(p.getMaxHealth(), progress.checkpointTravelerHealth));
                           }

                           progress.retryEscort = false;
                           QuestService.saveRoadState(p);
                        }

                        if (progress.checkpointStep != progress.step) {
                           progress.checkpointStep = progress.step;
                           progress.checkpointTravelerHealth = p.getHealth();
                           progress.checkpointHealth = progress.sellerHealth;
                           QuestService.saveRoadState(p);
                        }
                     }

                     if (seller || guide) {
                        companion(p, visit, step, progress, site, seller);
                     }

                     if (step.type.equals("road_scene")) {
                        scene(p, visit, step, site, progress);
                     }

                     if (step.type.equals("road_escort") && visit.companion != null) {
                        walk(p, visit, step, progress, true);
                     }

                     if (!step.roster.isEmpty()) {
                        fight(p, visit, q, step, progress, site);
                     }
                  }
               }
            }
         }
      }
   }

   private static void temple(ServerPlayer p, RoadEncounters.Visit v, QuestData.Quest q, QuestData.Step step) {
      if (!q.id.equals("journey/muster_temple")) {
         clearPainting(v);
      } else {
         QuestLoader.Site site = QuestLoader.sites().get("road_temple_painting_approach");
         if (site != null && site.anchors() != null) {
            JsonArray xyz = site.anchors().getAsJsonObject().getAsJsonArray("mural");
            Vec3 at = new Vec3(xyz.get(0).getAsDouble(), xyz.get(1).getAsDouble(), xyz.get(2).getAsDouble());
            if (p.distanceToSqr(at) > 2500.0) {
               clearPainting(v);
            } else {
               if (v.mural == null || v.mural.isRemoved()) {
                  v.mural = painting(p, DrillProp.Kind.MURAL, at);
               }

               if (step.id.equals("blessing") || step.id.equals("ascent")) {
                  if (v.gilding == null || v.gilding.isRemoved()) {
                     v.gilding = painting(p, DrillProp.Kind.GILDING, at.add(0.0, 0.0, -0.026));
                  }

                  if (step.id.equals("blessing")
                     && v.mural != null
                     && QuestService.state(p).session == null
                     && p.position().distanceToSqr(new Vec3(site.x(), site.y(), site.z())) < 36.0) {
                     QuestService.openDialogue(p, "road_voice", v.mural, step.place);
                  }
               }
            }
         }
      }
   }

   @Nullable
   private static DrillProp painting(ServerPlayer p, DrillProp.Kind kind, Vec3 at) {
      DrillProp prop = new DrillProp((EntityType<? extends DrillProp>)QuestSites.PROPS.get(kind).get(), p.level());
      prop.setOwner(p.getUUID());
      prop.snapTo(at.x, at.y, at.z, 0.0F, 0.0F);
      return p.level().addFreshEntity(prop) ? prop : null;
   }

   private static void clearPainting(RoadEncounters.Visit v) {
      if (v.mural != null) {
         v.mural.discard();
      }

      if (v.gilding != null) {
         v.gilding.discard();
      }

      v.mural = null;
      v.gilding = null;
   }

   private static void companion(ServerPlayer p, RoadEncounters.Visit v, QuestData.Step st, QuestState.Progress progress, Vec3 site, boolean seller) {
      if (v.companion != null && v.companion.isRemoved() && v.companion.isAlive()) {
         v.companion = null;
      }

      if (v.companion != null && !v.companion.isAlive()) {
         removeCompanion(v);
         if (seller) {
            resetPack(p, v, progress, st);
            return;
         }
      }

      if (v.companion == null) {
         Vec3 start = st.route.isEmpty() ? site : point(st.route.get(Math.min(progress.routeIndex, st.route.size() - 1)));
         if (!(p.distanceToSqr(start) > 2304.0)) {
            Vec3 at = SiteGround.near(p.level(), start);
            if (at != null) {
               if (seller) {
                  at = PeopleDirector.handOver(p, "road_seller", at);
                  CloverPerson body = new CloverPerson((EntityType<? extends CloverPerson>)CloverNpcs.PERSON.get(), p.level());
                  body.setStoryOwner(p.getUUID());
                  if (!st.roster.isEmpty()) {
                     v.roster.spawn(p, () -> {
                        FightGroups.claim(body, p);
                        return body;
                     });
                  }

                  body.setNpc("road_seller");
                  body.snapTo(at.x, at.y, at.z, p.getYRot(), 0.0F);
                  body.setTransientSpawn(true);
                  body.setPersistenceRequired();
                  if (p.level().addFreshEntity(body)) {
                     body.setLook("road_seller");
                     body.getAttribute(Attributes.MAX_HEALTH).setBaseValue(38.0);
                     body.setHealth(progress.sellerHealth);
                     v.companion = body;
                  }
               } else {
                  CloverBeast wolf = new CloverBeast((EntityType<? extends CloverBeast>)CloverNpcs.WOLF.get(), p.level());
                  wolf.setStoryOwner(p.getUUID());
                  if (!st.roster.isEmpty()) {
                     v.roster.spawn(p, () -> {
                        FightGroups.claim(wolf, p);
                        return wolf;
                     });
                  }

                  wolf.setNpc("road_guide");
                  wolf.setTransientSpawn(true);
                  wolf.setPersistenceRequired();
                  wolf.setInvulnerable(true);
                  wolf.snapTo(at.x, at.y, at.z, p.getYRot(), 0.0F);
                  if (p.level().addFreshEntity(wolf)) {
                     v.companion = wolf;
                  }
               }
            }
         }
      } else {
         if (!st.roster.isEmpty() && FightGroups.isPublic(v.companion)) {
            v.roster.spawn(p, () -> {
               FightGroups.claim(v.companion, p);
               return v.companion;
            });
         } else if (st.roster.isEmpty() && !FightGroups.isPublic(v.companion)) {
            FightGroups.releaseClaim(v.companion);
         }

         if (seller && v.companion.getHealth() != progress.sellerHealth) {
            progress.sellerHealth = v.companion.getHealth();
            QuestService.saveRoadState(p);
         }
      }
   }

   private static void scene(ServerPlayer p, RoadEncounters.Visit v, QuestData.Step st, Vec3 site, QuestState.Progress progress) {
      if (!(p.distanceToSqr(site) > 196.0) && v.companion != null) {
         long now = p.level().getGameTime();
         if (v.sceneAt < 0L) {
            v.sceneAt = now;
         }

         long elapsed = now - v.sceneAt;
         if (!v.heard && st.line != null && elapsed >= st.thoughtAt) {
            v.heard = true;
            QuestService.state(p).notices.add(new QuestState.Notice("said", st.line, v.quest, st.id, null, st.lineSpeaker, 0L, 0));
            QuestService.saveRoadState(p);
         }

         v.companion.getLookControl().setLookAt(p, 30.0F, 30.0F);
         if (st.turnAt > 0 && elapsed >= st.turnAt) {
            List<List<Double>> trail = QuestLoader.data().quest(v.quest).steps.get(progress.step + 1).route;
            Vec3 next = site.add(point(trail.get(1)).subtract(site).normalize().scale(3.0));
            v.companion.getNavigation().moveTo(next.x, next.y, next.z, 1.0);
         }

         if (!st.route.isEmpty()) {
            walk(p, v, st, progress, false);
            if (v.companion.distanceToSqr(point(st.route.getLast())) > 9.0 && elapsed < st.ticks + 160) {
               return;
            }
         }

         if (elapsed >= st.ticks) {
            QuestService.roadAction(p, v.quest, st.id);
         }
      }
   }

   private static Vec3 point(List<Double> at) {
      return new Vec3(at.get(0), at.get(1), at.get(2));
   }

   private static void walk(ServerPlayer p, RoadEncounters.Visit v, QuestData.Step step, QuestState.Progress progress, boolean waitForPlayer) {
      Mob mob = v.companion;
      if (mob != null && !step.route.isEmpty()) {
         long now = p.level().getGameTime();
         int index = Math.min(progress.routeIndex, step.route.size() - 1);
         Vec3 target = point(step.route.get(index));
         if (now >= v.pauseUntil && (!waitForPlayer || !(mob.distanceToSqr(p) > 196.0))) {
            if (mob.distanceToSqr(target) <= 6.25) {
               if (index + 1 == step.route.size()) {
                  if (waitForPlayer && p.distanceToSqr(target) <= 100.0) {
                     QuestService.roadAction(p, v.quest, step.id);
                  }

                  return;
               }

               for (QuestData.RoadPause pause : step.pauses) {
                  if (pause.node() == index) {
                     v.pauseUntil = now + Math.round(pause.seconds() * 20.0);
                     QuestService.state(p).notices.add(new QuestState.Notice("said", pause.line(), v.quest, step.id, null, "blockclover.road.guide", 0L, 0));
                  }
               }

               progress.routeIndex++;
               target = point(step.route.get(progress.routeIndex));
               QuestService.saveRoadState(p);
            }

            if (mob.position().distanceToSqr(v.last) > 0.4 || v.stalled == 0L) {
               v.last = mob.position();
               v.stalled = now;
            }

            if (now - v.stalled > 120L && p.distanceToSqr(target) < 81.0) {
               Vec3 at = SiteGround.near(p.level(), target, 2);
               if (at != null) {
                  mob.teleportTo(at.x, at.y, at.z);
               }

               v.stalled = now;
            }

            mob.getNavigation().moveTo(target.x, target.y, target.z, 1.05);
         } else {
            mob.getNavigation().stop();
         }
      }
   }

   private static boolean retireDuplicate(ServerPlayer owner, RoadEncounters.Visit visit) {
      if (visit.anchor != null && peerHosting(owner, visit)) {
         if (visit.companion != null && !FightGroups.isPublic(visit.companion)) {
            removeCompanion(visit);
         }

         return true;
      } else {
         return false;
      }
   }

   private static boolean hasPack(RoadEncounters.Visit visit) {
      return visit.foes.values().stream().anyMatch(PartyEncounterSites::live) || visit.sentries.values().stream().anyMatch(PartyEncounterSites::live);
   }

   private static boolean peerHosting(ServerPlayer player, RoadEncounters.Visit visit) {
      return PartyEncounterSites.hostedByPeer(
         player,
         hasPack(visit),
         (id, actor) -> {
            RoadEncounters.Visit peer = VISITS.get(id);
            if (peer != null
               && peer.quest.equals(visit.quest)
               && peer.step.equals(visit.step)
               && (peer.foes.containsValue(actor) || peer.sentries.containsValue(actor))) {
               visit.roster.inherit(FightGroups.roster(actor));
               return true;
            } else {
               return false;
            }
         }
      );
   }

   private static void fight(ServerPlayer p, RoadEncounters.Visit v, QuestData.Quest q, QuestData.Step step, QuestState.Progress prog, Vec3 site) {
      if (v.companion != null || !q.id.equals("journey/overlook_escort")) {
         if (p.distanceToSqr(site) > 6400.0) {
            if (!PartyEncounterSites.helperPresent(p.getUUID(), v.foes.values())) {
               removeFoes(v);
            }
         } else if (!(p.distanceToSqr(site) > 1024.0)) {
            long now = p.level().getGameTime();
            if (step.ticks > 0 && v.sceneAt < 0L) {
               v.sceneAt = now;
            }

            v.foes.values().removeIf(mobx -> mobx.isRemoved() || !mobx.isAlive());
            boolean quiet = v.foes.isEmpty();

            for (int i = 0; i < step.roster.size(); i++) {
               Mob existing = v.foes.get(i);
               if (existing != null && existing.isAlive() && !existing.isRemoved()) {
                  if (existing.distanceToSqr(site) > 2304.0 || site.y - existing.getY() > 12.0) {
                     QuestData.RoadFoe row = step.roster.get(i);
                     Vec3 back = SiteGround.near(p.level(), new Vec3(row.x(), row.y(), row.z()));
                     if (back != null) {
                        existing.teleportTo(back.x, back.y, back.z);
                     }
                  }
               } else {
                  boolean down = (prog.roadBits & 1 << i) != 0;
                  if (!down
                     || step.roadCargo
                        && Integer.bitCount(prog.roadBits) >= step.roster.size()
                        && !RoadFieldwork.hasCargo(p, i)
                        && quiet
                        && p.level().getGameTime() >= v.retry) {
                     QuestData.RoadFoe row = step.roster.get(i);
                     Vec3 at = SiteGround.near(p.level(), new Vec3(row.x(), row.y(), row.z()), 4);
                     if (at != null) {
                        int lv = Math.clamp((long)(prog.entryLevel + row.offset()), row.min(), row.max());
                        float yaw = (float)Math.toDegrees(Math.atan2(at.x - p.getX(), p.getZ() - at.z));
                        Mob mob = v.sentries.get(i);
                        if (mob == null || !mob.isAlive() || mob.isRemoved()) {
                           mob = v.roster.spawn(p, () -> FighterKits.spawn(p.level(), row.kit(), at, yaw, p.getUUID()));
                        }

                        if (mob != null) {
                           if (step.ticks > 0 && now - v.sceneAt < step.ticks) {
                              v.sentries.put(i, mob);
                              mob.getLookControl().setLookAt(p, 30.0F, 30.0F);
                           } else {
                              v.sentries.remove(i);
                              if (row.kit().equals("road_bandit") && mob instanceof CloverPerson bandit) {
                                 bandit.setLook("road_bandit_" + row.role());
                              }

                              UUID escort = q.id.equals("journey/overlook_escort") && v.companion != null ? v.companion.getUUID() : null;
                              if (!FighterKits.attach(mob, row.kit(), lv, p.getUUID(), row.role(), escort, !down && q.roadKillXp)) {
                                 mob.discard();
                              } else {
                                 v.foes.put(i, mob);
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   public static void tell(LivingEntity attacker, TellShape shape, int ticks) {
      FighterClaim claim = Combat.claimOf(attacker);
      if (!claim.escortId().isEmpty()) {
         RoadEncounters.Visit v = VISITS.get(claim.owner());
         if (v != null && v.companion != null && claim.escortId().get().equals(v.companion.getUUID())) {
            Mob seller = v.companion;
            if (shape.hits(seller.getBoundingBox())
               && attacker instanceof CloverFighter f
               && f.brain() instanceof McBrain brain
               && seller.getUUID().equals(brain.kit().targetId())) {
               v.preparingSwat = null;
               if (shape.kind() == Kind.CONE && !v.swatted) {
                  v.preparingSwat = attacker.getUUID();
                  v.swatDeadline = attacker.level().getGameTime() + ticks + 6L;
               } else if (shape.kind() == Kind.LINE) {
                  if (v.recovering) {
                     v.recovering = false;
                  } else {
                     ServerLevel level = (ServerLevel)seller.level();
                     double yaw = Math.toRadians(shape.yaw());

                     for (int side : new int[]{1, -1}) {
                        Vec3 at = SiteGround.near(level, seller.position().add(Math.cos(yaw) * 2.25 * side, 0.0, Math.sin(yaw) * 2.25 * side), 1);
                        if (at != null
                           && !(Math.abs(at.y - seller.getY()) > 1.2)
                           && !shape.hits(seller.getBoundingBox().move(at.subtract(seller.position())))
                           && seller.getNavigation().moveTo(at.x, at.y, at.z, 1.45)) {
                           v.recovering = true;
                           return;
                        }
                     }
                  }
               }
            }
         }
      }
   }

   static void defendSeller(LivingIncomingDamageEvent event) {
      if (event.getEntity() instanceof CloverPerson seller && seller.npcId().equals("road_seller") && event.getSource().getEntity() instanceof Mob attacker) {
         RoadEncounters.Visit v = VISITS.get(Combat.claimOf(attacker).owner());
         if (v != null
            && v.companion == seller
            && attacker.getUUID().equals(v.preparingSwat)
            && seller.level().getGameTime() <= v.swatDeadline
            && !(attacker.distanceTo(seller) > 1.35)) {
            v.swatted = true;
            v.preparingSwat = null;
            seller.swing(InteractionHand.MAIN_HAND);
            event.setAmount(event.getAmount() * 0.5F);
            attacker.setHealth(Math.max(1.0F, attacker.getHealth() - Math.min(2.0F, Math.max(0.0F, attacker.getHealth() - 1.0F))));
         }
      }
   }

   static void defeated(ServerLevel level, Mob mob, @Nullable UUID owner) {
      RoadEncounters.Visit v = VISITS.get(owner);
      if (v != null) {
         Integer slot = v.foes.entrySet().stream().filter(e -> e.getValue() == mob).map(Entry::getKey).findFirst().orElse(null);
         if (slot != null) {
            v.foes.remove(slot);
            v.retry = level.getGameTime() + 240L;

            for (ServerPlayer member : FighterEvents.defeatParticipants(mob)) {
               settleRoadSlot(member, v, slot, mob.position());
            }
         }
      }
   }

   private static void settleRoadSlot(ServerPlayer p, RoadEncounters.Visit v, int slot, Vec3 at) {
      QuestState state = QuestService.state(p);
      if (state != null) {
         QuestData.Step step = QuestRules.currentStep(QuestLoader.data(), state, v.quest);
         if (step != null && step.id.equals(v.step) && slot < step.roster.size()) {
            QuestState.Progress prog = state.quests.get(v.quest);
            boolean fresh = (prog.roadBits & 1 << slot) == 0;
            prog.roadBits |= 1 << slot;
            String flag = step.roster.get(slot).flag();
            if (flag != null) {
               state.flags.put(flag, true);
            }

            if (step.roadCargo) {
               prog.count = Math.min(step.of() - 1, Integer.bitCount(prog.roadBits));
               RoadFieldwork.banditFell(p, slot, at);
               QuestService.saveRoadState(p);
            } else if (fresh) {
               QuestService.roadAction(p, v.quest, v.step);
            }
         }
      }
   }

   private static void resetPack(ServerPlayer p, RoadEncounters.Visit v, QuestState.Progress progress, QuestData.Step st) {
      removeFoes(v);
      progress.sellerHealth = progress.checkpointHealth;
      progress.roadBits = 0;
      progress.count = 0;
      progress.routeIndex = 0;
      if (progress.checkpointStep >= 0) {
         progress.step = progress.checkpointStep;
         progress.retryEscort = true;
      }

      QuestService.state(p).notices.add(new QuestState.Notice("blocked", "blockclover.road.retry", v.quest, st.id, null, null, 0L, 0));
      QuestService.saveRoadState(p);
   }

   static void clear(ServerPlayer p, boolean died) {
      UUID owner = p.getUUID();
      RoadEncounters.Visit v = VISITS.get(owner);
      if (v != null) {
         if (!PartyEncounterSites.retain(v, p, List.copyOf(v.foes.values()), () -> {
            if (VISITS.remove(owner, v)) {
               removeFoes(v);
               removeCompanion(v);
               clearPainting(v);
            }
         })) {
            VISITS.remove(owner, v);
            if (died && "journey/overlook_escort".equals(v.quest)) {
               QuestState state = QuestService.state(p);
               QuestData.Step st = QuestRules.currentStep(QuestLoader.data(), state, v.quest);
               if (st != null && (!st.roster.isEmpty() || st.type.equals("road_escort"))) {
                  resetPack(p, v, state.quests.get(v.quest), st);
               }
            }

            removeFoes(v);
            removeCompanion(v);
            clearPainting(v);
         }
      }
   }

   static void stop() {
      VISITS.clear();
   }

   private static void releaseCompanion(ServerPlayer p, RoadEncounters.Visit v) {
      Mob c = v.companion;
      v.companion = null;
      if (c != null && !c.isRemoved() && c.isAlive()) {
         if (c instanceof CloverPerson seller) {
            PeopleDirector.handBack(p, seller, seller.npcId());
         } else {
            NpcExit.begin(c);
         }
      }
   }

   private static void removeCompanion(RoadEncounters.Visit v) {
      if (v.companion != null) {
         v.companion.discard();
      }

      v.companion = null;
   }

   private static void removeFoes(RoadEncounters.Visit v) {
      v.roster.end();
      v.sentries.values().forEach(Entity::discard);
      v.sentries.clear();
      v.foes.values().forEach(Entity::discard);
      v.foes.clear();
   }

   private static final class Visit {
      final EncounterRoster roster = new EncounterRoster();
      String quest = "";
      String step = "";
      final Map<Integer, Mob> foes = new HashMap<>();
      final Map<Integer, Mob> sentries = new HashMap<>();
      @Nullable
      Mob companion;
      @Nullable
      DrillProp mural;
      @Nullable
      DrillProp gilding;
      long retry;
      long sceneAt = -1L;
      boolean heard;
      long pauseUntil;
      long stalled;
      @Nullable
      Vec3 anchor;
      Vec3 last = Vec3.ZERO;
      boolean recovering;
      boolean swatted;
      @Nullable
      UUID preparingSwat;
      long swatDeadline;
   }
}
