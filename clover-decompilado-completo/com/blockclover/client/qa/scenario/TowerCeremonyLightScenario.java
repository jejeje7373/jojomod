package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CeremonySite;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.ceremony.CeremonyDirector;
import com.blockclover.client.ceremony.CeremonyVisuals;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.magic.book.CloverBookTextures;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.quest.CloverQuests;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.QuestSave;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverMana;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;

public final class TowerCeremonyLightScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final Vec3 AISLE = CeremonySite.toWorld(new Vec3(23.5, 4.0, 36.0));
   private final List<ItemStack> slots = new ArrayList<>();
   private final boolean sparklesOnly;
   private final TowerCeremonyLightChecks checks = new TowerCeremonyLightChecks();
   private ResourceKey<Level> dimension;
   private Vec3 home;
   private GameType mode;
   private CameraType camera;
   private CeremonyProgress story;
   private CeremonyProgress extra;
   private CloverPlayerGrimoire books;
   private String quests;
   private int selected;
   private int lightAtReceipt;
   private float yaw;
   private float pitch;
   private double mana;
   private boolean battle;

   public TowerCeremonyLightScenario() {
      this(false);
   }

   public TowerCeremonyLightScenario(boolean sparklesOnly) {
      this.sparklesOnly = sparklesOnly;
   }

   @Override
   public String description() {
      return this.sparklesOnly
         ? "Isolated, same-frame additive sparkle pass from the native participant camera in the busy tower"
         : "Tower hall sparkles, individual flying books, recipients, player handoff and the same edition cast under the tower roof";
   }

   @Override
   public long timeoutSeconds() {
      return 570L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("living_participant", ClientAudit.AnyScreen.class, 0.0F, 15.0F, mc -> {
         if (mc.player == null) {
            return false;
         } else {
            if (mc.gui.screen() instanceof DeathScreen) {
               mc.player.respawn();
            }

            return mc.player.isAlive() && !(mc.gui.screen() instanceof DeathScreen);
         }
      });
      s.action("save_participant", GAME, 0.2F, (mc, log) -> {
         this.camera = mc.options.getCameraType();
         this.battle = BattleMode.on();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            this.home = p.position();
            this.dimension = p.level().dimension();
            this.yaw = p.getYRot();
            this.pitch = p.getXRot();
            this.mode = p.gameMode();
            this.story = CloverCeremony.progress(p);
            this.extra = CloverCeremony.extraAward(p);
            this.books = CloverPlayerGrimoire.of(p);
            this.mana = CloverMana.current(p);
            this.quests = ((QuestSave)p.getData(CloverQuests.QUEST_SAVE)).json().toString();
            this.selected = p.getInventory().getSelectedSlot();

            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
               this.slots.add(p.getInventory().getItem(i).copy());
            }

            return null;
         });
      });
      this.take(s, "magna", "fire", "magna_exploding_fireball", true);
      if (!this.sparklesOnly) {
         this.take(s, "lotus", "smoke", "lotus_smoke_garden", false);
         this.take(s, "revchi", "chain", "revchi_iron_chain_binding", false);
         this.take(s, "yuno", "wind", "yuno_wind_blades_shower", false);
         this.take(s, "asta", "anti_magic", "asta_demon_slayer_leap_slam", false);
         this.checks.finish(s);
      }

      s.action("restore_player", GAME, 0.2F, (mc, log) -> {
         mc.options.setCameraType(this.camera);
         if (BattleMode.on() != this.battle) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         HageQa.onServer(mc, p -> {
            CloverCeremony.qaRestore(p, this.story, this.extra);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.books);
            QuestQa.load(p, this.quests);

            for (int i = 0; i < this.slots.size(); i++) {
               p.getInventory().setItem(i, this.slots.get(i));
            }

            p.getInventory().setSelectedSlot(this.selected);
            p.getInventory().setChanged();
            CloverMana.set(p, this.mana);
            p.setGameMode(this.mode);
            return p.teleportTo(p.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
         });
      });
      s.done(GAME, 0.2F);
   }

   private void take(ClientAudit.Script s, String id, String element, String spell, boolean crowd) {
      GrimoirePoolRules.Entry entry = GrimoirePoolRules.entry(id);
      double receipt = CeremonySite.receiptTicks(entry.leaf()) / 20.0;
      s.action(id + "_approach", GAME, 0.0F, (mc, log) -> {
         if (BattleMode.on()) {
            ClientAudit.Script.tapKey(mc, BattleMode.KEY);
         }

         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.teleport(mc, AISLE.x, AISLE.y, AISLE.z, -90.0F, 0.0F, GameType.ADVENTURE);
         HageQa.onServer(mc, p -> {
            p.getInventory().clearContent();
            p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            CloverMana.fill(p);
            CloverCeremony.qaRestore(p, CeremonyProgress.NEW.reserve(entry));
            return null;
         });
         this.checks.reset();
      });
      Predicate<Minecraft> settled = HageQa.settled(AISLE.x, AISLE.z, 2);
      s.waitFor(
         id + "_aisle_candidate_ready",
         GAME,
         0.2F,
         60.0F,
         mc -> settled.test(mc)
            && ClientCeremony.inHall()
            && ClientCeremony.state() != null
            && !ClientCeremony.state().spoken()
            && CeremonyVisuals.lastCastCount() >= 22
            && id.equals(ClientCeremony.book())
      );
      s.command(id + "_same_time", GAME, 0.0F, "time set noon");
      s.action(id + "_talk_with_use", GAME, 0.15F, (mc, log) -> {
         InteractionKeyMappingTriggered click = ClientHooks.onClickInput(1, mc.options.keyUse, InteractionHand.MAIN_HAND);
         HageQa.result(log, id + "_candidate_accepts_use", click.isCanceled(), ClientCeremony.book());
      });
      s.waitFor(id + "_reply", GAME, 0.0F, 8.0F, mc -> ClientCeremony.conversing());
      s.action(id + "_walk_along_aisle", GAME, 0.0F, (mc, log) -> ClientAudit.Script.keyEvent(mc, mc.options.keyUp.getKey().getValue(), true));
      s.waitFor(id + "_reached_own_floor_mark", GAME, 0.0F, 12.0F, mc -> mc.player.position().distanceTo(CeremonySite.MARK) < 0.55);
      s.action(id + "_release_w", GAME, 0.0F, (mc, log) -> ClientAudit.Script.keyEvent(mc, mc.options.keyUp.getKey().getValue(), false));
      s.waitFor(
         id + "_authored_participant_camera",
         GAME,
         0.0F,
         20.0F,
         mc -> ClientCeremony.storyActive() && ClientCeremony.currentFrame() != null && mc.getCameraEntity() == mc.player && id.equals(ClientCeremony.book())
      );
      if (crowd) {
         this.shot(s, id, "shelves", 13.6, 3);
         this.shot(s, id, "busy_orbit", 16.25, 18);
         this.checks.busyComparison(s);
         if (this.sparklesOnly) {
            s.waitFor("finish_normal_award", ClientAudit.AnyScreen.class, 0.0F, 28.0F, mc -> !ClientCeremony.active() && CloverPlayerGrimoire.is(mc.player, id));
            HageQa.putAwayReveal(s, id);
            return;
         }

         this.shot(s, id, "fanout", 19.72, 21);
         this.shot(s, id, "recipient", 20.58, 22);
         this.shot(s, id, "manuscript", 21.4, 22);
         this.shot(s, id, "friend", 23.34, 22);
      }

      this.shot(s, id, "player_in_flight", receipt - 0.98, 23);
      this.shot(s, id, "player_receipt", receipt + 0.27, 23);
      s.action(
         id + "_handed_edition",
         GAME,
         0.0F,
         (mc, log) -> {
            this.lightAtReceipt = markLight(mc);
            HageQa.result(
               log,
               id + "_same_illustrated_binding",
               CloverBookTextures.color(id).equals(CeremonyVisuals.lastHandoff())
                  && ClientCeremony.state().received()
                  && CloverPlayerGrimoire.is(mc.player, id),
               String.valueOf(CeremonyVisuals.lastHandoff())
            );
            this.checks.receipt(mc, log, id, element);
         }
      );
      s.waitFor(id + "_regular_camera_returns", ClientAudit.AnyScreen.class, 0.0F, 10.0F, mc -> !ClientCeremony.active());
      HageQa.putAwayReveal(s, id);
      HageQa.drawBook(s, id + "_earned", id);
      if (id.equals("asta")) {
         s.action("draw_earned_demon_slayer", GAME, 0.2F, (mc, log) -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            ClientAudit.Script.tapKey(mc, mc.options.keyHotbarSlots[0]);
         });
         s.waitFor("earned_demon_slayer_ready", GAME, 0.0F, 12.0F, mc -> CloverUnrealSword.held(mc.player));
      }

      s.action(
         id + "_cast_at_same_mark",
         GAME,
         0.0F,
         (mc, log) -> {
            HageQa.result(
               log,
               id + "_unchanged_tower_light",
               mc.getCameraEntity() == mc.player
                  && mc.player.position().distanceTo(CeremonySite.MARK) < 1.5
                  && markLight(mc) == this.lightAtReceipt
                  && ClientCeremony.inHall(),
               "Block/sky at receipt " + this.lightAtReceipt + ", at cast " + markLight(mc) + ", feet " + mc.player.position()
            );
            HageQa.castPage(mc, spell);
         }
      );
      s.waitFor(
         id + "_equipped_edition_rendered",
         GAME,
         0.0F,
         12.0F,
         mc -> {
            CloverBookAuraPose aura = CloverBookAura.lastDrawn(mc.player.getId());
            return aura != null
               && aura.strength() >= 0.25F
               && element.equals(aura.element())
               && aura.ink() != null
               && aura.ink().map().equals(CloverBookTextures.foil(id))
               && aura.foilOnly() == element.equals("chain");
         }
      );
      s.capture(id + "_equipped_cast_in_tower", GAME, 0.0F);
      s.waitFor(id + "_cast_finished", GAME, 0.0F, 24.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
      if (id.equals("asta")) {
         s.action("return_demon_slayer", GAME, 0.2F, (mc, log) -> ClientAudit.Script.tapKey(mc, mc.options.keyHotbarSlots[0]));
         s.waitFor("earned_demon_slayer_stowed", GAME, 0.0F, 12.0F, mc -> !CloverUnrealSword.held(mc.player));
      }
   }

   private void shot(ClientAudit.Script s, String id, String kind, double at, int minBooks) {
      String label = id + "_" + kind;
      s.waitFor(label + "_clock", GAME, 0.0F, 42.0F, mc -> ClientCeremony.storyActive() && ClientCeremony.seconds(0.0F) >= at);
      s.action(
         label + "_render",
         GAME,
         0.0F,
         (mc, log) -> {
            CeremonyDirector.Frame film = ClientCeremony.currentFrame();
            HageQa.result(
               log,
               label + "_normal_participant_view",
               film != null && mc.getCameraEntity() == mc.player && !ClientCeremony.state().preview() && CeremonyVisuals.lastBookCount() >= minBooks,
               String.format(
                  Locale.ROOT,
                  "t=%.2f shot=%s books=%d actors=%d eye=%s",
                  ClientCeremony.seconds(0.0F),
                  ClientCeremony.shot(),
                  CeremonyVisuals.lastBookCount(),
                  CeremonyVisuals.lastCastCount(),
                  film == null ? "" : film.eye()
               )
            );
            this.checks.frame(mc, log, id, kind);
         }
      );
      s.capture(label, GAME, 0.0F);
   }

   private static int markLight(Minecraft mc) {
      BlockPos pos = BlockPos.containing(CeremonySite.MARK.add(0.0, 1.0, 0.0));
      return mc.level.getBrightness(LightLayer.BLOCK, pos) << 4 | mc.level.getBrightness(LightLayer.SKY, pos);
   }
}
