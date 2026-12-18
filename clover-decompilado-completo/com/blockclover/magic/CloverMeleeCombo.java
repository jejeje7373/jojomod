package com.blockclover.magic;

import com.blockclover.aim.CloverMeleeFocus;
import com.blockclover.combat.CloverHeathCombat;
import com.blockclover.combat.CloverLotusCombat;
import com.blockclover.combat.CloverLuckCombat;
import com.blockclover.combat.CloverMagnaCombat;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.CloverRevchiCombat;
import com.blockclover.combat.CombatSwings;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.combat.MeleeComboSounds;
import com.blockclover.combat.MeleeContactRules;
import com.blockclover.combat.MeleeContactShape;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.relic.spell.FallingBellSpell;
import com.blockclover.skill.CloverSkills;
import com.blockclover.stats.HealthCombatActivity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

public final class CloverMeleeCombo {
   private static final Map<UUID, CloverMeleeCombo.Run> ACTIVE = new HashMap<>();

   private CloverMeleeCombo() {
   }

   public static MeleeComboChain.State state(Player player) {
      MeleeComboChain.State state = (MeleeComboChain.State)player.getExistingDataOrNull(CloverAttachments.MELEE_COMBO);
      return state == null ? MeleeComboChain.State.NONE : state;
   }

   public static boolean controlsTravel(ServerPlayer player) {
      CloverMeleeCombo.Run run = ACTIVE.get(player.getUUID());
      return run != null && !run.state.released();
   }

   public static void requestMovement(ServerPlayer p, long startFrame, int step) {
      CloverMeleeCombo.Run run = ACTIVE.get(p.getUUID());
      if (run != null
         && run.slot == p.getInventory().getSelectedSlot()
         && run.state.startFrame() == startFrame
         && run.state.step() == step
         && !run.state.released()
         && !run.state.queued()) {
         run.moveRequested = true;
      }
   }

   public static boolean bookBattle(Player player) {
      return Boolean.TRUE.equals(player.getExistingDataOrNull(CloverAttachments.BOOK_BATTLE)) && CloverPlayerGrimoire.equipped(player) != null;
   }

   public static void bookBattle(ServerPlayer player, boolean requested) {
      boolean active = requested && player.isAlive() && !player.isSpectator() && hasBattleBook(player);
      if (active != Boolean.TRUE.equals(player.getExistingDataOrNull(CloverAttachments.BOOK_BATTLE))) {
         if (active) {
            player.setData(CloverAttachments.BOOK_BATTLE, true);
         } else {
            player.removeData(CloverAttachments.BOOK_BATTLE);
         }
      }
   }

   private static boolean hasBattleBook(Player player) {
      CloverGrimoires.Book equipped = CloverPlayerGrimoire.equipped(player);
      if (equipped == null || equipped.moves().isEmpty() && equipped.mode() == null) {
         Inventory inventory = player.getInventory();

         for (int i = 0; i < 9; i++) {
            if (inventory.getItem(i).getItem() instanceof CloverGrimoireItem item && (!item.book().moves().isEmpty() || item.book().mode() != null)) {
               return true;
            }
         }

         return false;
      } else {
         return true;
      }
   }

   public static boolean supported(Player p) {
      boolean freeHands = CloverComboService.fists(p) && p.getOffhandItem().isEmpty() || bookBattle(p);
      return freeHands
         && !p.isPassenger()
         && !p.isSpectator()
         && p.isAlive()
         && !p.isSleeping()
         && !p.isUsingItem()
         && !p.isShiftKeyDown()
         && !p.getAbilities().flying
         && !p.isInWater()
         && !p.isInLava()
         && !p.isSwimming()
         && !p.isVisuallyCrawling()
         && !p.isFallFlying()
         && !p.onClimbable()
         && !p.isAutoSpinAttack();
   }

