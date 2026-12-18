package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.magic.vfx.CloverVfxHalo;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverMoveImpact;
import com.blockclover.network.CastStartPayload;
import com.blockclover.registry.CloverItems;
import java.util.Locale;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent.Pre;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

public final class SpiritDiveScenario implements ClientQaScenario {
   private static final String MODE = "yuno_spirit_dive";
   private static final String WIND = "yuno_wind_blades_shower";
   private static final int[] ACTIVATION_TICKS = new int[]{5, 6, 7, 8, 10, 20, 30, 38};
   private static final int DIM_LAST = 8;
   private static final int HELD_TICK = 70;
   private boolean sneak;
   private int casts;
   private long heldSince;
   private long impactsBefore;
   private long haloBefore;
   private double dimSeen;
   private boolean sawEnd;
   @Nullable
   private ArmorStand sideCamera;

   @Override
   public String description() {
      return "Spirit Dive activation, held form and release in four views, with normal and sneak casts, spell cooldown, hotbar switching and death";
   }

   @Override
   public long timeoutSeconds() {
      return 420L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      HageQa.allPages(script);
      Class<?> game = ClientAudit.InGame.class;
      ClientCasts.addListener(p -> this.casts++);
      NeoForge.EVENT_BUS.addListener(this::holdSneak);
      CloverGrimoireItem yuno = CloverItems.GRIMOIRES
         .stream()
         .map(i -> (CloverGrimoireItem)i.get())
         .filter(i -> "yuno".equals(i.book().id()))
         .findFirst()
         .orElseThrow();
      CloverGrimoireItem other = CloverItems.GRIMOIRES
         .stream()
         .map(i -> (CloverGrimoireItem)i.get())
         .filter(i -> i.book().mode() == null)
         .findFirst()
         .orElseThrow();
      script.command("noon", game, 1.0F, "time set noon");
      script.action("setup", game, 1.2F, (mc, s) -> HageQa.onServer(mc, player -> {
         player.setGameMode(GameType.CREATIVE);
         player.getAbilities().flying = false;
         player.onUpdateAbilities();
         player.getInventory().clearContent();
         player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(yuno));
         player.getInventory().setItem(1, new ItemStack(other));
         player.setXRot(0.0F);
         return null;
      }));
      script.waitFor("book_held", game, 0.5F, 5.0F, mc -> mc.player.getMainHandItem().is(yuno));
      this.sneakClickCasts(script);
      this.view(script, "f5", CameraType.THIRD_PERSON_BACK, true);
      this.view(script, "front", CameraType.THIRD_PERSON_FRONT, false);
      this.view(script, "first", CameraType.FIRST_PERSON, false);
      script.command("clear_mobs", game, 0.2F, "kill @e[type=!minecraft:player]");
      this.view(script, "side", CameraType.THIRD_PERSON_BACK, false);
      this.hotbarSwitch(script);
      this.death(script);
      script.action("cleanup", game, 0.5F, (mc, s) -> {
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, player -> {
            player.getInventory().clearContent();
            return null;
         });
      });
      script.done(game, 1.0F);
   }

   private void onAndHeld(ClientAudit.Script script, String name) {
      Class<?> game = ClientAudit.InGame.class;
      script.action(name + "_camera", game, 0.3F, (mc, s) -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
      script.action(name + "_toggle_on", game, 0.5F, (mc, s) -> pressKey());
      script.waitFor(name + "_on", game, 0.0F, 3.0F, mc -> mode(mc) != null);
      script.waitFor(name + "_held", game, 0.0F, 6.0F, mc -> mode(mc) != null && s(mc) >= 70.0);
   }

   private void hotbarSwitch(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      this.onAndHeld(script, "hotbar");
      script.action("hotbar_switch", game, 0.0F, (mc, s) -> mc.player.getInventory().setSelectedSlot(1));
      script.waitFor("hotbar_ending", game, 0.0F, 3.0F, mc -> {
         ClientModes.Mode m = mode(mc);
         return m != null && m.phase(now(mc)) == ClientModes.Phase.END;
      });
      script.action("hotbar_end", game, 0.0F, (mc, s) -> {
         ClientModes.Mode m = mode(mc);
         HageQa.result(s, "hotbar_switch_ends", m != null && m.phase(now(mc)) == ClientModes.Phase.END, m == null ? "no mode" : "end began, e " + m.e(now(mc)));
      });
      script.waitFor("hotbar_gone", game, 0.0F, 5.0F, mc -> mode(mc) == null);
      script.action("hotbar_key_other_book", game, 0.0F, (mc, s) -> pressKey());
      script.action(
         "hotbar_key_other_book_rule",
         game,
         1.0F,
         (mc, s) -> HageQa.result(
            s,
            "key_without_yuno_book_nothing",
            mode(mc) == null && ClientModes.isEmpty(),
            "holding " + mc.player.getMainHandItem() + ", mode " + (mode(mc) == null ? "none" : "started")
         )
      );
      script.action("hotbar_back", game, 0.0F, (mc, s) -> mc.player.getInventory().setSelectedSlot(0));
      script.waitFor("hotbar_cooldown_over", game, 0.5F, 6.0F, mc -> !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem()));
   }

   private void death(ClientAudit.Script script) {
      this.onAndHeld(script, "death");
      script.action("death_reset", ClientAudit.InGame.class, 0.0F, (mc, s) -> this.sawEnd = false);
      script.command("death_kill", ClientAudit.InGame.class, 0.1F, "kill @a");
      script.waitFor("death_gone", DeathScreen.class, 0.0F, 3.0F, mc -> {
         ClientModes.Mode m = mode(mc);
         this.sawEnd = this.sawEnd | (m != null && m.phase(now(mc)) == ClientModes.Phase.END);
         return m == null;
      });
      script.action(
         "death_rule",
         DeathScreen.class,
         0.0F,
         (mc, s) -> HageQa.result(
            s, "death_stops", mode(mc) == null && !this.sawEnd, "mode " + (mode(mc) == null ? "gone" : "still there") + ", designed end seen " + this.sawEnd
         )
      );
      script.action("respawn", DeathScreen.class, 0.5F, (mc, s) -> mc.player.respawn());
   }

   private void sideCamera(Minecraft mc) {
      if (this.sideCamera == null) {
         this.sideCamera = new ArmorStand(mc.level, 0.0, 0.0, 0.0);
      }

      double yaw = Math.toRadians(mc.player.getYRot());
      Vec3 across = new Vec3(Math.cos(yaw), 0.0, Math.sin(yaw));
      Vec3 eye = mc.player.position().add(0.0, 1.4, 0.0).subtract(across.scale(0.5));
      float lookYaw = (float)Math.toDegrees(Math.atan2(-across.x, across.z));
      this.sideCamera.snapTo(eye.x, eye.y - this.sideCamera.getEyeHeight(), eye.z, lookYaw, 8.0F);
      this.sideCamera.setYHeadRot(lookYaw);
      mc.setCameraEntity(this.sideCamera);
   }

   private void view(ClientAudit.Script script, String view, CameraType camera, boolean plainClick) {
      Class<?> game = ClientAudit.InGame.class;
      boolean third = camera != CameraType.FIRST_PERSON;
      boolean side = "side".equals(view);
      script.action(view + "_camera", game, 0.3F, (mc, s) -> {
         mc.options.setCameraType(camera);
         if (side) {
            this.sideCamera(mc);
         }

         this.dimSeen = 1.0;
      });
      script.action(view + "_toggle_on", game, 0.5F, (mc, s) -> {
         this.haloBefore = CloverVfxHalo.INSTANCE.frames();
         pressKey();
      });
      script.waitFor(view + "_on", game, 0.0F, 3.0F, mc -> mode(mc) != null);
      script.action(
         view + "_activation",
         game,
         0.0F,
         (mc, s) -> {
            ClientModes.Mode m = mode(mc);
            HageQa.result(
               s, view + "_key_starts", m != null && m.phase(now(mc)) == ClientModes.Phase.ACTIVATION, "phase " + (m == null ? "none" : m.phase(now(mc)))
            );
         }
      );
      script.waitFor(view + "_s4", game, 0.0F, 4.0F, mc -> s(mc) >= 4.0);
      script.action(view + "_freeze", game, 0.0F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.level().getServer().tickRateManager().setFrozen(true);
         return null;
      }));

      for (int tick : ACTIVATION_TICKS) {
         if (tick <= 8) {
            script.action(view + "_step_t" + tick, game, 0.1F, (mc, s) -> {
               int need = tick - (int)Math.floor(s(mc));
               if (need > 0) {
                  HageQa.onServer(mc, p -> p.level().getServer().tickRateManager().stepGameIfPaused(need));
               }
            });
         }

         script.waitFor(view + "_s" + tick, game, 0.0F, 4.0F, mc -> s(mc) >= tick);
         if (tick <= 8) {
            script.action(view + "_dim_t" + tick, game, 0.3F, (mc, s) -> {
               this.dimSeen = Math.min(this.dimSeen, CloverMoveVfxRenderer.lastDim());
               s.log(String.format(Locale.ROOT, "%s capture t%d at s %.2f, dim %.3f", view, tick, s(mc), CloverMoveVfxRenderer.lastDim()));
            });
         }

         script.capture("spirit_dive_" + view + "_t" + tick, game, 0.0F);
         if (tick == 8) {
            script.action(view + "_dim_rule", game, 0.0F, (mc, s) -> {
               HageQa.onServer(mc, p -> {
                  p.level().getServer().tickRateManager().setFrozen(false);
                  return null;
               });
               HageQa.result(s, view + "_dim_shows", this.dimSeen > 0.5, String.format(Locale.ROOT, "weakest dim at ticks 5-8: %.3f", this.dimSeen));
            });
         }
      }

      script.waitFor(view + "_held_tick", game, 0.0F, 6.0F, mc -> s(mc) >= 70.0);
      script.action(
         view + "_held",
         game,
         0.0F,
         (mc, s) -> {
            ClientModes.Mode m = mode(mc);
            int crown = CloverMoveVfxRenderer.lastQuads("/crown.png");
            int wing = CloverMoveVfxRenderer.lastQuads("/wing.png");
            int ring = CloverMoveVfxRenderer.lastQuads("/ring.png");
            int arm = CloverMoveVfxRenderer.lastQuads("/arm.png");
            long halo = CloverVfxHalo.INSTANCE.frames() - this.haloBefore;
            String detail = String.format(
               Locale.ROOT,
               "phase %s, pose tick %.1f, quads crown %d wing %d ring %d arm %d, halo frames %d",
               m == null ? "none" : m.phase(now(mc)),
               m == null ? Double.NaN : m.poseTick(now(mc)),
               crown,
               wing,
               ring,
               arm,
               halo
            );
            HageQa.result(s, view + "_held_state", m != null && m.phase(now(mc)) == ClientModes.Phase.HELD, detail);
            HageQa.result(s, view + "_worn_layers", third ? crown > 0 && wing > 0 && ring > 0 && arm > 0 : crown + wing + ring + arm == 0, detail);
            boolean noArmHalo = !third && CloverMoveVfxRenderer.packInUse();
            HageQa.result(s, view + "_halo_runs", noArmHalo ? halo == 0L : halo > 0L, detail + (noArmHalo ? ", pack: none expected" : ""));
         }
      );
      script.capture("spirit_dive_" + view + "_held", game, 0.0F);
      if (plainClick) {
         this.castWhileHeld(script);
      }

      script.action(view + "_toggle_off", game, 0.5F, (mc, s) -> pressKey());
      script.waitFor(view + "_ending", game, 0.0F, 3.0F, mc -> {
         ClientModes.Mode m = mode(mc);
         return m != null && m.phase(now(mc)) == ClientModes.Phase.END;
      });
      script.action(
         view + "_end", game, 0.0F, (mc, s) -> HageQa.result(s, view + "_toggle_off_end", true, "end began at pose tick " + mode(mc).poseTick(now(mc)))
      );
      script.waitFor(view + "_e6", game, 0.0F, 3.0F, mc -> {
         ClientModes.Mode m = mode(mc);
         return m == null || m.e(now(mc)) >= 6.0;
      });
      script.capture("spirit_dive_" + view + "_end", game, 0.0F);
      script.waitFor(view + "_gone", game, 0.0F, 5.0F, mc -> mode(mc) == null);
      script.check(view + "_nothing_left", game, 0.3F, mc -> {
         script.log(view + " after the end: quads " + CloverMoveVfxRenderer.lastQuads() + ", live " + CloverMoveVfxRenderer.lastLive());
         return mode(mc) == null && CloverMoveVfxRenderer.lastQuads() == 0;
      });
      script.waitFor(view + "_cooldown_over", game, 0.0F, 6.0F, mc -> !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem()));
      if (side) {
         script.action(view + "_camera_back", game, 0.0F, (mc, s) -> mc.setCameraEntity(mc.player));
      }
   }

   private void castWhileHeld(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      script.action("dive_cast", game, 0.0F, (mc, audit) -> {
         this.casts = 0;
         this.heldSince = mode(mc).state().startTick();
         this.impactsBefore = HageQa.onServer(mc, player -> CloverMoveImpact.count());
         HageQa.castPage(mc, "yuno_wind_blades_shower");
      });
      script.waitFor("dive_wind_started", game, 0.0F, 4.0F, mc -> this.casts == 1 && this.castingWindInSameDive(mc));
      script.action(
         "dive_repeat_before_cooldown",
         game,
         0.0F,
         (mc, audit) -> {
            HageQa.castPage(mc, "yuno_wind_blades_shower");
            boolean duplicate = HageQa.onServer(mc, player -> {
               CloverGrimoireItem book = (CloverGrimoireItem)player.getMainHandItem().getItem();
               return CloverCastService.tryCast(player, player.level(), InteractionHand.MAIN_HAND, book.book());
            });
            HageQa.result(
               audit,
               "dive_spell_cooldown",
               !duplicate && mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem()),
               "server duplicate " + duplicate + ", wind casts " + this.casts
            );
         }
      );
      script.capture("spirit_dive_wind_cast", game, 0.65F);
      script.waitFor("dive_recast_ready", game, 0.0F, 10.0F, mc -> !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem()));
      script.action("dive_sneak_hold", game, 0.0F, (mc, audit) -> this.sneak = true);
      script.action("dive_sneak_cast", game, 0.2F, (mc, audit) -> HageQa.castPage(mc, "yuno_wind_blades_shower"));
      script.waitFor("dive_second_wind_started", game, 0.0F, 4.0F, mc -> this.casts == 2 && this.castingWindInSameDive(mc));
      script.action("dive_release_sneak", game, 0.0F, (mc, audit) -> this.sneak = false);
      script.waitFor(
         "dive_wind_complete",
         game,
         0.0F,
         12.0F,
         mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null && !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem())
      );
      script.action(
         "dive_cast_receipts",
         game,
         0.0F,
         (mc, audit) -> {
            long impacts = HageQa.onServer(mc, player -> CloverMoveImpact.count()) - this.impactsBefore;
            ClientModes.Mode mode = mode(mc);
            HageQa.result(
               audit,
               "both_spells_impacted_in_same_dive",
               this.casts == 2 && impacts == 2L && mode != null && mode.state().startTick() == this.heldSince && mode.phase(now(mc)) == ClientModes.Phase.HELD,
               this.casts + " spell starts, " + impacts + " server impacts"
            );
         }
      );
   }

   private boolean castingWindInSameDive(Minecraft mc) {
      ClientModes.Mode mode = mode(mc);
      CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
      return cast != null
         && "yuno_wind_blades_shower".equals(cast.moveId())
         && mode != null
         && mode.state().startTick() == this.heldSince
         && mode.phase(now(mc)) == ClientModes.Phase.HELD;
   }

   private void sneakClickCasts(ClientAudit.Script script) {
      Class<?> game = ClientAudit.InGame.class;
      script.action("sneak_off_hold", game, 0.3F, (mc, s) -> {
         this.casts = 0;
         this.sneak = true;
      });
      script.action("sneak_off_click", game, 0.2F, (mc, s) -> HageQa.castPage(mc, "yuno_wind_blades_shower"));
      script.waitFor("sneak_off_cast", game, 0.0F, 3.0F, mc -> this.casts > 0);
      script.action(
         "sneak_off_rule",
         game,
         0.5F,
         (mc, s) -> {
            this.sneak = false;
            HageQa.result(
               s,
               "sneak_click_casts_not_toggles",
               this.casts > 0 && mode(mc) == null && ClientModes.isEmpty(),
               "cast payloads " + this.casts + ", mode " + (mode(mc) == null ? "none" : "started")
            );
         }
      );
      script.waitFor(
         "sneak_off_cast_over",
         game,
         0.0F,
         10.0F,
         mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null && !mc.player.getCooldowns().isOnCooldown(mc.player.getMainHandItem())
      );
   }

   private static void pressKey() {
      KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey());
   }

   private static double now(Minecraft mc) {
      return mc.level.getGameTime();
   }

   @Nullable
   private static ClientModes.Mode mode(Minecraft mc) {
      ClientModes.Mode m = ClientModes.get(mc.player.getId(), now(mc));
      return m != null && "yuno_spirit_dive".equals(m.state().moveId()) ? m : null;
   }

   private static double s(Minecraft mc) {
      ClientModes.Mode m = mode(mc);
      return m == null ? Double.POSITIVE_INFINITY : m.s(now(mc));
   }

   private void holdSneak(Pre event) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         mc.options.keyShift.setDown(this.sneak);
      }
   }
}
