package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.combat.ComboOneChain;
import com.blockclover.combat.ComboOneMotion;
import com.blockclover.magic.CloverUnrealSword;
import java.util.Arrays;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3f;

final class SwordAimingQa {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final float[] AIM = new float[]{12.0F, 102.0F, -148.0F, -60.0F, 34.0F};
   private final SwordRenderProbe render = new SwordRenderProbe();
   private final CloverUnrealSword.Start[] starts = new CloverUnrealSword.Start[5];
   private final int[] serverSamples = new int[5];
   private final int[] clientSamples = new int[5];
   private final double[] serverError = new double[5];
   private final double[] clientError = new double[5];
   private boolean running;
   private volatile Vec3 end;
   private double scale;

   private static Vec3 at(CloverUnrealSword.Start start, double age, double scale) {
      Vector3f point = ComboOneMotion.strikeTravel(start.strike(), age / 20.0, new Vector3f());
      double angle = Math.toRadians(AIM[start.strike()]);
      return new Vec3(
         start.x() + scale * (-Math.cos(angle) * point.x + Math.sin(angle) * point.z),
         0.0,
         start.z() + scale * (-Math.sin(angle) * point.x - Math.cos(angle) * point.z)
      );
   }

   private synchronized void read(Player p, boolean server) {
      if (this.running && p != null) {
         CloverUnrealSword.Start start = CloverUnrealSword.start(p);
         int n = start.strike();
         if (n >= 0) {
            long tick = p.level().getGameTime();
            long age = tick - start.strikeTick();
            if (age >= 0L && (!start.queued() || tick < start.handoffTick())) {
               Vec3 position = new Vec3(p.getX(), 0.0, p.getZ());
               double error = position.distanceTo(at(start, age, this.scale));
               if (server) {
                  this.starts[n] = start;
                  this.serverSamples[n]++;
                  this.serverError[n] = Math.max(this.serverError[n], error);
               } else {
                  error = Math.min(error, position.distanceTo(at(start, age + 1L, this.scale)));
                  this.clientError[n] = Math.max(this.clientError[n], error);
                  this.clientSamples[n]++;
               }
            }
         }
      }
   }

   private static void press(Minecraft mc, int n) {
      mc.player.setYRot(AIM[n]);
      KeyMapping.click(mc.options.keyAttack.getKey());
   }

   void add(ClientAudit.Script s) {
      NeoForge.EVENT_BUS.addListener(event -> this.read(Minecraft.getInstance().player, false));
      NeoForge.EVENT_BUS.addListener(event -> {
         if (!event.getServer().getPlayerList().getPlayers().isEmpty()) {
            this.read((Player)event.getServer().getPlayerList().getPlayers().getFirst(), true);
         }
      });
      s.action("aimed_chain_first_click", GAME, 0.25F, (mc, script) -> {
         this.render.register();
         this.render.expectClickHeadings(AIM);
         this.render.begin();
         synchronized (this) {
            this.scale = 0.9375 * mc.player.getScale();
            this.running = true;
         }

         press(mc, 0);
      });

      for (int i = 0; i < AIM.length; i++) {
         int n = i;
         s.waitFor("aimed_strike_" + (n + 1) + "_confirmed", GAME, 0.0F, 4.0F, mc -> CloverUnrealSword.start(mc.player).strike() == n);
         if (n == AIM.length - 1) {
            break;
         }

         if (n == 1) {
            s.waitFor("third_input_after_second_strike_chain_gate", GAME, 0.0F, 3.0F, mc -> {
               CloverUnrealSword.Start st = CloverUnrealSword.start(mc.player);
               return st.strike() == n && mc.level.getGameTime() > st.handoffTick();
            });
         }

         s.action("aim_new_click_for_strike_" + (n + 2), GAME, 0.0F, (mc, script) -> press(mc, n + 1));
         if (n != 1) {
            s.waitFor("buffer_records_click_yaw_" + (n + 2), GAME, 0.0F, 2.0F, mc -> {
               CloverUnrealSword.Start st = CloverUnrealSword.start(mc.player);
               return st.strike() == n && st.queued() && Math.abs(Mth.wrapDegrees(st.queuedYaw() - AIM[n + 1])) < 0.05;
            });
            s.action("look_elsewhere_after_buffer_" + (n + 2), GAME, 0.0F, (mc, script) -> {
               mc.player.setYRot(AIM[n + 1] + 73.0F);
               if (n == 0) {
                  KeyMapping.click(mc.options.keyAttack.getKey());
               }
            });
         }
      }

      s.waitFor("five_individually_aimed_strikes_end", GAME, 0.0F, 6.0F, mc -> CloverUnrealSword.start(mc.player).strike() < 0);
      s.action("read_aimed_server_endpoint", GAME, 0.0F, (mc, script) -> {
         IntegratedServer server = mc.getSingleplayerServer();
         server.execute(() -> this.end = ((ServerPlayer)server.getPlayerList().getPlayers().getFirst()).position());
      });
      s.waitFor("authoritative_aimed_endpoint_ready", GAME, 0.0F, 3.0F, mc -> this.end != null);
      s.check("actual_paths_contacts_and_seams_follow_distinct_clicks", GAME, 0.0F, mc -> this.verify(s, mc));
      s.action("restore_forward_look_for_obstacle_course", GAME, 0.0F, (mc, script) -> {
         synchronized (this) {
            this.running = false;
         }

         this.render.close();
         mc.player.setYRot(0.0F);
      });
   }

