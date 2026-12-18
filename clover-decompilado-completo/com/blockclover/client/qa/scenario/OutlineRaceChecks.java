package com.blockclover.client.qa.scenario;

import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.RaceLookRules;
import com.blockclover.client.appearance.ClientAppearances;
import com.blockclover.client.character.CharacterRenderMode;
import com.blockclover.client.character.CharacterRenderer;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.loot.RoadTrinkets;
import com.blockclover.npc.CloverNpcs;
import com.blockclover.npc.CloverPerson;
import com.blockclover.npc.NpcLooks;
import com.blockclover.npc.ResidentLooks;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.stats.CloverStats;
import com.blockclover.stats.PlayerStats;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

final class OutlineRaceChecks {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final List<String> RACES = List.of("human", "elf", "witch", "devil", "dwarf");
   private static final UUID NPC_UUID = UUID.fromString("0a12800e-0000-4000-8000-000000000028");
   static final String KEY = "resident:outline_qa_race_";
   private static final String CAMERA = "clover_qa_race_camera";
   private static final String AS_PLAYER = "execute as @p at @s run ";
   private PlayerStats originalStats;
   private RoadTrinkets.Collection originalTrinkets;
   private int originalFov;
   private Map<String, NpcLooks.Look> fixtureLooks;

   void append(ClientAudit.Script script, OutlineMotionChecks motion) {
      script.command("park_comparison_mannequin", GAME, 0.0F, "execute as @p at @s run tp @e[tag=clover_qa_figure] ~16 ~ ~16");
      script.command(
         "race_fixed_camera",
         GAME,
         0.0F,
         "execute as @p at @s run summon minecraft:armor_stand ~0.85 ~1.35 ~4.1 {Invisible:1b,Marker:1b,NoGravity:1b,Tags:[\"clover_qa_race_camera\"],Rotation:[180f,2f]}"
      );
      script.action(
         "stage_race_npc",
         GAME,
         0.0F,
         (mc, s) -> {
            this.originalFov = (Integer)mc.options.fov().get();
            mc.options.fov().set(48);
            CloverClientConfig.previewFraming(CloverClientConfig.savedFraming());
            CharacterRenderMode.set(CharacterRenderMode.FULL_OUTLINE);
            this.fixtureLooks = installNpcLooks();
            HageQa.onServer(
               mc,
               player -> {
                  this.originalStats = CloverStats.stats(player);
                  this.originalTrinkets = RoadTrinkets.of(player);
                  player.setData(
                     CloverAttachments.ROAD_TRINKETS,
                     new RoadTrinkets.Collection(
                        this.originalTrinkets.receipts(),
                        this.originalTrinkets.worn(),
                        this.originalTrinkets.pieces(),
                        this.originalTrinkets.pity(),
                        Map.of(),
                        this.originalTrinkets.cleared()
                     )
                  );
                  CloverPerson npc = new CloverPerson((EntityType<? extends CloverPerson>)CloverNpcs.PERSON.get(), player.level());
                  npc.setUUID(NPC_UUID);
                  npc.setNpc("commoner");
                  npc.setTransientSpawn(true);
                  npc.setNoAi(true);
                  npc.snapTo(player.getX() + 1.7, player.getY(), player.getZ(), 12.0F, 0.0F);
                  npc.setYHeadRot(12.0F);
                  npc.setYBodyRot(12.0F);
                  if (!player.level().addFreshEntity(npc)) {
                     throw new IllegalStateException("Race fixture NPC did not spawn");
                  } else {
                     return null;
                  }
               }
            );
         }
      );
      script.command("face_race_camera", GAME, 0.0F, "execute as @p at @s run tp @s ~ ~ ~ -12 0");
      script.waitFor(
         "race_pair_and_camera_loaded",
         GAME,
         0.0F,
         20.0F,
         mc -> {
            Vec3 at = mc.player.position().add(0.85, 1.35, 4.1);
            ArmorStand camera = (ArmorStand)mc.level
               .getEntitiesOfClass(
                  ArmorStand.class, mc.player.getBoundingBox().inflate(8.0), entity -> entity.isMarker() && entity.position().distanceToSqr(at) < 0.02
               )
               .stream()
               .findFirst()
               .orElse(null);
            if (camera != null && npc(mc) != null) {
               mc.setCameraEntity(camera);
               mc.options.setCameraType(CameraType.FIRST_PERSON);
               return true;
            } else {
               return false;
            }
         }
      );

      for (String race : RACES) {
         script.action("assign_" + race, GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, player -> {
            CloverStats.setRace(player, race, race.equals("devil") ? "lowest" : "commoner");
            ((CloverPerson)player.level().getEntity(NPC_UUID)).setLook("resident:outline_qa_race_" + race);
            return null;
         }));
         script.waitFor("race_" + race + "_ready", GAME, 0.25F, 25.0F, mc -> ready(mc, race));
         script.action(
            "race_" + race + "_audit",
            GAME,
            0.0F,
            (mc, s) -> {
               CloverPerson npc = npc(mc);
               LocalPlayer player = mc.player;
               player.setYRot(-12.0F);
               player.setYHeadRot(-12.0F);
               player.setYBodyRot(-12.0F);
               player.yRotO = player.yHeadRotO = player.yBodyRotO = -12.0F;
               s.log(
                  "race pair "
                     + race
                     + " player "
                     + player.getUUID()
                     + " mark "
                     + ClientAppearances.effective(player.getUUID()).get("raceMark")
                     + " scale "
                     + player.getScale()
                     + " npc "
                     + npc.getUUID()
                     + " mark "
                     + npc.appearance().get("raceMark")
                     + " scale "
                     + npc.getScale()
               );
               CloverClientConfig.previewCharacterOutline(false);
            }
         );
         script.command("freeze_race_" + race, GAME, 0.0F, "tick freeze");
         script.capture("race_" + race + "_off", GAME, 1.2F);
         script.action("ink_race_" + race, GAME, 1.3F, (mc, s) -> CloverClientConfig.previewCharacterOutline(true));
         script.capture("race_" + race + "_on", GAME, 2.5F);
         motion.inkPair(script, "race_" + race);
         script.command("thaw_race_" + race, GAME, 0.0F, "tick unfreeze");
      }

