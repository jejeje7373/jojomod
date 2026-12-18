package com.blockclover.client.qa;

import java.lang.reflect.Field;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer.MultiplayerScope;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

final class GrimoireLanQa implements ClientQaScenario {
   private final ClientQaScenario test;
   private final Consumer<ServerStartedEvent> start = this::start;
   private final Consumer<ServerStoppingEvent> stop = e -> {
      if (e.getServer() instanceof IntegratedServer server) {
         this.restore(server);
      }
   };
   private volatile IntegratedServer active;
   private ClientAudit.Script script;

   private GrimoireLanQa(ClientQaScenario test) {
      this.test = test;
   }

   static Supplier<ClientQaScenario> simulate(Supplier<ClientQaScenario> test) {
      return () -> new GrimoireLanQa(test.get());
   }

   @Override
   public String description() {
      return this.test.description() + " (simulated LAN scope, no port)";
   }

   @Override
   public long timeoutSeconds() {
      return this.test.timeoutSeconds();
   }

   @Override
   public void build(ClientAudit.Script script) {
      if (Boolean.getBoolean("blockclover.clientAudit") && this.test.needsWorld()) {
         this.script = script;
         NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, this.start);
         NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, this.stop);
         script.check(
            "simulated_lan_without_listener",
            ClientAudit.AnyScreen.class,
            0.0F,
            mc -> this.active != null && mc.getSingleplayerServer() == this.active && this.active.isPublished() && this.active.getPort() == -1
         );
         this.test.build(script);
      } else {
         throw new IllegalStateException("Requires an integrated QA world");
      }
   }

   private void start(ServerStartedEvent event) {
      if (event.getServer() instanceof IntegratedServer server && !server.isPublished() && server.getPort() == -1) {
         this.active = server;
         this.setScope(server, MultiplayerScope.LAN);
      } else {
         this.script.fail("LAN fixture requires a private QA world");
      }
   }

   private void restore(IntegratedServer server) {
      if (this.active == server) {
         if (server.getPort() != -1) {
            this.script.fail("QA world unexpectedly opened a port");
         } else {
            this.setScope(server, MultiplayerScope.OFF);
            this.active = null;
         }
      }
   }

   private void setScope(IntegratedServer server, MultiplayerScope scope) {
      try {
         Field field = IntegratedServer.class.getDeclaredField("multiplayerScope");
         field.setAccessible(true);
         field.set(server, scope);
         if (server.isPublished() != (scope == MultiplayerScope.LAN)) {
            this.script.fail("Could not set simulated scope " + scope);
         }

         this.script.log("QA simulated " + scope + ", port=" + server.getPort());
      } catch (ReflectiveOperationException var4) {
         this.script.fail("Failed to set integrated QA scope " + scope + " " + var4);
      }
   }

   @Override
   public void cleanup(Minecraft mc) {
      try {
         this.test.cleanup(mc);
      } finally {
         NeoForge.EVENT_BUS.unregister(this.start);
         NeoForge.EVENT_BUS.unregister(this.stop);
         IntegratedServer server = this.active;
         if (server != null && server.isRunning()) {
            try {
               server.submit(() -> this.restore(server)).get(5L, TimeUnit.SECONDS);
            } catch (Exception var10) {
               this.script.fail("Failed to restore the private QA world " + var10);
            }
         }
      }
   }
}
