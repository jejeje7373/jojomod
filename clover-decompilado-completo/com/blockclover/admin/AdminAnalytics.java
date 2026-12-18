package com.blockclover.admin;

import com.blockclover.combat.Combat;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.npc.CloverBeast;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestData;
import com.blockclover.quest.QuestLoader;
import com.blockclover.quest.QuestRules;
import com.blockclover.quest.QuestState;
import com.blockclover.relic.RelicData;
import com.blockclover.relic.place.PlaceDef;
import com.blockclover.relic.place.PlaceDefs;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import com.blockclover.worldgen.HageWorld;
import com.blockclover.worldgen.rules.ContinentalTravel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.jspecify.annotations.Nullable;

public final class AdminAnalytics {
   private AdminAnalytics() {
   }

   public static void register() {
      IEventBus bus = NeoForge.EVENT_BUS;
      bus.addListener(EventPriority.HIGHEST, event -> {
         if (event.getEntity() instanceof ServerPlayer p && !(p instanceof FakePlayer)) {
            AdminEconomyAccess.observe(p);
            AdminData data = AdminData.of(p.level().getServer());
            AdminLedger.History h = data.ledger.join(p.getUUID(), p.getPlainTextName(), System.currentTimeMillis());
            identify(p, h);
            data.setDirty();
         }
      });
      bus.addListener(EventPriority.LOWEST, event -> {
         if (event.getEntity() instanceof ServerPlayer p) {
            AdminLedger.History h = sample(p);
            if (h != null) {
               h.leave();
            }
         }
      });
      bus.addListener(event -> {
         if (event.getEntity() instanceof ServerPlayer p && (p.tickCount + p.getId()) % 100 == 0) {
            sample(p);
         }
      });
      bus.addListener(
         EventPriority.LOWEST,
         event -> {
            if (!event.isCanceled() && event.getEntity() instanceof ServerPlayer p) {
               AdminLedger.History h = sample(p);
               if (h != null) {
                  BlockPos pos = p.blockPosition();
                  AdminSnapshot.Death death = new AdminSnapshot.Death(
                     h.lastSeen, cause(event.getSource()), p.level().dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ(), h.area, h.step
                  );
                  AdminData.of(p.level().getServer()).ledger.death(h, death);
               }
            }
         }
      );
      AdminEvents.register();
   }

   private static void identify(ServerPlayer p, AdminLedger.History h) {
      PlayerStats stats = CloverStats.stats(p);
      CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(p);
      h.identify(stats.level(), stats.race(), stats.cls(), book == null ? "" : book.id(), area(p));
   }

   private static long latestAction(ServerPlayer p, long now) {
      Input input = p.getLastClientInput();
      return !input.forward() && !input.backward() && !input.left() && !input.right() && !input.jump()
         ? now - Math.max(0L, Util.getMillis() - p.getLastActionTime())
         : now;
   }

   @Nullable
   private static AdminLedger.History sample(ServerPlayer p) {
      if (p instanceof FakePlayer) {
         return null;
      } else {
         AdminData data = AdminData.of(p.level().getServer());
         AdminLedger.History h = data.ledger.people.get(p.getUUID());
         if (h != null && h.online) {
            long now = System.currentTimeMillis();
            h.sample(now, latestAction(p, now));
            identify(p, h);
            data.setDirty();
            return h;
         } else {
            return null;
         }
      }
   }

   public static void levelChanged(ServerPlayer player) {
      sample(player);
   }

   public static void progress(ServerPlayer p, QuestData data, QuestState state, List<QuestState.Notice> notices) {
      if (!(p instanceof FakePlayer)) {
         AdminData store = AdminData.of(p.level().getServer());
         AdminLedger.History h = store.ledger.people.get(p.getUUID());
         if (h != null && h.online) {
            String next = current(data, state);
            if (!next.equals(h.step)) {
               long now = System.currentTimeMillis();
               h.sample(now, latestAction(p, now));
               h.enter(next);
               store.setDirty();
            }

            for (QuestState.Notice n : notices) {
               if ("step_done".equals(n.kind()) && n.quest() != null && n.step() != null) {
                  QuestData.Quest quest = data.quest(n.quest());
                  if (quest != null && "main".equals(quest.kind)) {
                     h.complete(n.quest() + "#" + n.step());
                     store.setDirty();
                  }
               }
            }
         }
      }
   }

