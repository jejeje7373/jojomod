package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.farming.StoveGhostsAudit;
import com.blockclover.network.KitchenCookPayload;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerData.Type;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class StoveGhostsScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private final Path dir = Path.of(System.getProperty("blockclover.qa.coordDir"));
   private final String role = System.getProperty("blockclover.qa.role", "A");

   @Override
   public boolean needsWorld() {
      return false;
   }

   @Override
   public long timeoutSeconds() {
      return 1500L;
   }

   @Override
   public String description() {
      return "Stove ghosts with three clients on a dedicated server";
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("launch_ready", ANY, 0.0F, 90.0F, mc -> mc.gui.overlay() == null && mc.gui.screen() instanceof TitleScreen);
      this.join(s, "join");
      this.step(
         s,
         "staged",
         this.pick(
            mc -> this.body(mc, "B") && this.body(mc, "C"), mc -> this.body(mc, "A") && this.body(mc, "C"), mc -> this.body(mc, "A") && this.body(mc, "B")
         ),
         this.role + "_baseline"
      );
      this.step(
         s,
         "a_cooking",
         this.pick(
            mc -> this.gone(mc, "B") && this.gone(mc, "C") && ownDish(),
            mc -> this.ghost(mc, "A") && this.noDish("A") && this.body(mc, "C"),
            mc -> this.ghost(mc, "A") && this.noDish("A") && this.body(mc, "B")
         ),
         this.role.equals("C") ? null : (this.role.equals("A") ? "A_cooking_camera" : this.role + "_a_cooking")
      );
      this.step(
         s,
         "c_cooking",
         this.pick(
            mc -> this.gone(mc, "B") && this.gone(mc, "C") && ownDish(),
            mc -> this.ghost(mc, "A") && this.ghost(mc, "C") && this.noDish("A") && this.noDish("C"),
            mc -> this.gone(mc, "A") && this.gone(mc, "B") && ownDish()
         ),
         this.role + "_two_cooks"
      );
      this.step(
         s,
         "a_hurt",
         this.pick(
            mc -> this.body(mc, "B") && this.ghost(mc, "C"), mc -> this.body(mc, "A") && this.ghost(mc, "C"), mc -> this.gone(mc, "A") && this.gone(mc, "B")
         ),
         this.role.equals("B") ? "B_after_hurt" : null
      );
      this.step(
         s,
         "b_list_open",
         this.pick(
            mc -> this.ghost(mc, "B") && this.ghost(mc, "C"),
            mc -> this.gone(mc, "A") && this.gone(mc, "C"),
            mc -> this.gone(mc, "A") && this.gone(mc, "B") && ownDish()
         ),
         this.role.equals("B") ? "B_list_open" : null
      );
      Predicate<Minecraft> allBodies = this.pick(
         mc -> this.body(mc, "B") && this.body(mc, "C"), mc -> this.body(mc, "A") && this.body(mc, "C"), mc -> this.body(mc, "A") && this.body(mc, "B")
      );
      this.step(s, "c_closed", allBodies, null);
      this.step(s, "a_walked", allBodies, this.role.equals("B") ? "B_after_walk_away" : null);
      this.step(s, "c_cooking2", this.pick(mc -> this.ghost(mc, "C"), mc -> this.ghost(mc, "C"), mc -> ownDish()), null);
      if (this.role.equals("C")) {
         this.waitSignal(s, "c_disconnect");
         s.action("disconnect_while_cooking", ANY, 0.0F, (mc, a) -> mc.disconnectFromWorld(Component.empty()));
         s.waitFor("left_world", ANY, 0.0F, 30.0F, mc -> mc.level == null);
         this.waitSignal(s, "c_reconnect");
         this.join(s, "rejoin");
      } else {
         this.step(s, "c_gone", mc -> this.gone(mc, "C"), null);
      }

      this.step(s, "c_back", allBodies, null);
      this.step(
         s,
         "party_cooking",
         this.pick(mc -> this.gone(mc, "B") && this.gone(mc, "C") && ownDish(), mc -> this.ghost(mc, "A"), mc -> this.ghost(mc, "A")),
         this.role.equals("C") ? null : this.role + "_party_cooking"
      );
      this.step(s, "a_respawned", allBodies, null);
      this.waitSignal(s, "complete");
      s.done(ANY, 0.2F);
   }

   private void join(ClientAudit.Script s, String name) {
      s.action(
         name,
         ANY,
         0.0F,
         (mc, a) -> {
            String host = System.getProperty("blockclover.qa.server");
            ConnectScreen.startConnecting(
               new TitleScreen(), mc, ServerAddress.parseString(host), new ServerData("Clover stove ghosts QA", host, Type.OTHER), false, null
            );
         }
      );
      s.waitFor(name + "_world", ANY, 0.0F, 120.0F, mc -> mc.player != null && mc.level != null && !mc.hasSingleplayerServer());
   }

   private Predicate<Minecraft> pick(Predicate<Minecraft> a, Predicate<Minecraft> b, Predicate<Minecraft> c) {
      String var4 = this.role;

      return switch (var4) {
         case "B" -> b;
         case "C" -> c;
         default -> a;
      };
   }

   private void step(ClientAudit.Script s, String signal, Predicate<Minecraft> expected, String capture) {
      this.waitSignal(s, signal);
      s.waitFor(signal + "_view", ANY, 0.0F, 30.0F, mc -> mc.level != null && mc.player != null && expected.test(mc));
      s.action(signal + "_log", ANY, 0.0F, (mc, a) -> s.log(signal + ": " + this.describe(mc)));
      if (capture != null && capture.endsWith("_camera")) {
         s.capture(capture, ANY, 2.0F);
      } else if (capture != null) {
         s.action(
            capture + "_aim",
            ANY,
            0.0F,
            (mc, a) -> {
               mc.gui.setScreen(null);
               CloverTaskCamera.setQaAllowFirstPerson(true);
               mc.setCameraEntity(mc.player);
               mc.options.setCameraType(CameraType.FIRST_PERSON);
               Vec3 target = this.role.equals("B")
                  ? StoveGhostsAudit.A_SPOT.lerp(StoveGhostsAudit.C_SPOT, 0.5)
                  : StoveGhostsAudit.B_SPOT.lerp(this.role.equals("A") ? StoveGhostsAudit.C_SPOT : StoveGhostsAudit.A_SPOT, 0.35);
               float[] r = CloverAimMath.rotation(target.add(0.0, 1.0, 0.0).subtract(mc.player.getEyePosition()));
               mc.player.setYRot(r[0]);
               mc.player.setXRot(r[1]);
               mc.player.setYHeadRot(r[0]);
               mc.player.yRotO = r[0];
               mc.player.xRotO = r[1];
            }
         );
         s.capture(capture, ANY, 0.5F);
         s.action(capture + "_restore", ANY, 0.0F, (mc, a) -> {
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            CloverTaskCamera.setQaAllowFirstPerson(false);
         });
      }

      s.action(signal + "_ack", ANY, 0.0F, (mc, a) -> this.write(signal + "." + this.role));
   }

   private String describe(Minecraft mc) {
      StringBuilder out = new StringBuilder();

      for (String other : new String[]{"A", "B", "C"}) {
         if (!other.equals(this.role)) {
            out.append(other)
               .append('=')
               .append(this.body(mc, other) ? "body" : (this.ghost(mc, other) ? "ghost" : (this.gone(mc, other) ? "none" : "body+ghost")))
               .append(this.noDish(other) ? "" : "+dish")
               .append(' ');
         }
      }

      return out.append("ownDish=").append(ownDish()).toString();
   }

   private int id(String role) {
      try {
         return Integer.parseInt(Files.readString(this.dir.resolve(role + ".id")).trim());
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }

   private boolean body(Minecraft mc, String r) {
      return mc.level.getEntity(this.id(r)) instanceof Player && !ClientFightGroups.hasGhost(this.id(r));
   }

   private boolean ghost(Minecraft mc, String r) {
      return ClientFightGroups.hasGhost(this.id(r)) && mc.level.getEntity(this.id(r)) == null;
   }

   private boolean gone(Minecraft mc, String r) {
      return !ClientFightGroups.hasGhost(this.id(r)) && mc.level.getEntity(this.id(r)) == null;
   }

   private boolean noDish(String r) {
      KitchenCookPayload cook = KitchenCooks.all().get(this.id(r));
      return cook == null || cook.recipe().isEmpty();
   }

   private static boolean ownDish() {
      KitchenCookPayload cook = KitchenCooks.own();
      return cook != null && !cook.recipe().isEmpty();
   }

   private void waitSignal(ClientAudit.Script s, String name) {
      s.waitFor("signal_" + name, ANY, 0.0F, 600.0F, mc -> {
         if (Files.exists(this.dir.resolve("failure.txt"))) {
            throw new IllegalStateException("Dedicated server failed");
         } else {
            return Files.exists(this.dir.resolve(name));
         }
      });
   }

   private void write(String name) {
      try {
         Files.writeString(this.dir.resolve(name), "ok");
      } catch (IOException var3) {
         throw new UncheckedIOException(var3);
      }
   }
}
