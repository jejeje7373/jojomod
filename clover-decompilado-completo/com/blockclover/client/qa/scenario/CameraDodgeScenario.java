package com.blockclover.client.qa.scenario;

import com.blockclover.client.combat.ClientDodge;
import com.blockclover.client.combat.ClientDodgePose;
import com.blockclover.client.magic.ClientMarsDefense;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CloverDodgePayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.google.gson.GsonBuilder;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Post;
import net.neoforged.neoforge.client.settings.KeyModifier;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

public final class CameraDodgeScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   static final double MAX_STEP = 0.25;
   static final double MAX_LEAD = 0.35;
   private static final String[] NAMES = new String[]{"left", "right", "front", "back"};
   private static final int[][] DIRS = new int[][]{{-1, 0}, {1, 0}, {0, 1}, {0, -1}};
   private static final Vec3 LANE = new Vec3(400.5, -60.0, 400.5);
   private final List<double[]> frames = new ArrayList<>();
   private final Map<String, Object> report = new LinkedHashMap<>();
   private boolean recording;
   private long before;
   private Vec3 restOffset = Vec3.ZERO;
   private CloverPlayerGrimoire books = CloverPlayerGrimoire.NONE;

   @Override
   public String description() {
      return "Dodge camera: the shoulder camera follows the drawn dodge in four directions with no per-frame jump";
   }

   @Override
   public void build(ClientAudit.Script script) {
      int[] clear = new int[]{0};
      script.waitFor("screens_closed", ClientAudit.AnyScreen.class, 0.5F, 15.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         clear[0] = mc.gui.screen() == null ? clear[0] + 1 : 0;
         return clear[0] >= 40;
      });
      script.action("stage", GAME, 0.2F, (mc, s) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         ClientMarsDefense.DODGE.setKeyModifierAndCode(KeyModifier.NONE, ClientMarsDefense.DODGE.getDefaultKey());
         KeyMapping.resetMapping();
         NeoForge.EVENT_BUS.addListener(Post.class, e -> this.sample(Minecraft.getInstance()));
      });
      script.command("flat_world", GAME, 0.3F, "execute in minecraft:overworld run tp @a 400.5 -60 400.5 0 9");
      script.waitFor("in_flat_world", GAME, 0.6F, 20.0F, mc -> mc.level.dimension() == Level.OVERWORLD && mc.player.getX() > 390.0);
      script.action("save_books", GAME, 0.1F, (mc, s) -> this.books = HageQa.onServer(mc, CloverPlayerGrimoire::of));
      this.equip(script, "mars");

      for (int i = 0; i < NAMES.length; i++) {
         this.dodge(script, "mars_" + NAMES[i], DIRS[i][0], DIRS[i][1]);
      }

      this.equip(script, "heath");

      for (int i = 0; i < NAMES.length; i++) {
         this.dodge(script, "heath_" + NAMES[i], DIRS[i][0], DIRS[i][1]);
      }

      script.action("leave_battle", GAME, 0.2F, (mc, s) -> {
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
      script.action("restore_books", GAME, 0.4F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
         CloverPages.refresh(p);
         return null;
      }));
      script.action(
         "write",
         GAME,
         0.2F,
         (mc, s) -> Files.writeString(s.output().resolve("dodge-camera-frames.json"), new GsonBuilder().setPrettyPrinting().create().toJson(this.report))
      );
      script.done(GAME, 0.4F);
   }

   private void dodge(ClientAudit.Script script, String name, int side, int forward) {
      script.action(name + "_lane", GAME, 0.2F, (mc, s) -> HageQa.onServer(mc, p -> {
         p.setGameMode(GameType.SURVIVAL);
         p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         p.setDeltaMovement(Vec3.ZERO);
         return p.teleportTo(p.level(), LANE.x, LANE.y, LANE.z, Set.of(), 0.0F, 9.0F, true);
      }));
      script.waitFor(name + "_settled", GAME, 1.2F, 6.0F, mc -> mc.player.onGround() && mc.player.position().distanceTo(LANE) < 0.1);
      script.action(name + "_press", GAME, 0.8F, (mc, s) -> {
         this.restOffset = cameraOffset(mc);
         this.frames.clear();
         this.recording = true;
         CloverDodgePayload last = ClientDodge.accepted(mc.player);
         this.before = last == null ? Long.MIN_VALUE : last.startTick();
         keys(mc, side, forward, true);
         press(mc, ClientMarsDefense.DODGE.getKey().getValue(), true);
         press(mc, ClientMarsDefense.DODGE.getKey().getValue(), false);
      });
      script.waitFor(name + "_accepted", GAME, 0.0F, 3.0F, mc -> {
         CloverDodgePayload d = ClientDodge.accepted(mc.player);
         return d != null && d.startTick() > this.before;
      });
      script.action(name + "_release", GAME, 0.4F, (mc, s) -> keys(mc, side, forward, false));
      script.action(
         name + "_check",
         GAME,
         1.6F,
         (mc, s) -> {
            this.recording = false;
            CloverDodgePayload d = ClientDodge.accepted(mc.player);
            Vec3 dir = d == null ? Vec3.ZERO : d.travel().multiply(1.0, 0.0, 1.0).normalize();
            double worst = 0.0;
            double lead = 0.0;
            double travel = d == null ? 0.0 : d.travel().horizontalDistance();
            List<double[]> kept = new ArrayList<>(this.frames);

            for (int i = 1; i < kept.size(); i++) {
               double[] a = kept.get(i - 1);
               double[] b = kept.get(i);
               worst = Math.max(worst, Math.hypot(b[1] - a[1], b[3] - a[3]));
            }

            for (double[] f : kept) {
               Vec3 ahead = new Vec3(f[1] - f[4] - this.restOffset.x, 0.0, f[3] - f[6] - this.restOffset.z);
               lead = Math.max(lead, ahead.dot(dir));
            }

            Vec3 end = cameraOffset(mc).subtract(this.restOffset);
            boolean settled = end.horizontalDistance() < 0.05;
            this.report.put(name, Map.of("frames", kept, "worstStep", worst, "lead", lead, "travel", travel, "endOffset", end.horizontalDistance()));
            HageQa.result(
               s,
               "dodge_" + name,
               d != null && travel > 1.0 && kept.size() > 20 && worst <= 0.25 && lead <= 0.35 && settled,
               String.format(
                  Locale.ROOT,
                  "travel %.2f, %d frames, worst step %.3f (limit %.2f), lead %.3f (limit %.2f), ends %.3f off its rest offset",
                  travel,
                  kept.size(),
                  worst,
                  0.25,
                  lead,
                  0.35,
                  end.horizontalDistance()
               )
            );
         }
      );
   }

   private void equip(ClientAudit.Script script, String edition) {
      script.action("bind_" + edition, GAME, 0.2F, (mc, s) -> HageQa.onServer(mc, p -> {
         CloverPlayerGrimoire.bind(p, CloverGrimoires.book(edition));
         CloverPages.refresh(p);
         CloverMana.fill(p);
         return null;
      }));
      script.waitFor(edition + "_bound", GAME, 0.2F, 25.0F, mc -> {
         if (!CloverPlayerGrimoire.is(mc.player, edition)) {
            return false;
         } else if (!UnlockMoment.active()) {
            return true;
         } else {
            try {
               ClientAudit.Script.tapKey(mc, 257);
               return false;
            } catch (ReflectiveOperationException var3) {
               throw new IllegalStateException(var3);
            }
         }
      });
      script.action(edition + "_battle", GAME, 0.3F, (mc, s) -> {
         if (!BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }
      });
      script.waitFor(edition + "_battle_on", GAME, 0.2F, 5.0F, mc -> BattleMode.on());
   }

   private static Vec3 cameraOffset(Minecraft mc) {
      float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      Vec3 feet = mc.player.getPosition(partial);
      return mc.gameRenderer.mainCamera().position().subtract(ClientDodgePose.renderFeet(mc.player, partial, feet));
   }

   private void sample(Minecraft mc) {
      if (this.recording && mc.player != null && mc.level != null) {
         float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         Vec3 feet = mc.player.getPosition(partial);
         Vec3 body = ClientDodgePose.renderFeet(mc.player, partial, feet);
         Vec3 cam = mc.gameRenderer.mainCamera().position();
         this.frames.add(new double[]{(float)mc.level.getGameTime() + partial, cam.x, cam.y, cam.z, body.x, body.y, body.z, feet.x, feet.z});
      }
   }

   private static void keys(Minecraft mc, int side, int forward, boolean down) throws Exception {
      if (side != 0) {
         press(mc, (side > 0 ? mc.options.keyRight : mc.options.keyLeft).getKey().getValue(), down);
      }

      if (forward != 0) {
         press(mc, (forward > 0 ? mc.options.keyUp : mc.options.keyDown).getKey().getValue(), down);
      }
   }

   private static void press(Minecraft mc, int key, boolean down) throws Exception {
      Method keyPress = KeyboardHandler.class.getDeclaredMethod("keyPress", long.class, int.class, KeyEvent.class);
      keyPress.setAccessible(true);
      int modifiers = key == 342 && down ? 4 : 0;
      keyPress.invoke(mc.keyboardHandler, mc.getWindow().handle(), down ? 1 : 0, new KeyEvent(key, GLFW.glfwGetKeyScancode(key), modifiers));
   }
}
