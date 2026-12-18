package com.blockclover.client.combat;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientCombos;
import com.blockclover.client.magic.ClientLuckMelee;
import com.blockclover.combat.BreakFreePayload;
import com.blockclover.combat.CloverHeathStatus;
import com.blockclover.combat.CloverLotusStatus;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.CloverMagnaStatus;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.combat.CloverMimosaStatus;
import com.blockclover.combat.CloverNoelleStatus;
import com.blockclover.combat.CloverSekkeStatus;
import com.blockclover.combat.ControlLockPayload;
import com.blockclover.combat.MeleeComboChain;
import com.blockclover.magic.CloverMagnaKit;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.magic.CloverYunoKit;
import com.blockclover.network.AttackMovementPayload;
import com.blockclover.network.CastStartPayload;
import com.blockclover.quest.site.Drills;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Input;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class ClientControlLock {
   private static int stun;
   private static int bind;
   private static int bindFull;
   private static boolean jumpDown;
   private static boolean spellBlocksJump;
   private static boolean spellBlocksSprint;
   @Nullable
   private static LocalPlayer who;
   @Nullable
   private static ClientInput own;
   @Nullable
   private static AttackMovementPayload requested;
   @Nullable
   private static AttackMovementPayload pending;

   private ClientControlLock() {
   }

   static void register() {
      NeoForge.EVENT_BUS.addListener(ClientControlLock::spellMovement);
      NeoForge.EVENT_BUS.addListener(ClientControlLock::onTick);
      NeoForge.EVENT_BUS.addListener(ClientControlLock::onKey);
      NeoForge.EVENT_BUS.addListener(LoggingOut.class, event -> clear());
   }

   static void receive(ControlLockPayload payload) {
      if (payload.kind() == 0) {
         stun = payload.ticks();
      } else {
         if (bind == 0) {
            bindFull = payload.ticks();
            jumpDown = true;
         }

         bind = payload.ticks();
      }
   }

   public static boolean locked() {
      return stun > 0 || bind > 0;
   }

   public static boolean allowsAutoJump(ClientInput input) {
      return !(input instanceof ClientControlLock.Held) && !spellBlocksJump;
   }

   public static boolean blocksSprint() {
      return spellBlocksSprint;
   }

   public static void holdFeetNow(LocalPlayer player) {
      if (player == who && !(player.input instanceof ClientControlLock.Held)) {
         own = player.input;
         player.input = new ClientControlLock.Held();
      }

      player.setSprinting(false);
   }

   public static boolean bound() {
      return bind > 0 || who != null && CloverMagnaStatus.of(who).cageUntil() > who.level().getGameTime();
   }

   public static double bindLeft() {
      if (bind == 0 && who != null && CloverMagnaStatus.of(who).caged()) {
         long left = CloverMagnaStatus.of(who).cageUntil() - who.level().getGameTime();
         return Math.clamp((double)left / CloverMagnaKit.page("magna_prison_kill_buckshot").ticks(), 0.0, 1.0);
      } else {
         return bindFull <= 0 ? 0.0 : Math.min(1.0, (double)bind / bindFull);
      }
   }

   private static void onTick(Pre event) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player != who || player == null || !player.isAlive()) {
         clear();
         who = player;
      } else if (!mc.isPaused()) {
         CloverMagnaStatus magna = CloverMagnaStatus.of(player);
         CloverLotusStatus lotus = CloverLotusStatus.of(player);
         CloverNoelleStatus water = CloverNoelleStatus.of(player);
         if (windSpeed(player) != 0.0
            && !locked()
            && magna.castSpeed() != 0.0F
            && lotus.castSpeed() != 0.0F
            && water.castSpeed() != 0.0F
            && !lotus.riding()
            && CloverSekkeStatus.of(player).castSpeed() != 0.0F
            && CloverMarsStatus.of(player).speed() != 0.0F
            && CloverHeathStatus.of(player).speed() != 0.0F
            && CloverMimosaStatus.of(player).castSpeed() != 0.0F
            && !attackOwnsFeet(mc, player)
            && !ClientLuckMelee.ownsFeet(player)
            && !ClientCombos.committed()) {
            restore();
         } else {
            if (!(player.input instanceof ClientControlLock.Held)) {
               own = player.input;
               player.input = new ClientControlLock.Held();
            }

            player.setSprinting(false);
         }

         boolean down = mc.options.keyJump.isDown();
         long now = player.level().getGameTime();
         if ((bind > 0 || magna.caged() || lotus.bindUntil() > now || water.drownUntil() > now || CloverHeathStatus.of(player).frozenEnd() > now)
            && down
            && !jumpDown) {
            ClientPacketDistributor.sendToServer(new BreakFreePayload(), new CustomPacketPayload[0]);
         }

         jumpDown = down;
         stun = Math.max(0, stun - 1);
         bind = Math.max(0, bind - 1);
      }
   }

   private static double windSpeed(LocalPlayer player) {
      long now = player.level().getGameTime();
      CastStartPayload cast = ClientCasts.active(player.getId(), now);
      return cast != null && CloverYunoKit.isPage(cast.moveId())
         ? CloverYunoKit.speed(cast.moveId(), (double)(now - cast.startTick()), ClientCastMovement.yunoSkills(player, cast.startTick()))
         : 1.0;
   }

   private static void spellMovement(MovementInputUpdateEvent event) {
      if (event.getEntity() instanceof LocalPlayer p) {
         double var26 = ClientCastMovement.update(p);
         CloverMagnaStatus state = CloverMagnaStatus.of(p);
         CloverLotusStatus lotus = CloverLotusStatus.of(p);
         CloverMimosaStatus plant = CloverMimosaStatus.of(p);
         CloverNoelleStatus water = CloverNoelleStatus.of(p);
         boolean waterCast = water.castSpeed() < 1.0F || water.drownUntil() > p.level().getGameTime();
         boolean lotusCast = lotus.castSpeed() < 1.0F || lotus.riding() || lotus.bindUntil() > p.level().getGameTime();
         boolean rim = lotus.slowUntil() > p.level().getGameTime();
         boolean castRestricted = var26 < 1.0;
         CloverMarsStatus mineral = CloverMarsStatus.of(p);
         double mineralSpeed = mineral.speed();
         CloverLuckStatus luck = CloverLuckStatus.of(p);
         boolean luckSlow = luck.speed() < 1.0F || luck.whiffUntil() > p.level().getGameTime();
         CloverHeathStatus ice = CloverHeathStatus.of(p);
         boolean iceWalk = ice.castSpeed() < 1.0F;
         boolean frosted = ice.frost() > 0 && ice.frostEnd() > p.level().getGameTime();
         boolean bronzeCast = CloverSekkeStatus.of(p).castSpeed() < 1.0F || mineralSpeed < 1.0 || mineral.forming() || luckSlow;
         boolean carryingLog = Drills.blocksSprint(p);
         spellBlocksJump = castRestricted || bronzeCast || iceWalk || state.castSpeed() < 1.0F || state.caged() || lotusCast || waterCast || plant.noJump();
         spellBlocksSprint = spellBlocksJump
            || carryingLog
            || frosted
            || state.slowed()
            || rim
            || water.slowed()
            || plant.noSprint()
            || ClientCastMovement.windSprintLocked(p);
         Input keys = event.getInput().keyPresses;
         if (ClientCastMovement.windJumpLocked(p)) {
            spellBlocksJump = true;
            if (!spellBlocksSprint) {
               event.getInput().keyPresses = new Input(keys.forward(), keys.backward(), keys.left(), keys.right(), false, keys.shift(), keys.sprint());
               return;
            }
         }

         if (spellBlocksSprint) {
            p.setSprinting(false);
            boolean release = state.castSpeed() == 0.6F
               && !carryingLog
               && !lotusCast
               && !rim
               && !waterCast
               && !water.slowed()
               && !plant.noSprint()
               && keys.sprint();
            boolean jump = !spellBlocksJump && keys.jump();
            boolean mobile = var26 > 0.0 && mineralSpeed > 0.0 && ice.speed() > 0.0F;
            event.getInput().keyPresses = new Input(
               mobile && keys.forward(),
               mobile && keys.backward(),
               mobile && keys.left(),
               mobile && keys.right(),
               jump,
               keys.shift(),
               release && mineralSpeed >= 1.0 && !iceWalk && !frosted
            );
         }
      }
   }

   private static boolean attackOwnsFeet(Minecraft mc, LocalPlayer player) {
      long now = player.level().getGameTime();
      boolean sword = CloverUnrealSword.held(player);
      boolean projected;
      boolean committed;
      long start;
      int part;
      if (sword) {
         CloverUnrealSword.Start state = ClientComboOne.start(player);
         projected = state.queued() && now >= state.handoffTick();
         if (projected) {
            state = state.bufferedAt(0.0, 0.0);
         }

         if (state.strike() < 0 || state.released() || now >= state.strikeTick() + state.durationTicks()) {
            return false;
         }

         start = state.strikeTick();
         part = state.strike();
         committed = state.feetLocked(now);
      } else {
         if (!CloverMeleeCombo.supported(player)) {
            return false;
         }

         MeleeComboChain.State statex = CloverMeleeCombo.state(player);
         projected = statex.queued() && now * 3L >= statex.handoffFrame();
         if (projected) {
            statex = statex.buffered(0.0, 0.0);
         }

         if (!statex.active(now) || statex.released()) {
            return false;
         }

         start = statex.startFrame();
         part = statex.step();
         committed = statex.feetLocked(now);
      }

      if (!committed && mc.gui.screen() == null) {
         boolean moving = mc.options.keyUp.isDown() != mc.options.keyDown.isDown()
            || mc.options.keyLeft.isDown() != mc.options.keyRight.isDown()
            || mc.options.keyJump.isDown();
         if (moving || pending != null) {
            AttackMovementPayload stroke = new AttackMovementPayload(sword, start, part);
            if (moving) {
               pending = stroke;
            }

            if (!projected && stroke.equals(pending)) {
               if (!stroke.equals(requested)) {
                  ClientPacketDistributor.sendToServer(stroke, new CustomPacketPayload[0]);
               }

               requested = stroke;
               pending = null;
            } else if (!stroke.equals(pending)) {
               pending = null;
            }
         }
      }

      return true;
   }

   private static void onKey(InteractionKeyMappingTriggered event) {
      LocalPlayer player = Minecraft.getInstance().player;
      if ((locked() || player != null && CloverMimosaStatus.of(player).sheltered()) && !event.isPickBlock()) {
         event.setSwingHand(false);
         event.setCanceled(true);
      }
   }

   private static void restore() {
      if (who != null && who.input instanceof ClientControlLock.Held) {
         who.input = (ClientInput)(own != null ? own : new KeyboardInput(Minecraft.getInstance().options));
      }

      own = null;
   }

   private static void clear() {
      restore();
      ClientCastMovement.clear();
      spellBlocksJump = false;
      spellBlocksSprint = false;
      bindFull = 0;
      bind = 0;
      stun = 0;
      who = null;
      requested = null;
      pending = null;
   }

   private static final class Held extends ClientInput {
      public void tick() {
         Minecraft mc = Minecraft.getInstance();
         boolean dismount = mc.player != null
            && (CloverLotusStatus.of(mc.player).riding() || CloverMimosaStatus.of(mc.player).sheltered())
            && mc.options.keyShift.isDown();
         this.keyPresses = dismount ? new Input(false, false, false, false, false, true, false) : Input.EMPTY;
      }
   }
}
