package com.blockclover.client.qa.scenario;

import com.blockclover.client.loot.ClientLoot;
import com.blockclover.client.loot.LootRevealScreen;
import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.client.ui.CloverStatSheetScreen;
import com.blockclover.client.ui.hud.CloverHudLayers;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.loot.RewardChests;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.loot.TrinketLoot;
import com.blockclover.network.LootRevealPayload;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.EntityHitResult;
import org.lwjgl.glfw.GLFW;

public final class LootRevealScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 2680;
   private static final List<String> QUESTS = List.of("prelude/may_west_fence", "prelude/m7", "prelude/ev_boar");
   private RoadTrinkets.Collection original;
   private Difficulty difficulty;
   private GameType mode;
   private int width;
   private int height;
   private int gui;
   private long[] draws = new long[3];

   @Override
   public String description() {
      return "Loot reveal popup: centred at three sizes, HUD hidden under it, input guard, click and Esc close";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ANY, 0.0F, 60.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else {
            if (mc.player.isDeadOrDying()) {
               mc.player.respawn();
            }

            return mc.gui.screen() == null && mc.player.isAlive();
         }
      });
      s.command("flat_world", GAME, 0.3F, "execute in minecraft:overworld run tp @a 2680.5 -60 2680.5");
      s.waitFor("arrive_on_flat", GAME, 0.3F, 12.0F, mc -> mc.level.dimension() == Level.OVERWORLD);
      s.command("daylight", GAME, 0.1F, "time set noon");
      s.waitFor("no_unlock_moment", ANY, 0.1F, 40.0F, mc -> {
         if (!UnlockMoment.active()) {
            return true;
         } else {
            try {
               ClientAudit.Script.tapKey(mc, 257);
               return false;
            } catch (ReflectiveOperationException var2x) {
               throw new IllegalStateException(var2x);
            }
         }
      });
      s.action("stage", GAME, 0.2F, (mc, a) -> {
         this.width = mc.getWindow().getWidth();
         this.height = mc.getWindow().getHeight();
         this.gui = (Integer)mc.options.guiScale().get();
         HageQa.onServer(mc, p -> {
            this.original = RoadTrinkets.of(p);
            this.difficulty = p.level().getDifficulty();
            this.mode = p.gameMode();
            p.level().getServer().setDifficulty(Difficulty.PEACEFUL, true);
            p.setGameMode(GameType.SURVIVAL);
            p.setHealth(p.getMaxHealth());
            p.setData(CloverAttachments.ROAD_TRINKETS, RoadTrinkets.Collection.EMPTY);
            int y = p.level().getChunk(167, 167).getHeight(Types.MOTION_BLOCKING, 2680, 2680) + 1;
            return p.teleportTo(p.level(), 2680.5, y, 2680.5, Set.of(), 0.0F, 20.0F, true);
         });
      });
      int[][] sizes = new int[][]{{1920, 1080}, {1280, 720}, {854, 480}};

      for (int i = 0; i < sizes.length; i++) {
         int w = sizes[i][0];
         int h = sizes[i][1];
         String size = w + "x" + h;
         String quest = QUESTS.get(i);
         s.action(size + "_viewport", ANY, 0.3F, (mc, a) -> {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h);
            mc.options.guiScale().set(0);
         });
         s.waitFor(size + "_viewport_ready", ANY, 0.0F, 8.0F, mc -> mc.getWindow().getWidth() == w && mc.getWindow().getHeight() == h);
         s.action(
            size + "_award_chest",
            GAME,
            0.3F,
            (mc, a) -> HageQa.result(a, size + "_chest_awarded", HageQa.onServer(mc, p -> TrinketLoot.awardChest(p, quest)).isPresent(), quest)
         );
         s.waitFor(size + "_chest_stands", GAME, 0.0F, 15.0F, mc -> clientChest(mc) != null);
         s.action(size + "_hud_snapshot", GAME, 0.6F, (mc, a) -> this.snapshot(mc));
         s.waitFor(size + "_hud_drawing", GAME, 0.2F, 8.0F, mc -> this.advanced());
         s.capture("hud_before_" + size, GAME, 0.2F);
         s.action(size + "_owner_clicks_chest", GAME, 0.2F, (mc, a) -> {
            RewardChestEntity c = clientChest(mc);
            mc.gameMode.interact(mc.player, c, new EntityHitResult(c, c.position().add(0.0, 0.5, 0.0)), InteractionHand.MAIN_HAND);
         });
         s.waitFor(size + "_popup_opens", ANY, 0.0F, 8.0F, mc -> LootRevealScreen.current() != null && this.snapshot(mc));
         s.action(size + "_guard_ignores_click_and_esc", ANY, 0.0F, (mc, a) -> {
            LootRevealScreen popup = LootRevealScreen.current();
            boolean guarded = popup.guarded();
            click(popup, 4.0, 4.0);
            popup.keyPressed(new KeyEvent(256, 0, 0));
            popup.keyReleased(new KeyEvent(256, 0, 0));
            HageQa.result(a, size + "_click_and_esc_in_guard_do_not_close", guarded && LootRevealScreen.current() == popup, "guarded " + guarded);
         });
         s.waitFor(
            size + "_guard_over",
            ANY,
            0.0F,
            6.0F,
            mc -> LootRevealScreen.current() != null && !LootRevealScreen.current().guarded() && LootRevealScreen.current().showing()
         );
         s.capture("chest_popup_" + size, ANY, 0.3F);
         s.action(
            size + "_centred_and_hud_hidden",
            ANY,
            0.0F,
            (mc, a) -> {
               HageQa.result(a, size + "_centred", centred(mc), centre(mc));
               HageQa.result(
                  a,
                  size + "_hud_hidden_while_open",
                  Arrays.equals(this.draws, CloverHudLayers.DRAWS),
                  Arrays.toString(this.draws) + " -> " + Arrays.toString(CloverHudLayers.DRAWS)
               );
               click(LootRevealScreen.current(), 4.0, 4.0);
               HageQa.result(
                  a, size + "_click_after_guard_closes", LootRevealScreen.current() == null && mc.gui.screen() == null, String.valueOf(mc.gui.screen())
               );
            }
         );
         s.waitFor(size + "_hud_restored", GAME, 0.2F, 8.0F, mc -> this.advanced());
         s.capture("hud_after_" + size, GAME, 0.2F);
         staged(
            s,
            size + "_four",
            new LootRevealPayload(
               false,
               "major",
               "",
               List.of(
                  new LootRevealPayload.Piece("qa_reveal_1", "ox_hide_cuff", "common", false),
                  new LootRevealPayload.Piece("qa_reveal_2", "wellstone_pendant", "uncommon", false),
                  new LootRevealPayload.Piece("qa_reveal_3", "frost_clasp", "uncommon", false),
                  new LootRevealPayload.Piece("qa_reveal_4", "elder_leaf_circlet", "rare", false)
               )
            )
         );
         s.capture("four_" + size, ANY, 0.3F);
         s.action(size + "_four_esc_closes", ANY, 0.0F, (mc, a) -> {
            boolean centred = centred(mc);
            String at = centre(mc);
            LootRevealScreen.current().keyPressed(new KeyEvent(256, 0, 0));
            HageQa.result(a, size + "_four_centred", centred, at);
            HageQa.result(a, size + "_esc_after_guard_closes", LootRevealScreen.current() == null && mc.gui.screen() == null, String.valueOf(mc.gui.screen()));
         });
         staged(
            s,
            size + "_tiers",
            new LootRevealPayload(
               false,
               "major",
               "",
               List.of(
                  new LootRevealPayload.Piece("qa_reveal_5", "ox_hide_cuff", "common", false),
                  new LootRevealPayload.Piece("qa_reveal_6", "ember_band", "uncommon", false),
                  new LootRevealPayload.Piece("qa_reveal_7", "chapel_bell_ring", "rare", false),
                  new LootRevealPayload.Piece("qa_reveal_8", "wellstone_pendant", "epic", false),
                  new LootRevealPayload.Piece("qa_reveal_9", "wheat_plait_band", "legendary", false),
                  new LootRevealPayload.Piece("qa_reveal_10", "lamplighters_circlet", "mythic", false)
               )
            )
         );
         s.capture("tiers_" + size, ANY, 0.3F);
         boolean view = i == 0;
         s.action(
            size + "_tiers_button",
            ANY,
            0.0F,
            (mc, a) -> {
               boolean centred = centred(mc);
               String at = centre(mc);
               LootRevealScreen popup = LootRevealScreen.current();
               double[] c = popup.controlCentre(view ? "collection" : "close");
               click(popup, c[0], c[1]);
               HageQa.result(a, size + "_tiers_centred", centred, at);
               if (view) {
                  HageQa.result(
                     a, "view_collection_click_opens_the_collection", mc.gui.screen() instanceof CloverStatSheetScreen, String.valueOf(mc.gui.screen())
                  );
               } else {
                  HageQa.result(a, size + "_close_button_closes", mc.gui.screen() == null, String.valueOf(mc.gui.screen()));
               }

               mc.gui.setScreen(null);
            }
         );
      }

      s.action("restore", ANY, 0.3F, (mc, a) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.width, this.height);
         mc.options.guiScale().set(this.gui);
         ClientLoot.PENDING.clear();
         HageQa.onServer(mc, p -> {
            RewardChestEntity c = RewardChests.standing(p);
            p.setData(CloverAttachments.ROAD_TRINKETS, this.original);
            if (c != null) {
               c.discard();
            }

            RewardChests.opened().forEach(Entity::discard);
            p.level().getServer().setDifficulty(this.difficulty, true);
            p.setGameMode(this.mode);
            CloverStats.apply(p);
            return null;
         });
      });
      s.done(ANY, 0.5F);
   }

   private static void staged(ClientAudit.Script s, String name, LootRevealPayload payload) {
      s.action(name + "_payload", GAME, 0.4F, (mc, a) -> ClientLoot.receive(payload));
      s.waitFor(
         name + "_shows",
         ANY,
         0.0F,
         8.0F,
         mc -> LootRevealScreen.current() != null && !LootRevealScreen.current().guarded() && LootRevealScreen.current().showing()
      );
   }

   static void click(LootRevealScreen popup, double x, double y) {
      popup.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)), false);
   }

   private boolean snapshot(Minecraft mc) {
      this.draws = (long[])CloverHudLayers.DRAWS.clone();
      return true;
   }

   private boolean advanced() {
      long[] now = CloverHudLayers.DRAWS;
      return now[0] > this.draws[0] && now[1] > this.draws[1] && now[2] > this.draws[2];
   }

   private static boolean centred(Minecraft mc) {
      int[] d = LootRevealScreen.current().drawn();
      int t = QuestHud.frame().t();
      return Math.abs(d[0] + d[2] / 2.0 - mc.getWindow().getWidth() / 2.0) <= t
         && Math.abs(d[1] + d[3] / 2.0 - mc.getWindow().getHeight() / 2.0) <= t
         && d[0] >= 0
         && d[1] >= 0
         && d[0] + d[2] <= mc.getWindow().getWidth()
         && d[1] + d[3] <= mc.getWindow().getHeight();
   }

   private static String centre(Minecraft mc) {
      int[] d = LootRevealScreen.current().drawn();
      return "frame " + Arrays.toString(d) + " in " + mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight() + ", texel " + QuestHud.frame().t();
   }

   static RewardChestEntity clientChest(Minecraft mc) {
      if (mc.level != null && mc.player != null) {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof RewardChestEntity c && !c.isOpen()) {
               return c;
            }
         }

         return null;
      } else {
         return null;
      }
   }
}