   static void register() {
      MeleeComboSounds.preload();
      NeoForge.EVENT_BUS.addListener(event -> {
         for (CloverMeleeCombo.Run run : List.copyOf(ACTIVE.values())) {
            ServerPlayer player = run.player;
            if (canUseFistCombo(player) && player.getInventory().getSelectedSlot() == run.slot) {
               long now = player.level().getGameTime() * 3L;
               run.advance(now);
               if (ACTIVE.get(player.getUUID()) == run) {
                  if (!run.state.released()) {
                     player.connection.resetPosition();
                  }

                  if (now >= run.state.endFrame()) {
                     stop(player);
                  }
               }
            } else {
               stop(player);
            }
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getEntity() instanceof ServerPlayer p && ACTIVE.remove(p.getUUID()) != null) {
            p.removeData(CloverAttachments.MELEE_COMBO);
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> ACTIVE.clear());
   }

   public static boolean canUseFistCombo(ServerPlayer p) {
      return supported(p)
         && !p.isRemoved()
         && CloverComboService.mayFight(p)
         && !FallingBellSpell.isStaggered(p)
         && !CloverMarsCombat.busy(p)
         && !CloverHeathCombat.busy(p)
         && !CloverLuckCombat.busy(p)
         && !CloverLuckCombat.handlesMelee(p)
         && !CloverMagnaCombat.dashBusy(p)
         && (!CloverSkills.enabled() || !CloverRevchiCombat.busy(p))
         && !CloverAstaKit.busy(p)
         && !CloverModeService.active(p.getUUID())
         && CloverCastService.meleeFree(p);
   }

   public static boolean press(ServerPlayer p, float aim) {
      return press(p, aim, -1);
   }

   public static boolean press(ServerPlayer p, float aim, int requestedId) {
      if (Float.isFinite(aim)
         && supported(p)
         && !p.isRemoved()
         && CloverComboService.mayFight(p)
         && !FallingBellSpell.isStaggered(p)
         && CloverLuckCombat.handlesMelee(p)) {
         stop(p);
         return CloverLuckCombat.melee(p, aim, requestedId);
      } else if (Float.isFinite(aim) && canUseFistCombo(p)) {
         float yaw = Mth.wrapDegrees(aim);
         long frame = p.level().getGameTime() * 3L;
         CloverMeleeCombo.Run run = ACTIVE.get(p.getUUID());
         if (run != null && run.slot != p.getInventory().getSelectedSlot()) {
            stop(p);
            run = null;
         }

         if (run != null) {
            run.advance(frame);
            if (ACTIVE.get(p.getUUID()) == run && canUseFistCombo(p)) {
               MeleeComboChain.State current = run.state;
               int prev = CloverMeleeFocus.previousTarget(
                  p, false, p.level().getGameTime(), current.startTick(), current.startFrame(), current.previousTargetForPress(frame)
               );
               if (frame < current.handoffFrame()) {
                  if (current.queued()) {
                     return false;
                  }

                  Entity target = CloverMeleeTarget.select(p, yaw, requestedId, prev, false);
                  run.state = current.buffer(yaw, target == null ? -1 : target.getId());
                  p.setData(CloverAttachments.MELEE_COMBO, run.state);
               } else {
                  int next = current.canContinue(frame) ? current.step() + 1 : 0;
                  Entity target = CloverMeleeTarget.select(p, yaw, requestedId, prev, false);
                  if (target != null) {
                     yaw = CloverMeleeTarget.yaw(p, target, yaw);
                  }

                  run.begin(current.advance(next, frame, p.getX(), p.getZ(), yaw, target == null ? -1 : target.getId()));
               }

               return true;
            } else {
               return false;
            }
         } else if (CloverComboService.committed(p)) {
            return false;
         } else {
            CloverComboService.stop(p);
            int prev = CloverMeleeFocus.previousTarget(p, false, p.level().getGameTime(), -1L, Long.MIN_VALUE, -1);
            Entity target = CloverMeleeTarget.select(p, yaw, requestedId, prev, false);
            if (target != null) {
               yaw = CloverMeleeTarget.yaw(p, target, yaw);
            }

            ACTIVE.put(
               p.getUUID(), new CloverMeleeCombo.Run(p, MeleeComboChain.State.first(frame, yaw, p.getX(), p.getZ(), target == null ? -1 : target.getId()))
            );
            return true;
         }
      } else {
         return false;
      }
   }

   public static boolean stop(ServerPlayer p) {
      CloverMeleeCombo.Run run = ACTIVE.remove(p.getUUID());
      if (run == null) {
         return false;
      } else {
         p.removeData(CloverAttachments.MELEE_COMBO);
         if (!run.state.released()) {
            CloverUnrealSword.syncTravelEndpoint(p);
         }

         return true;
      }
   }

   public static MeleeComboChain.State buffered(Player player, MeleeComboChain.State state) {
      int queuedId = CloverMeleeFocus.bufferedTarget(player, false, state.startFrame(), state.queuedTargetId());
      Entity target = CloverMeleeTarget.continueTarget(player, queuedId, false);
      float aim = target == null ? state.queuedYaw() : CloverMeleeTarget.yaw(player, target, state.queuedYaw());
      return state.advance((state.step() + 1) % 5, state.handoffFrame(), player.getX(), player.getZ(), aim, target == null ? -1 : target.getId());
   }

   private static final class Run {
      final ServerPlayer player;
      final int slot;
      final ArrayList<ArrayList<MeleeContactShape.Box>> sweep = new ArrayList<>();
      final ArrayList<ArrayList<LivingEntity>> pending = new ArrayList<>();
      final ArrayList<HashSet<Integer>> struck = new ArrayList<>();
      boolean heard;
      boolean hitLiving;
      Vec3 leadPoint;
      MeleeComboChain.State state;
      CloverMeleeCombo.Travel travel;
      int reached;
      boolean moveRequested;

      Run(ServerPlayer p, MeleeComboChain.State first) {
         this.player = p;
         this.slot = p.getInventory().getSelectedSlot();
         this.begin(first);
      }

      void begin(MeleeComboChain.State next) {
         if (next.targetId() >= 0) {
            HealthCombatActivity.attacked(this.player, this.player.level().getEntity(next.targetId()));
         }

         CloverLotusCombat.swing(this.player);
         this.state = next;
         this.reached = 0;
         this.moveRequested = false;
         this.sweep.clear();
         this.pending.clear();
         this.struck.clear();

         for (int i = 0; i < MeleeComboChain.contacts(next.step()).size(); i++) {
            this.sweep.add(new ArrayList<>());
            this.pending.add(new ArrayList<>());
            this.struck.add(new HashSet<>());
         }

         this.heard = false;
         this.hitLiving = false;
         this.leadPoint = null;
         this.travel = new CloverMeleeCombo.Travel(this.player, next);
         this.player.setDeltaMovement(0.0, this.player.getDeltaMovement().y(), 0.0);
         this.player.setData(CloverAttachments.MELEE_COMBO, next);
         if (MeleeComboSounds.swingTick(next.step()) == 0) {
            MeleeComboSounds.swing(this.player, next.step());
         }

         CloverComboService.fireMeleeSwing(this.player, "basic_brawl", next.step(), 5, this.player.position(), this.player.level().getGameTime());
      }

      void advance(long frame) {
         if (this.state.queued() && frame >= this.state.handoffFrame()) {
            if (!this.state.released()) {
               this.sample(MeleeComboChain.chainFrames(this.state.step()));
            }

            if (CloverMeleeCombo.ACTIVE.get(this.player.getUUID()) != this || !CloverMeleeCombo.canUseFistCombo(this.player)) {
               return;
            }

            this.begin(CloverMeleeCombo.buffered(this.player, this.state));
         }

         if (!this.state.released()) {
            this.sample(Math.clamp((long)MeleeComboChain.takeFrames(frame - this.state.startFrame()), 0, MeleeComboChain.durationFrames(this.state.step())));
            if (this.moveRequested && CloverMeleeCombo.ACTIVE.get(this.player.getUUID()) == this && !this.state.feetLocked(frame / 3.0)) {
               this.state = this.state.release();
               this.player.setData(CloverAttachments.MELEE_COMBO, this.state);
               CloverUnrealSword.syncTravelEndpoint(this.player);
            }
         }
      }

      void sample(int target) {
         int step = this.state.step();
         List<MeleeContactRules.Contact> contacts = MeleeComboChain.contacts(step);

         while (this.reached < target) {
            int f = ++this.reached;
            Vec3 feet = this.player.position();
            this.travel.advance(f);
            if (f == MeleeComboSounds.swingTick(step) * 3) {
               MeleeComboSounds.swing(this.player, step);
            }

            for (int i = 0; i < contacts.size(); i++) {
               MeleeContactRules.Contact blow = contacts.get(i);
               if (MeleeContactRules.inSwing(f, contacts, i)) {
                  ArrayList<MeleeContactShape.Box> limb = new ArrayList<>(2);

                  for (double part : new double[]{0.5, 1.0}) {
                     double t = f - 1 + part;
                     limb.add(
                        MeleeContactShape.at(
                           step,
                           blow.limb(),
                           t / 60.0,
                           feet.lerp(this.player.position(), part),
                           this.state.bodyYaw((this.state.startFrame() + t / MeleeComboChain.playerRate()) / 3.0),
                           this.player.getScale()
                        )
                     );
                  }

                  ArrayList<LivingEntity> waiting = this.pending.get(i);

                  for (LivingEntity victim : CombatSwings.meleeTouched(this.player, step, limb)) {
                     if (!this.struck.get(i).contains(victim.getId()) && !waiting.contains(victim)) {
                        waiting.add(victim);
                     }
                  }

                  this.sweep.get(i).addAll(limb);
                  boolean apex = f == blow.frame();
                  if (MeleeContactRules.resolves(f, contacts, i) && (apex && blow.main() || !waiting.isEmpty())) {
                     boolean hadWaiting = !waiting.isEmpty();

                     for (LivingEntity victimx : waiting) {
                        this.struck.get(i).add(victimx.getId());
                     }

                     Vec3 point = CombatSwings.meleeLand(
                        this.player,
                        step,
                        this.state.yaw(),
                        List.copyOf(waiting),
                        this.sweep.get(i),
                        apex && blow.main(),
                        MeleeContactRules.share(contacts),
                        blow.main()
                     );
                     waiting.clear();
                     if (hadWaiting && point != null) {
                        this.hitLiving = true;
                     }

                     if (point != null && !blow.main()) {
                        this.leadPoint = point;
                     }

                     if (blow.main() && apex && point == null) {
                        point = this.leadPoint;
                     }

                     if (blow.main() && point != null && !this.heard) {
                        MeleeComboSounds.hit(this.player, step, point);
                        this.heard = true;
                     }

                     if (blow.main() && apex && !this.hitLiving) {
                        CloverComboService.fireMeleeMiss(this.player, "basic_brawl", step, 5, this.player.position(), this.player.level().getGameTime());
                     }

                     if (!CloverMeleeCombo.canUseFistCombo(this.player)) {
                        return;
                     }
                  }
               }
            }
         }
      }
   }

   public static final class Travel {
      private final Player player;
      private final MeleeComboChain.State state;
      private final CloverMeleeApproach approach;
      private final Vector3f previous = new Vector3f();
      private final Vector3f next = new Vector3f();
      private int reached;

      public Travel(Player player, MeleeComboChain.State state) {
         this.player = player;
         this.state = state;
         this.approach = new CloverMeleeApproach(state.targetId(), false, state.step(), state.strikeFacing());
         ComboOneMotion.locomotionTravel(MeleeComboChain.clip(state.step()), 0.0, this.previous);
      }

      public void advance(int target) {
         double yaw = Math.toRadians(this.state.strikeFacing());
         double c = Math.cos(yaw);
         double s = Math.sin(yaw);
         double scale = 0.9375 * this.player.getScale() / 16.0;

         while (this.reached < Math.min(target, MeleeComboChain.durationFrames(this.state.step()))) {
            ComboOneMotion.locomotionTravel(MeleeComboChain.clip(this.state.step()), ++this.reached / 60.0, this.next);
            double dx = (this.next.x - this.previous.x) * scale;
            double dz = (this.next.z - this.previous.z) * scale;
            this.player.setDeltaMovement(0.0, this.player.getDeltaMovement().y(), 0.0);
            this.player.move(MoverType.SELF, this.approach.step(this.player, new Vec3(-c * dx + s * dz, 0.0, -s * dx - c * dz), this.reached));
            this.previous.set(this.next);
         }
      }
   }
}