   private synchronized boolean verify(ClientAudit.Script s, Minecraft mc) {
      boolean valid = this.render.finish(s, "five separately aimed strikes");
      double clientEnd = mc.player.position().subtract(this.end).horizontalDistance();
      s.log("Aimed owner/server final horizontal discrepancy " + clientEnd);

      for (int n = 0; n < 5; n++) {
         CloverUnrealSword.Start st = this.starts[n];
         SwordRenderProbe.Draw hit = this.render.contacts[n];
         if (st != null && hit != null) {
            long age = n == 4 ? ComboOneChain.durationTicks(n) : (this.starts[n + 1] == null ? -1L : this.starts[n + 1].strikeTick() - st.strikeTick());
            Vec3 actual = n == 4 ? this.end : (this.starts[n + 1] == null ? this.end : new Vec3(this.starts[n + 1].x(), 0.0, this.starts[n + 1].z()));
            double route = actual.subtract(at(st, age, this.scale)).horizontalDistance();
            double aim = Math.abs(Mth.wrapDegrees(st.yaw() - AIM[n]));
            double body = Math.abs(Mth.wrapDegrees(hit.body() - AIM[n]));
            double contactLocal = (ComboOneChain.contactFrame(n) - ComboOneChain.startFrame(n)) / 60.0;
            s.log(
               "Strike "
                  + (n + 1)
                  + " click "
                  + AIM[n]
                  + ", server yaw "
                  + st.yaw()
                  + ", rendered contact yaw "
                  + hit.body()
                  + " at +"
                  + (hit.local() - contactLocal)
                  + "s; authoritative/predicted samples "
                  + this.serverSamples[n]
                  + "/"
                  + this.clientSamples[n]
                  + ", max path error "
                  + this.serverError[n]
                  + "/"
                  + this.clientError[n]
                  + ", exit error "
                  + route
                  + " blocks, active ticks "
                  + age
            );
            valid &= aim < 0.05
               && body < 1.0
               && hit.local() - contactLocal < 0.17
               && this.serverSamples[n] >= 3
               && this.clientSamples[n] >= 3
               && route < 0.11
               && this.serverError[n] < 0.14
               && this.clientError[n] < 0.28;
            if (n == 1) {
               valid &= age > ComboOneChain.chainTicks(n);
            }
         } else {
            s.log("Missing authoritative or rendered strike " + (n + 1));
            valid = false;
         }
      }

      return valid && clientEnd < 0.08 && Arrays.stream(this.serverSamples).allMatch(nx -> nx > 0);
   }
}
