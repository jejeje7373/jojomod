package com.blockclover.client.magic;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.combat.ClientMeleeCombo;
import com.blockclover.client.combat.ClientSwordPress;
import com.blockclover.client.magic.anim.CloverPlayerAnimations;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.CombatRules;
import com.blockclover.magic.CloverCastCommit;
import com.blockclover.magic.CloverClipCore;
import com.blockclover.magic.CloverComboDef;
import com.blockclover.magic.CloverComboRig;
import com.blockclover.magic.CloverComboService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverLuckKit;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverRevchiKit;
import com.blockclover.magic.CloverRootMotion;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.magic.CloverSwordAbility;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.ComboStepPayload;
import com.blockclover.network.MeleeSwingPayload;
import com.blockclover.network.SwingPayload;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jspecify.annotations.Nullable;

public final class ClientCombos {
   private static final int LINGER = 12;
   private static final int MAX_STEPS = 3;
   private static final int MAX_ENTITIES = 64;
   private static final double LATE_BLEND = 3.0;
   private static final int REPEAT = 3;
   private static final double CLOSE = 3.0;
   private static final double CLOSE_ARC = 60.0;
   private static final Map<Integer, List<ClientCombos.Run>> RUNS = new HashMap<>();
   @Nullable
   private static CloverRootMotion page;
   @Nullable
   private static CastStartPayload pageCast;
   private static long lastSwing;
   private static final ArrayDeque<CloverShoulderAim.StrikeAim> PRESSES = new ArrayDeque<>();
   @Nullable
   private static BiConsumer<Boolean, CloverShoulderAim.StrikeAim> meleeInputObserver;
   private static boolean swungOnBlock;

   public static void observeMeleeInput(@Nullable BiConsumer<Boolean, CloverShoulderAim.StrikeAim> observer) {
      meleeInputObserver = observer;
   }

   private ClientCombos() {
   }

