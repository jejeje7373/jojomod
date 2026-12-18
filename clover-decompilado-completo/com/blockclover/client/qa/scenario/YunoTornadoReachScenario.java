package com.blockclover.client.qa.scenario;

import com.blockclover.BlockClover;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.quest.QuestMonthScreen;
import com.blockclover.network.CastStartPayload;
import com.blockclover.stats.CloverMana;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post;

public final class YunoTornadoReachScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int SITE = 2712;
   private static final Map<String, double[]> HUSKS = new LinkedHashMap<>(
      Map.of(
         "aimed",
         new double[]{0.0, 0.0, 1.0},
         "behind_1_0",
         new double[]{0.0, 1.0, 1.0},
         "side_1_5",
         new double[]{-1.5, 0.0, 1.0},
         "clear_2_6",
         new double[]{2.6, 0.0, 0.0}
      )
   );
   private final Map<String, Mob> mobs = new LinkedHashMap<>();
   private final Map<Integer, List<Long>> damage = new LinkedHashMap<>();
   private Vec3 origin;
   private long start = -1L;
   private final Consumer<Post> hurt = event -> {
      if (event.getSource().getEntity() instanceof ServerPlayer) {
         this.damage.computeIfAbsent(event.getEntity().getId(), id -> new ArrayList<>()).add(event.getEntity().level().getGameTime());
      }
   };

   @Override
   public String description() {
      return "Towering Tornado hits husks inside and against its funnel, not ones clear of it";
   }

   @Override
   public void build(ClientAudit.Script s) {
      HageQa.allPages(s);
      s.waitFor("world", ClientAudit.AnyScreen.class, 0.0F, 60.0F, mc -> {
         if (mc.gui.screen() instanceof QuestMonthScreen month) {
            month.onClose();
         }

         return mc.player != null && mc.level != null && mc.gui.screen() == null;
      });
      s.command("day", GAME, 0.0F, "time set noon");
      s.command("site", GAME, 0.0F, "execute in minecraft:overworld run tp @a[limit=1] 2712.5 -60 2712.5");
      s.command("old_husks", GAME, 0.2F, "kill @e[tag=clover_qa_tornado]");
      s.action("equip", GAME, 0.3F, (mc, audit) -> {
         this.origin = HageQa.onServer(mc, p -> {
            int y = p.level().getChunk(169, 169).getHeight(Types.MOTION_BLOCKING, 2712, 2712) + 1;
            Vec3 at = new Vec3(2712.5, y, 2712.5);
            p.teleportTo(p.level(), at.x, at.y, at.z, Set.of(), 0.0F, 0.0F, true);
            p.setGameMode(GameType.SURVIVAL);
            p.getInventory().setSelectedSlot(0);
            p.getInventory().setItem(0, new ItemStack((ItemLike)BuiltInRegistries.ITEM.getValue(BlockClover.id("yuno_grimoire"))));
            CloverMana.fill(p);
            HUSKS.forEach((name, o) -> {
               Husk husk = (Husk)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
               husk.setNoAi(true);
               husk.setPersistenceRequired();
               husk.addTag("clover_qa_tornado");
               husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500.0);
               husk.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
               husk.setHealth(500.0F);
               husk.snapTo(at.x + o[0], at.y, at.z + 8.0 + o[1], 180.0F, 0.0F);
               p.level().addFreshEntity(husk);
               this.mobs.put(name, husk);
            });
            return at;
         });
         mc.player.getInventory().setSelectedSlot(0);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         NeoForge.EVENT_BUS.addListener(Post.class, this.hurt);
      });
      HageQa.drawBook(s, "yuno", "yuno");
      int[] steady = new int[]{0};
      Vec3[] chest = new Vec3[1];
      s.waitFor("aim", GAME, 0.1F, 8.0F, mc -> ShoulderAimScenario.aimAt(mc, chest[0] = this.origin.add(0.0, 1.1, 8.0), steady));
      s.action("tornado_key", GAME, 0.0F, (mc, audit) -> HageQa.castPage(mc, "yuno_towering_tornado"));
      s.waitFor("cast", GAME, 0.0F, 5.0F, mc -> {
         ShoulderAimScenario.aimAt(mc, chest[0], steady);
         CastStartPayload active = ClientCasts.active(mc.player.getId(), mc.level.getGameTime());
         if (active != null && "yuno_towering_tornado".equals(active.moveId())) {
            this.start = active.startTick();
            return true;
         } else {
            return false;
         }
      });
      s.waitFor("funnel_gone", GAME, 0.0F, 8.0F, mc -> mc.level.getGameTime() > this.start + 24L + 34L);
      s.action(
         "evidence",
         GAME,
         0.0F,
         (mc, audit) -> {
            NeoForge.EVENT_BUS.unregister(this.hurt);
            long travel = this.start + 24L;
            HUSKS.forEach(
               (name, o) -> {
                  List<Long> ticks = this.damage.getOrDefault(this.mobs.get(name).getId(), List.of()).stream().map(t -> t - travel).toList();
                  boolean want = o[2] > 0.0;
                  HageQa.result(
                     audit,
                     name,
                     want ? !ticks.isEmpty() && ticks.getFirst() <= 2L : ticks.isEmpty(),
                     String.format(
                        Locale.ROOT,
                        "%.1f from the aimed husk, damage ticks after travel %s (want %s)",
                        Math.hypot(o[0], o[1]),
                        ticks,
                        want ? "a hit from the eruption" : "none"
                     )
                  );
               }
            );
            HageQa.onServer(mc, p -> {
               this.mobs.values().forEach(Entity::discard);
               return null;
            });
         }
      );
      s.done(GAME, 0.1F);
   }
}
