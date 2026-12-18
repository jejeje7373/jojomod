package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.ceremony.CeremonyBookAppearance;
import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CeremonySite;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BaseBar;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CeremonyActionPayload;
import com.blockclover.registry.CloverAttachments;
import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered;

public final class CeremonyAwardScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final CeremonyProgress COMPLETED = CeremonyProgress.NEW.converse().reserve(GrimoirePoolRules.entry("noelle")).receive(true);
   private static final String WIND = "yuno_wind_blades_shower";
   private static final String DIVE = "yuno_spirit_dive";
   private final List<ItemStack> savedSlots = new ArrayList<>();
   private CeremonyProgress story;
   private CeremonyProgress extra;
   private CloverPlayerGrimoire savedBooks;
   private ResourceKey<Level> dimension;
   private Vec3 home;
   private GameType mode;
   private CameraType camera;
   private float yaw;
   private float pitch;
   private int selected;
   private int preexisting;

   @Override
   public String description() {
      return "Earn a four-leaf after finishing the tower, equip it and cast Wind Blades Shower and Spirit Dive";
   }

   @Override
   public long timeoutSeconds() {
      return 200L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      script.action(
         "prepare_operator_award",
         GAME,
         0.4F,
         (mc, s) -> {
            this.camera = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            HageQa.onServer(
               mc,
               p -> {
                  this.savedBooks = CloverPlayerGrimoire.of(p);
                  this.story = CloverCeremony.progress(p);
                  this.extra = CloverCeremony.extraAward(p);
                  this.dimension = p.level().dimension();
                  this.home = p.position();
                  this.yaw = p.getYRot();
                  this.pitch = p.getXRot();
                  this.mode = p.gameMode();
                  Inventory pack = p.getInventory();
                  this.selected = pack.getSelectedSlot();

                  for (int i = 0; i < pack.getContainerSize(); i++) {
                     this.savedSlots.add(pack.getItem(i).copy());
                  }

                  CloverCeremony.qaRestore(p, CeremonyProgress.NEW.converse().reserve(GrimoirePoolRules.entry("asta")));
                  command(p, 4);
                  CeremonyProgress changed = CloverCeremony.progress(p);
                  HageQa.result(
                     s,
                     "operator_overrides_interrupted_five",
                     changed.spoken() && changed.leaf() == 4 && !changed.received() && CloverCeremony.extraAward(p) == null,
                     changed.toString()
                  );
                  p.removeData(CloverAttachments.BOUND_GRIMOIRES);
                  CloverCeremony.qaRestore(p, COMPLETED);
                  pack.setItem(this.selected, new ItemStack(Items.PAPER));

                  int slot;
                  while ((slot = pack.getFreeSlot()) >= 0) {
                     pack.setItem(slot, new ItemStack(Items.PAPER));
                  }

                  this.preexisting = count(p);
                  command(p, 4);
                  command(p, 5);
                  HageQa.result(
                     s,
                     "one_reserved_return_visit",
                     CloverCeremony.snapshot(p).leaf() == 4
                        && !CloverCeremony.snapshot(p).preview()
                        && CloverCeremony.progress(p).equals(COMPLETED)
                        && count(p) == this.preexisting,
                     "The accepted four-leaf stays reserved"
                  );
                  return null;
               }
            );
            Vec3 aisle = CeremonySite.TALKER.add(-1.0, 0.0, 0.0);
            HageQa.teleport(mc, aisle.x, aisle.y, aisle.z, -90.0F, 0.0F, GameType.ADVENTURE);
         }
      );
      script.waitFor(
         "paid_objective_at_tower",
         GAME,
         0.0F,
         20.0F,
         mc -> ClientCeremony.inHall()
            && ClientCeremony.state() != null
            && !ClientCeremony.state().received()
            && !ClientCeremony.state().preview()
            && ClientCeremony.leaf() == 4
      );
      script.action("speak_to_candidate", GAME, 0.25F, (mc, s) -> {
         InteractionKeyMappingTriggered interaction = ClientHooks.onClickInput(1, mc.options.keyUse, InteractionHand.MAIN_HAND);
         HageQa.result(s, "native_talk", interaction.isCanceled(), "Right-click beside the aisle candidate");
      });
      script.waitFor("paid_conversation", GAME, 0.0F, 6.0F, mc -> ClientCeremony.conversing());
      script.action("take_place", GAME, 0.0F, (mc, s) -> {
         Vec3 mark = CeremonySite.MARK;
         HageQa.teleport(mc, mark.x, mark.y, mark.z, -90.0F, 0.0F, GameType.ADVENTURE);
      });
      script.waitFor("four_leaf_award_scene", GAME, 0.0F, 18.0F, mc -> ClientCeremony.active() && ClientCeremony.leaf() == 4);
      script.check("no_combat_belt_in_scene", GAME, 0.0F, mc -> mc.gameMode.canHurtPlayer() && !BaseBar.shown());
      script.waitFor("actual_award_receipt", GAME, 0.0F, 45.0F, mc -> ClientCeremony.state().received() && !ClientCeremony.state().deliveryPending());
      script.capture("earned_four_leaf", GAME, 0.0F);
      script.waitFor("return_to_body", ClientAudit.AnyScreen.class, 0.0F, 8.0F, mc -> !ClientCeremony.active());
      HageQa.putAwayReveal(script, "award");
      script.action(
         "verify_full_inventory_award",
         GAME,
         0.0F,
         (mc, s) -> HageQa.onServer(
            mc,
            p -> {
               CloverPlayerGrimoire books = CloverPlayerGrimoire.of(p);
               Codec<CloverPlayerGrimoire> codec = CloverPlayerGrimoire.CODEC.codec();
               JsonElement saved = (JsonElement)codec.encodeStart(JsonOps.INSTANCE, books).getOrThrow();
               HageQa.result(
                  s,
                  "earned_editions_survive_save",
                  ((CloverPlayerGrimoire)codec.parse(JsonOps.INSTANCE, saved).getOrThrow()).equals(books)
                     && books.books().contains("noelle")
                     && "yuno".equals(books.books().getFirst()),
                  books.toString()
               );
               CloverCeremony.action(p, new CeremonyActionPayload(3, -1L));
               HageQa.result(
                  s,
                  "exactly_one_paid_return",
                  count(p) == this.preexisting
                     && CloverCeremony.extraAward(p) == null
                     && p.getInventory().getFreeSlot() < 0
                     && CloverCeremony.progress(p).equals(COMPLETED)
                     && CloverCeremony.snapshot(p).startTick() < 0L,
                  "The four-leaf is bound and the original three-leaf remains"
               );
               Vec3 porch = CeremonySite.DOOR.add(CeremonySite.worldDirection(new Vec3(0.0, 0.0, 7.0)));
               int floor = p.level().getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(porch.x), (int)Math.floor(porch.z));
               return p.teleportTo(p.level(), porch.x, floor, porch.z, Set.of(), -85.0F, 0.0F, true);
            }
         )
      );
      script.waitFor("equipped_tower_yuno", GAME, 0.2F, 8.0F, mc -> !ClientCeremony.inHall() && reward(CloverPlayerGrimoire.stack(mc.player)));
      script.action(
         "tower_book_tier", GAME, 0.0F, (mc, s) -> GrimoireBagScenario.tierOf(s, "tower_yuno", CloverPlayerGrimoire.owned(mc.player).id(), "legendary", 4)
      );
      HageQa.allPages(script);
      script.waitFor("wind_pages_ready_for_cast_checks", GAME, 0.0F, 5.0F, mc -> CloverPages.unlocked(mc.player, "yuno_wind_blades_shower"));
      script.action("cast_wind_from_earned_book", GAME, 0.0F, (mc, s) -> HageQa.castPage(mc, "yuno_wind_blades_shower"));
      script.waitFor("native_wind_spell_and_aura", GAME, 0.0F, 8.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         return cast != null && "yuno_wind_blades_shower".equals(cast.moveId()) && windAura(mc);
      });
      script.capture("earned_book_wind_blades", GAME, 0.0F);
      script.waitFor(
         "wind_spell_complete",
         GAME,
         0.0F,
         14.0F,
         mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null
            && !mc.player.getCooldowns().isOnCooldown(CloverPlayerGrimoire.stack(mc.player))
      );
      script.action("enable_spirit_dive", GAME, 0.0F, (mc, s) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey());
      });
      script.waitFor("spirit_dive_held_with_wind_aura", GAME, 0.0F, 10.0F, mc -> {
         ClientModes.Mode m = ClientModes.get(mc.player.getId(), mc.level.getGameTime());
         return m != null && "yuno_spirit_dive".equals(m.state().moveId()) && m.phase(mc.level.getGameTime()) == ClientModes.Phase.HELD && windAura(mc);
      });
      script.capture("earned_book_spirit_dive", GAME, 0.0F);
      script.action("deactivate_spirit_dive", GAME, 0.0F, (mc, s) -> KeyMapping.click(ClientModes.SPIRIT_DIVE.getKey()));
      script.waitFor("dive_ended", GAME, 0.0F, 8.0F, mc -> ClientModes.get(mc.player.getId(), mc.level.getGameTime()) == null);
      script.action("restore_before_test", GAME, 0.0F, (mc, s) -> {
         mc.options.setCameraType(this.camera);
         mc.player.getInventory().setSelectedSlot(this.selected);
         HageQa.onServer(mc, p -> {
            CloverCeremony.qaRestore(p, this.story, this.extra);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);

            for (int i = 0; i < this.savedSlots.size(); i++) {
               p.getInventory().setItem(i, this.savedSlots.get(i));
            }

            p.getInventory().setSelectedSlot(this.selected);
            p.getInventory().setChanged();
            p.setGameMode(this.mode);
            return p.teleportTo(p.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
         });
      });
      script.done(GAME, 0.4F);
   }

   private static boolean windAura(Minecraft mc) {
      CloverBookAuraPose aura = CloverBookAura.lastDrawn(mc.player.getId());
      return reward(CloverPlayerGrimoire.stack(mc.player))
         && aura != null
         && "wind".equals(aura.element())
         && aura.strength() > 0.3F
         && aura.ink() != null
         && aura.ink().map().getPath().endsWith("/yuno_glow.png");
   }

   private static void command(ServerPlayer p, int leaf) {
      MinecraftServer server = p.level().getServer();
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withEntity(p), "clover ceremony award " + leaf);
   }

   private static boolean reward(ItemStack stack) {
      return stack.is((Item)BuiltInRegistries.ITEM.getOptional(BlockClover.id("yuno_grimoire")).orElseThrow()) && CeremonyBookAppearance.matches(stack, "yuno");
   }

   private static int count(ServerPlayer p) {
      int n = 0;

      for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
         if (reward(p.getInventory().getItem(i))) {
            n++;
         }
      }

      return n;
   }
}