   static String current(QuestData data, QuestState state) {
      if (!state.started) {
         return "";
      } else {
         for (QuestData.Quest q : data.quests) {
            if ("main".equals(q.kind) && QuestRules.isActive(state, q.id)) {
               int step = state.quests.get(q.id).step;
               if (step >= 0 && step < q.steps.size()) {
                  return q.id + "#" + q.steps.get(step).id;
               }
            }
         }

         return "";
      }
   }

   public static void count(ServerPlayer p, String key, long amount) {
      if (!(p instanceof FakePlayer)) {
         count(p.level().getServer(), p.getUUID(), key, amount);
      }
   }

   public static void count(MinecraftServer server, UUID id, String key, long amount) {
      AdminData data = AdminData.of(server);
      if (data.ledger.count(id, key, amount)) {
         data.setDirty();
      }
   }

   public static AdminSnapshot snapshot(MinecraftServer server) {
      AdminData data = AdminData.of(server);
      long now = System.currentTimeMillis();
      if (data.cached != null && now >= data.cached.now() && now - data.cached.now() < 500L) {
         return data.cached;
      } else {
         for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            sample(p);
         }

         QuestData quests = QuestLoader.data();
         List<AdminLedger.Objective> order = new ArrayList<>();
         if (quests != null) {
            for (QuestData.Quest q : quests.quests) {
               if ("main".equals(q.kind)) {
                  for (QuestData.Step step : q.steps) {
                     order.add(new AdminLedger.Objective(q.id + "#" + step.id, q.title, step.text));
                  }
               }
            }
         }

         data.cached = data.ledger.snapshot(System.currentTimeMillis(), order);
         return data.cached;
      }
   }

   private static String cause(DamageSource source) {
      if (source.is(Combat.MOVE)) {
         String spell = Combat.resolvingMove();
         return spell.isBlank() ? "spell.generic" : "spell." + spell;
      } else {
         Entity killer = source.getEntity();
         if (killer instanceof Player) {
            return "player";
         } else if (killer instanceof CloverPerson person && !person.npcId().isBlank()) {
            return person.npcId();
         } else if (killer instanceof CloverBeast beast && !beast.npcId().isBlank()) {
            return beast.npcId();
         } else if (killer != null) {
            return BuiltInRegistries.ENTITY_TYPE.getKey(killer.getType()).getPath();
         } else {
            String var6 = source.getMsgId();

            return switch (var6) {
               case "drown" -> "drowning";
               case "inFire", "onFire" -> "fire";
               case "inWall" -> "suffocation";
               case "outOfWorld" -> "void";
               default -> source.getMsgId();
            };
         }
      }
   }

   private static String area(ServerPlayer p) {
      if (p.level().dimension() != HageWorld.LEVEL) {
         return p.level().dimension().identifier().getPath();
      } else {
         BlockPos pos = p.blockPosition();
         PlaceDefs places = RelicData.places();
         if (places != null) {
            for (PlaceDef place : places.places().values()) {
               if (place.bounds().contains(pos.getX(), pos.getY(), pos.getZ())) {
                  return place.id();
               }
            }
         }

         QuestData data = QuestLoader.data();
         if (data != null) {
            double best = Double.POSITIVE_INFINITY;
            String name = "";

            for (QuestData.Place site : data.places) {
               QuestLoader.Site at = QuestLoader.sites().get(site.id);
               if (at != null) {
                  double dx = pos.getX() - at.x();
                  double dz = pos.getZ() - at.z();
                  double dy = pos.getY() - at.y();
                  double d = dx * dx + dz * dz + dy * dy;
                  if (d < best && d <= Math.max(2304.0, at.radius() * at.radius())) {
                     name = site.name;
                     best = d;
                  }
               }
            }

            if (!name.isEmpty()) {
               return name;
            }
         }

         if (HageWorld.inEasternExtension(pos.getX(), pos.getZ())) {
            return "kikka_road";
         } else {
            return HageWorld.inRegion(pos.getX(), pos.getZ()) ? "hage" : ContinentalTravel.mask().regionAt(pos.getX(), pos.getZ());
         }
      }
   }
}
