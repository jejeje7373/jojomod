package com.blockclover.relic;

import com.blockclover.BlockClover;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

public final class RelicSpells {
   private static final String SPELL_PKG = "com.blockclover.relic.spell.";
   private static final Map<String, RelicSpell> SPELLS = new ConcurrentHashMap<>();
   private static final List<Consumer<Collection<UUID>>> DROP_HOOKS = new ArrayList<>();
   private static final List<Predicate<ServerPlayer>> BLOCK_HOOKS = new ArrayList<>();
   private static boolean registeredAll;

   private RelicSpells() {
   }

   public static void registerAll() {
      if (!registeredAll) {
         registeredAll = true;
         invokeNoArg("ScrollServer", "register");
         register("AbyssalWhirlpoolSpell");
         register("CrimsonBloodthornSpell");
         register("CrimsonMeteorSpell");
         register("DesertCoffinSpell");
         register("EarthshakerSpiresSpell");
         register("EmberAshStormSpell");
         register("FallingBellSpell");
         register("GlacierBreathSpell");
         register("GreatTreeSanctuarySpell");
         register("JudgmentPillarsSpell");
         register("LullabyOfDreamsSpell");
         register("MirrorMasqueradeSpell");
         register("MurmurationSpell");
         register("RequiemOfEchoesSpell");
         register("SkySpearThunderfallSpell");
         register("SkywardGaleSpell");
         register("SteelBulwarkSpell");
         register("TomeBindingSpell");
         register("TomeConfinementSpell");
         register("TomeReversalSpell");
         register("VeilOfNightSpell");
         hookDrop("TomePowersServer", "forgetIds");
         hookDrop("ScrollServer", "forgetIds");
         hookDrop("ScrollTrioRuntime", "forgetIds");
         hookDrop("GreatTreeSanctuarySpell", "dropIds");
         hookDrop("LullabyOfDreamsSpell", "dropIds");
         hookDrop("SteelBulwarkSpell", "dropFor");
         hookDrop("MirrorMasqueradeSpell", "dropFor");
         hookDrop("SkySpearThunderfallSpell", "dropFor");
         hookDrop("SkywardGaleSpell", "dropFor");
         hookDrop("FallingBellSpell", "dropFor");
         hookDrop("VeilOfNightSpell", "dropFor");
         hookBlock("ScrollControlServer", "isSilenced");
      }
   }

   private static void invokeNoArg(String simpleName, String methodName) {
      try {
         Class.forName("com.blockclover.relic.spell." + simpleName).getMethod(methodName).invoke(null);
      } catch (NoSuchMethodException | ClassNotFoundException var3) {
      } catch (ReflectiveOperationException var4) {
         BlockClover.LOGGER.warn("Relics: {}.{} failed: {}", new Object[]{simpleName, methodName, var4.toString()});
      }
   }

   private static void register(String simpleName) {
      try {
         Class<?> cls = Class.forName("com.blockclover.relic.spell." + simpleName);
         if (!(cls.getDeclaredConstructor().newInstance() instanceof RelicSpell spell)) {
            throw new IllegalStateException(cls.getName() + " does not implement RelicSpell");
         }

         register(spell);
      } catch (ClassNotFoundException var4) {
         BlockClover.LOGGER.debug("Relics: spell class {}{} not present in this build slice; skipped", "com.blockclover.relic.spell.", simpleName);
      } catch (ReflectiveOperationException var5) {
         throw new IllegalStateException("Failed to instantiate relic spell com.blockclover.relic.spell." + simpleName, var5);
      }
   }

   private static void hookDrop(String simpleName, String methodName) {
      try {
         Method m = Class.forName("com.blockclover.relic.spell." + simpleName).getMethod(methodName, Collection.class);
         DROP_HOOKS.add(ids -> {
            try {
               m.invoke(null, ids);
            } catch (ReflectiveOperationException var5) {
               BlockClover.LOGGER.warn("Relics: {}.{} failed: {}", new Object[]{simpleName, methodName, var5.toString()});
            }
         });
      } catch (NoSuchMethodException | ClassNotFoundException var3) {
      }
   }

   private static void hookBlock(String simpleName, String methodName) {
      try {
         Method m = Class.forName("com.blockclover.relic.spell." + simpleName).getMethod(methodName, LivingEntity.class);
         BLOCK_HOOKS.add(player -> {
            try {
               return Boolean.TRUE.equals(m.invoke(null, player));
            } catch (ReflectiveOperationException var5) {
               BlockClover.LOGGER.warn("Relics: {}.{} failed: {}", new Object[]{simpleName, methodName, var5.toString()});
               return false;
            }
         });
      } catch (NoSuchMethodException | ClassNotFoundException var3) {
      }
   }

   public static void register(RelicSpell spell) {
      if (SPELLS.putIfAbsent(spell.moveId(), spell) != null) {
         throw new IllegalStateException("Relic spell registered twice: " + spell.moveId());
      } else {
         spell.onRegister();
      }
   }

   @Nullable
   public static RelicSpell get(String moveId) {
      return SPELLS.get(moveId);
   }

   public static void onRunEntitiesDropped(Collection<UUID> ids) {
      if (!ids.isEmpty()) {
         for (RelicSpell spell : SPELLS.values()) {
            spell.onRunEntitiesDropped(ids);
         }

         for (Consumer<Collection<UUID>> hook : DROP_HOOKS) {
            hook.accept(ids);
         }
      }
   }

   public static boolean blocksRelicCast(ServerPlayer player) {
      for (RelicSpell spell : SPELLS.values()) {
         if (spell.blocksRelicCast(player)) {
            return true;
         }
      }

      for (Predicate<ServerPlayer> hook : BLOCK_HOOKS) {
         if (hook.test(player)) {
            return true;
         }
      }

      return false;
   }
}
