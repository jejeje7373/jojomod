package net.arna.jcraft.common.tickable;

import dev.architectury.registry.registries.RegistrySupplier;
import java.util.ArrayList;
import java.util.List;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.item.Peacemaker;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

@Deprecated(
   forRemoval = false
)
public final class PeacemakerReload {
   private static final List<PeacemakerReload.Reload> reloads = new ArrayList<>();
   private static final List<PeacemakerReload.Reload> toAdd = new ArrayList<>();

   public static void start(LivingEntity user, Level world, InteractionHand hand, ItemStack stack) {
      toAdd.add(new PeacemakerReload.Reload(user, world.dimension(), hand, stack));
      Peacemaker.markAnimation(stack, PeacemakerReload.Stage.START.animation);
      playStageSound(PeacemakerReload.Stage.START, world, user);
   }

   private static void playStageSound(PeacemakerReload.Stage stage, Level world, LivingEntity user) {
      if (stage.sound != null) {
         world.playSound(null, user.getX(), user.getY(), user.getZ(), (SoundEvent)stage.sound.get(), SoundSource.PLAYERS, 0.7F, 1.0F);
      }
   }

   public static boolean isReloading(ItemStack stack) {
      return holds(reloads, stack) || holds(toAdd, stack);
   }

   public static void finishEarly(ItemStack stack, Level world) {
      for (PeacemakerReload.Reload reload : reloads) {
         if (reload.stack == stack && reload.stage != PeacemakerReload.Stage.END) {
            reload.enter(PeacemakerReload.Stage.END, world);
         }
      }

      for (PeacemakerReload.Reload reloadx : toAdd) {
         if (reloadx.stack == stack && reloadx.stage != PeacemakerReload.Stage.END) {
            reloadx.enter(PeacemakerReload.Stage.END, world);
         }
      }
   }

   public static int endTicks() {
      return PeacemakerReload.Stage.END.ticks;
   }

   private static boolean holds(List<PeacemakerReload.Reload> list, ItemStack stack) {
      for (PeacemakerReload.Reload reload : list) {
         if (reload.stack == stack) {
            return true;
         }
      }

      return false;
   }

   public static int totalTicks(int rounds) {
      int perRound = PeacemakerReload.Stage.EJECT.ticks + PeacemakerReload.Stage.FEED.ticks + PeacemakerReload.Stage.CYCLE.ticks;
      return PeacemakerReload.Stage.START.ticks + Math.max(rounds, 0) * perRound + PeacemakerReload.Stage.END.ticks;
   }

   public static void tick(MinecraftServer server) {
      if (!toAdd.isEmpty()) {
         reloads.addAll(toAdd);
         toAdd.clear();
      }

      if (!reloads.isEmpty()) {
         List<PeacemakerReload.Reload> active = new ArrayList<>();

         for (PeacemakerReload.Reload reload : reloads) {
            if (reload.tick(server)) {
               active.add(reload);
            }
         }

         reloads.clear();
         reloads.addAll(active);
      }
   }

   private PeacemakerReload() {
      throw new UnsupportedOperationException("This is a utility class and cannot be instantiated");
   }

   private static final class Reload {
      private final LivingEntity user;
      private final ResourceKey<Level> worldKey;
      private final InteractionHand hand;
      private final ItemStack stack;
      private PeacemakerReload.Stage stage = PeacemakerReload.Stage.START;
      private int timer = PeacemakerReload.Stage.START.ticks;

      private Reload(LivingEntity user, ResourceKey<Level> worldKey, InteractionHand hand, ItemStack stack) {
         this.user = user;
         this.worldKey = worldKey;
         this.hand = hand;
         this.stack = stack;
      }

      private boolean tick(MinecraftServer server) {
         ServerLevel world = server.getLevel(this.worldKey);
         if (world != null && this.user != null && this.user.isAlive() && !this.interrupted()) {
            return --this.timer > 0 ? true : this.advance(world);
         } else {
            Peacemaker.abortReload(this.stack, this.user);
            return false;
         }
      }

      private boolean interrupted() {
         return this.user.getItemInHand(this.hand) != this.stack;
      }

      private boolean advance(ServerLevel world) {
         switch (this.stage) {
            case START:
               this.enter(PeacemakerReload.Stage.EJECT, world);
               break;
            case EJECT:
               this.enter(PeacemakerReload.Stage.FEED, world);
               break;
            case FEED:
               Peacemaker.loadRound(this.stack, this.user);
               this.enter(PeacemakerReload.Stage.CYCLE, world);
               break;
            case CYCLE:
               this.enter(Peacemaker.canLoadMore(this.stack, this.user) ? PeacemakerReload.Stage.EJECT : PeacemakerReload.Stage.END, world);
               break;
            case END:
               Peacemaker.finishReload(this.stack, this.user);
               return false;
         }

         return true;
      }

      private void enter(PeacemakerReload.Stage next, Level world) {
         this.stage = next;
         this.timer = next.ticks;
         Peacemaker.markAnimation(this.stack, next.animation);
         PeacemakerReload.playStageSound(next, world, this.user);
      }
   }

   private static enum Stage {
      START("reload_start", 10, JSoundRegistry.GUN_GATE),
      EJECT("reload_eject", 8, JSoundRegistry.GUN_EJECT),
      FEED("reload_feed", 2, JSoundRegistry.GUN_LOAD),
      CYCLE("reload_cycle", 2, JSoundRegistry.GUN_CYCLE),
      END("reload_end", 18, JSoundRegistry.GUN_GATE);

      private final String animation;
      private final int ticks;
      @Nullable
      private final RegistrySupplier<SoundEvent> sound;

      private Stage(String animation, int ticks, @Nullable RegistrySupplier<SoundEvent> sound) {
         this.animation = animation;
         this.ticks = ticks;
         this.sound = sound;
      }
   }
}
