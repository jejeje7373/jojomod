package com.blockclover.client.qa.scenario;

import com.blockclover.client.magic.unlock.UnlockMoment;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.combat.WorldInteractRules;
import com.blockclover.quest.QuestQa;
import com.blockclover.quest.site.DrillProp;
import com.blockclover.quest.site.QuestSites;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;

public final class EncounterPropsQaScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final List<EncounterPropsQaScenario.Slot> SLOTS = List.of(
      new EncounterPropsQaScenario.Slot(DrillProp.Kind.BROKEN_CART, -178.5, -1.5, 22.0F, "prop_01_broken_cart", 2.3, 1.55, 2.7),
      new EncounterPropsQaScenario.Slot(DrillProp.Kind.GRAIN_SACK, -174.5, -0.5, 18.0F, "prop_02_grain_sacks", 1.15, 0.95, 1.45),
      new EncounterPropsQaScenario.Slot(DrillProp.Kind.WRAPPED_PARCEL, -172.0, -0.5, -15.0F, "prop_03_wrapped_parcel", 0.95, 0.85, 1.25),
      new EncounterPropsQaScenario.Slot(DrillProp.Kind.WHEEL_PIN, -169.5, -0.5, 25.0F, "prop_04_cart_pin", 0.9, 0.8, 1.15),
      new EncounterPropsQaScenario.Slot(DrillProp.Kind.SCOUT_MAP, -167.0, -0.5, -10.0F, "prop_05_map_scroll", 0.75, 1.05, 1.05),
      new EncounterPropsQaScenario.Slot(DrillProp.Kind.TORN_HEDGE, -163.5, -1.5, -12.0F, "prop_06_bramble_hedge", 1.85, 1.35, 2.35)
   );
   private final List<DrillProp> spawned = new ArrayList<>();

   @Override
   public String description() {
      return "Dynamic encounter props QA: spawns all 6 real GeckoLib encounter props on Hage road_west, verifies rules and captures lineup + close-ups";
   }

   @Override
   public long timeoutSeconds() {
      return 180L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("world_loaded", ANY, 0.0F, 90.0F, mc -> {
         dismissOverlays(mc);
         return mc.player != null && mc.level != null && mc.getSingleplayerServer() != null;
      });
      s.command("set_daytime", ANY, 0.05F, "execute in blockclover:hage run time set 3500");
      s.action("prepare_road", ANY, 0.05F, (mc, log) -> {
         mc.options.renderDistance().set(8);
         mc.options.broadcastOptions();
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         HageQa.onServer(mc, p -> {
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
            QuestQa.reset(p);
            QuestQa.month(p, "may");
            tp(HageQa.hage(p), p, new Vec3(-171.0, 74.8, 6.8), new Vec3(-171.0, 72.4, -0.8));
            return null;
         });
      });
      s.waitFor("road_settled", ANY, 0.25F, 45.0F, HageQa.settled(-171.0, 6.8, 3));
      s.action(
         "spawn_and_verify_props",
         ANY,
         0.1F,
         (mc, log) -> HageQa.onServer(
            mc,
            p -> {
               ServerLevel level = HageQa.hage(p);

               for (DrillProp old : this.spawned) {
                  if (!old.isRemoved()) {
                     old.discard();
                  }
               }

               this.spawned.clear();
               int okCount = 0;

               for (EncounterPropsQaScenario.Slot slotx : SLOTS) {
                  int surface = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(slotx.x), (int)Math.floor(slotx.z));
                  DrillProp prop = new DrillProp((EntityType<? extends DrillProp>)QuestSites.PROPS.get(slotx.kind).get(), level);
                  prop.snapTo(slotx.x, surface, slotx.z, slotx.yaw, 0.0F);
                  boolean added = level.addFreshEntity(prop);
                  boolean ok = added && prop.isPickable() && WorldInteractRules.isInteractiveDrillProp(slotx.kind.id);
                  HageQa.result(
                     log,
                     "spawn_" + slotx.kind.id,
                     ok,
                     String.format(
                        "at=(%.1f,%d,%.1f) box=(%.2fx%.2f) pickable=%s", slotx.x, surface, slotx.z, prop.getBbWidth(), prop.getBbHeight(), prop.isPickable()
                     )
                  );
                  if (ok) {
                     okCount++;
                  }

                  this.spawned.add(prop);
               }

               HageQa.result(log, "all_six_encounter_props_spawned", okCount == SLOTS.size(), "ok=" + okCount + "/" + SLOTS.size());
               return null;
            }
         )
      );
      s.waitFor("client_props_synced", ANY, 0.25F, 15.0F, mc -> {
         if (mc.level == null) {
            return false;
         } else {
            int found = 0;

            for (Entity e : mc.level.entitiesForRendering()) {
               if (e instanceof DrillProp dp && dp.kind().id.startsWith("encounter_")) {
                  found++;
               }
            }

            return found >= SLOTS.size();
         }
      });
      s.action("aim_lineup", ANY, 0.1F, (mc, log) -> {
         dismissOverlays(mc);
         HageQa.onServer(mc, p -> {
            tp(HageQa.hage(p), p, new Vec3(-171.0, 74.8, 7.2), new Vec3(-171.0, 72.4, -0.8));
            return null;
         });
      });
      s.waitFor("lineup_settled", ANY, 0.25F, 15.0F, HageQa.settled(-171.0, 7.2, 3));
      s.capture("prop_00_lineup", ANY, 0.2F);

      for (EncounterPropsQaScenario.Slot slot : SLOTS) {
         s.action(
            "aim_" + slot.shot,
            ANY,
            0.1F,
            (mc, log) -> {
               dismissOverlays(mc);
               HageQa.onServer(
                  mc,
                  p -> {
                     ServerLevel level = HageQa.hage(p);
                     int sy = level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, (int)Math.floor(slot.x), (int)Math.floor(slot.z));
                     tp(
                        level,
                        p,
                        new Vec3(slot.x + slot.camDx, sy + slot.camDy, slot.z + slot.camDz),
                        new Vec3(slot.x, sy + Math.max(0.25, slot.kind.height * 0.42), slot.z)
                     );
                     return null;
                  }
               );
            }
         );
         s.waitFor("settle_" + slot.shot, ANY, 0.2F, 10.0F, HageQa.settled(slot.x + slot.camDx, slot.z + slot.camDz, 2));
         s.capture(slot.shot, ANY, 0.2F);
      }

      s.action("cleanup_and_restore", ANY, 0.05F, (mc, log) -> {
         HageQa.onServer(mc, p -> {
            for (DrillProp dp : this.spawned) {
               if (!dp.isRemoved()) {
                  dp.discard();
               }
            }

            this.spawned.clear();
            return null;
         });
         mc.options.renderDistance().set(16);
         mc.options.broadcastOptions();
      });
   }

   private static void tp(ServerLevel level, ServerPlayer p, Vec3 pos, Vec3 lookAt) {
      level.getChunkAt(BlockPos.containing(pos));
      level.getChunkAt(BlockPos.containing(lookAt));
      p.teleportTo(level, pos.x, pos.y, pos.z, Set.of(), p.getYRot(), p.getXRot(), false);
      p.lookAt(Anchor.EYES, lookAt);
   }

   private static void dismissOverlays(Minecraft mc) {
      RoadQuestScenario.closeChapterCards(mc);
      if (UnlockMoment.active()) {
         try {
            ClientAudit.Script.tapKey(mc, 257);
         } catch (ReflectiveOperationException var2) {
         }
      }
   }

   private record Slot(DrillProp.Kind kind, double x, double z, float yaw, String shot, double camDx, double camDy, double camDz) {
   }
}
