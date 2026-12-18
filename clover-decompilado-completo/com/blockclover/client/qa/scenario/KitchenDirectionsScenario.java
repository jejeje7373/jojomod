package com.blockclover.client.qa.scenario;

import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.farming.ClientFarming;
import com.blockclover.client.farming.KitchenGuidance;
import com.blockclover.client.farming.KitchenInput;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestClientModel;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.client.quest.QuestUiQa;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.farming.FarmBasket;
import com.blockclover.farming.FarmCatalog;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.farming.kitchen.KitchenPlan;
import com.blockclover.network.KitchenCookPayload;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.registry.CloverAttachments;
import com.mojang.blaze3d.platform.InputConstants.Key;
import com.mojang.blaze3d.platform.InputConstants.Type;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

public final class KitchenDirectionsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private final Set<Integer> drawn = new HashSet<>();
   private KitchenGuidance.Guide guide;
   private boolean edge;
   private int x;
   private int y;
   private int width;
   private int height;
   private int scale;
   private float rotation;
   private FarmBasket basket;
   private String story;
   private Key sneakKey;
   private KeyModifier sneakModifier;
   private KitchenBot bot;

   @Override
   public String description() {
      return "Cooking pointer at both UI sizes and every step of all five dishes in the actual stove camera";
   }

   @Override
   public long timeoutSeconds() {
      return 480L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("world_ready", ClientAudit.AnyScreen.class, 0.2F, 20.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.gui.screen() == null && mc.player != null;
      });
      s.action("churchyard", GAME, 0.1F, (mc, log) -> {
         this.width = mc.getWindow().getScreenWidth();
         this.height = mc.getWindow().getScreenHeight();
         this.scale = (Integer)mc.options.guiScale().get();
         this.sneakKey = mc.options.keyShift.getKey();
         this.sneakModifier = mc.options.keyShift.getKeyModifier();
         mc.options.keyShift.setKeyModifierAndCode(KeyModifier.NONE, Type.KEYSYM.getOrCreate(86));
         KeyMapping.resetMapping();
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1680, 945);
         mc.options.guiScale().set(3);
         this.basket = HageQa.onServer(mc, p -> {
            this.story = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            QuestQa.reset(p);
            QuestQa.complete(p, "prelude/m1");
            QuestQa.start(p, "prelude/m2");
            return (FarmBasket)p.getData(CloverAttachments.FARM_BASKET);
         });
         QuestClientModel.track("prelude/m2");
         HageQa.teleport(mc, KitchenParts.STAND.x, KitchenParts.STAND.y, KitchenParts.STAND.z, 180.0F, 12.0F, GameType.SURVIVAL);
         KitchenInput.observeGuide((g, e, px, py, r) -> {
            this.guide = g;
            this.edge = e;
            this.x = px;
            this.y = py;
            this.rotation = r;
            KitchenCookPayload cook = KitchenCooks.own();
            KitchenPlan.KitchenStep expected = KitchenPlan.plans().get(cook.recipe()).steps().get(cook.index());
            AABB bounds = KitchenParts.PARTS.get(expected.part()).box();
            if (expected.equals(g.step()) && bounds.getCenter().distanceToSqr(g.world()) < 1.0E-8 && CloverTaskCamera.ownsCustomFirstPerson()) {
               this.drawn.add(cook.index());
            }
         });
      });
      s.command("noon", GAME, 0.2F, "execute in blockclover:hage run time set noon");
      s.waitFor("stove_loaded", GAME, 0.5F, 85.0F, HageQa.settled(KitchenParts.STAND.x, KitchenParts.STAND.z, 2));

      for (String recipe : FarmCatalog.recipes().keySet()) {
         this.cook(s, recipe);
      }

      s.action("restore", GAME, 0.2F, (mc, log) -> {
         KitchenInput.observeGuide(null);
         KitchenBot.release(mc);
         mc.options.keyShift.setKeyModifierAndCode(this.sneakModifier, this.sneakKey);
         KeyMapping.resetMapping();
         mc.options.guiScale().set(this.scale);
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), this.width, this.height);
         HageQa.onServer(mc, p -> {
            p.setData(CloverAttachments.FARM_BASKET, this.basket);
            QuestQa.load(p, this.story);
            return null;
         });
      });
      s.done(GAME, 0.3F);
   }

   private void cook(ClientAudit.Script s, String id) {
      s.action(id + "_ingredients", GAME, 0.15F, (mc, log) -> {
         this.drawn.clear();
         this.guide = null;
         this.bot = new KitchenBot();
         HageQa.onServer(mc, p -> {
            p.setData(CloverAttachments.FARM_BASKET, FarmBasket.packed(1, FarmCatalog.recipes().get(id).ingredients()));
            return null;
         });
      });
      int[] stable = new int[]{0};
      s.waitFor(id + "_aim_at_stove", GAME, 0.3F, 15.0F, mc -> CloverTaskCamera.state()[0] < 0.001 && StoveCameraScenario.aimAt(mc, KitchenBot.STOVE, stable));
      s.action(id + "_use", GAME, 0.1F, (mc, log) -> KeyMapping.click(mc.options.keyUse.getKey()));
      s.waitFor(id + "_list", GAME, 0.2F, 8.0F, mc -> KitchenInput.list() && CloverTaskCamera.ownsCustomFirstPerson() && CloverTaskCamera.state()[0] > 0.999);
      if (id.equals("boiled_tatoes")) {
         s.check("active_stove_close_binding_is_v", GAME, 0.15F, mc -> mc.options.keyShift.getTranslatedKeyMessage().getString().equalsIgnoreCase("V"));
         s.capture("normal_dish_list_rebound_v", GAME, 0.2F);
      }

      s.waitFor(id + "_select", GAME, 0.1F, 6.0F, mc -> {
         if (!id.equals(KitchenInput.selected())) {
            KitchenBot.wheel(mc, -1.0);
         }

         return id.equals(KitchenInput.selected());
      });
      s.action(id + "_start", GAME, 0.1F, (mc, log) -> ClientAudit.Script.tapKey(mc, 257));
      s.waitFor(id + "_first_step", GAME, 0.1F, 8.0F, mc -> this.guide != null && KitchenCooks.own() != null);
      if (id.equals("boiled_tatoes")) {
         this.sampleSize(s, "normal", 1680, 945, 3);
         this.sampleSize(s, "small", 854, 480, 2);
         s.action("match_previous_stove_window", GAME, 0.1F, (mc, log) -> {
            GLFW.glfwSetWindowSize(mc.getWindow().handle(), 1280, 720);
            mc.options.guiScale().set(3);
         });
         s.waitFor("take_jug_with_use", GAME, 0.3F, 10.0F, mc -> {
            if (KitchenCooks.own().index() == 0) {
               this.bot.tick(mc, id);
            }

            return KitchenCooks.own().index() == 1;
         });
         s.capture("carry_jug_turn_to_pot", GAME, 0.25F);
         s.action("aim_at_pot", GAME, 0.3F, (mc, log) -> KitchenBot.look(mc, KitchenBot.part("vessel")));
         s.waitFor("hold_use_to_pour", GAME, 0.2F, 8.0F, mc -> {
            this.bot.tick(mc, id);
            KitchenCookPayload own = KitchenCooks.own();
            return own != null && own.index() == 1 && own.held(mc.level.getGameTime()) >= 4.0;
         });
         s.capture("pour_into_pot", GAME, 0.0F);
      }

      s.waitFor(id + "_prepare", GAME, 0.1F, 100.0F, mc -> {
         if (KitchenCooks.own() == null) {
            return true;
         } else {
            this.bot.tick(mc, id);
            return false;
         }
      });
      s.action(id + "_check_all_steps", GAME, 0.2F, (mc, log) -> {
         KitchenBot.release(mc);
         int count = KitchenPlan.plans().get(id).steps().size();
         HageQa.result(log, id + "_all_targets_in_actual_camera", this.drawn.size() == count, "drawn " + this.drawn + " of " + count);
         HageQa.result(log, id + "_packed", ClientFarming.state().basket().contains(id), ClientFarming.state().basket().toString());
      });
   }

   private void sampleSize(ClientAudit.Script s, String size, int w, int h, int gs) {
      s.action(size + "_window", GAME, 0.2F, (mc, log) -> {
         GLFW.glfwSetWindowSize(mc.getWindow().handle(), w, h);
         mc.options.guiScale().set(gs);
      });
      s.waitFor(size + "_size", GAME, 0.25F, 6.0F, mc -> mc.getWindow().getScreenWidth() == w && mc.getWindow().getGuiScale() == gs);

      for (int turn : new int[]{0, 83, -83, 167}) {
         String name = size + switch (turn) {
            case -83 -> "_right";
            case 0 -> "_on_jug";
            case 83 -> "_left";
            default -> "_behind";
         };
         s.action(name + "_look", GAME, 0.15F, (mc, log) -> {
            KitchenBot.look(mc, KitchenBot.part("jug"));
            mc.player.setYRot(Mth.wrapDegrees(mc.player.getYRot() + turn));
            mc.player.yRotO = mc.player.getYRot();
         });
         s.action(
            name + "_position",
            GAME,
            0.65F,
            (mc, log) -> {
               CloverTexelFrame frame = CloverTexelFrame.of(mc.getWindow().getWidth(), mc.getWindow().getHeight(), mc.getWindow().getGuiScale());
               double cx = frame.cols() * 0.5;
               double cy = frame.rows() * 0.5;
               boolean correct = this.guide != null
                  && this.guide.part().equals("jug")
                  && CloverTaskCamera.ownsCustomFirstPerson()
                  && this.x > 8
                  && this.x < frame.cols() - 8
                  && this.y > 8
                  && this.y < frame.rows() - 8;
               int gap = 13 + (int)Math.ceil(8.0 * frame.guiScale() / frame.t());
               if (correct && turn == 0) {
                  correct = !this.edge && Math.abs(this.x - cx) < 5.0 && Math.abs(this.y + gap - cy) < 5.0;
               }

               if (correct && turn != 0) {
                  correct = this.edge
                     && Math.signum(this.x - cx) == -Math.signum((float)turn)
                     && Math.signum(-Math.sin(this.rotation)) == -Math.signum((float)turn)
                     && (turn != 167 || this.guide.placement() == KitchenGuidance.Placement.BEHIND);
               }

               HageQa.result(
                  log,
                  name + "_pointer",
                  correct,
                  "target="
                     + this.guide
                     + " draw="
                     + this.x
                     + ","
                     + this.y
                     + " rotation="
                     + this.rotation
                     + " edge="
                     + this.edge
                     + " grid="
                     + frame.cols()
                     + "x"
                     + frame.rows()
               );
            }
         );
         s.capture(name, GAME, 0.1F);
         if (turn == 0) {
            s.action(size + "_open_chat", GAME, 0.2F, (mc, log) -> {
               if (size.equals("normal")) {
                  mc.gui.hud.getChat().addClientSystemMessage(Component.literal("I'm at the churchyard stove."));
                  mc.gui.hud.getChat().addClientSystemMessage(Component.literal("The water jug is beside the mortar."));
               }

               ClientAudit.Script.tapKey(mc, mc.options.keyChat);
            });
            s.action(size + "_type_bound_key_in_chat", ChatScreen.class, 0.2F, (mc, log) -> {
               ChatScreen chat = (ChatScreen)mc.gui.screen();
               chat.insertText("", true);
               chat.charTyped(new CharacterEvent(118));
            });
            s.check(
               size + "_chat_keeps_dish_and_text",
               ChatScreen.class,
               0.3F,
               mc -> mc.gui.screen().getFocused() instanceof EditBox input
                  && input.isFocused()
                  && input.getValue().equals("v")
                  && KitchenCooks.own() != null
                  && KitchenCooks.own().index() == 0
                  && ClientFarming.taskHudBottom() > 0
            );
            if (size.equals("small")) {
               s.action(
                  "field_waypoint_clear_of_recipe",
                  ChatScreen.class,
                  0.32F,
                  (mc, log) -> HageQa.result(
                     log,
                     "field_waypoint_shifted_clear_of_rebound_v",
                     QuestUiQa.kitchenWaypointOffset() > 0,
                     "waypoint moved " + QuestUiQa.kitchenWaypointOffset() + " HUD texels"
                  )
               );
            }

            s.capture(size + "_stove_and_chat", ChatScreen.class, 0.35F);
            s.key(size + "_close_chat", ChatScreen.class, 0.5F, 256);
         }
      }
   }
}
