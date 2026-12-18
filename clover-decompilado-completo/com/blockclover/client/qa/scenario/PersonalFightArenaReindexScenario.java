package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.encounter.FightGroups;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.quest.QuestQa;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.level.entity.Visibility;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class PersonalFightArenaReindexScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final double LANE = -200.5;
   private static final double BOSS_X = 1661.5;
   private static final double INSIDE_X = 1652.0;
   private UUID boss;
   private Entity first;
   private String lastState;

   @Override
   public String description() {
      return "Boss arena index survives HIDDEN chunks, walking away and a real unload";
   }

   @Override
   public long timeoutSeconds() {
      return 300L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world", ClientAudit.AnyScreen.class, 0.2F, 45.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         RoadQuestScenario.closeChapterCards(mc);
         return mc.level != null && mc.player != null && mc.gui.screen() == null;
      });
      s.action("lane", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> QuestQa.goTo(p, "lane")));
      s.waitFor("terrain_ready", GAME, 0.0F, 45.0F, HageQa.settled(147.0, -200.5, 4));
      s.command("hold_time", GAME, 0.0F, "gamerule advance_time false");
      s.action("boss", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         CloverPerson actor = CloverNpcs.spawnPerson(p.level(), "", ground(p, 1661.5, -200.5), 90.0F, false);
         if (actor == null) {
            throw new IllegalStateException("Missing boss");
         } else {
            actor.setNoAi(true);
            FightGroups.claimBoss(actor, p);
            this.boss = actor.getUUID();
            this.first = actor;
            move(p, 1652.0);
            return null;
         }
      }));
      this.admitted(s, "admitted_at_start");
      s.action("chunk_hidden_and_back", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         setVisibility(p.level(), this.first, Visibility.HIDDEN);
         if (p.level().getEntity(this.boss) == null && !this.first.isRemoved()) {
            setVisibility(p.level(), this.first, Visibility.TICKING);
            if (p.level().getEntity(this.boss) != this.first) {
               throw new IllegalStateException("Boss did not come back as the same object");
            } else {
               return null;
            }
         } else {
            throw new IllegalStateException("Boss is not hidden-but-loaded");
         }
      }));
      this.admitted(s, "admitted_after_hidden_round_trip");
      s.check("same_boss_after_hidden_round_trip", GAME, 0.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> p.level().getEntity(this.boss) == this.first && !this.first.isRemoved());
         } catch (Exception var3) {
            return false;
         }
      });
      s.action("walk_away", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         move(p, 2052.0);
         return null;
      }));
      s.waitFor("away", GAME, 1.0F, 30.0F, mc -> {
         try {
            return !ClientFightGroups.hasArena() && HageQa.onServer(mc, p -> p.level().getEntity(this.boss) == null);
         } catch (Exception var3) {
            return false;
         }
      });
      s.action("away_state", GAME, 0.0F, (mc, audit) -> audit.log("away: boss tracked=false, old boss removal=" + this.first.getRemovalReason()));
      s.action("walk_back", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         move(p, 1652.0);
         return null;
      }));
      this.admitted(s, "admitted_after_walking_back");
      s.action(
         "rebind",
         GAME,
         0.0F,
         (mc, audit) -> HageQa.onServer(
            mc,
            p -> {
               Entity now = p.level().getEntity(this.boss);
               audit.log(
                  "walked back: boss "
                     + (now == this.first ? "same object (stayed loaded)" : "reloaded from disk")
                     + ", old removal="
                     + this.first.getRemovalReason()
               );
               this.first = now;
               return null;
            }
         )
      );
      s.action("travel_far", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         move(p, 4052.0);
         return null;
      }));
      s.waitFor("boss_unloaded", GAME, 1.0F, 120.0F, mc -> {
         if (this.first.isRemoved()) {
            return true;
         } else {
            try {
               String state = HageQa.onServer(mc, p -> entityChunkState(p.level(), this.first));
               if (!state.equals(this.lastState)) {
                  BlockClover.LOGGER.info("[arena-reindex] unload wait: {}", this.lastState = state);
               }
            } catch (Exception var3) {
            }

            return false;
         }
      });
      s.action("unload_reason", GAME, 0.0F, (mc, audit) -> audit.log("old boss removal: " + this.first.getRemovalReason()));
      s.action("travel_back", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         move(p, 1652.0);
         return null;
      }));
      s.waitFor("boss_reloaded", GAME, 0.5F, 60.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> p.level().getEntity(this.boss) != null);
         } catch (Exception var3) {
            return false;
         }
      });
      this.admitted(s, "admitted_after_reload");
      s.check("reloaded_is_new_object", GAME, 0.0F, mc -> {
         try {
            return HageQa.onServer(mc, p -> p.level().getEntity(this.boss) != this.first);
         } catch (Exception var3) {
            return false;
         }
      });
      s.action("cleanup", GAME, 0.0F, (mc, audit) -> HageQa.onServer(mc, p -> {
         Entity actor = p.level().getEntity(this.boss);
         if (actor != null) {
            actor.discard();
         }

         return null;
      }));
      s.done(GAME, 0.2F);
   }

   private void admitted(ClientAudit.Script s, String name) {
      s.waitFor(
         name,
         GAME,
         0.2F,
         20.0F,
         mc -> {
            try {
               String state = HageQa.onServer(
                  mc,
                  p -> {
                     Entity actor = p.level().getEntity(this.boss);
                     return "boss="
                        + (actor == null ? "absent" : (actor == this.first ? "same" : "reloaded"))
                        + " owned="
                        + (actor != null && FightGroups.ownedBy(actor, p))
                        + " arenaCenter="
                        + (actor != null && FightGroups.arenaCenter(actor).isPresent())
                        + " admitted="
                        + FightGroups.inPrivateArena(p)
                        + " oldRemoved="
                        + this.first.getRemovalReason()
                        + " player="
                        + p.blockPosition().toShortString()
                        + " clientArena="
                        + ClientFightGroups.hasArena();
                  }
               );
               if (!state.equals(this.lastState)) {
                  BlockClover.LOGGER.info("[arena-reindex] {}: {}", name, this.lastState = state);
               }

               return !state.startsWith("boss=same") && !state.startsWith("boss=reloaded")
                  ? false
                  : state.contains("owned=true arenaCenter=true admitted=true") && state.endsWith("clientArena=true");
            } catch (Exception var4) {
               return false;
            }
         }
      );
   }

   static void setVisibility(ServerLevel level, Entity entity, Visibility visibility) {
      try {
         for (Field field : ServerLevel.class.getDeclaredFields()) {
            if (field.getType() == PersistentEntitySectionManager.class) {
               field.setAccessible(true);
               ((PersistentEntitySectionManager)field.get(level)).updateChunkStatus(ChunkPos.containing(entity.blockPosition()), visibility);
               return;
            }
         }
      } catch (ReflectiveOperationException var7) {
         throw new IllegalStateException(var7);
      }

      throw new IllegalStateException("No entity manager");
   }

   private static String entityChunkState(ServerLevel level, Entity entity) {
      try {
         long key = ChunkPos.containing(entity.blockPosition()).pack();

         for (Field field : ServerLevel.class.getDeclaredFields()) {
            if (field.getType() == PersistentEntitySectionManager.class) {
               field.setAccessible(true);
               Object manager = field.get(level);
               StringBuilder out = new StringBuilder();

               for (String name : new String[]{"chunkLoadStatuses", "chunkVisibility", "chunksToUnload"}) {
                  Field f = PersistentEntitySectionManager.class.getDeclaredField(name);
                  f.setAccessible(true);
                  Object value = f.get(manager);
                  out.append(name)
                     .append('=')
                     .append(value instanceof Map<?, ?> map ? map.get(key) : (value instanceof LongSet set ? set.contains(key) : "?"))
                     .append(' ');
               }

               return out.append("holderLoaded=")
                  .append(level.getChunkSource().getChunkNow(entity.chunkPosition().x(), entity.chunkPosition().z()) != null)
                  .toString();
            }
         }

         return "no manager";
      } catch (ReflectiveOperationException var18) {
         return "reflection failed: " + var18;
      }
   }

   private static void move(ServerPlayer p, double x) {
      Vec3 at = ground(p, x, -200.5);
      p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), -90.0F, 0.0F, true);
   }

   private static Vec3 ground(ServerPlayer p, double x, double z) {
      p.level().getChunk((int)Math.floor(x) >> 4, (int)Math.floor(z) >> 4);
      return new Vec3(x, p.level().getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(x), (int)Math.floor(z)), z);
   }
}
