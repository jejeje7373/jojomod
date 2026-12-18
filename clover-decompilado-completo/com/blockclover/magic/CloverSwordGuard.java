package com.blockclover.magic;

import com.blockclover.combat.CloverTaskLock;
import com.blockclover.combat.SwordInputRules;
import com.blockclover.registry.CloverAttachments;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import org.jspecify.annotations.Nullable;

public final class CloverSwordGuard {
   public static final int HOLD_TICKS = CloverAntiMagicRules.inputHoldTicks();
   public static final int TAP_TICKS = SwordInputRules.tapBlockTicks(CloverAntiMagicRules.bracedFrame(), CloverAntiMagicRules.windowTicks());
   private static final Map<UUID, CloverSwordGuard.Session> ACTIVE = new HashMap<>();
   private static long lastPossibleReturn = Long.MIN_VALUE;

   private CloverSwordGuard() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(CloverSwordGuard::tick);
      NeoForge.EVENT_BUS.addListener(event -> {
         if (event.getEntity() instanceof ServerPlayer player && ACTIVE.remove(player.getUUID()) != null) {
            clear(player);
         }
      });
      NeoForge.EVENT_BUS.addListener(event -> {
         ACTIVE.clear();
         lastPossibleReturn = Long.MIN_VALUE;
      });
   }

   public static CloverSwordGuard.State state(Player player) {
      CloverSwordGuard.State value = (CloverSwordGuard.State)player.getExistingDataOrNull(CloverAttachments.TEST_SWORD_GUARD);
      return value != null && value != CloverSwordGuard.State.NONE && CloverUnrealSword.held(player) ? value : CloverSwordGuard.State.NONE;
   }

   public static boolean blocksAttack(Player player) {
      return switch (state(player).at(player.level().getGameTime())) {
         case RAISE, HOLD, HIT, BREAK -> true;
         default -> false;
      };
   }

   private static boolean grounded(ServerPlayer player) {
      if (player.onGround()) {
         return true;
      } else {
         AABB feet = player.getBoundingBox();
         AABB soles = new AABB(feet.minX + 0.001, feet.minY - 0.025, feet.minZ + 0.001, feet.maxX - 0.001, feet.minY + 0.001, feet.maxZ - 0.001);
         return player.getDeltaMovement().y() <= 0.025
            && player.getDeltaMovement().y() > -0.1
            && player.level().getBlockCollisions(player, soles).iterator().hasNext();
      }
   }

   private static boolean eligible(ServerPlayer p) {
      return grounded(p)
         && !p.isPassenger()
         && !p.isSleeping()
         && !p.isInWater()
         && !p.isShiftKeyDown()
         && !p.getAbilities().flying
         && !p.isFallFlying()
         && CloverComboService.mayFight(p)
         && CloverUnrealSword.start(p).strike() < 0
         && CloverComboService.running(p) == null
         && CloverCastService.casting(p) == null
         && !CloverAstaKit.busy(p);
   }

   public static void input(ServerPlayer player, boolean down, int slot, int epoch) {
      if (CloverUnrealSword.held(player)
         && player.isAlive()
         && !player.isSpectator()
         && !CloverTaskLock.active(player)
         && player.getInventory().getSelectedSlot() == slot) {
         CloverSwordGuard.Session session = ACTIVE.get(player.getUUID());
         long now = player.level().getGameTime();
         if (down) {
            if (session != null && session.slot == slot && (session.epoch != epoch || session.held)) {
               return;
            }

            if (session == null || session.slot != slot) {
               clear(player);
               session = new CloverSwordGuard.Session(player, slot, epoch);
               ACTIVE.put(player.getUUID(), session);
            }

            CloverSwordGuard.Mode mode = state(player).at(now);
            session.held = true;
            session.pressed = now;
            session.endAt = -1L;
            session.handled = mode != CloverSwordGuard.Mode.NONE && mode != CloverSwordGuard.Mode.END;
            raiseIfDue(session, now);
         } else if (session != null && session.held && session.slot == slot && session.epoch == epoch) {
            raiseIfDue(session, now);
            session.held = false;
            if (raisedNow(player, now)) {
               long due = session.raised + TAP_TICKS;
               if (now < due) {
                  session.endAt = due;
               } else {
                  set(session, CloverSwordGuard.Mode.END, now);
               }
            } else if (!session.handled) {
               session.endAt = now + TAP_TICKS;
            }
         }
      }
   }

   private static boolean raisedNow(ServerPlayer player, long now) {
      return switch (state(player).at(now)) {
         case RAISE, HOLD, HIT -> true;
         default -> false;
      };
   }

   private static void raiseIfDue(CloverSwordGuard.Session session, long now) {
      if ((session.held || now < session.endAt) && !session.handled && now - session.pressed >= HOLD_TICKS) {
         if (state(session.player).at(now) == CloverSwordGuard.Mode.BREAK) {
            session.handled = true;
         } else if (eligible(session.player)) {
            session.handled = true;
            CloverSwordBrake.cancel(session.player);
            session.player.setSprinting(false);
            session.raised = now;
            if (!session.held) {
               session.endAt = now + TAP_TICKS;
            }

            session.returned = false;
            lastPossibleReturn = Math.max(lastPossibleReturn, now + CloverAntiMagicRules.bracedFrame() / 3 + CloverAntiMagicRules.windowTicks() - 1L);
            set(session, CloverSwordGuard.Mode.RAISE, now);
         }
      }
   }

   public static boolean possibleReturn(long now) {
      return now <= lastPossibleReturn && !ACTIVE.isEmpty();
   }

   @Nullable
   public static Vec3 returnContact(ServerPlayer player, Vec3 from, Vec3 to, double radius) {
      CloverSwordGuard.Session s = ACTIVE.get(player.getUUID());
      long now = player.level().getGameTime();
      if (s != null && (s.held || now < s.endAt) && !s.returned) {
         raiseIfDue(s, now);
         return state(player).deflectWindow(now) && eligible(player)
            ? contactPoint(player.position(), player.getYRot(), player.getBbWidth(), player.getBbHeight(), from, to, radius)
            : null;
      } else {
         return null;
      }
   }

   @Nullable
   public static Vec3 contactPoint(Vec3 feet, float yaw, double width, double height, Vec3 from, Vec3 to, double radius) {
      Vec3 incoming = to.subtract(from);
      double horizontal = incoming.horizontalDistance();
      if (horizontal < 1.0E-6) {
         return null;
      } else {
         Vec3 front = new Vec3(-incoming.x / horizontal, 0.0, -incoming.z / horizontal);
         Vec3 facing = Vec3.directionFromRotation(0.0F, yaw);
         if (facing.dot(front) < Math.cos(Math.toRadians(CloverAntiMagicRules.frontDegrees()))) {
            return null;
         } else {
            double distance = from.subtract(feet).dot(front);
            double fraction = (distance - CloverAntiMagicRules.guardReach()) / horizontal;
            if (!(fraction <= 1.0E-7) && !(fraction > 1.0000001)) {
               Vec3 contact = from.lerp(to, Math.clamp(fraction, 0.0, 1.0));
               Vec3 relative = contact.subtract(feet);
               double side = relative.x * front.z - relative.z * front.x;
               return Math.abs(side) <= width * 0.5 + radius && relative.y >= 0.25 - radius && relative.y <= height + radius ? contact : null;
            } else {
               return null;
            }
         }
      }
   }

   public static void returned(ServerPlayer player) {
      CloverSwordGuard.Session s = ACTIVE.get(player.getUUID());
      s.returned = true;
      set(s, CloverSwordGuard.Mode.HIT, player.level().getGameTime());
   }

   public static long guardRaisedAt(ServerPlayer player) {
      CloverSwordGuard.Session session = ACTIVE.get(player.getUUID());
      return session == null ? Long.MIN_VALUE : session.raised;
   }

   public static double physicalGuardArc(ServerPlayer player, double baseArcDegrees) {
      return CloverAstaKit.physicalGuardArc(player, baseArcDegrees);
   }

   public static boolean canDefend(ServerPlayer player, DamageSource source) {
      return !source.is(DamageTypeTags.BYPASSES_SHIELD)
         && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
         && !(source.getDirectEntity() instanceof AbstractArrow arrow && arrow.getPierceLevel() > 0)
         && state(player).defends(player.level().getGameTime())
         && eligible(player);
   }

   public static void breakGuard(ServerPlayer player) {
      CloverSwordGuard.Session session = ACTIVE.get(player.getUUID());
      if (session != null) {
         session.candidates.clear();
         set(session, CloverSwordGuard.Mode.BREAK, player.level().getGameTime());
      }
   }

   public static void incoming(ServerPlayer player, DamageContainer hit, boolean physical, boolean frontal) {
      CloverSwordGuard.Session session = ACTIVE.get(player.getUUID());
      if (session != null) {
         session.candidates.add(hit, new CloverSwordGuard.GuardContact(physical, frontal));
      }
   }

   public static void impact(ServerPlayer player, DamageContainer hit, float remainingDamage) {
      CloverSwordGuard.Session session = ACTIVE.get(player.getUUID());
      if (session != null) {
         CloverSwordGuard.GuardContact contact = session.candidates.finish(hit, remainingDamage);
         if (contact != null) {
            CloverAstaKit.onIncomingGuard(player, true, contact.physical(), contact.frontal(), false);
            DamageSource source = hit.getSource();
            boolean broken = source.getEntity() instanceof LivingEntity attacker
               && source.getDirectEntity() == attacker
               && attacker.getSecondsToDisableBlocking() > 0.0F;
            session.impact = source;
            session.impactTick = player.level().getGameTime();
            set(session, broken ? CloverSwordGuard.Mode.BREAK : CloverSwordGuard.Mode.HIT, player.level().getGameTime());
         }
      }
   }

   public static boolean bracedImpact(ServerPlayer player, DamageSource source) {
      CloverSwordGuard.Session session = ACTIVE.get(player.getUUID());
      return session != null && session.impact == source && session.impactTick == player.level().getGameTime();
   }

   private static void set(CloverSwordGuard.Session session, CloverSwordGuard.Mode mode, long now) {
      session.player.setData(CloverAttachments.TEST_SWORD_GUARD, new CloverSwordGuard.State(mode, now, session.epoch));
   }

   private static void clear(ServerPlayer player) {
      if (player.hasData(CloverAttachments.TEST_SWORD_GUARD)) {
         player.removeData(CloverAttachments.TEST_SWORD_GUARD);
      }
   }

   public static void cancel(ServerPlayer player) {
      unequip(player);
   }

   static void unequip(ServerPlayer player) {
      ACTIVE.remove(player.getUUID());
      clear(player);
   }

   private static void tick(Post event) {
      Iterator<CloverSwordGuard.Session> sessions = ACTIVE.values().iterator();

      while (sessions.hasNext()) {
         CloverSwordGuard.Session s = sessions.next();
         ServerPlayer p = s.player;
         long now = p.level().getGameTime();
         s.candidates.clear();
         if (s.impactTick != now) {
            s.impact = null;
         }

         if (!p.isRemoved() && p.isAlive() && !p.isSpectator() && CloverUnrealSword.held(p) && s.slot == p.getInventory().getSelectedSlot()) {
            raiseIfDue(s, now);
            if (!s.held && s.endAt >= 0L && now >= s.endAt) {
               s.endAt = -1L;
               if (raisedNow(p, now)) {
                  set(s, CloverSwordGuard.Mode.END, now);
               }
            }

            CloverSwordGuard.Mode mode = state(p).at(now);
            if (mode == CloverSwordGuard.Mode.BREAK && grounded(p) && !p.isPassenger() || mode != CloverSwordGuard.Mode.NONE && eligible(p)) {
               continue;
            }

            if (mode != CloverSwordGuard.Mode.NONE) {
               s.handled = true;
            }

            clear(p);
            if (s.held || !s.handled && now < s.endAt) {
               continue;
            }
         }

         clear(p);
         sessions.remove();
      }
   }

   record GuardContact(boolean physical, boolean frontal) {
   }

   public static enum Mode {
      NONE,
      RAISE,
      HOLD,
      HIT,
      END,
      BREAK;
   }

   static final class PendingGuardHits {
      private final Map<DamageContainer, CloverSwordGuard.GuardContact> contacts = new IdentityHashMap<>();

      void add(DamageContainer hit, CloverSwordGuard.GuardContact contact) {
         this.contacts.put(hit, contact);
      }

      @Nullable
      CloverSwordGuard.GuardContact finish(DamageContainer hit, float remainingDamage) {
         CloverSwordGuard.GuardContact contact = this.contacts.remove(hit);
         return remainingDamage > 0.0F ? contact : null;
      }

      void clear() {
         this.contacts.clear();
      }
   }

   private static final class Session {
      final ServerPlayer player;
      final int slot;
      final int epoch;
      long pressed;
      long raised = Long.MIN_VALUE;
      long endAt = -1L;
      boolean held;
      boolean handled;
      boolean returned;
      DamageSource impact;
      final CloverSwordGuard.PendingGuardHits candidates = new CloverSwordGuard.PendingGuardHits();
      long impactTick = -1L;

      Session(ServerPlayer player, int slot, int epoch) {
         this.player = player;
         this.slot = slot;
         this.epoch = epoch;
      }
   }

   public record State(CloverSwordGuard.Mode mode, long tick, int equipmentEpoch) {
      public static final CloverSwordGuard.State NONE = new CloverSwordGuard.State(CloverSwordGuard.Mode.NONE, -1L, 0);
      public static final StreamCodec<ByteBuf, CloverSwordGuard.State> CODEC = StreamCodec.of(
         (buf, s) -> buf.writeByte(s.mode.ordinal()).writeLong(s.tick).writeInt(s.equipmentEpoch),
         buf -> new CloverSwordGuard.State(CloverSwordGuard.Mode.values()[buf.readUnsignedByte()], buf.readLong(), buf.readInt())
      );

      public CloverSwordGuard.Mode at(double now) {
         double frames = (now - this.tick) * 3.0;

         return switch (this.mode) {
            case RAISE -> frames >= 35.0 ? CloverSwordGuard.Mode.HOLD : CloverSwordGuard.Mode.RAISE;
            default -> this.mode;
            case HIT -> frames >= 50.0 ? CloverSwordGuard.Mode.HOLD : CloverSwordGuard.Mode.HIT;
            case END -> frames >= 55.0 ? CloverSwordGuard.Mode.NONE : CloverSwordGuard.Mode.END;
            case BREAK -> frames >= 93.0 ? CloverSwordGuard.Mode.NONE : CloverSwordGuard.Mode.BREAK;
         };
      }

      public double phaseTick(double now) {
         if (this.at(now) == CloverSwordGuard.Mode.HOLD) {
            if (this.mode == CloverSwordGuard.Mode.RAISE) {
               return this.tick + 11.666666666666666;
            }

            if (this.mode == CloverSwordGuard.Mode.HIT) {
               return this.tick + 16.666666666666668;
            }
         }

         return this.tick;
      }

      public boolean defends(long now) {
         return switch (this.at(now)) {
            case RAISE -> now - this.tick >= 5L;
            case HOLD, HIT -> true;
            default -> false;
         };
      }

      public boolean deflectWindow(long now) {
         long first = this.tick + CloverAntiMagicRules.bracedFrame() / 3;
         return this.mode == CloverSwordGuard.Mode.RAISE && now >= first && now < first + CloverAntiMagicRules.windowTicks();
      }
   }
}
