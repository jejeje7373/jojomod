package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.battle.BaseBar;
import com.blockclover.client.ui.battle.BaseBarPaint;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.battle.BattleModeRules;
import com.blockclover.client.ui.hud.CloverAntiMagicGauge;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.magic.CloverAntiMagicRules;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.registry.CloverAttachments;
import com.mojang.blaze3d.platform.Window;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

public final class BattleHudTransitionScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final double FADE_SPEED = 6.0;
   private static final double DROP_SPEED = 366.0;
   private final List<String> rows = new ArrayList<>();
   private String segment;
   private long start;
   private long lastTime;
   private int lastDrop;
   private int frames;
   private int worstDrop;
   private double lastFade;
   private double worstFade;
   private double dropExcess;
   private double fadeExcess;
   private CloverPlayerGrimoire original;
   private CloverAntiMagicRules.Meter originalStrain;
   private final Map<Integer, ItemStack> heldBooks = new HashMap<>();
   private GameType originalMode;
   private Difficulty originalDifficulty;
   private ResourceKey<Level> originalLevel;
   private Vec3 originalPosition;
   private float originalYaw;
   private float originalPitch;
   private int originalSlot;
   private int width;
   private int height;
   private int scale;
   private BlockPos support;
   private BlockState originalSupport;

   @Override
   public String description() {
      return "Battle mode's belt and book-bar hand-off (enter, leave, reversal) and the Strain gauge's spot at two sizes";
   }

   @Override
   public void build(ClientAudit.Script script) {
      NeoForge.EVENT_BUS.addListener(Post.class, e -> this.record());
      this.rows.add("segment,elapsed_ms,battle,opening,belt_drop,book_fade,belt_y_px");
      script.waitFor("traveler_ready", ClientAudit.AnyScreen.class, 0.0F, 18.0F, mc -> {
         if (mc.gui.screen() instanceof DeathScreen && mc.player != null) {
            mc.player.respawn();
         }

         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.gui.screen() == null && mc.player != null && mc.player.isAlive();
      });
      script.waitFor("no_unlock_moment", GAME, 0.0F, 40.0F, mc -> {
         if (!UnlockMoment.active()) {
            return true;
         } else {
            try {
               ClientAudit.Script.tapKey(mc, 257);
               return false;
            } catch (ReflectiveOperationException var2) {
               throw new IllegalStateException(var2);
            }
         }
      });
      script.action("stage_asta_on_flat_ground", GAME, 0.0F, (mc, audit) -> {
         this.width = mc.getWindow().getScreenWidth();
         this.height = mc.getWindow().getScreenHeight();
         this.scale = (Integer)mc.options.guiScale().get();
         this.originalSlot = mc.player.getInventory().getSelectedSlot();
         HageQa.onServer(mc, p -> {
            this.original = CloverPlayerGrimoire.of(p);
            this.originalStrain = (CloverAntiMagicRules.Meter)p.getData(CloverAttachments.ANTI_MAGIC_STRAIN);
            this.originalMode = p.gameMode();
            this.originalLevel = p.level().dimension();
            this.originalPosition = p.position();
            this.originalYaw = p.getYRot();
            this.originalPitch = p.getXRot();
            MinecraftServer server = p.level().getServer();
            this.originalDifficulty = server.getWorldData().getDifficulty();
            server.setDifficulty(Difficulty.PEACEFUL, true);
            ServerLevel flat = server.overworld();
            flat.getChunk(1, 1);
            int ground = Math.max(flat.getMinY() + 1, flat.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, 20, 20));
            this.support = new BlockPos(20, ground - 1, 20);
            this.originalSupport = flat.getBlockState(this.support);
            if (this.originalSupport.getCollisionShape(flat, this.support).isEmpty()) {
               flat.setBlockAndUpdate(this.support, Blocks.GRASS_BLOCK.defaultBlockState());
            }

            p.teleportTo(flat, 20.5, ground, 20.5, Set.of(), 0.0F, 0.0F, true);
            p.setDeltaMovement(Vec3.ZERO);
            p.fallDistance = 0.0;
            p.setGameMode(GameType.SURVIVAL);

            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
               ItemStack stack = p.getInventory().getItem(i);
               if (stack.getItem() instanceof CloverGrimoireItem) {
                  this.heldBooks.put(i, stack.copy());
                  p.getInventory().setItem(i, ItemStack.EMPTY);
               }
            }

            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("asta"));
            p.setData(CloverAttachments.ANTI_MAGIC_STRAIN, new CloverAntiMagicRules.Meter(60.0, p.level().getGameTime() + 1000000L, -1L));
            return true;
         });
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }
      });
      script.waitFor(
         "bound_and_idle",
         GAME,
         0.0F,
         12.0F,
         mc -> mc.level.dimension() == Level.OVERWORLD
            && mc.player.onGround()
            && !BattleMode.on()
            && BaseBar.shown()
            && CloverHudLayers.antiMagicGauge().visible()
            && CloverPlayerGrimoire.owned(mc.player) == CloverGrimoires.book("asta")
      );
      this.exercise(script, "normal", 1920, 1080, 3);
      this.exercise(script, "small", 854, 480, 2);
      script.action(
         "save_frames_and_restore",
         GAME,
         0.0F,
         (mc, audit) -> {
            Files.write(audit.output().resolve("battle-hud-frames.csv"), this.rows);
            HageQa.onServer(
               mc,
               p -> {
                  p.setData(CloverAttachments.BOUND_GRIMOIRES, this.original);
                  p.setData(CloverAttachments.ANTI_MAGIC_STRAIN, this.originalStrain);
                  this.heldBooks.forEach(p.getInventory()::setItem);
                  p.setGameMode(this.originalMode);
                  MinecraftServer server = p.level().getServer();
                  server.setDifficulty(this.originalDifficulty, true);
                  server.overworld().setBlockAndUpdate(this.support, this.originalSupport);
                  return p.teleportTo(
                     server.getLevel(this.originalLevel),
                     this.originalPosition.x,
                     this.originalPosition.y,
                     this.originalPosition.z,
                     Set.of(),
                     this.originalYaw,
                     this.originalPitch,
                     true
                  );
               }
            );
            mc.player.getInventory().setSelectedSlot(this.originalSlot);
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.width, this.height);
            mc.options.guiScale().set(this.scale);
         }
      );
      script.done(GAME, 0.5F);
   }

   private void exercise(ClientAudit.Script script, String size, int w, int h, int gui) {
      script.action(size + "_viewport", GAME, 0.0F, (mc, audit) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h);
         mc.options.guiScale().set(gui);
      });
      script.waitFor(
         size + "_viewport_ready",
         GAME,
         0.0F,
         8.0F,
         mc -> mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h && mc.getWindow().getGuiScale() == gui
      );
      script.capture(size + "_calm", GAME, 0.4F);
      script.action(size + "_strain_spot_calm", GAME, 0.0F, (mc, audit) -> this.spot(audit, mc, size + "_calm"));
      script.action(size + "_enter", GAME, 0.0F, (mc, audit) -> {
         this.begin(size + "_enter");
         ClientAudit.Script.tapKey(mc, BattleMode.KEY);
      });
      script.capture(size + "_entering", GAME, 0.1F);
      script.waitFor(size + "_open", GAME, 0.0F, 5.0F, mc -> BattleMode.on() && BattleMode.drawnOpening() == 6.0);
      this.summary(script, size + "_enter");
      script.capture(size + "_open", GAME, 0.1F);
      script.action(
         size + "_strain_spot_open",
         GAME,
         0.0F,
         (mc, audit) -> {
            this.spot(audit, mc, size + "_open");
            HageQa.result(
               audit,
               size + "_open_end_state",
               BattleMode.bookFade() == 1.0 && BattleMode.beltDrop() == 61,
               "fade " + BattleMode.bookFade() + ", belt drop " + BattleMode.beltDrop()
            );
         }
      );
      script.action(size + "_leave", GAME, 0.0F, (mc, audit) -> {
         this.begin(size + "_leave");
         ClientAudit.Script.tapKey(mc, BattleMode.KEY);
      });
      script.capture(size + "_leaving", GAME, 0.62F);
      script.waitFor(size + "_closed", GAME, 0.0F, 5.0F, mc -> !BattleMode.on() && !BattleMode.bookBar() && BaseBar.shown());
      this.summary(script, size + "_leave");
      script.action(
         size + "_calm_end_state",
         GAME,
         0.1F,
         (mc, audit) -> HageQa.result(
            audit,
            size + "_calm_end_state",
            BattleMode.bookFade() == 0.0 && BattleMode.beltDrop() == 0,
            "fade " + BattleMode.bookFade() + ", belt drop " + BattleMode.beltDrop()
         )
      );
      script.action(size + "_reverse_enter", GAME, 0.2F, (mc, audit) -> {
         this.begin(size + "_reverse");
         ClientAudit.Script.tapKey(mc, BattleMode.KEY);
      });
      script.waitFor(size + "_inside_handoff", GAME, 0.0F, 5.0F, mc -> BattleMode.drawnOpening() >= 0.8 && BattleMode.drawnOpening() < 2.0 && BattleMode.on());
      script.action(size + "_reverse_leave", GAME, 0.0F, (mc, audit) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.capture(size + "_reversed", GAME, 0.06F);
      script.action(size + "_reverse_enter_again", GAME, 0.04F, (mc, audit) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.waitFor(size + "_reopened", GAME, 0.0F, 6.0F, mc -> BattleMode.on() && BattleMode.drawnOpening() == 6.0);
      script.action(size + "_reverse_out", GAME, 0.0F, (mc, audit) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.waitFor(size + "_calm_again", GAME, 0.0F, 5.0F, mc -> !BattleMode.bookBar() && BaseBar.shown());
      this.summary(script, size + "_reverse");
   }

   private void spot(ClientAudit.Script audit, Minecraft mc, String name) {
      Window win = mc.getWindow();
      CloverTexelFrame f = CloverTexelFrame.of(win.getWidth(), win.getHeight(), win.getGuiScale());
      int barX = BattleModeRules.barX(f.cols());
      int barY = BattleModeRules.barY(f.rows());
      boolean indicator = mc.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR && mc.player.getMainArm() == HumanoidArm.RIGHT;
      int indicatorRight = barX + BaseBarPaint.reach(0.0)[1] + Math.ceilDiv(22 * f.guiScale(), f.t());
      int[] at = CloverAntiMagicGauge.place(f.cols(), f.rows(), f.guiScale(), f.t(), indicator);
      int x = at[0];
      int y = at[1];
      int w = 148;
      int gh = 30;
      CloverHudLayers.Rect vitals = CloverHudLayers.vitalsRect();
      boolean clearBar = x >= barX + 305 + 53 && x >= barX + 334;
      boolean clearBelt = x >= barX + BaseBarPaint.reach(6.0)[1] && (!indicator || x >= indicatorRight);
      boolean clearVitals = x >= vitals.x() + vitals.w() || y >= vitals.y() + vitals.h();
      boolean inWindow = x + w <= f.cols() && y + gh <= f.rows() && y >= barY && y + gh <= barY + 55;
      HageQa.result(
         audit,
         name + "_strain_spot",
         clearBar && clearBelt && clearVitals && inWindow,
         String.format(
            Locale.ROOT,
            "window %dx%d texel %d gui %d indicator %s: strain [%d,%d %dx%d], bar [%d..%d] dodge to %d, belt indicator to %d, vitals [%d,%d %dx%d], cols %d rows %d",
            win.getWidth(),
            win.getHeight(),
            f.t(),
            f.guiScale(),
            indicator,
            x,
            y,
            w,
            gh,
            barX,
            barX + 334,
            barX + 305 + 53,
            indicatorRight,
            vitals.x(),
            vitals.y(),
            vitals.w(),
            vitals.h(),
            f.cols(),
            f.rows()
         )
      );
   }

   private void begin(String name) {
      this.segment = name;
      this.start = this.lastTime = System.nanoTime();
      this.lastDrop = BattleMode.beltDrop();
      this.lastFade = BattleMode.bookFade();
      this.frames = this.worstDrop = 0;
      this.worstFade = this.dropExcess = this.fadeExcess = 0.0;
   }

   private void record() {
      if (this.segment != null) {
         long now = System.nanoTime();
         double dt = (now - this.lastTime) / 1.0E9;
         int drop = BattleMode.beltDrop();
         double fade = BattleMode.bookFade();
         this.worstDrop = Math.max(this.worstDrop, Math.abs(drop - this.lastDrop));
         this.worstFade = Math.max(this.worstFade, Math.abs(fade - this.lastFade));
         this.dropExcess = Math.max(this.dropExcess, Math.abs(drop - this.lastDrop) - 366.0 * dt - 1.0);
         this.fadeExcess = Math.max(this.fadeExcess, Math.abs(fade - this.lastFade) - 6.0 * dt);
         this.frames++;
         this.rows
            .add(
               String.format(
                  Locale.ROOT,
                  "%s,%.3f,%s,%.4f,%d,%.4f,%d",
                  this.segment,
                  (now - this.start) / 1000000.0,
                  BattleMode.on(),
                  BattleMode.drawnOpening(),
                  drop,
                  fade,
                  BaseBar.drawn()[1]
               )
            );
         this.lastTime = now;
         this.lastDrop = drop;
         this.lastFade = fade;
      }
   }

   private void summary(ClientAudit.Script script, String name) {
      script.action(
         name + "_frame_measurements",
         GAME,
         0.0F,
         (mc, audit) -> {
            this.segment = null;
            boolean smooth = this.frames > 10 && this.dropExcess <= 2.0 && this.fadeExcess <= 0.03;
            HageQa.result(
               audit,
               name + "_no_jumps",
               smooth,
               String.format(
                  Locale.ROOT,
                  "%d frames; largest frame step: belt %d texels, fade %.3f; beyond the eased motion's own: belt %.2f texels, fade %.3f",
                  this.frames,
                  this.worstDrop,
                  this.worstFade,
                  this.dropExcess,
                  this.fadeExcess
               )
            );
         }
      );
   }
}