   public static void register(IEventBus modBus) {
      ClientMeleeCombo.register();
      modBus.addListener(e -> e.register(ComboStepPayload.TYPE, ClientCombos::onStep));
      NeoForge.EVENT_BUS.addListener(ClientCombos::onTick);
      NeoForge.EVENT_BUS.addListener(ClientCombos::onKey);
      ClientSwordPress.register();
      NeoForge.EVENT_BUS.addListener(e -> press(e.getAction(), Type.MOUSE.getOrCreate(e.getButton())));
      NeoForge.EVENT_BUS.addListener(e -> press(e.getAction(), InputConstants.getKey(e.getKeyEvent())));
      NeoForge.EVENT_BUS.addListener(e -> {
         RUNS.clear();
         meleeInputObserver = null;
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getLevel().isClientSide()) {
            RUNS.remove(e.getEntity().getId());
         }
      });
      NeoForge.EVENT_BUS.addListener(e -> {
         if (e.getLevel().isClientSide()) {
            RUNS.clear();
         }
      });
   }

   private static void onStep(ComboStepPayload p, IPayloadContext context) {
      ClientLevel level = Minecraft.getInstance().level;
      if (p.step() < 0) {
         RUNS.remove(p.entityId());
      } else {
         CloverComboDef combo = CloverComboDef.get(p.comboId());
         CloverComboDef.Step step = combo == null ? null : combo.step(p.step());
         if (level != null && step != null && level.getEntity(p.entityId()) != null && (RUNS.size() < 64 || RUNS.containsKey(p.entityId()))) {
            List<ClientCombos.Run> runs = RUNS.computeIfAbsent(p.entityId(), id -> new ArrayList<>());
            runs.add(new ClientCombos.Run(p, combo, step, runs.isEmpty() ? null : runs.getLast()));

            while (runs.size() > 3) {
               runs.removeFirst();
            }
         }
      }
   }

   @Nullable
   public static ClientCombos.Run current(int entityId, double now) {
      List<ClientCombos.Run> runs = RUNS.get(entityId);
      return runs != null && !runs.getLast().over(now) ? runs.getLast() : null;
   }

   public static boolean has(int entityId) {
      return !RUNS.isEmpty() && RUNS.containsKey(entityId);
   }

   public static boolean isEmpty() {
      return RUNS.isEmpty();
   }

   public static Map<Integer, List<ClientCombos.Run>> all() {
      return RUNS;
   }

   public static boolean swordOut(int entityId, double now) {
      ClientCombos.Run run = current(entityId, now);
      return run != null && run.step.fx() != null || swordPage(entityId, now) != null;
   }

   @Nullable
   public static CastStartPayload swordPage(int entityId, double now) {
      CastStartPayload cast = ClientCasts.active(entityId, (long)Math.floor(now));
      if (cast != null && CloverSwordAbility.of(cast.moveId()) != null) {
         CloverGrimoires.Move move = CloverGrimoires.move(cast.moveId());
         return move != null && now - cast.startTick() < move.endTick() ? cast : null;
      } else {
         return null;
      }
   }

   public static boolean committed() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && mc.level != null) {
         double now = mc.level.getGameTime();
         if (CloverMeleeCombo.supported(mc.player) && CloverMeleeCombo.state(mc.player).feetLocked(now)) {
            return true;
         } else {
            ClientCombos.Run run = current(mc.player.getId(), now);
            if (run != null) {
               return run.local(now) < run.step.hits()[run.step.hits().length - 1];
            } else {
               CastStartPayload cast = swordPage(mc.player.getId(), now);
               if (cast == null) {
                  return false;
               } else {
                  CloverSwordAbility ability = CloverSwordAbility.of(cast.moveId());
                  double holdUntil = "check".equals(ability.kind()) ? 14.0 : ability.arrival();
                  return now - cast.startTick() < holdUntil;
               }
            }
         }
      } else {
         return false;
      }
   }

   private static void press(int action, Key key) {
      Minecraft mc = Minecraft.getInstance();
      if (!CloverTaskCamera.blocksCombat() && !QuestHud.talking()) {
         if (action == 1 && mc.player != null && mc.options.keyAttack.matches(key)) {
            PRESSES.addLast(
               !ClientModes.swordOwnsAttackInput(mc.player) && !CloverComboService.fists(mc.player) && !CloverMeleeCombo.bookBattle(mc.player)
                  ? new CloverShoulderAim.StrikeAim(mc.player.getYRot(), -1)
                  : CloverShoulderAim.strikeAim(mc.player)
            );
         }
      }
   }

   private static void onTick(Post event) {
      PRESSES.clear();
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && !mc.isPaused()) {
         double now = mc.level.getGameTime();
         RUNS.values().removeIf(runs -> {
            runs.removeIf(r -> r.local(now) > r.step.length() + 12);
            return runs.isEmpty();
         });
         LocalPlayer player = mc.player;
         if (player != null) {
            ClientCombos.Run run = current(player.getId(), now);
            if (run != null) {
               run.motion.carry(player, run.start.yaw(), run.step.travel(run.local(now)), 0.0);
            }

            CastStartPayload cast = run == null ? swordPage(player.getId(), now) : null;
            if (cast == null) {
               page = null;
               pageCast = null;
            } else {
               CloverSwordAbility ability = CloverSwordAbility.of(cast.moveId());
               if (ability != null && !"check".equals(ability.kind()) && (!ability.flank() || ability.track() == null)) {
                  if (page == null || pageCast.startTick() != cast.startTick()) {
                     page = new CloverRootMotion();
                  }

                  pageCast = cast;
                  double[] at = ability.travel(
                     now - cast.startTick(), cast.aim().subtract(cast.origin()).horizontalDistance(), CloverSwordAbility.side(cast.seed())
                  );
                  page.carry(player, cast.yaw(), -at[2], at[1], at[0]);
               }
            }
         }
      }
   }

   private static boolean swingsAtBlock(LocalPlayer player, double now) {
      ClientCombos.Run run = current(player.getId(), now);
      return CloverMeleeCombo.state(player).active(now)
         || run != null && run.combo.id().equals("basic_brawl")
         || !player.level()
            .getEntitiesOfClass(
               Entity.class,
               player.getBoundingBox().inflate(3.0, 1.0, 3.0),
               e -> e != player
                  && e.isAlive()
                  && !e.isInvisible()
                  && e.isPickable()
                  && CloverComboService.fistTarget(e)
                  && !(e instanceof Player other && (other.isCreative() || !player.canHarmPlayer(other)))
                  && player.position().subtract(e.position()).horizontalDistance() <= 3.0
                  && CombatRules.faces(player.getYRot(), e.getX() - player.getX(), e.getZ() - player.getZ(), 60.0)
            )
            .isEmpty();
   }

   private static boolean riding(String moveId) {
      CloverSekkeKit.Page sekke = CloverSekkeKit.page(moveId);
      return "lotus_bustling_lazy_vehicle".equals(moveId) || sekke != null && sekke.ride() != null;
   }

   private static boolean sheathingSword(@Nullable ClientModes.Mode mode) {
      return mode != null && "asta_demon_slayer_sword".equals(mode.state().moveId()) && !mode.state().held();
   }

   private static boolean bookFists(LocalPlayer player, CloverGrimoires.Book book, @Nullable ClientModes.Mode mode) {
      return !player.isPassenger() && !player.isSpectator()
         ? CloverGrimoires.combo(book.mode()) == null && !"asta_demon_slayer_sword".equals(book.mode())
            || mode == null
            || !mode.state().moveId().equals(book.mode())
            || sheathingSword(mode)
         : false;
   }

   private static void onKey(InteractionKeyMappingTriggered event) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (event.isAttack() && !event.isCanceled() && player != null && mc.level != null && !QuestHud.talking() && !CloverTaskCamera.blocksCombat()) {
         double now = mc.level.getGameTime();
         HitResult hit = mc.hitResult;
         boolean onBlock = hit != null && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK;
         CloverShoulderAim.StrikeAim pressed = PRESSES.pollFirst();
         boolean click = !onBlock || pressed != null || !mc.options.keyAttack.isDown();
         if (ClientModes.swordOwnsAttackInput(player) && !player.isSpectator()) {
            event.setSwingHand(false);
            event.setCanceled(true);
            if (click || ClientSwordPress.freshDown()) {
               ClientSwordPress.press(player, pressed);
            }
         } else {
            boolean battle = BattleMode.on();
            CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(player);
            ClientModes.Mode mode = ClientModes.get(player.getId(), now);
            boolean ready;
            if (!CloverComboService.fists(player) && (!battle || book == null) || book != null && !bookFists(player, book, mode)) {
               if (book != null && "asta_demon_slayer_sword".equals(book.mode()) && mode != null) {
                  event.setSwingHand(false);
                  event.setCanceled(true);
                  return;
               }

               if (book == null || CloverGrimoires.combo(book.mode()) == null) {
                  if (battle && onBlock && !player.isSpectator() && !player.getMainHandItem().has(DataComponents.PIERCING_WEAPON)) {
                     event.setSwingHand(false);
                     event.setCanceled(true);
                     if (click) {
                        player.swing(event.getHand());
                        player.resetAttackStrengthTicker();
                     }
                  }

                  return;
               }

               if (mode == null || !mode.state().moveId().equals(book.mode())) {
                  return;
               }

               ready = mode.phase(now) == ClientModes.Phase.HELD;
            } else {
               if (!battle && hit instanceof EntityHitResult e && !CloverComboService.fistTarget(e.getEntity())) {
                  return;
               }

               if (click) {
                  swungOnBlock = onBlock && (battle || !mc.gameMode.isDestroying() && swingsAtBlock(player, now));
               }

               if (onBlock && !swungOnBlock && !battle) {
                  return;
               }

               ready = click;
            }

            event.setSwingHand(false);
            event.setCanceled(true);
            if (ready && (click || Math.abs(now - lastSwing) >= 3.0)) {
               lastSwing = (long)now;
               CastStartPayload activeCast = ClientCasts.active(player.getId(), (long)now);
               boolean castFree = activeCast == null
                  || CloverRevchiKit.isPage(activeCast.moveId()) && now - activeCast.startTick() >= CloverRevchiKit.page(activeCast.moveId()).busyTo()
                  || ("luck_thunder_god_boots".equals(activeCast.moveId()) || "luck_thunder_god_gloves".equals(activeCast.moveId()))
                     && now - activeCast.startTick() >= CloverLuckKit.page(activeCast.moveId()).busyTo()
                  || !riding(activeCast.moveId())
                     && now - activeCast.startTick() >= Math.ceil(CloverCastCommit.meleeFrom(activeCast.moveId(), CloverPlayerAnimations.rig(activeCast)));
               if (CloverMeleeCombo.supported(player) && (mode == null || sheathingSword(mode)) && castFree) {
                  CloverLuckStatus luck = CloverLuckStatus.of(player);
                  if (luck.boots() || luck.gloves()) {
                     CloverShoulderAim.resend(player);
                  }

                  CloverShoulderAim.StrikeAim aim = pressed != null ? pressed : CloverShoulderAim.strikeAim(player);
                  if (meleeInputObserver != null) {
                     meleeInputObserver.accept(pressed != null, aim);
                  }

                  ClientPacketDistributor.sendToServer(
                     new MeleeSwingPayload(aim.yaw(), player.getInventory().getSelectedSlot(), aim.targetId()), new CustomPacketPayload[0]
                  );
                  if (luck.boots() || luck.gloves()) {
                     ClientLuckMelee.armPendingSwing(player);
                  }
               } else {
                  ClientPacketDistributor.sendToServer(SwingPayload.INSTANCE, new CustomPacketPayload[0]);
               }
            }
         }
      }
   }

   public static final class Run {
      public final ComboStepPayload start;
      public final CloverComboDef combo;
      public final CloverComboDef.Step step;
      public final CloverComboRig rig;
      public final String key;
      @Nullable
      private final CloverComboDef.Step before;
      private final double beforeLocal;
      private final double blend;
      private final CloverRootMotion motion = new CloverRootMotion();

      private Run(ComboStepPayload start, CloverComboDef combo, CloverComboDef.Step step, @Nullable ClientCombos.Run prev) {
         this.start = start;
         this.combo = combo;
         this.step = step;
         this.rig = new CloverComboRig(step);
         double local = prev == null ? 0.0 : prev.local(start.startTick());
         boolean chained = prev != null && prev.combo == combo && local < prev.step.length();
         this.before = chained ? prev.step : null;
         this.beforeLocal = local;
         this.blend = chained ? (local <= prev.step.chain() ? prev.step.blend() : 3.0) : 0.0;
         this.key = chained ? prev.key : combo.id() + "@" + start.startTick();
      }

      public double local(double now) {
         return Math.max(0.0, now - this.start.startTick());
      }

      public boolean over(double now) {
         return this.local(now) >= this.step.length();
      }

      public Map<String, CloverClipCore.BonePose> pose(double now) {
         return this.combo
            .pose(
               this.start.step(),
               this.local(now),
               this.before,
               this.before == null ? 0.0 : Math.min(this.beforeLocal + this.local(now), (double)this.before.length()),
               this.blend
            );
      }
   }
}
