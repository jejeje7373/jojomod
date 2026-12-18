package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyBookAppearance;
import com.blockclover.ceremony.CeremonyProgress;
import com.blockclover.ceremony.CeremonySite;
import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.ceremony.GrimoirePoolRules;
import com.blockclover.client.ceremony.CeremonyVisuals;
import com.blockclover.client.ceremony.ClientCeremony;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.magic.book.CloverBookTextures;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.ui.battle.BattleMode;
import com.blockclover.magic.CloverCastTable;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverSwordAbility;
import com.blockclover.network.CastStartPayload;
import com.blockclover.network.CeremonyActionPayload;
import com.blockclover.network.ModeTogglePayload;
import com.blockclover.registry.CloverAttachments;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class CeremonyPoolScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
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

   @Override
   public String description() {
      return "Roll each of the nine pool grimoires in the tower, then equip and cast it";
   }

   @Override
   public long timeoutSeconds() {
      return 1100L;
   }

   @Override
   public void build(ClientAudit.Script script) {
      HageQa.allPages(script);
      script.action("save_player", GAME, 0.4F, (mc, s) -> {
         this.camera = mc.options.getCameraType();
         HageQa.onServer(mc, p -> {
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

            return null;
         });
         Vec3 mark = CeremonySite.MARK;
         HageQa.teleport(mc, mark.x, mark.y, mark.z, -90.0F, 0.0F, GameType.ADVENTURE);
      });
      script.waitFor("tower_loaded", GAME, 0.0F, 60.0F, HageQa.settled(CeremonySite.MARK.x, CeremonySite.MARK.z, 2));

      for (GrimoirePoolRules.Entry entry : GrimoirePoolRules.pool()) {
         this.book(script, entry);
      }

      script.action("restore_before_test", GAME, 0.0F, (mc, s) -> {
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         mc.options.setCameraType(this.camera);
         mc.player.getInventory().setSelectedSlot(this.selected);
         HageQa.onServer(mc, p -> {
            CloverCeremony.qaRestore(p, this.story, this.extra);
            p.setData(CloverAttachments.BOUND_GRIMOIRES, this.savedBooks);
            Inventory pack = p.getInventory();

            for (int i = 0; i < this.savedSlots.size(); i++) {
               pack.setItem(i, this.savedSlots.get(i));
            }

            pack.setSelectedSlot(this.selected);
            pack.setChanged();
            p.setGameMode(this.mode);
            return p.teleportTo(p.level().getServer().getLevel(this.dimension), this.home.x, this.home.y, this.home.z, Set.of(), this.yaw, this.pitch, true);
         });
      });
      script.done(GAME, 0.4F);
   }

   private void book(ClientAudit.Script script, GrimoirePoolRules.Entry entry) {
      String id = entry.id();
      CloverGrimoires.Book edition = CloverGrimoires.book(id);
      String showcase = CloverCastTable.get().books().stream().filter(b -> b.id().equals(id)).findFirst().orElseThrow().castId();
      String first = edition.page(showcase) != null
         ? showcase
         : edition.moves()
            .stream()
            .map(CloverGrimoires.Move::id)
            .filter(m -> CloverSwordAbility.of(m) == null || !CloverSwordAbility.of(m).flank())
            .findFirst()
            .orElseThrow();
      int page = edition.moves().indexOf(edition.page(first));
      script.action(id + "_reserve_and_take_place", GAME, 0.0F, (mc, s) -> {
         if (BattleMode.on()) {
            KeyMapping.click(BattleMode.KEY.getKey());
         }

         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            p.getInventory().clearContent();
            p.removeData(CloverAttachments.BOUND_GRIMOIRES);
            p.getInventory().setSelectedSlot(0);
            CloverCeremony.qaRestore(p, CeremonyProgress.NEW.converse().reserve(entry));
            Vec3 mark = CeremonySite.MARK;
            p.teleportTo(HageQa.hage(p), mark.x, mark.y, mark.z, Set.of(), -90.0F, 0.0F, true);
            p.setGameMode(GameType.ADVENTURE);
            CloverCeremony.action(p, new CeremonyActionPayload(3, -1L));
            return null;
         });
      });
      script.waitFor(
         id + "_scene", GAME, 0.0F, 12.0F, mc -> ClientCeremony.active() && id.equals(ClientCeremony.book()) && ClientCeremony.leaf() == entry.leaf()
      );
      script.waitFor(
         id + "_handoff_beat",
         GAME,
         0.0F,
         45.0F,
         mc -> ClientCeremony.active() && ClientCeremony.seconds(0.0F) > CeremonySite.receiptTicks(entry.leaf()) / 20.0 - 0.35
      );
      script.check(id + "_handoff_wears_edition", GAME, 0.0F, mc -> CloverBookTextures.color(id).equals(CeremonyVisuals.lastHandoff()));
      script.capture(id + "_handoff", GAME, 0.0F);
      script.waitFor(
         id + "_received",
         GAME,
         0.0F,
         6.0F,
         mc -> ClientCeremony.state() != null && ClientCeremony.state().received() && !ClientCeremony.state().deliveryPending()
      );
      script.waitFor(
         id + "_bound_to_player",
         GAME,
         0.0F,
         3.0F,
         mc -> CloverPlayerGrimoire.is(mc.player, id) && mc.player.getInventory().isEmpty() && bound(CloverPlayerGrimoire.stack(mc.player), entry)
      );
      script.waitFor(id + "_scene_ends", ClientAudit.AnyScreen.class, 0.0F, 8.0F, mc -> !ClientCeremony.active());
      HageQa.putAwayReveal(script, id);
      script.action(id + "_equip_on_porch", GAME, 0.0F, (mc, s) -> {
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         HageQa.onServer(mc, p -> {
            Vec3 porch = CeremonySite.DOOR.add(CeremonySite.worldDirection(new Vec3(0.0, 0.0, 7.0)));
            int floor = p.level().getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(porch.x), (int)Math.floor(porch.z));
            return p.teleportTo(p.level(), porch.x, floor, porch.z, Set.of(), -85.0F, 0.0F, true);
         });
      });
      script.waitFor(id + "_equipped", GAME, 0.4F, 10.0F, mc -> !ClientCeremony.inHall() && bound(CloverPlayerGrimoire.stack(mc.player), entry));
      script.action(
         id + "_pages",
         GAME,
         0.0F,
         (mc, s) -> {
            CloverGrimoires.Book held = CloverPlayerGrimoire.equipped(mc.player);
            HageQa.result(
               s,
               id + "_page_list",
               held != null && held.id().equals(id) && !held.moves().isEmpty(),
               held == null ? "no grimoire" : held.moves().stream().map(CloverGrimoires.Move::id).toList() + " mode " + held.mode()
            );
         }
      );
      script.capture(id + "_equipped_icon", GAME, 0.0F);
      boolean sword = "asta_demon_slayer_sword".equals(edition.mode());
      if (sword) {
         script.action(id + "_draw_sword", GAME, 0.0F, (mc, s) -> ClientPacketDistributor.sendToServer(ModeTogglePayload.SLOT, new CustomPacketPayload[0]));
         script.waitFor(id + "_sword_held", GAME, 0.0F, 10.0F, mc -> {
            ClientModes.Mode m = ClientModes.get(mc.player.getId(), mc.level.getGameTime());
            return m != null && m.phase(mc.level.getGameTime()) == ClientModes.Phase.HELD;
         });
      }

      script.action(id + "_cast_page", GAME, 0.0F, (mc, s) -> HageQa.castPage(mc, page));
      script.waitFor(id + "_cast_started", GAME, 0.0F, 8.0F, mc -> {
         CastStartPayload cast = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         return cast != null && first.equals(cast.moveId());
      });
      script.capture(id + "_cast", GAME, 0.3F);
      script.waitFor(id + "_aura_wears_edition", GAME, 0.0F, 20.0F, mc -> {
         CloverBookAuraPose aura = CloverBookAura.lastDrawn(mc.player.getId());
         return aura != null && aura.ink() != null && aura.ink().map().getPath().endsWith("/" + id + "_glow.png");
      });
      script.waitFor(id + "_cast_done", GAME, 0.0F, 20.0F, mc -> ClientCasts.active(mc.player.getId(), mc.level.getGameTime()) == null);
      if (sword) {
         script.action(id + "_sheathe", GAME, 0.0F, (mc, s) -> ClientPacketDistributor.sendToServer(ModeTogglePayload.SLOT, new CustomPacketPayload[0]));
         script.waitFor(id + "_sheathed", GAME, 0.0F, 10.0F, mc -> ClientModes.get(mc.player.getId(), mc.level.getGameTime()) == null);
      }
   }

   private static boolean bound(ItemStack stack, GrimoirePoolRules.Entry entry) {
      return stack.getItem() instanceof CloverGrimoireItem item && item.book().id().equals(entry.id()) && CeremonyBookAppearance.matches(stack, entry.id());
   }
}
