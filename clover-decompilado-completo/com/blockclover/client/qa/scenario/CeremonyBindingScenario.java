package com.blockclover.client.qa.scenario;

import com.blockclover.ceremony.CeremonyBookAppearance;
import com.blockclover.client.magic.book.CloverBookAura;
import com.blockclover.client.magic.book.CloverBookAuraPose;
import com.blockclover.client.magic.book.CloverBookFloatRenderer;
import com.blockclover.client.magic.book.CloverBookInk;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.magic.CloverGrimoireItem;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import net.minecraft.client.CameraType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredItem;
import org.joml.Vector3f;

public final class CeremonyBindingScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private final Vector3f focus = new Vector3f();
   private String drawnMap = "";
   private int vertices;
   private int oldFov;
   private double opening;
   private double minOpen;
   private double maxOpen;
   private boolean aiming;
   private boolean casting;
   private boolean lit;
   private CameraType oldCamera;
   private ItemStack oldHand;
   private CloverPlayerGrimoire oldBooks;

   @Override
   public String description() {
      return "Illustrated spell books and tower rewards while walking, sprinting, turning pages and casting";
   }

   @Override
   public void build(ClientAudit.Script script) {
      NeoForge.EVENT_BUS.addListener(this::camera);
      script.command("daylight", GAME, 0.5F, "time set noon");
      script.action("binding_setup", GAME, 0.5F, (mc, audit) -> {
         this.oldCamera = mc.options.getCameraType();
         this.oldFov = (Integer)mc.options.fov().get();
         this.oldHand = HageQa.onServer(mc, player -> {
            this.oldBooks = CloverPlayerGrimoire.of(player);
            player.removeData(CloverAttachments.BOUND_GRIMOIRES);
            return player.getMainHandItem().copy();
         });
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         mc.options.fov().set(38);
         this.aiming = true;
         CloverBookFloatRenderer.observePageMesh((idx, mesh) -> {
            if (mc.player != null && mc.player.getId() == idx) {
               this.measure(mesh);
            }
         });
      });
      CloverGrimoireItem yuno = book("yuno");

      for (DeferredItem<CloverGrimoireItem> entry : CloverItems.GRIMOIRES) {
         CloverGrimoireItem spell = (CloverGrimoireItem)entry.get();
         if (spell.book().move() != null) {
            String id = spell.book().id();
            this.equip(script, spell, false, "spell_" + id);
            script.capture("spell_" + id + "_spread", GAME, 0.2F);
         }
      }

      for (String id : new String[]{"hage_three_leaf", "asta", "yuno"}) {
         this.equip(script, book(id), true, id);
         script.capture(id + "_resting_spread", GAME, 0.3F);
      }

      script.action("use_wind_grimoire", GAME, 0.0F, (mc, audit) -> {
         this.minOpen = this.maxOpen = this.opening;
         this.casting = true;
         HageQa.castPage(mc, 0);
      });
      script.waitFor("marked_foil_and_edge_aura", GAME, 0.0F, 8.0F, mc -> {
         CloverBookAuraPose aura = CloverBookAura.lastDrawn(mc.player.getId());
         return this.lit && aura != null && aura.strength() > 0.45 && this.drawnMap.equals("textures/grimoire/yuno_glow.png");
      });
      script.capture("yuno_casting_foil", GAME, 0.0F);
      script.waitFor("board_rotates_to_close", GAME, 0.0F, 8.0F, mc -> this.maxOpen - this.minOpen > 32.0);
      script.capture("yuno_closing_binding", GAME, 0.0F);
      script.waitFor(
         "board_reopens_after_cast",
         GAME,
         0.0F,
         18.0F,
         mc -> this.opening > 90.0
            && !mc.player.getCooldowns().isOnCooldown(CloverPlayerGrimoire.stack(mc.player))
            && CloverBookAura.lastDrawn(mc.player.getId()) == null
      );
      script.action("binding_observations", GAME, 0.0F, (mc, audit) -> {
         this.casting = false;
         audit.log("Measured cover angles " + this.minOpen + " to " + this.maxOpen + " degrees, " + this.vertices + " posed vertices");
      });
      this.equip(script, yuno, false, "ordinary_yuno");
      script.action("release_closeup_camera", GAME, 0.0F, (mc, audit) -> {
         this.aiming = false;
         mc.options.fov().set(this.oldFov);
      });
      new GrimoireMovementQa().addSteps(script);
      script.action("binding_restore", GAME, 0.0F, (mc, audit) -> {
         this.aiming = false;
         CloverBookFloatRenderer.observePageMesh(null);
         mc.options.setCameraType(this.oldCamera);
         mc.options.fov().set(this.oldFov);
         HageQa.onServer(mc, player -> {
            player.setData(CloverAttachments.BOUND_GRIMOIRES, this.oldBooks);
            player.setItemInHand(InteractionHand.MAIN_HAND, this.oldHand);
            return null;
         });
      });
      script.done(GAME, 0.2F);
   }

   private static CloverGrimoireItem book(String id) {
      return CloverItems.GRIMOIRES.stream().map(entry -> (CloverGrimoireItem)entry.get()).filter(item -> item.book().id().equals(id)).findFirst().orElseThrow();
   }

   private void equip(ClientAudit.Script script, CloverGrimoireItem item, boolean reward, String label) {
      String expected = "textures/grimoire/" + item.book().id() + "_glow.png";
      script.action(label + "_equip", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, player -> {
         ItemStack stack = new ItemStack(item);
         player.setItemInHand(InteractionHand.MAIN_HAND, reward ? CeremonyBookAppearance.mark(stack) : stack);
         return null;
      }));
      HageQa.drawBook(script, label, item.book().id());
      script.waitFor(
         label + "_open_geometry",
         GAME,
         0.0F,
         10.0F,
         mc -> expected.equals(this.drawnMap)
            && this.opening > 90.0
            && this.vertices > 500
            && (reward ? mc.player.getMainHandItem().isEmpty() && CloverPlayerGrimoire.owned(mc.player) == item.book() : mc.player.getMainHandItem().is(item))
            && CeremonyBookAppearance.matches(CloverPlayerGrimoire.stack(mc.player), item.book().id()) == reward
      );
   }

   private void measure(CloverBookInk.Mesh mesh) {
      this.drawnMap = mesh.map().getPath();
      this.vertices = mesh.vertices();
      float[] data = mesh.data();
      Vector3f front = null;
      Vector3f back = null;
      this.focus.zero();

      for (int i = 0; i < this.vertices; i += 4) {
         int at = i * 6;

         for (int v = at; v < at + 24; v += 6) {
            this.focus.add(data[v], data[v + 1], data[v + 2]);
         }

         float minU = 32.0F * Math.min(data[at + 3], data[at + 15]);
         float width = 32.0F * Math.abs(data[at + 3] - data[at + 15]);
         float height = 16.0F * Math.abs(data[at + 4] - data[at + 16]);
         float minV = 16.0F * Math.min(data[at + 4], data[at + 16]);
         if (!(width < 4.5) && !(height < 6.5) && !(Math.abs(minV) > 0.01)) {
            Vector3f normal = new Vector3f(data[at + 6] - data[at], data[at + 7] - data[at + 1], data[at + 8] - data[at + 2])
               .cross(data[at + 18] - data[at], data[at + 19] - data[at + 1], data[at + 20] - data[at + 2])
               .normalize();
            if (Math.abs(minU) < 0.01) {
               front = normal;
            }

            if (Math.abs(minU - 3.0F * width) < 0.01) {
               back = normal;
            }
         }
      }

      if (this.vertices > 0) {
         this.focus.div(this.vertices);
      }

      this.opening = front != null && back != null ? Math.toDegrees(Math.acos(Math.clamp(front.dot(back), -1.0F, 1.0F))) : Double.NaN;
      if (this.casting && Double.isFinite(this.opening)) {
         this.minOpen = Math.min(this.minOpen, this.opening);
         this.maxOpen = Math.max(this.maxOpen, this.opening);
         if (data[5] > 0.42) {
            this.lit = true;
         }
      }
   }

   private void camera(ComputeCameraAngles event) {
      if (this.aiming && !(this.focus.lengthSquared() < 0.001F)) {
         event.setYaw((float)Math.toDegrees(Math.atan2(-this.focus.x, this.focus.z)));
         event.setPitch((float)(-Math.toDegrees(Math.atan2(this.focus.y, Math.hypot(this.focus.x, this.focus.z)))));
      }
   }
}
