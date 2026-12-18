package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CeremonySite;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.client.ui.relic.RelicChoiceScreen;
import com.blockclover.client.ui.reveal.GrimoireRevealScreen;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.MovePicks;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CeremonyActionPayload;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

public final class GrimoireParchmentScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final List<String> BOOKS = List.of("magna", "noelle", "yuno");
   private static final int SITE = 1832;
   private final Consumer<ComputeCameraAngles> lens = this::aim;
   private final Vector3f focus = new Vector3f();
   private CloverBookFloatRenderer.MotionSample pose;
   private String map;
   private boolean close;
   private boolean bothPagesVisible;
   private boolean observing;
   private CameraType oldCamera;
   private boolean oldHudHidden;
   private boolean oldBattle;
   private int oldFov;
   private GrimoireParchmentScenario.Saved original;

   @Override
   public String description() {
      return "Grimoire paper in the tower handoff, inventory, first and third person, casting and Spirit Dive";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor(
         "arrival",
         ClientAudit.AnyScreen.class,
         0.0F,
         35.0F,
         mc -> mc.player != null && mc.player.tickCount >= 20 && (mc.gui.screen() == null || mc.gui.screen() instanceof RelicChoiceScreen)
      );
      s.action("save_qa_character", ClientAudit.InLevel.class, 0.0F, (mc, a) -> {
         if (mc.gui.screen() instanceof RelicChoiceScreen choice) {
            choice.onClose();
         }

         this.oldCamera = mc.options.getCameraType();
         this.oldFov = (Integer)mc.options.fov().get();
         this.oldHudHidden = mc.gui.hud.isHidden();
         this.oldBattle = BattleMode.on();
         if (this.oldBattle) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         this.original = HageQa.onServer(mc, GrimoireParchmentScenario.Saved::new);
      });
      s.command("daylight", GAME, 0.2F, "time set noon");
      this.tower(s);
      s.action("display_editions", GAME, 0.2F, (mc, a) -> HageQa.onServer(mc, p -> {
         ServerLevel flat = p.level().getServer().overworld();
         int y = flat.getChunk(114, 114).getHeight(Types.MOTION_BLOCKING, 1832, 1832) + 1;
         p.teleportTo(flat, 1832.5, y, 1832.5, Set.of(), 0.0F, 7.0F, true);

         for (int i = 0; i < BOOKS.size(); i++) {
            p.getInventory().setItem(9 + i, new ItemStack(UiPortScenario.grimoire(BOOKS.get(i))));
         }

         p.inventoryMenu.broadcastChanges();
         CloverPages.qaOpenAll(p);
         CloverMana.fillFresh(p);
         return null;
      }));
      s.waitFor("three_item_icons", GAME, 0.5F, 30.0F, mc -> {
         if (mc.level.dimension() == Level.OVERWORLD && !(Math.abs(mc.player.getX() - 1832.0) > 2.0)) {
            for (int i = 0; i < BOOKS.size(); i++) {
               if (!mc.player.getInventory().getItem(9 + i).is(UiPortScenario.grimoire(BOOKS.get(i)))) {
                  return false;
               }
            }

            return true;
         } else {
            return false;
         }
      });
      s.action("open_inventory", GAME, 0.1F, (mc, a) -> mc.gui.setScreen(new InventoryScreen(mc.player)));
      s.capture("inventory_icons", InventoryScreen.class, 0.4F);
      s.key("close_inventory", InventoryScreen.class, 0.1F, 256);
      s.action("observe_live_pages", GAME, 0.3F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.CREATIVE);
            return null;
         });
         this.observe(mc);
      });

      for (String book : BOOKS) {
         this.spread(s, book);
      }

      this.wind(s);
      s.action("restore_character", GAME, 0.2F, (mc, a) -> this.restore(mc));
      s.done(GAME, 0.6F);
   }

   private void tower(ClientAudit.Script s) {
      Vec3 mark = CeremonySite.MARK;
      s.action("enter_tower", GAME, 0.3F, (mc, a) -> {
         HageQa.onServer(mc, p -> {
            p.getInventory().clearContent();
            p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            p.setData(CloverAttachments.UNLOCK_MARKS, UnlockMarks.NONE);
            return null;
         });
         HageQa.teleport(mc, mark.x, mark.y, mark.z, -90.0F, 0.0F, GameType.SURVIVAL);
      });
      s.waitFor("tower_loaded", GAME, 0.0F, 70.0F, HageQa.settled(mark.x, mark.z, 2));
      s.action("take_yuno_mark", GAME, 0.0F, (mc, a) -> HageQa.onServer(mc, p -> {
         CloverCeremony.qaRestore(p, CeremonyProgress.NEW.converse().reserve(GrimoirePoolRules.entry("yuno")));
         p.teleportTo(HageQa.hage(p), mark.x, mark.y, mark.z, Set.of(), -90.0F, 0.0F, true);
         CloverCeremony.action(p, new CeremonyActionPayload(3, -1L));
         return null;
      }));
      s.waitFor("tower_opening", GAME, 0.0F, 55.0F, mc -> ClientCeremony.active() && ClientCeremony.seconds(0.0F) >= 21.4);
      s.capture("tower_open_pages", GAME, 0.0F);
      s.waitFor(
         "tower_delivery", GAME, 0.0F, 25.0F, mc -> ClientCeremony.active() && ClientCeremony.seconds(0.0F) >= 29.3 && "yuno".equals(ClientCeremony.book())
      );
      s.capture("tower_yuno_approach", GAME, 0.0F);
      s.waitFor(
         "tower_bound_yuno",
         GAME,
         0.0F,
         12.0F,
         mc -> GrimoireRevealScreen.due() && ClientCeremony.active() && CloverPlayerGrimoire.is(mc.player, "yuno") && mc.player.getMainHandItem().isEmpty()
      );
      s.capture("tower_yuno_handoff", GAME, 0.3F);
      s.waitFor(
         "received_card",
         ClientAudit.AnyScreen.class,
         0.0F,
         25.0F,
         mc -> GrimoireRevealScreen.showing()
            && GrimoireRevealScreen.allShown()
            && GrimoireRevealScreen.shown() != null
            && "yuno".equals(GrimoireRevealScreen.shown().id())
      );
      s.capture("tower_yuno_received", GrimoireRevealScreen.class, 0.2F);
      s.key("accept_yuno", GrimoireRevealScreen.class, 0.1F, 256);
   }

   private void observe(Minecraft mc) {
      this.observing = true;
      NeoForge.EVENT_BUS.addListener(this.lens);
      CloverBookFloatRenderer.observeMotion(sample -> {
         if (mc.player != null && sample.entityId() == mc.player.getId()) {
            this.pose = sample;
         }
      });
      CloverBookFloatRenderer.observePageMesh((id, mesh) -> {
         if (mc.player != null && mc.player.getId() == id) {
            this.map = mesh.map().getPath();
            if (this.close) {
               this.bothPagesVisible = GrimoirePageImage.openSpread(mesh, this.focus);
            }
         }
      });
   }

   private void spread(ClientAudit.Script s, String id) {
      s.action(id + "_equip", GAME, 0.1F, (mc, a) -> {
         this.view(mc, false);
         HageQa.onServer(mc, p -> {
            p.setItemInHand(InteractionHand.MAIN_HAND, id.equals("yuno") ? ItemStack.EMPTY : new ItemStack(UiPortScenario.grimoire(id)));
            CloverPages.refresh(p);
            return null;
         });
      });
      HageQa.drawBook(s, id, id);
      s.waitFor(id + "_floating_open", GAME, 0.45F, 12.0F, mc -> this.drawn(id, false) && this.pose.openDegrees() > 45.0);
      s.capture(id + "_third_person", GAME, 0.35F);
      s.action(id + "_read", GAME, 0.0F, (mc, a) -> this.view(mc, true));
      s.waitFor(
         id + "_eye_spread",
         GAME,
         0.3F,
         10.0F,
         mc -> this.drawn(id, true) && this.pose.openDegrees() > 45.0 && this.bothPagesVisible && mc.options.getCameraType() == CameraType.FIRST_PERSON
      );
      s.capture(id + "_first_person", GAME, 0.35F);
   }

   private boolean drawn(String id, boolean first) {
      return this.pose != null
         && this.pose.firstPerson() == first
         && this.pose.bookId().equals(id)
         && this.pose.drawWeight() >= 0.999
         && ("textures/grimoire/" + id + "_glow.png").equals(this.map);
   }

   private boolean casting(Minecraft mc, boolean first) {
      int id = mc.player.getId();
      CastStartPayload cast = ClientCasts.active(id, mc.level.getGameTime());
      CloverBookAuraPose aura = CloverBookAura.lastDrawn(id);
      return cast != null
         && cast.moveId().equals("yuno_crescent_kamaitachi")
         && this.drawn("yuno", first)
         && aura != null
         && aura.strength() > 0.45
         && aura.ink().map().getPath().equals(this.map);
   }

   private void wind(ClientAudit.Script s) {
      s.action("wind_first_cast", GAME, 0.1F, (mc, a) -> HageQa.castPage(mc, "yuno_crescent_kamaitachi"));
      s.waitFor("wind_foil_drawn", GAME, 0.0F, 8.0F, mc -> this.casting(mc, true));
      s.capture("yuno_first_cast", GAME, 0.0F);
      s.action("watch_cast", GAME, 0.0F, (mc, a) -> this.view(mc, false));
      s.waitFor("wind_third_foil_drawn", GAME, 0.15F, 5.0F, mc -> this.casting(mc, false));
      s.capture("yuno_third_cast", GAME, 0.0F);
      s.waitFor(
         "wind_recovered",
         GAME,
         0.0F,
         18.0F,
         mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null
            && !mc.player.getCooldowns().isOnCooldown(CloverPlayerGrimoire.stack(mc.player))
      );
      s.action("transform", GAME, 0.25F, (mc, a) -> KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey()));
      s.waitFor(
         "spirit_dive_open_book",
         GAME,
         0.0F,
         10.0F,
         mc -> {
            ClientModes.Mode mode = ClientModes.get(mc.player.getId(), mc.level.getGameTime());
            return mode != null
               && mode.phase(mc.level.getGameTime()) == ClientModes.Phase.HELD
               && this.drawn("yuno", false)
               && CloverBookAura.lastDrawn(mc.player.getId()) != null;
         }
      );
      s.capture("yuno_spirit_dive", GAME, 0.3F);
   }

   private void aim(ComputeCameraAngles event) {
      if (this.close && !(this.focus.lengthSquared() < 0.001F)) {
         event.setYaw((float)Math.toDegrees(Math.atan2(-this.focus.x, this.focus.z)));
         event.setPitch((float)(-Math.toDegrees(Math.atan2(this.focus.y, Math.hypot(this.focus.x, this.focus.z)))));
      }
   }

   private void view(Minecraft mc, boolean first) {
      this.close = first;
      this.bothPagesVisible = false;
      this.pose = null;
      this.map = null;
      this.focus.zero();
      CloverTaskCamera.setQaAllowFirstPerson(first);
      mc.options.setCameraType(first ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK);
      mc.options.fov().set(first ? 38 : this.oldFov);
      if (mc.gui.hud.isHidden() != (first || this.oldHudHidden)) {
         mc.gui.hud.toggle();
      }
   }

   private void restore(Minecraft mc) throws Exception {
      if (this.observing) {
         this.observing = false;
         NeoForge.EVENT_BUS.unregister(this.lens);
         CloverBookFloatRenderer.observePageMesh(null);
         CloverBookFloatRenderer.observeMotion(null);
      }

      if (this.original != null) {
         this.view(mc, false);
         mc.options.setCameraType(this.oldCamera);
         if (BattleMode.on() != this.oldBattle) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         HageQa.onServer(mc, p -> {
            this.original.restore(p);
            return null;
         });
         this.original = null;
      }
   }

   @Override
   public void cleanup(Minecraft mc) {
      try {
         this.restore(mc);
      } catch (Exception var3) {
         throw new IllegalStateException("Could not restore the grimoire QA character", var3);
      }
   }

   private record Saved(
      ResourceKey<Level> dimension,
      Vec3 home,
      float yaw,
      float pitch,
      GameType mode,
      boolean flying,
      float health,
      int food,
      float saturation,
      int selected,
      List<ItemStack> items,
      CeremonyProgress story,
      CeremonyProgress extra,
      String quests,
      PlayerStats stats,
      double mana,
      CloverPlayerGrimoire books,
      UnlockMarks marks,
      MovePicks picks
   ) {
      Saved(ServerPlayer p) {
         this(
            p.level().dimension(),
            p.position(),
            p.getYRot(),
            p.getXRot(),
            p.gameMode(),
            p.getAbilities().flying,
            p.getHealth(),
            p.getFoodData().getFoodLevel(),
            p.getFoodData().getSaturationLevel(),
            p.getInventory().getSelectedSlot(),
            new ArrayList<>(),
            CloverCeremony.progress(p),
            CloverCeremony.extraAward(p),
            ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString(),
            CloverStats.stats(p),
            CloverMana.current(p),
            CloverPlayerGrimoire.of(p),
            (UnlockMarks)p.getData(CloverAttachments.UNLOCK_MARKS),
            (MovePicks)p.getData(CloverAttachments.MOVE_PICKS)
         );

         for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            this.items.add(p.getInventory().getItem(i).copy());
         }
      }

      void restore(ServerPlayer p) {
         CloverCastService.cancel(p);
         CloverModeService.forceStop(p);
         CloverCeremony.qaRestore(p, this.story, this.extra);
         QuestQa.load(p, this.quests);
         p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
         p.setData(CloverAttachments.UNLOCK_MARKS, this.marks);
         p.setData(CloverAttachments.MOVE_PICKS, this.picks);
         p.getInventory().setSelectedSlot(this.selected);

         for (int i = 0; i < this.items.size(); i++) {
            p.getInventory().setItem(i, this.items.get(i));
         }

         p.inventoryMenu.broadcastChanges();
         CloverStats.set(p, this.stats);
         CloverMana.set(p, this.mana);
         CloverPages.refresh(p);
         p.setGameMode(this.mode);
         p.getAbilities().flying = this.flying;
         p.onUpdateAbilities();
         p.setHealth(this.health);
         p.getFoodData().setFoodLevel(this.food);
         p.getFoodData().setSaturation(this.saturation);
         p.teleportTo(p.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
      }
   }
}
