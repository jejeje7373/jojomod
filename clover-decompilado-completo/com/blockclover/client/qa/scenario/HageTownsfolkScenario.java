package com.blockclover.client.qa.scenario;

import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.npc.ResidentLookRules;
import com.blockclover.npc.ResidentLooks;
import com.blockclover.quest.people.TownResidentRules;
import com.blockclover.worldgen.TownResidentsData;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class HageTownsfolkScenario implements ClientQaScenario {
   private static final Class<?> ANY = ClientAudit.AnyScreen.class;
   private static final int ROW = 7;
   private int failuresBefore;

   @Override
   public String description() {
      return "Hage's resident looks (resident_looks.json) reach the client and draw, shot as a crowd";
   }

   @Override
   public long timeoutSeconds() {
      return 240L;
   }

   @Override
   public void build(ClientAudit.Script s) {
      TownResidentsData.Town hage = Objects.requireNonNull(TownResidentsData.load().town("hage"));
      List<ResidentLookRules.Slot> slots = ResidentLookRules.townSlots(hage);
      s.command("stage", ANY, 0.4F, "execute in minecraft:overworld run tp @a 16.5 -59 16.5 0 0");

      for (String command : List.of(
         "gamemode creative @a",
         "clear @a",
         "time set noon",
         "weather clear",
         "gamerule spawn_mobs false",
         "gamerule advance_time false",
         "execute as @p at @s positioned over motion_blocking_no_leaves run tp @s ~ ~ ~ 0 8"
      )) {
         s.command("prepare", ANY, 0.8F, command);
      }

      s.action("view", ANY, 2.0F, (mc, x) -> {
         this.failuresBefore = CharacterRenderer.stats().failures();
         mc.options.fov().set(50);
         mc.options.setCameraType(CameraType.FIRST_PERSON);
         if (!mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
      int from = 0;

      for (int row = 0; from < slots.size(); row++) {
         List<ResidentLookRules.Slot> part = slots.subList(from, Math.min(slots.size(), from + 7));
         s.action(
            "spawn_row" + row,
            ANY,
            0.3F,
            (mc, x) -> HageQa.onServer(
               mc,
               player -> {
                  player.level().getEntitiesOfClass(CloverPerson.class, new AABB(-60.0, -80.0, -60.0, 90.0, 320.0, 90.0)).forEach(Entity::discard);

                  for (int i = 0; i < part.size(); i++) {
                     ResidentLookRules.Slot slot = part.get(i);
                     CloverPerson person = CloverNpcs.spawnPerson(
                        player.level(), "commoner", new Vec3(16.5 + (part.size() - 1) * 0.6 - i * 1.2, player.getY(), 22.5), 180.0F, true
                     );
                     Objects.requireNonNull(person).setLook(TownResidentRules.lookFor("hage", slot.id(), slot.role()));
                  }

                  return null;
               }
            )
         );
         int count = part.size();
         s.waitFor("drawn_row" + row, ANY, 0.5F, 30.0F, mc -> {
            List<CloverPerson> people = people(mc);
            return people.size() == count && people.stream().allMatch(p -> CharacterRenderer.drawnTier(p.getId()) >= 0);
         });
         s.check(
            "resident_looks_row" + row,
            ANY,
            0.1F,
            mc -> {
               List<CloverPerson> people = people(mc);
               return people.stream().allMatch(p -> ResidentLooks.isResident(p.look()) && ResidentLooks.look(p.look()) != null)
                  && people.stream().map(CloverPerson::look).distinct().count() == count;
            }
         );
         s.capture("hage_townsfolk_row" + row, ANY, 1.2F);
         from += 7;
      }

      List<String> dressed = Stream.of("hage_linen_apron", "hage_slate_shawl")
         .map(
            outfit -> slots.stream()
               .map(slot -> TownResidentRules.lookFor("hage", slot.id(), slot.role()))
               .filter(look -> look.contains("," + outfit + ","))
               .findFirst()
               .orElseThrow()
         )
         .toList();
      s.action("spawn_walkers", ANY, 0.3F, (mc, x) -> HageQa.onServer(mc, player -> {
         player.level().getEntitiesOfClass(CloverPerson.class, new AABB(-60.0, -80.0, -60.0, 90.0, 320.0, 90.0)).forEach(Entity::discard);

         for (int i = 0; i < dressed.size(); i++) {
            CloverPerson person = CloverNpcs.spawnPerson(player.level(), "commoner", new Vec3(19.5 + i * 2.2, player.getY(), 19.5), 90.0F, true);
            Objects.requireNonNull(person).setLook(dressed.get(i));
         }

         return null;
      }));
      s.waitFor(
         "drawn_walkers",
         ANY,
         0.5F,
         30.0F,
         mc -> people(mc).size() == dressed.size() && people(mc).stream().allMatch(p -> CharacterRenderer.drawnTier(p.getId()) >= 0)
      );
      s.action(
         "walk",
         ANY,
         0.5F,
         (mc, x) -> HageQa.onServer(
            mc,
            player -> {
               player.level()
                  .getEntitiesOfClass(CloverPerson.class, new AABB(-60.0, -80.0, -60.0, 90.0, 320.0, 90.0))
                  .forEach(person -> person.getNavigation().moveTo(person.getX() - 14.0, person.getY(), person.getZ(), 1.0));
               return null;
            }
         )
      );
      s.waitFor(
         "walkers_in_stride",
         ANY,
         0.2F,
         20.0F,
         mc -> people(mc).stream().allMatch(p -> p.walkAnimation.speed() > 0.3F) && people(mc).stream().mapToDouble(Entity::getX).average().orElse(99.0) < 14.6
      );
      s.capture("hage_townsfolk_walk_side", ANY, 0.05F);
      s.check("no_compose_failures", ANY, 0.1F, mc -> CharacterRenderer.stats().failures() == this.failuresBefore);
      s.action("restore", ANY, 0.2F, (mc, x) -> {
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }
      });
   }

   private static List<CloverPerson> people(Minecraft mc) {
      return mc.level.getEntitiesOfClass(CloverPerson.class, mc.player.getBoundingBox().inflate(40.0));
   }
}
