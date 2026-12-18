package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BaseBar;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.PageLocks;
import com.blockclover.registry.CloverAttachments;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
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

public final class BattleBarMotionScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private final boolean baseline;
   private final List<String> rows = new ArrayList<>();
   private final List<Double> phases = new ArrayList<>();
   private String segment;
   private long start;
   private long lastTime;
   private double lastPhase;
   private double worstExcess;
   private CloverPlayerGrimoire original;
   private PageLocks originalLocks;
   private final Map<Integer, ItemStack> heldBooks = new HashMap<>();
   private GameType originalMode;
   private ResourceKey<Level> originalLevel;
   private Vec3 originalPosition;
   private float originalYaw;
   private float originalPitch;
   private int originalSlot;
   private BlockPos support;
   private BlockState originalSupport;
   private int width;
   private int height;
   private int scale;
   private int firstPaint;
   private int expectedSlot;
   private long previousPress;

   public BattleBarMotionScenario(boolean baseline) {
      this.baseline = baseline;
   }

   @Override
   public String description() {
      return "Battle bar opening, closing, rapid reversal and live keyboard ownership at two GUI sizes";
   }

   @Override
   public void build(ClientAudit.Script script) {
      NeoForge.EVENT_BUS.addListener(Post.class, e -> this.record());
      this.rows.add("segment,elapsed_ms,battle,opening_pose,changed_pixel_buffers");
      script.waitFor("traveler_ready", ClientAudit.AnyScreen.class, 0.0F, 18.0F, mc -> {
         if (mc.gui.screen() instanceof DeathScreen && mc.player != null) {
            mc.player.respawn();
         }

         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.gui.screen() == null && mc.player != null && mc.player.isAlive();
      });
      script.action("stage", GAME, 0.0F, (mc, audit) -> {
         this.width = mc.getWindow().getScreenWidth();
         this.height = mc.getWindow().getScreenHeight();
         this.scale = (Integer)mc.options.guiScale().get();
         this.originalSlot = mc.player.getInventory().getSelectedSlot();
         HageQa.onServer(mc, p -> {
            this.original = CloverPlayerGrimoire.of(p);
            this.originalLocks = (PageLocks)p.getData(CloverAttachments.PAGE_LOCKS);
            this.originalMode = p.gameMode();
            this.originalLevel = p.level().dimension();
            this.originalPosition = p.position();
            this.originalYaw = p.getYRot();
            this.originalPitch = p.getXRot();
            ServerLevel flat = p.level().getServer().overworld();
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

            CloverPlayerGrimoire.bind(p, CloverGrimoires.book("magna"));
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
            && CloverPlayerGrimoire.owned(mc.player) == CloverGrimoires.book("magna")
      );
      this.exercise(script, "normal", 1920, 1080, 3);
      this.exercise(script, "small", 854, 480, 2);
      script.action("unbound_belt", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         p.removeData(CloverAttachments.BOUND_GRIMOIRES);
         return true;
      }));
      script.waitFor("no_book", GAME, 0.0F, 5.0F, mc -> CloverPlayerGrimoire.owned(mc.player) == null && BaseBar.shown());
      this.belt(script, "small_belt");
      script.action("normal_belt_viewport", GAME, 0.0F, (mc, audit) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1920, 1080);
         mc.options.guiScale().set(3);
      });
      script.waitFor("normal_belt_ready", GAME, 0.0F, 8.0F, mc -> mc.getWindow().getWidth() == 1920 && mc.getWindow().getGuiScale() == 3);
      this.belt(script, "normal_belt");
      script.action(
         "save_frames_and_restore",
         GAME,
         0.0F,
         (mc, audit) -> {
            Files.write(audit.output().resolve("battle-bar-frames.csv"), this.rows);
            HageQa.onServer(
               mc,
               p -> {
                  p.setData(CloverAttachments.BOUND_GRIMOIRES, this.original);
                  p.setData(CloverAttachments.PAGE_LOCKS, this.originalLocks);
                  this.heldBooks.forEach(p.getInventory()::setItem);
                  p.setGameMode(this.originalMode);
                  p.level().getServer().overworld().setBlockAndUpdate(this.support, this.originalSupport);
                  return p.teleportTo(
                     p.level().getServer().getLevel(this.originalLevel),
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

   private void belt(ClientAudit.Script script, String size) {
      script.action(size + "_open_and_select", GAME, 0.0F, (mc, audit) -> {
         this.begin(size + "_open");
         ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         this.expectedSlot = mc.player.getInventory().getSelectedSlot() == 4 ? 3 : 4;
         ClientAudit.Script.tapKey(mc, mc.options.keyHotbarSlots[this.expectedSlot]);
      });
      script.check(
         size + "_input",
         GAME,
         0.0F,
         mc -> BattleMode.on() && !BattleMode.bookBar() && BaseBar.shown() && mc.player.getInventory().getSelectedSlot() == this.expectedSlot
      );
      script.waitFor(size + "_opened", GAME, 0.0F, 5.0F, mc -> BattleMode.drawnOpening() == 6.0);
      this.summary(script, size + "_open", true);
      script.capture(size + "_open", GAME, 0.1F);
      script.action(size + "_leave", GAME, 0.0F, (mc, audit) -> {
         this.begin(size + "_close");
         ClientAudit.Script.tapKey(mc, BattleMode.KEY);
      });
      script.waitFor(size + "_closed", GAME, 0.0F, 5.0F, mc -> !BattleMode.on() && BattleMode.drawnOpening() == 0.0);
      this.summary(script, size + "_close", true);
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
      script.action(size + "_B_and_slot_together", GAME, 0.6F, (mc, audit) -> {
         this.begin(size + "_open");
         this.previousPress = BattleMode.lastPressedTick();
         ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         ClientAudit.Script.tapKey(mc, BattleMode.SLOTS[1]);
      });
      script.check(
         size + "_slot_on_first_tick",
         GAME,
         0.61F,
         mc -> BattleMode.on() && BattleMode.lastPressedSlot() == 1 && BattleMode.lastPressedTick() > this.previousPress && BattleMode.drawnOpening() < 6.0
      );
      script.capture(size + "_mid_open", GAME, 0.78F);
      script.waitFor(size + "_open", GAME, 0.0F, 5.0F, mc -> BattleMode.drawnOpening() == 6.0 && BattleMode.on());
      this.summary(script, size + "_open", true);
      script.capture(size + "_fully_open", GAME, 0.1F);
      script.action(size + "_B_and_vanilla_slot", GAME, 0.2F, (mc, audit) -> {
         this.begin(size + "_close");
         ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         this.expectedSlot = mc.player.getInventory().getSelectedSlot() == 7 ? 6 : 7;
         ClientAudit.Script.tapKey(mc, mc.options.keyHotbarSlots[this.expectedSlot]);
      });
      script.check(
         size + "_vanilla_slot_on_first_tick",
         GAME,
         0.21F,
         mc -> !BattleMode.on() && mc.player.getInventory().getSelectedSlot() == this.expectedSlot && BattleMode.drawnOpening() > 0.0
      );
      script.waitFor(size + "_closed", GAME, 0.0F, 5.0F, mc -> !BattleMode.bookBar() && BaseBar.shown());
      this.summary(script, size + "_close", true);
      script.action(size + "_start_reversal", GAME, 0.2F, (mc, audit) -> {
         this.begin(size + "_reverse");
         ClientAudit.Script.tapKey(mc, BattleMode.KEY);
      });
      script.waitFor(size + "_opening_started", GAME, 0.0F, 5.0F, mc -> BattleMode.drawnOpening() >= 1.0 && BattleMode.on());
      script.action(size + "_reverse_at_partial", GAME, 0.0F, (mc, audit) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.capture(size + "_reversed", GAME, 0.09F);
      script.action(size + "_reverse_again", GAME, 0.12F, (mc, audit) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.waitFor(size + "_reopened", GAME, 0.0F, 6.0F, mc -> BattleMode.on() && BattleMode.drawnOpening() == 6.0);
      this.summary(script, size + "_reverse", false);
      script.action(size + "_leave", GAME, 0.0F, (mc, audit) -> ClientAudit.Script.tapKey(mc, BattleMode.KEY));
      script.waitFor(size + "_calm_again", GAME, 0.0F, 5.0F, mc -> !BattleMode.bookBar() && BaseBar.shown());
   }

   private void begin(String name) {
      this.segment = name;
      this.start = System.nanoTime();
      this.lastTime = this.start;
      this.lastPhase = BattleMode.drawnOpening();
      this.firstPaint = BattleMode.barPaints();
      this.worstExcess = 0.0;
      this.phases.clear();
   }

   private void record() {
      if (this.segment != null) {
         long now = System.nanoTime();
         double p = BattleMode.drawnOpening();
         double travel = Math.abs(p - this.lastPhase);
         double dt = (now - this.lastTime) / 1.0E9;
         this.worstExcess = Math.max(this.worstExcess, travel - 8.0 * dt);
         this.phases.add(p);
         this.rows
            .add(
               String.format(
                  Locale.ROOT, "%s,%.3f,%s,%.4f,%d", this.segment, (now - this.start) / 1000000.0, BattleMode.on(), p, BattleMode.barPaints() - this.firstPaint
               )
            );
         this.lastTime = now;
         this.lastPhase = p;
      }
   }

   private void summary(ClientAudit.Script script, String name, boolean full) {
      script.action(
         name + "_frame_measurements",
         GAME,
         0.0F,
         (mc, audit) -> {
            this.segment = null;
            long distinct = this.phases.stream().distinct().count();
            int paints = BattleMode.barPaints() - this.firstPaint;
            boolean smooth = (!full || distinct > 7L && paints > 7) && this.worstExcess < 0.45;
            HageQa.result(
               audit,
               name + "_motion",
               this.baseline || smooth,
               String.format(
                  Locale.ROOT,
                  "%d native frames, %d different poses, %d changed pixel buffers, %.3f maximum pose movement beyond elapsed frame time",
                  this.phases.size(),
                  distinct,
                  paints,
                  this.worstExcess
               )
            );
         }
      );
   }
}
