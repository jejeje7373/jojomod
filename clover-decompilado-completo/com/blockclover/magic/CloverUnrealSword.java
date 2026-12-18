package com.blockclover.magic;

import com.blockclover.aim.CloverMeleeFocus;
import com.blockclover.combat.CombatSwings;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.GreatswordContacts;
import com.blockclover.combat.GreatswordCues;
import com.blockclover.combat.GreatswordTravel;
import com.blockclover.combat.SwordContactRules;
import com.blockclover.combat.SwordInputRules;
import com.blockclover.network.GreatswordContactPayload;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.QuestTargets;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.SkillBuild;
import com.blockclover.stats.HealthCombatActivity;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class CloverUnrealSword {
   private static final AtomicLong NEXT_STRING_ID = new AtomicLong(1L);
   private static final Map<UUID, CloverUnrealSword.Run> ACTIVE = new HashMap<>();
   private static Predicate<Player> clientHeld = player -> false;
   private static final Set<Relative> PRESERVE_LOOK_AND_HEIGHT = Set.of(Relative.Y, Relative.X_ROT, Relative.Y_ROT, Relative.DELTA_Y);
   private static final Map<UUID, CloverUnrealSword.FollowUp> FOLLOW_UPS = new HashMap<>();
   private static final Map<UUID, Long> LAST_PRESS = new HashMap<>();

   private static boolean canContinueStanding(int strike, double ageTicks) {
      return ageTicks < Math.min((double)ComboOneChain.durationTicks(strike), ComboOneChain.chainTicks(strike) + 7.0 * CloverDemonSlayerRules.STRING_RATE);
   }

   private CloverUnrealSword() {
   }

   static void register() {
      CloverDemonSlayerRpg.register();
      CloverAstaKit.register();
      GreatswordCues.preload();
      CloverSwordGuard.register();
      GreatswordTravel.preload();
      CloverSwordBrake.register();
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getEntity() instanceof ServerPlayer player) {
            if (ACTIVE.remove(player.getUUID()) != null) {
               player.removeData(CloverAttachments.TEST_SWORD_START);
            }

            if (player.hasData(CloverAttachments.DEMON_SLAYER_FRACTURES)) {
               player.removeData(CloverAttachments.DEMON_SLAYER_FRACTURES);
            }

            CloverDemonSlayerRpg.page(player, null, 0L);
            FOLLOW_UPS.remove(player.getUUID());
            LAST_PRESS.remove(player.getUUID());
         }
      });
      NeoForge.EVENT_BUS.addListener(CloverUnrealSword::tick);
      NeoForge.EVENT_BUS.addListener(event -> {
         ACTIVE.clear();
         FOLLOW_UPS.clear();
         LAST_PRESS.clear();
      });
   }

   public static boolean held(Player player) {
      CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
      if (book != null && "asta_demon_slayer_sword".equals(book.mode())) {
         return player.level().isClientSide() ? clientHeld.test(player) : CloverModeService.held(player, "asta_demon_slayer_sword");
      } else {
         return false;
      }
   }

   public static void clientHeld(Predicate<Player> query) {
      clientHeld = query;
   }

   static void drawn(ServerPlayer player) {
      player.setData(CloverAttachments.TEST_SWORD_STANCE, new CloverUnrealSword.Stance(true, player.level().getGameTime(), false));
   }

   static void sheathed(ServerPlayer player) {
      CloverDemonSlayerRpg.update(player, false);
      stowing(player);
   }

   static void stowing(ServerPlayer player) {
      CloverDemonSlayerRpg.page(player, null, 0L);
      CloverSwordGuard.unequip(player);
      stopSwing(player);
      CloverMeleeFocus.clear(player);
      if (player.hasData(CloverAttachments.TEST_SWORD_STANCE)) {
         player.removeData(CloverAttachments.TEST_SWORD_STANCE);
      }
   }

   static boolean blocksPage(ServerPlayer player) {
      CloverUnrealSword.Run run = ACTIVE.get(player.getUUID());
      return run != null && (run.start.queued() || !run.start.released() && player.level().getGameTime() < run.start.handoffTick());
   }

   public static void stopSwing(ServerPlayer player) {
      FOLLOW_UPS.remove(player.getUUID());
      CloverUnrealSword.Run run = ACTIVE.remove(player.getUUID());
      if (run != null) {
         finish(run);
      }
   }

   public static CloverUnrealSword.Stance stance(Player player) {
      CloverUnrealSword.Stance stance = (CloverUnrealSword.Stance)player.getExistingDataOrNull(CloverAttachments.TEST_SWORD_STANCE);
      return stance == null ? CloverUnrealSword.Stance.NORMAL : stance;
   }

   public static boolean combatStance(Player player) {
      return held(player) && stance(player).combat();
   }

   public static CloverUnrealSword.Start start(Player player) {
      CloverUnrealSword.Start start = (CloverUnrealSword.Start)player.getExistingDataOrNull(CloverAttachments.TEST_SWORD_START);
      return start == null ? CloverUnrealSword.Start.NONE : start;
   }

   public static boolean swinging() {
      return !ACTIVE.isEmpty();
   }

   @Nullable
   public static CloverUnrealSword.Cut cut(Player player, long now) {
      if (!player.level().isClientSide() && ACTIVE.containsKey(player.getUUID()) && held(player)) {
         CloverUnrealSword.Start s = start(player);
         if (s.strike() >= 0 && !s.runAttack() && !s.released()) {
            if (s.queued() && now >= s.handoffTick()) {
               s = s.bufferedAt(player);
            }

            long contactTick = contactTickOf(s);
            return new CloverUnrealSword.Cut(s.strike(), now - contactTick, s.bodyYaw(now), s.strikeTick());
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   public static long contactTickOf(CloverUnrealSword.Start s) {
      double sourceTicks = (ComboOneChain.contactFrame(s.strike()) - ComboOneChain.startFrame(s.strike())) / 3.0;
      return s.strikeTick() + (long)Math.ceil(sourceTicks / s.rate() - 1.0E-9);
   }

   public static long startTick(Player player) {
      return start(player).tick();
   }

   public static float startYaw(Player player) {
      return start(player).yaw();
   }

   public static boolean controlsTravel(ServerPlayer player) {
      CloverUnrealSword.Run run = ACTIVE.get(player.getUUID());
      return run != null && !run.start.released() || CloverAstaKit.feetLocked(player) || CloverCastService.controlsTravel(player);
   }

   public static boolean controlsHeight(ServerPlayer player) {
      return CloverAstaKit.feetLocked(player) || CloverCastService.controlsTravel(player);
   }

   public static void requestMovement(ServerPlayer p, long strikeTick, int strike) {
      CloverUnrealSword.Run run = ACTIVE.get(p.getUUID());
      if (run != null
         && run.handSlot == p.getInventory().getSelectedSlot()
         && run.start.strikeTick() == strikeTick
         && run.start.strike() == strike
         && !run.start.released()
         && !run.start.queued()) {
         run.moveRequested = true;
      }
   }

   public static double seconds(Player player, double gameTick) {
      ComboOneChain.Phase phase = phase(player, gameTick);
      return phase == null ? -1.0 : phase.sourceSeconds();
   }

   @Nullable
   public static ComboOneChain.Phase phase(Player player, double gameTick) {
      return held(player) && player.isAlive() && !player.isSpectator() ? start(player).phase(gameTick) : null;
   }

   public static boolean swing(ServerPlayer player, float clickYaw, int equipmentEpoch) {
      return swing(player, clickYaw, equipmentEpoch, -1);
   }

   public static boolean swing(ServerPlayer player, float clickYaw, int equipmentEpoch, int requestedId) {
      return swing(player, clickYaw, equipmentEpoch, requestedId, 0);
   }

   public static boolean swing(ServerPlayer player, float clickYaw, int equipmentEpoch, int requestedId, int holdTicks) {
      if (!held(player)) {
         return false;
      } else {
         long now = player.level().getGameTime();
         Long last = LAST_PRESS.put(player.getUUID(), now);
         boolean charged = SwordInputRules.plausibleLunge(holdTicks, last == null ? 4611686018427387903L : now - last);
         return swing(player, clickYaw, equipmentEpoch, requestedId, CloverDemonSlayerRpg.refreshHeld(player), charged);
      }
   }

   private static boolean swing(ServerPlayer player, float clickYaw, int equipmentEpoch, int requestedId, boolean strained, boolean charged) {
      if (Float.isFinite(clickYaw)
         && held(player)
         && !player.isSpectator()
         && player.isAlive()
         && !player.isPassenger()
         && !CloverSwordGuard.blocksAttack(player)
         && !CloverAstaKit.busy(player)
         && CloverComboService.mayFight(player)) {
         float yaw = Mth.wrapDegrees(clickYaw);
         long now = player.level().getGameTime();
         CloverCastService.Running cast = CloverCastService.casting(player);
         CloverSwordAbility ability = cast == null ? null : CloverSwordAbility.of(cast.moveId());
         boolean flank = ability != null && ability.flank();
         if (cast == null || flank && CloverCastService.flankPlanted(player)) {
            if (CloverComboService.committed(player)) {
               return false;
            } else {
               FOLLOW_UPS.remove(player.getUUID());
               CloverUnrealSword.Run run = ACTIVE.get(player.getUUID());
               if (run != null && run.handSlot != player.getInventory().getSelectedSlot()) {
                  ACTIVE.remove(player.getUUID());
                  finish(run);
                  run = null;
               }

               if (run != null && run.start.runAttack()) {
                  if (run.start.runAttackBlocksPress(now) || equipmentEpoch != run.start.equipmentEpoch()) {
                     return false;
                  }

                  run.advance(now);
                  ACTIVE.remove(player.getUUID());
                  run = null;
               }

               if (run != null) {
                  if (equipmentEpoch != run.start.equipmentEpoch()) {
                     return false;
                  } else {
                     run.advance(now);
                     CloverUnrealSword.Start current = run.start;
                     double age = current.sourceAge(now);
                     if (age < ComboOneChain.chainTicks(current.strike())) {
                        if (current.queued()) {
                           return false;
                        }

                        int prev = CloverMeleeFocus.previousTarget(
                           player, true, now, current.strikeTick(), current.strikeTick(), current.previousTargetForPress(now)
                        );
                        Entity target = CloverMeleeTarget.select(player, yaw, requestedId, prev, true);
                        run.start = current.buffer(yaw, strained, target == null ? -1 : target.getId());
                        player.setData(CloverAttachments.TEST_SWORD_START, run.start);
                     } else {
                        int next = canContinueStanding(current.strike(), age) ? ComboOneChain.next(current.strike()) : 0;
                        int prev = CloverMeleeFocus.previousTarget(
                           player, true, now, current.strikeTick(), current.strikeTick(), current.previousTargetForPress(now)
                        );
                        Entity target = CloverMeleeTarget.select(player, yaw, requestedId, prev, true);
                        if (target != null) {
                           yaw = CloverMeleeTarget.yaw(player, target, yaw);
                        }

                        run.begin(
                           current.nextAt(player.getX(), player.getZ(), now, next, now > current.handoffTick() || next == 0, yaw)
                              .atStrain(strained)
                              .aimed(yaw, target == null ? -1 : target.getId())
                        );
                     }

                     return true;
                  }
               } else {
                  if (CloverComboService.running(player) != null) {
                     CloverComboService.stop(player);
                  }

                  float followUp = CloverCastService.followUpYaw(player, yaw);
                  CloverCastService.yieldFlank(player);
                  int prev = followUp == yaw ? CloverMeleeFocus.previousTarget(player, true, now, -1L, Long.MIN_VALUE, -1) : -1;
                  Entity target = CloverMeleeTarget.select(player, followUp, followUp == yaw ? requestedId : -1, prev, true);
                  yaw = target != null && followUp == yaw ? CloverMeleeTarget.yaw(player, target, yaw) : followUp;
                  boolean sprintAttack = charged
                     && player.isSprinting()
                     && player.onGround()
                     && player.getLastClientInput().forward()
                     && !player.isInWater()
                     && !player.getAbilities().flying
                     && !player.isFallFlying();
                  CloverUnrealSword.Start start = sprintAttack
                     ? CloverUnrealSword.Start.runningStrike(now, yaw, player.getX(), player.getZ(), equipmentEpoch)
                     : CloverUnrealSword.Start.first(now, yaw, player.getX(), player.getZ(), equipmentEpoch);
                  ACTIVE.put(player.getUUID(), new CloverUnrealSword.Run(player, start.atStrain(strained).aimed(yaw, target == null ? -1 : target.getId())));
                  return true;
               }
            }
         } else {
            if (flank || cast.endTick() - now <= 4L) {
               long due = flank ? SwordInputRules.flankFollowUp(cast.startTick(), ability.arrival()) : cast.endTick();
               FOLLOW_UPS.putIfAbsent(
                  player.getUUID(),
                  new CloverUnrealSword.FollowUp(
                     due, cast.endTick(), flank, yaw, player.getInventory().getSelectedSlot(), equipmentEpoch, requestedId, strained
                  )
               );
            }

            return false;
         }
      } else {
         return false;
      }
   }

   public static boolean swingStepForQa(ServerPlayer player, int step, long stringId, float yaw) {
      return swingStepForQa(player, step, stringId, yaw, -1);
   }

   public static boolean swingStepForQa(ServerPlayer player, int step, long stringId, float yaw, int targetId) {
      if (held(player) && step >= 0 && step < ComboOneChain.COUNT) {
         stopSwing(player);
         long now = player.level().getGameTime();
         float wrapped = Mth.wrapDegrees(yaw);
         CloverUnrealSword.Start base = CloverUnrealSword.Start.first(now, wrapped, player.getX(), player.getZ(), 0);
         CloverUnrealSword.Start atStep = step == 0 ? base : base.nextAt(player.getX(), player.getZ(), now, step, true, wrapped);
         ACTIVE.put(player.getUUID(), new CloverUnrealSword.Run(player, atStep.atStrain(false).aimed(wrapped, targetId), stringId));
         return true;
      } else {
         return false;
      }
   }

   private static void followUps(Post event) {
      if (!FOLLOW_UPS.isEmpty()) {
         for (Entry<UUID, CloverUnrealSword.FollowUp> entry : List.copyOf(FOLLOW_UPS.entrySet())) {
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(entry.getKey());
            CloverUnrealSword.FollowUp click = entry.getValue();
            long now = player == null ? Long.MAX_VALUE : player.level().getGameTime();
            if (now >= click.due
               && (
                  player == null || !click.flank || now >= click.castEnd || CloverCastService.casting(player) == null || CloverCastService.flankPlanted(player)
               )) {
               FOLLOW_UPS.remove(entry.getKey());
               if (player != null && (click.flank ? now <= click.castEnd : now == click.due) && player.getInventory().getSelectedSlot() == click.slot) {
                  swing(player, click.yaw, click.equipmentEpoch, click.requestedId, click.strained, false);
               }
            }
         }
      }
   }

   private static void tick(Post event) {
      followUps(event);
      if (!ACTIVE.isEmpty()) {
         for (CloverUnrealSword.Run run : List.copyOf(ACTIVE.values())) {
            ServerPlayer player = run.player;
            if (ACTIVE.get(player.getUUID()) == run) {
               long now = player.level().getGameTime();
               if (held(player)
                  && run.handSlot == player.getInventory().getSelectedSlot()
                  && player.isAlive()
                  && !player.isPassenger()
                  && !player.isSpectator()) {
                  run.advance(now);
                  if (!run.start.released()) {
                     player.connection.resetPosition();
                  }

                  if (now - run.start.strikeTick() < run.start.durationTicks()) {
                     continue;
                  }
               }

               if (ACTIVE.remove(player.getUUID(), run)) {
                  finish(run);
               }
            }
         }
      }
   }

   private static void finish(CloverUnrealSword.Run run) {
      run.player.removeData(CloverAttachments.TEST_SWORD_START);
      if (!run.start.released()) {
         syncTravelEndpoint(run.player);
      }
   }

   static void syncTravelEndpoint(ServerPlayer player) {
      if (player.isAlive() && !player.isRemoved() && !player.isPassenger()) {
         PositionMoveRotation endpoint = new PositionMoveRotation(new Vec3(player.getX(), 0.0, player.getZ()), Vec3.ZERO, 0.0F, 0.0F);
         player.connection.teleport(endpoint, PRESERVE_LOOK_AND_HEIGHT);
      }
   }

   static void syncTravelEndpointWithY(ServerPlayer player) {
      if (player.isAlive() && !player.isRemoved() && !player.isPassenger()) {
         PositionMoveRotation endpoint = new PositionMoveRotation(player.position(), Vec3.ZERO, 0.0F, 0.0F);
         player.connection.teleport(endpoint, Set.of(Relative.X_ROT, Relative.Y_ROT));
      }
   }

   public record Cut(int strike, long sinceContact, float yaw, long swingStart) {
   }

   private record FollowUp(long due, long castEnd, boolean flank, float yaw, int slot, int equipmentEpoch, int requestedId, boolean strained) {
   }

   private static final class Run {
      private final ServerPlayer player;
      private final int handSlot;
      private CloverUnrealSword.Start start;
      private CloverUnrealSword.Travel travel;
      private boolean finishedWindow;
      private boolean hitBody;
      private boolean hitLiving;
      private boolean hitFlanked;
      private boolean pathSent;
      private boolean coneChecked;
      private boolean checkedFloor;
      private boolean moveRequested;
      private int nextHitFrame;
      private double lastFollowFrame;
      private final Map<Entity, Vec3> pendingHits = new LinkedHashMap<>();
      private final Set<Entity> struck = new LinkedHashSet<>();
      @Nullable
      private Map<Integer, Integer> reachMarks;
      private final Set<Entity> reachOnly = new LinkedHashSet<>();
      private long stringId;
      private SkillBuild build = SkillBuild.EMPTY;
      @Nullable
      private CloverDemonSlayerRpg.TakenFlank flanked;

      Run(ServerPlayer player, CloverUnrealSword.Start start) {
         this(player, start, 0L);
      }

      Run(ServerPlayer player, CloverUnrealSword.Start start, long forcedStringId) {
         this.player = player;
         this.stringId = forcedStringId;
         this.handSlot = player.getInventory().getSelectedSlot();
         this.begin(start);
      }

      void begin(CloverUnrealSword.Start next) {
         if (next.targetId() >= 0) {
            HealthCombatActivity.attacked(this.player, this.player.level().getEntity(next.targetId()));
         }

         CloverSwordBrake.cancel(this.player);
         this.player.setDeltaMovement(0.0, this.player.getDeltaMovement().y(), 0.0);
         this.start = next;
         if (next.strike() == 0 || next.runAttack() || this.stringId == 0L) {
            this.stringId = CloverUnrealSword.NEXT_STRING_ID.getAndIncrement();
         }

         this.build = CloverSkills.of(this.player);
         this.flanked = CloverDemonSlayerRpg.takeFlankDetailed(this.player, next.strikeTick());
         this.travel = new CloverUnrealSword.Travel(this.player, next);
         this.nextHitFrame = this.travel.firstHitFrame;
         this.lastFollowFrame = next.runAttack() ? 0.0 : ComboOneChain.startFrame(next.strike());
         this.pendingHits.clear();
         this.struck.clear();
         this.reachMarks = null;
         this.reachOnly.clear();
         this.finishedWindow = this.hitBody = this.hitLiving = this.hitFlanked = this.pathSent = this.coneChecked = this.checkedFloor = this.moveRequested = false;
         this.player.setData(CloverAttachments.TEST_SWORD_START, next);
      }

      void advance(long now) {
         if (this.start.queued() && now >= this.start.handoffTick()) {
            if (!this.start.released()) {
               this.travel.advanceToHandoff();
            }

            this.begin(this.start.bufferedAt(this.player));
         }

         if (!this.start.released()) {
            this.follow(now);
            this.travel.advance(now);
            this.contact(now);
            if (this.moveRequested && CloverUnrealSword.ACTIVE.get(this.player.getUUID()) == this && !this.start.feetLocked(now)) {
               this.start = this.start.release();
               this.player.setData(CloverAttachments.TEST_SWORD_START, this.start);
               CloverUnrealSword.syncTravelEndpoint(this.player);
            }
         }
      }

      private void follow(long now) {
         if (!this.start.runAttack() && this.start.targetId() >= 0) {
            int strike = this.start.strike();
            double curFrame = ComboOneChain.startFrame(strike) + this.start.sourceAge(now) * 3.0;
            int contactFrame = ComboOneChain.contactFrame(strike);
            double dtFrames = Math.max(0.0, curFrame - this.lastFollowFrame);
            this.lastFollowFrame = curFrame;
            if (!(dtFrames <= 0.0) && !(curFrame > contactFrame - 6)) {
               Entity target = CloverMeleeTarget.continueTarget(this.player, this.start.targetId(), true);
               if (target != null) {
                  float targetYaw = CloverMeleeTarget.yaw(this.player, target, this.start.yaw());
                  float nextYaw = (float)SwordContactRules.follow(this.start.yaw(), targetYaw, (int)Math.floor(curFrame), contactFrame, dtFrames);
                  if (Math.abs(Mth.wrapDegrees(nextYaw - this.start.yaw())) > 0.01F) {
                     this.start = this.start.aimed(nextYaw, this.start.targetId());
                     this.player.setData(CloverAttachments.TEST_SWORD_START, this.start);
                  }
               }
            }
         }
      }

      private float frameYaw(int frame) {
         if (this.start.runAttack()) {
            return this.start.yaw();
         } else {
            double age = (frame - ComboOneChain.startFrame(this.start.strike())) / 60.0;
            return this.start.bodyYaw(this.start.strikeTick() + age * 20.0 / this.start.rate());
         }
      }

      private void contact(long now) {
         if (!this.checkedFloor) {
            int strike = this.start.strike();
            double frame = GreatswordCues.firstFrame(strike) + this.start.sourceAge(now) * 3.0;
            GreatswordCues.Cut cues = GreatswordCues.strike(strike);
            int contactFrame = cues.hit().frame();
            int hitEnd = this.travel.hitFrame;
            int through = Math.min((int)Math.floor(frame), hitEnd);
            if (!this.finishedWindow) {
               if (through >= this.nextHitFrame) {
                  boolean noEscape = !this.start.runAttack() && AstaSkillRules.active(this.build, "no_escape");
                  if (noEscape && this.reachMarks == null) {
                     this.reachMarks = CloverDemonSlayerRpg.fractureCounts(this.player);
                  }

                  List<GreatswordContacts.Hit> swept = noEscape
                     ? GreatswordContacts.sweptContacts(
                        this.player,
                        this.start,
                        this.nextHitFrame,
                        through,
                        this.travel::feetAt,
                        this::frameYaw,
                        this.struck,
                        ex -> AstaSkillRules.swordReachBonus(this.build, this.reachMarks.getOrDefault(ex.getId(), 0)),
                        0.5
                     )
                     : GreatswordContacts.sweptContacts(this.player, this.start, this.nextHitFrame, through, this.travel::feetAt, this::frameYaw, this.struck);
                  this.nextHitFrame = through + 1;

                  for (GreatswordContacts.Hit h : swept) {
                     if (this.pendingHits.putIfAbsent(h.entity(), h.point()) == null && h.reachUsed()) {
                        this.reachOnly.add(h.entity());
                     }
                  }
               }

               boolean atOrPastContact = this.start.runAttack() ? !this.pendingHits.isEmpty() : frame >= contactFrame;
               if (atOrPastContact) {
                  int blow = this.start.runAttack() ? 0 : strike;
                  boolean standing = !this.start.runAttack();
                  if (!this.pathSent) {
                     this.pathSent = true;
                     CombatSwings.greatswordPath(this.player, this.start.bodyYaw(now), blow);
                  }

                  if (standing && !this.coneChecked) {
                     this.coneChecked = true;

                     for (GreatswordContacts.Hit hx : GreatswordContacts.closeConeContacts(this.player, this.start.bodyYaw(now), this.struck)) {
                        this.pendingHits.putIfAbsent(hx.entity(), hx.point());
                        this.reachOnly.remove(hx.entity());
                     }
                  }

                  if (!this.pendingHits.isEmpty()) {
                     Vec3 firstPoint = null;

                     for (Entry<Entity, Vec3> entry : this.pendingHits.entrySet()) {
                        Entity e = entry.getKey();
                        if (this.struck.add(e)) {
                           if (firstPoint == null) {
                              firstPoint = entry.getValue();
                           }

                           this.resolveOneHit(e, blow, standing);
                        }
                     }

                     this.pendingHits.clear();
                     if (firstPoint != null && !this.hitBody) {
                        this.hitBody = true;
                        this.broadcast(false, firstPoint);
                     }
                  }
               }

               if (through >= hitEnd) {
                  this.finishedWindow = true;
                  int blowx = this.start.runAttack() ? 0 : strike;
                  boolean standingx = !this.start.runAttack();
                  if (!this.pathSent) {
                     this.pathSent = true;
                     CombatSwings.greatswordPath(this.player, this.start.bodyYaw(now), blowx);
                  }

                  if (!this.hitLiving || this.flanked != null && !this.hitFlanked) {
                     CloverAstaKit.onSwordMiss(this.player, blowx, this.stringId, standingx && !this.hitLiving, this.build, this.flanked);
                  }

                  this.checkedFloor = this.hitBody || cues.ground() == null;
               }
            }

            if (this.finishedWindow && !this.hitBody && cues.ground() != null && !this.checkedFloor && frame >= cues.ground().frame()) {
               this.checkedFloor = true;
               Vec3 point = GreatswordContacts.floorAt(this.player, this.start, cues.ground().frame(), this.travel::feetAt);
               if (point != null) {
                  this.broadcast(true, point);
               }
            }
         }
      }

      private void resolveOneHit(Entity entity, int blow, boolean standing) {
         if (entity instanceof DrillProp prop) {
            if (QuestTargets.onSwordContact(this.player, prop)) {
               CloverComboService.confirmedContact(this.player, prop);
            }
         } else if (entity instanceof LivingEntity victim) {
            boolean isFlanked = this.flanked != null && victim.getUUID().equals(this.flanked.target());
            int marksBefore = CloverDemonSlayerRpg.fractures(this.player, victim);
            CloverDemonSlayerRpg.beginSwingContact();
            boolean reachUsed = this.reachOnly.contains(victim);
            CloverAstaKit.peekSwordHit(this.player, victim, blow, this.stringId, standing, standing, this.build, this.flanked);

            boolean landed;
            try {
               landed = CombatSwings.greatsword(this.player, victim, blow, this.start.strained(), isFlanked);
            } finally {
               CloverAstaKit.clearCurrentSwordPlan();
            }

            boolean unblocked = CloverDemonSlayerRpg.consumeSwingGainAttempted();
            boolean marked = CloverDemonSlayerRpg.consumeSwingGainApplied();
            boolean blocked = landed && !unblocked;
            if (landed) {
               this.hitLiving = true;
               if (isFlanked) {
                  this.hitFlanked = true;
               }
            }

            CloverAstaKit.SwordHitPlan committed = CloverAstaKit.commitSwordHit(
               this.player, victim, blow, this.stringId, standing, standing, landed, blocked, marked, marksBefore, reachUsed, this.build, this.flanked
            );
            if (marked && committed.fractureExtraTicks() > 0) {
               CloverDemonSlayerRpg.extend(this.player, victim, committed.fractureExtraTicks());
            }
         }
      }

      private void broadcast(boolean ground, Vec3 point) {
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(
            this.player,
            new GreatswordContactPayload(this.player.getId(), this.start.strikeTick(), this.start.strike(), ground, point, this.start.strained()),
            new CustomPacketPayload[0]
         );
      }
   }

   public record Stance(boolean combat, long tick, boolean animate) {
      public static final CloverUnrealSword.Stance NORMAL = new CloverUnrealSword.Stance(false, -1L, false);
      public static final StreamCodec<ByteBuf, CloverUnrealSword.Stance> CODEC = StreamCodec.of(
         (buf, value) -> buf.writeBoolean(value.combat).writeLong(value.tick).writeBoolean(value.animate),
         buf -> new CloverUnrealSword.Stance(buf.readBoolean(), buf.readLong(), buf.readBoolean())
      );
   }

   public record Start(
      long tick,
      float yaw,
      double x,
      double z,
      int strike,
      long strikeTick,
      boolean queued,
      int previousStrike,
      float previousAgeTicks,
      float previousYaw,
      float queuedYaw,
      int equipmentEpoch,
      boolean released,
      boolean strained,
      boolean queuedStrained,
      int targetId,
      int queuedTargetId
   ) {
      public static final CloverUnrealSword.Start NONE = new CloverUnrealSword.Start(-1L, 0.0F, 0.0, 0.0, -1, -1L, false, -1, 0, 0.0F, 0.0F, 0);
      public static final StreamCodec<ByteBuf, CloverUnrealSword.Start> CODEC = StreamCodec.of(
         (buf, value) -> buf.writeLong(value.tick)
            .writeFloat(value.yaw)
            .writeDouble(value.x)
            .writeDouble(value.z)
            .writeByte(value.strike)
            .writeLong(value.strikeTick)
            .writeBoolean(value.queued)
            .writeByte(value.previousStrike)
            .writeFloat(value.previousAgeTicks)
            .writeFloat(value.previousYaw)
            .writeFloat(value.queuedYaw)
            .writeInt(value.equipmentEpoch)
            .writeBoolean(value.released)
            .writeBoolean(value.strained)
            .writeBoolean(value.queuedStrained)
            .writeInt(value.targetId)
            .writeInt(value.queuedTargetId),
         buf -> new CloverUnrealSword.Start(
            buf.readLong(),
            buf.readFloat(),
            buf.readDouble(),
            buf.readDouble(),
            buf.readByte(),
            buf.readLong(),
            buf.readBoolean(),
            buf.readByte(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readFloat(),
            buf.readInt(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readBoolean(),
            buf.readInt(),
            buf.readInt()
         )
      );

      public Start(
         long tick,
         float yaw,
         double x,
         double z,
         int strike,
         long strikeTick,
         boolean queued,
         int previousStrike,
         float previousAgeTicks,
         float previousYaw,
         float queuedYaw,
         int equipmentEpoch,
         boolean released,
         boolean strained,
         boolean queuedStrained
      ) {
         this(
            tick,
            yaw,
            x,
            z,
            strike,
            strikeTick,
            queued,
            previousStrike,
            previousAgeTicks,
            previousYaw,
            queuedYaw,
            equipmentEpoch,
            released,
            strained,
            queuedStrained,
            -1,
            -1
         );
      }

      public Start(
         long tick,
         float yaw,
         double x,
         double z,
         int strike,
         long strikeTick,
         boolean queued,
         int previousStrike,
         int previousAgeTicks,
         float previousYaw,
         float queuedYaw,
         int equipmentEpoch,
         boolean released
      ) {
         this(
            tick,
            yaw,
            x,
            z,
            strike,
            strikeTick,
            queued,
            previousStrike,
            previousAgeTicks,
            previousYaw,
            queuedYaw,
            equipmentEpoch,
            released,
            false,
            false,
            -1,
            -1
         );
      }

      public Start(
         long tick,
         float yaw,
         double x,
         double z,
         int strike,
         long strikeTick,
         boolean queued,
         int previousStrike,
         int previousAgeTicks,
         float previousYaw,
         float queuedYaw,
         int equipmentEpoch
      ) {
         this(tick, yaw, x, z, strike, strikeTick, queued, previousStrike, previousAgeTicks, previousYaw, queuedYaw, equipmentEpoch, false);
      }

      public static CloverUnrealSword.Start first(long time, float yaw, double x, double z, int equipmentEpoch) {
         return new CloverUnrealSword.Start(time, yaw, x, z, 0, time, false, -1, 0, yaw, yaw, equipmentEpoch);
      }

      public static CloverUnrealSword.Start runningStrike(long time, float yaw, double x, double z, int equipmentEpoch) {
         return new CloverUnrealSword.Start(time, yaw, x, z, ComboOneChain.COUNT, time, false, -1, 0, yaw, yaw, equipmentEpoch);
      }

      public double sourceAge(double gameTick) {
         double age = (gameTick - this.strikeTick) * this.rate();
         return this.queued ? Math.min(age, (double)ComboOneChain.chainTicks(this.strike)) : age;
      }

      public double rate() {
         return this.runAttack() ? 1.0 : CloverDemonSlayerRules.rate(this.strained);
      }

      private int realTicks(double sourceTicks) {
         return (int)Math.ceil(sourceTicks / this.rate() - 1.0E-9);
      }

      public CloverUnrealSword.Start strokeAt(double gameTick) {
         return this.queued && gameTick >= this.handoffTick() ? this.bufferedAt(0.0, 0.0) : this;
      }

      public CloverUnrealSword.Start atStrain(boolean active) {
         return new CloverUnrealSword.Start(
            this.tick,
            this.yaw,
            this.x,
            this.z,
            this.strike,
            this.strikeTick,
            this.queued,
            this.previousStrike,
            this.previousAgeTicks,
            this.previousYaw,
            this.queuedYaw,
            this.equipmentEpoch,
            this.released,
            active,
            this.queuedStrained,
            this.targetId,
            this.queuedTargetId
         );
      }

      public CloverUnrealSword.Start aimed(float heading, int target) {
         return new CloverUnrealSword.Start(
            this.tick,
            heading,
            this.x,
            this.z,
            this.strike,
            this.strikeTick,
            this.queued,
            this.previousStrike,
            this.previousAgeTicks,
            this.previousYaw,
            this.queuedYaw,
            this.equipmentEpoch,
            this.released,
            this.strained,
            this.queuedStrained,
            target,
            this.queuedTargetId
         );
      }

      public boolean runAttack() {
         return this.strike == ComboOneChain.COUNT;
      }

      public boolean playingRunAttack(double now) {
         return this.runAttack() && now < this.strikeTick + this.durationTicks();
      }

      public long runCancelTick() {
         return this.strikeTick + this.realTicks(12.0);
      }

      public boolean runAttackBlocksPress(double now) {
         return this.playingRunAttack(now) && now < this.runCancelTick();
      }

      public boolean feetLocked(double now) {
         if (this.strike < 0) {
            return false;
         } else {
            return this.queued && now >= this.handoffTick()
               ? this.bufferedAt(0.0, 0.0).feetLocked(now)
               : !this.released && (this.queued || this.sourceAge(now) < (this.runAttack() ? 9 : ComboOneChain.releaseTick(this.strike)));
         }
      }

      public CloverUnrealSword.Start release() {
         return new CloverUnrealSword.Start(
            this.tick,
            this.yaw,
            this.x,
            this.z,
            this.strike,
            this.strikeTick,
            this.queued,
            this.previousStrike,
            this.previousAgeTicks,
            this.previousYaw,
            this.queuedYaw,
            this.equipmentEpoch,
            true,
            this.strained,
            this.queuedStrained,
            this.targetId,
            this.queuedTargetId
         );
      }

      public int durationTicks() {
         return this.realTicks(
            this.runAttack() ? GreatswordTravel.duration("ue_great_sword_s2_run_attack_02") * 20.0 : ComboOneChain.durationFrames(this.strike) / 3.0
         );
      }

      public CloverUnrealSword.Start forEquipment(int activeEpoch) {
         return this.equipmentEpoch == activeEpoch ? this : NONE;
      }

      public long handoffTick() {
         return this.strikeTick + (this.runAttack() ? this.durationTicks() : this.realTicks(ComboOneChain.chainTicks(this.strike)));
      }

      public boolean bufferOccupied(long now) {
         return this.queued && now < this.handoffTick();
      }

      public int previousTargetForPress(long now) {
         if (this.strike < 0 || this.runAttack() || now < this.strikeTick) {
            return -1;
         } else if (this.queued) {
            return this.bufferOccupied(now) ? -1 : this.bufferedAt(this.x, this.z).previousTargetForPress(now);
         } else {
            double age = this.sourceAge(now);
            return !(age < ComboOneChain.chainTicks(this.strike))
                  && (ComboOneChain.next(this.strike) == 0 || !CloverUnrealSword.canContinueStanding(this.strike, age))
               ? -1
               : this.targetId;
         }
      }

      public boolean sameStroke(CloverUnrealSword.Start other) {
         return this.strikeTick == other.strikeTick
            && this.strike == other.strike
            && this.tick == other.tick
            && this.equipmentEpoch == other.equipmentEpoch
            && this.strained == other.strained;
      }

      public CloverUnrealSword.Start buffer(float nextYaw) {
         return this.buffer(nextYaw, this.strained);
      }

      public CloverUnrealSword.Start buffer(float nextYaw, boolean nextStrained) {
         return this.buffer(nextYaw, nextStrained, -1);
      }

      public CloverUnrealSword.Start buffer(float nextYaw, boolean nextStrained, int nextTarget) {
         return !this.queued && !this.runAttack()
            ? new CloverUnrealSword.Start(
               this.tick,
               this.yaw,
               this.x,
               this.z,
               this.strike,
               this.strikeTick,
               true,
               this.previousStrike,
               this.previousAgeTicks,
               this.previousYaw,
               nextYaw,
               this.equipmentEpoch,
               this.released,
               this.strained,
               nextStrained,
               this.targetId,
               nextTarget
            )
            : this;
      }

      public CloverUnrealSword.Start nextAt(double x, double z, long time, int nextStrike, boolean blend, float nextYaw) {
         int previous = blend && !this.released ? this.strike : -1;
         float previousAge = blend ? (float)Math.min(this.sourceAge(time), (double)ComboOneChain.durationTicks(this.strike)) : 0.0F;
         return new CloverUnrealSword.Start(
            nextStrike == 0 ? time : this.tick,
            nextYaw,
            x,
            z,
            nextStrike,
            time,
            false,
            previous,
            previousAge,
            this.strikeFacing(),
            nextYaw,
            this.equipmentEpoch,
            false,
            false,
            false,
            -1,
            -1
         );
      }

      public CloverUnrealSword.Start bufferedAt(double x, double z) {
         int next = ComboOneChain.next(this.strike);
         return this.nextAt(x, z, this.handoffTick(), next, next == 0, this.queuedYaw).atStrain(this.queuedStrained).aimed(this.queuedYaw, this.queuedTargetId);
      }

      public CloverUnrealSword.Start bufferedAt(Player player) {
         CloverUnrealSword.Start next = this.bufferedAt(player.getX(), player.getZ());
         int queuedId = CloverMeleeFocus.bufferedTarget(player, true, this.strikeTick, this.queuedTargetId);
         Entity target = CloverMeleeTarget.continueTarget(player, queuedId, true);
         return target == null ? next.aimed(this.queuedYaw, -1) : next.aimed(CloverMeleeTarget.yaw(player, target, this.queuedYaw), target.getId());
      }

      public float aimYaw(double gameTick) {
         return this.queued && gameTick >= this.handoffTick() ? this.queuedYaw : this.yaw;
      }

      public float bodyYaw(double gameTick) {
         if (this.strike < 0 || this.runAttack()) {
            return this.yaw;
         } else {
            return this.queued && gameTick >= this.handoffTick()
               ? this.bufferedAt(0.0, 0.0).bodyYaw(gameTick)
               : windupYaw(this.strike, this.sourceAge(gameTick), this.previousYaw, this.strikeFacing());
         }
      }

      private float strikeFacing() {
         return this.yaw;
      }

      private static float windupYaw(int strike, double ageTicks, float from, float to) {
         double contactFrames = ComboOneChain.contactFrame(strike) - ComboOneChain.startFrame(strike);
         double u = Math.clamp(ageTicks * 3.0 / contactFrames, 0.0, 1.0);
         return u == 1.0 ? to : Mth.wrapDegrees(from + Mth.wrapDegrees(to - from) * (float)(u * u * (3.0 - 2.0 * u)));
      }

      @Nullable
      public ComboOneChain.Phase phase(double gameTick) {
         if (this.strike < 0 || this.runAttack()) {
            return null;
         } else if (this.queued && gameTick >= this.handoffTick()) {
            return this.bufferedAt(0.0, 0.0).phase(gameTick);
         } else if (gameTick >= this.strikeTick + this.durationTicks()) {
            return null;
         } else {
            double elapsed = this.sourceAge(gameTick);
            return ComboOneChain.phaseAt(this.strike, elapsed / 20.0, this.previousStrike, this.previousAgeTicks / 20.0);
         }
      }
   }

   public static final class Travel {
      private final Player player;
      private final CloverUnrealSword.Start start;
      private final Vector3f previous = new Vector3f();
      private final Vector3f next = new Vector3f();
      private final double cos;
      private final double sin;
      private final double scale;
      private final CloverMeleeApproach approach;
      private final Vec3[] contactFeet;
      private final int firstHitFrame;
      private final int hitFrame;
      private final int floorFrame;
      private double sourceFrame;
      private int reached;

      public Travel(Player player, CloverUnrealSword.Start start) {
         this.player = player;
         this.start = start;
         this.approach = new CloverMeleeApproach(start.targetId(), true, start.strike(), start.yaw(), start.strikeTick(), start.rate());
         GreatswordCues.Cut cues = GreatswordCues.strike(start.strike());
         int[] window = GreatswordContacts.cutWindow(start.strike());
         this.firstHitFrame = window[0];
         this.hitFrame = window[1];
         this.floorFrame = cues.ground() == null ? -3 : cues.ground().frame();
         this.contactFeet = new Vec3[this.hitFrame - this.firstHitFrame + 1 + (this.floorFrame >= 0 ? 3 : 0)];
         double yaw = Math.toRadians(start.yaw());
         this.cos = Math.cos(yaw);
         this.sin = Math.sin(yaw);
         this.scale = 0.9375 * player.getScale();
      }

      public void advance(long gameTick) {
         this.advance(gameTick, Double.POSITIVE_INFINITY);
      }

      public void advanceToHandoff() {
         this.advance(this.start.handoffTick(), ComboOneChain.chainTicks(this.start.strike()));
      }

      private void advance(long gameTick, double lastSourceTick) {
         long goal = Math.min((long)this.start.durationTicks(), gameTick - this.start.strikeTick());

         while (this.reached < goal) {
            double endFrame = Math.min(++this.reached * this.start.rate(), lastSourceTick) * 3.0;

            while (this.sourceFrame < endFrame) {
               this.sourceFrame = Math.min(Math.floor(this.sourceFrame) + 1.0, endFrame);
               double seconds = this.sourceFrame / 60.0;
               if (this.start.runAttack()) {
                  GreatswordTravel.at("ue_great_sword_s2_run_attack_02", seconds, this.next).mul(0.0625F);
               } else {
                  ComboOneMotion.strikeTravel(this.start.strike(), seconds, this.next);
               }

               double dx = (this.next.x - this.previous.x) * this.scale;
               double dz = (this.next.z - this.previous.z) * this.scale;
               this.player.setDeltaMovement(0.0, this.player.getDeltaMovement().y(), 0.0);
               this.player
                  .move(
                     MoverType.SELF,
                     this.approach.step(this.player, new Vec3(-this.cos * dx + this.sin * dz, 0.0, -this.sin * dx - this.cos * dz), this.sourceFrame)
                  );
               this.previous.set(this.next);
               if (this.sourceFrame == (int)this.sourceFrame) {
                  int frame = GreatswordCues.firstFrame(this.start.strike()) + (int)this.sourceFrame;
                  if (frame >= this.firstHitFrame && frame <= this.hitFrame) {
                     this.contactFeet[frame - this.firstHitFrame] = this.player.position();
                  }

                  if (frame >= this.floorFrame - 2 && frame <= this.floorFrame) {
                     this.contactFeet[this.contactFeet.length - 1 + frame - this.floorFrame] = this.player.position();
                  }
               }
            }
         }
      }

      Vec3 feetAt(int frame) {
         int idx = frame >= this.firstHitFrame && frame <= this.hitFrame
            ? frame - this.firstHitFrame
            : Math.clamp((long)(this.contactFeet.length - 1 + frame - this.floorFrame), 0, this.contactFeet.length - 1);
         Vec3 stored = this.contactFeet[idx];
         return stored != null ? stored : this.player.position();
      }
   }
}