      script.action("pin_comparison_player_to_elf", GAME, 0.1F, (mc, s) -> {
         mc.setCameraEntity(mc.player);
         mc.options.fov().set(this.originalFov);
         CloverClientConfig.clearFramingPreview();
         CloverClientConfig.clearCharacterOutlinePreview();
         CharacterRenderMode.set(CharacterRenderMode.FULL);
         HageQa.onServer(mc, player -> {
            player.level().getEntity(NPC_UUID).discard();
            CloverStats.setRace(player, "elf", "commoner");
            return null;
         });
         removeNpcLooks(this.fixtureLooks);
      });
      script.waitFor(
         "pinned_elf_visible",
         GAME,
         0.0F,
         25.0F,
         mc -> ClientAppearances.race(mc.player.getUUID()).equals("elf")
            && CharacterRenderer.request(ClientAppearances.effective(mc.player.getUUID()))
            && npc(mc) == null
      );
      script.command("restore_comparison_mannequin", GAME, 0.0F, "execute as @p at @s run tp @e[tag=clover_qa_figure] ~1.5 ~ ~-1.5 0 0");
      script.command("face_south_after_races", GAME, 0.0F, "execute as @p at @s run tp @s ~ ~ ~ 0 0");
      script.command("remove_race_camera", GAME, 0.0F, "kill @e[tag=clover_qa_race_camera]");
   }

   void restore(ClientAudit.Script script) {
      script.action("restore_original_race", GAME, 0.0F, (mc, s) -> HageQa.onServer(mc, player -> {
         CloverStats.set(player, this.originalStats);
         player.setData(CloverAttachments.ROAD_TRINKETS, this.originalTrinkets);
         return null;
      }));
   }

   private static CloverPerson npc(Minecraft mc) {
      return (CloverPerson)mc.level
         .getEntitiesOfClass(CloverPerson.class, mc.player.getBoundingBox().inflate(8.0), entity -> entity.getUUID().equals(NPC_UUID))
         .stream()
         .findFirst()
         .orElse(null);
   }

   private static boolean ready(Minecraft mc, String race) {
      LocalPlayer player = mc.player;
      CloverPerson npc = npc(mc);
      double scale = RaceLookRules.scale(RaceLookRules.get(), race);
      CloverAppearance look = ClientAppearances.effective(player.getUUID());
      return npc != null
         && ("resident:outline_qa_race_" + race).equals(npc.look())
         && race.equals(ClientAppearances.race(player.getUUID()))
         && RaceLookRules.mark(RaceLookRules.get(), race, player.getUUID()).equals(look.get("raceMark"))
         && RaceLookRules.mark(RaceLookRules.get(), race, NPC_UUID).equals(npc.appearance().get("raceMark"))
         && Math.abs(npc.getScale() - scale) < 0.01
         && Math.abs(player.getScale() - scale) < 0.01
         && CharacterRenderer.request(look)
         && CharacterRenderer.request(npc.appearance());
   }

   static Map<String, NpcLooks.Look> installNpcLooks() throws ReflectiveOperationException {
      Field resolved = ResidentLooks.class.getDeclaredField("RESOLVED");
      resolved.setAccessible(true);
      Map<String, NpcLooks.Look> looks = (Map<String, NpcLooks.Look>)resolved.get(null);
      CloverAppearance base = NpcLooks.get("commoner").appearance().with("hairStyle", "close_crop").with("hairColor", "blonde");

      for (String race : RACES) {
         String mark = RaceLookRules.mark(RaceLookRules.get(), race, NPC_UUID);
         looks.put(
            "resident:outline_qa_race_" + race, new NpcLooks.Look(RaceLookRules.withMark(base, mark), (float)RaceLookRules.scale(RaceLookRules.get(), race))
         );
      }

      return looks;
   }

   static void removeNpcLooks(Map<String, NpcLooks.Look> looks) {
      for (String race : RACES) {
         looks.remove("resident:outline_qa_race_" + race);
      }
   }
}
