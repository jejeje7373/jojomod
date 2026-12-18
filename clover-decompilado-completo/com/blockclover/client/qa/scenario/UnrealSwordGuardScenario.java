package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.magic.CloverSwordBrake;
import com.blockclover.magic.CloverSwordGuard;
import com.blockclover.magic.CloverUnrealSword;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

public final class UnrealSwordGuardScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private UnrealSwordScenario.SavedPlayer previous;
   private CameraType camera;
   private volatile float amount;
   private volatile boolean landed;
   private volatile boolean serverWalk;
   private boolean checkingDamage;

   @Override
   public String description() {
      return "Test sword tap, held guard, directional footwork, turns, chip damage, vanilla axe break and recovery";
   }

   private void watch(LivingIncomingDamageEvent event) {
      if (this.checkingDamage && event.getEntity() instanceof ServerPlayer) {
         this.amount = event.getAmount();
      }
   }

   private static void clip(ClientAudit.Script s, String label, String name) {
      s.waitFor(label, GAME, 0.0F, 8.0F, mc -> ("ue_great_sword_s2_" + name).equals(CharacterRenderer.locomotionDraws().bodyClip()));
   }

   private static void hold(Minecraft mc) {
      mc.options.keyUse.setDown(true);
      KeyMapping.click(mc.options.keyUse.getKey());
   }

   private void hit(Minecraft mc, boolean rear, boolean axe) {
      this.hit(mc, rear, axe, false);
   }

   private void hit(Minecraft mc, boolean rear, boolean axe, boolean invulnerable) {
      this.amount = -1.0F;
      this.landed = false;
      IntegratedServer server = mc.getSingleplayerServer();
      server.execute(() -> {
         ServerPlayer p = (ServerPlayer)server.getPlayerList().getPlayers().getFirst();
         ServerLevel level = p.level();
         double yaw = Math.toRadians(p.getYHeadRot());
         double d = rear ? -2.0 : 2.0;
         ArmorStand attacker = new ArmorStand(level, p.getX() - d * Math.sin(yaw), p.getY(), p.getZ() + d * Math.cos(yaw));
         attacker.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(axe ? Items.IRON_AXE : Items.STICK));
         p.invulnerableTime = invulnerable ? 20 : 0;
         this.checkingDamage = true;

         try {
            this.landed = p.hurtServer(level, p.damageSources().mobAttack(attacker), 4.0F);
         } finally {
            this.checkingDamage = false;
         }
      });
   }

   @Override
   public void build(ClientAudit.Script s) {
      NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::watch);
      s.action("equip_grimoire_sword", GAME, 0.0F, (mc, script) -> {
         this.camera = mc.options.getCameraType();
         mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
         UnrealSwordScenario.equipAtQaSite(mc, saved -> this.previous = saved);
      });
      s.waitFor("grounded_main_hand", GAME, 0.0F, 10.0F, mc -> CloverUnrealSword.held(mc.player) && mc.player.onGround());
      clip(s, "drawn_combat_idle", "idle_combat");
      s.action("tap_use_blocks", GAME, 0.0F, (mc, script) -> KeyMapping.click(mc.options.keyUse.getKey()));
      clip(s, "tap_raises_block", "block_start");
      clip(s, "tap_block_lowers_into_combat_idle", "idle_combat");
      s.check("tap_never_stows", GAME, 0.0F, mc -> CloverUnrealSword.combatStance(mc.player));
      s.action("start_forward_sprint", GAME, 0.0F, (mc, script) -> {
         mc.options.keyUp.setDown(true);
         mc.options.keySprint.setDown(true);
      });
      clip(s, "native_fast_stride", "run_fast_combat_loop");
      s.action("release_into_fast_stop", GAME, 0.0F, (mc, script) -> mc.options.keyUp.setDown(false));
      s.waitFor("server_braking_before_guard", GAME, 0.0F, 3.0F, mc -> CloverSwordBrake.startTick(mc.player) >= 0L);
      s.action("hold_use_from_back", GAME, 0.0F, (mc, script) -> {
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> server.setDifficulty(Difficulty.NORMAL, true));
         hold(mc);
      });
      clip(s, "raising_from_sprint_brake", "block_start");
      s.check("raising_cancels_sprint_brake", GAME, 0.0F, mc -> CloverSwordBrake.startTick(mc.player) < 0L);
      clip(s, "standing_guard", "block_loop");
      s.capture("standing_guard", GAME, 0.25F);
      s.action("attempt_swing_while_braced", GAME, 0.0F, (mc, script) -> KeyMapping.click(mc.options.keyAttack.getKey()));
      s.check("server_rejects_simultaneous_attack", GAME, 0.2F, mc -> CloverUnrealSword.start(mc.player).strike() < 0);
      s.action("walk_guard_forward", GAME, 0.0F, (mc, script) -> mc.options.keyUp.setDown(true));
      clip(s, "walking_guard_start", "walk_block_start_f_0");
      clip(s, "walking_guard_loop", "walk_block_loop_f_0");
      s.action("attempt_to_sprint_while_guarding", GAME, 0.0F, (mc, script) -> {
         mc.player.setSprinting(true);
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> {
            ServerPlayer p = (ServerPlayer)server.getPlayerList().getPlayers().getFirst();
            p.setSprinting(true);
            this.serverWalk = !p.isSprinting();
         });
      });
      s.waitFor("local_and_server_keep_normal_walking_speed", GAME, 0.15F, 2.0F, mc -> this.serverWalk && !mc.player.isSprinting());
      s.action("release_sprint", GAME, 0.0F, (mc, script) -> mc.options.keySprint.setDown(false));
      s.action("strafe_guard", GAME, 0.0F, (mc, script) -> mc.options.keyRight.setDown(true));
      clip(s, "diagonal_guard", "walk_block_loop_f_r_45");
      s.action("stop_guard_walk", GAME, 0.0F, (mc, script) -> {
         mc.options.keyUp.setDown(false);
         mc.options.keyRight.setDown(false);
      });
      clip(s, "walking_guard_stop", "walk_block_stop_f_r_45");
      clip(s, "walk_restores_guard", "block_loop");
      s.action("quarter_turn", GAME, 0.0F, (mc, script) -> mc.player.setYRot(mc.player.getYRot() + 90.0F));
      clip(s, "right_quarter_guard", "turn_block_90_r");
      clip(s, "quarter_turn_settled", "block_loop");
      s.action("half_turn", GAME, 0.0F, (mc, script) -> mc.player.setYRot(mc.player.getYRot() - 175.0F));
      clip(s, "left_half_guard", "turn_block_180_l");
      clip(s, "half_turn_settled", "block_loop");
      s.action("real_front_hit", GAME, 0.0F, (mc, script) -> this.hit(mc, false, false));
      clip(s, "guard_reaction", "block_hit");
      s.check("four_damage_becomes_one", GAME, 0.0F, mc -> this.landed && Math.abs(this.amount - 1.0F) < 0.001);
      clip(s, "absorbed_hit_returns_to_guard", "block_loop");
      s.action("axe_hit_inside_vanilla_invulnerability", GAME, 0.0F, (mc, script) -> this.hit(mc, false, true, true));
      s.waitFor(
         "unaccepted_hit_does_not_break_or_restart_guard",
         GAME,
         0.15F,
         2.0F,
         mc -> this.amount == 1.0F && !this.landed && CloverSwordGuard.state(mc.player).at(mc.level.getGameTime()) == CloverSwordGuard.Mode.HOLD
      );
      s.action("release_use", GAME, 0.0F, (mc, script) -> mc.options.keyUse.setDown(false));
      clip(s, "lowering_guard", "block_end");
      clip(s, "guard_end_returns_to_combat_idle", "idle_combat");
      s.action("brace_again", GAME, 0.0F, (mc, script) -> hold(mc));
      clip(s, "ready_for_axe", "block_loop");
      s.action("real_front_axe_hit", GAME, 0.0F, (mc, script) -> this.hit(mc, false, true));
      clip(s, "shield_disabling_weapon_breaks_guard", "block_hit_break");
      s.check("breaking_hit_initially_deflected", GAME, 0.0F, mc -> this.landed && Math.abs(this.amount - 1.0F) < 0.001);
      s.action("second_blow_during_break", GAME, 0.0F, (mc, script) -> this.hit(mc, false, false));
      s.waitFor("broken_guard_takes_full_damage", GAME, 0.0F, 3.0F, mc -> this.landed && Math.abs(this.amount - 4.0F) < 0.001);
      s.waitFor("held_button_does_not_rearm_after_break", GAME, 1.65F, 4.0F, mc -> !CloverSwordGuard.blocksAttack(mc.player));
      s.action("release_after_break", GAME, 0.0F, (mc, script) -> mc.options.keyUse.setDown(false));
      s.action("brace_for_rear_hit", GAME, 0.25F, (mc, script) -> hold(mc));
      clip(s, "ready_for_rear_hit", "block_loop");
      s.action("real_rear_hit", GAME, 0.0F, (mc, script) -> this.hit(mc, true, false));
      s.waitFor("rear_hit_bypasses_guard", GAME, 0.0F, 3.0F, mc -> this.landed && Math.abs(this.amount - 4.0F) < 0.001);
      s.action("restore_controls", GAME, 0.0F, (mc, script) -> {
         mc.options.keyUse.setDown(false);
         mc.options.setCameraType(this.camera);
         script.log("Final unguarded damage " + this.amount + ", source guard multiplier 0.25.");
      });
      UnrealSwordScenario.restoreHand(s, () -> this.previous);
      s.done(GAME, 0.0F);
   }
}
