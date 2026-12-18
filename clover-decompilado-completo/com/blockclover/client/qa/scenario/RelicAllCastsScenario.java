package com.blockclover.client.qa.scenario;

import com.blockclover.aim.CloverAimMath;
import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.qa.ClientAudit;
import com.blockclover.client.qa.ClientQaScenario;
import com.blockclover.client.relic.ClientVeilOfNight;
import com.blockclover.client.relic.RelicClientState;
import com.blockclover.client.relic.RelicKeys;
import com.blockclover.combat.Binds;
import com.blockclover.combat.Combat;
import com.blockclover.combat.Tells;
import com.blockclover.loot.RewardChestEntity;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.relic.RelicData;
import com.blockclover.relic.RelicDefs;
import com.blockclover.relic.RelicItemIds;
import com.blockclover.relic.RelicService;
import com.blockclover.relic.RelicSpells;
import com.blockclover.relic.RelicState;
import com.blockclover.relic.RelicSwitch;
import com.blockclover.relic.ScrollDef;
import com.blockclover.relic.Slot;
import com.blockclover.relic.TomeDef;
import com.blockclover.relic.spell.AbyssalWhirlpoolSpell;
import com.blockclover.relic.spell.CrimsonBloodthornSpell;
import com.blockclover.relic.spell.CrimsonMeteorSpell;
import com.blockclover.relic.spell.DesertCoffinSpell;
import com.blockclover.relic.spell.EmberAshStormSpell;
import com.blockclover.relic.spell.FallingBellSpell;
import com.blockclover.relic.spell.GlacierBreathSpell;
import com.blockclover.relic.spell.GreatTreeSanctuarySpell;
import com.blockclover.relic.spell.LullabyOfDreamsSpell;
import com.blockclover.relic.spell.MirrorMasqueradeSpell;
import com.blockclover.relic.spell.MurmurationSpell;
import com.blockclover.relic.spell.RequiemOfEchoesSpell;
import com.blockclover.relic.spell.ScrollControlServer;
import com.blockclover.relic.spell.ScrollServer;
import com.blockclover.relic.spell.ScrollTrioRuntime;
import com.blockclover.relic.spell.SkySpearThunderfallSpell;
import com.blockclover.relic.spell.SkywardGaleSpell;
import com.blockclover.relic.spell.SteelBulwarkSpell;
import com.blockclover.relic.spell.TomePowersServer;
import com.blockclover.relic.spell.VeilOfNightSpell;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class RelicAllCastsScenario implements ClientQaScenario {
   private static final Class<?> GAME = ClientAudit.InGame.class;
   private static final int HOME_X = 1660;
   private static final int HOME_Z = -1288;
   private static final double CASTER_Z_OFF = 1.5;
   private static final double DUMMY_Z_OFF = 5.5;
   private static final float DUMMY_HP = 200.0F;
   private static final float PLAYER_START_HP = 14.0F;
   private static final Map<String, int[]> TIMING = Map.ofEntries(
      Map.entry("scroll_crimson_meteor", new int[]{58, 70, 195}),
      Map.entry("scroll_desert_coffin", new int[]{34, 48, 175}),
      Map.entry("scroll_ember_ash_storm", new int[]{32, 55, 160}),
      Map.entry("scroll_steel_bulwark", new int[]{44, 198, 295}),
      Map.entry("scroll_earthshaker_spires", new int[]{46, 62, 195}),
      Map.entry("scroll_judgment_pillars", new int[]{38, 65, 175}),
      Map.entry("scroll_skyward_gale", new int[]{32, 48, 225}),
      Map.entry("scroll_sky_spear_thunderfall", new int[]{41, 58, 195}),
      Map.entry("scroll_mirror_masquerade", new int[]{34, 140, 210}),
      Map.entry("scroll_glacier_breath", new int[]{44, 75, 220}),
      Map.entry("scroll_requiem_of_echoes", new int[]{40, 58, 200}),
      Map.entry("scroll_murmuration", new int[]{71, 115, 195}),
      Map.entry("scroll_great_tree_sanctuary", new int[]{48, 182, 245}),
      Map.entry("scroll_lullaby_of_dreams", new int[]{45, 74, 170}),
      Map.entry("scroll_abyssal_whirlpool", new int[]{68, 112, 180}),
      Map.entry("scroll_falling_bell", new int[]{47, 110, 220}),
      Map.entry("scroll_veil_of_night", new int[]{55, 190, 255}),
      Map.entry("scroll_crimson_bloodthorn", new int[]{35, 48, 160}),
      Map.entry("tome_binding", new int[]{36, 52, 220}),
      Map.entry("tome_confinement", new int[]{32, 42, 265}),
      Map.entry("tome_reversal", new int[]{34, 34, 175})
   );
   private final List<RelicAllCastsScenario.Entry> entries = buildEntries();
   private final List<RelicAllCastsScenario.SpellRun> results = new ArrayList<>();
   private final int[] aimStreak = new int[]{0};
   private int arenaY;
   @Nullable
   private Mob dummy;
   private Vec3 dummyStart = Vec3.ZERO;
   private Vec3 dummyBody = Vec3.ZERO;

   private static List<RelicAllCastsScenario.Entry> buildEntries() {
      List<RelicAllCastsScenario.Entry> out = new ArrayList<>();
      Set<String> placeholders = Set.copyOf(RelicItemIds.PLACEHOLDER_SCROLLS);

      for (String id : RelicItemIds.SCROLLS) {
         if (!placeholders.contains(id)) {
            int[] t = TIMING.getOrDefault(id, new int[]{36, 60, 180});
            out.add(new RelicAllCastsScenario.Entry(id, Slot.SCROLL, t[0], t[1], t[2]));
         }
      }

      for (String idx : RelicItemIds.TOMES) {
         int[] t = TIMING.getOrDefault(idx, new int[]{36, 60, 220});
         out.add(new RelicAllCastsScenario.Entry(idx, Slot.TOME, t[0], t[1], t[2]));
      }

      return List.copyOf(out);
   }

   @Override
   public String description() {
      return "All 18 scrolls and 3 ancient tomes cast in turn via relic keys at a dummy foe on uneven ground beside a wall, with per-spell audit table and shoulder frames";
   }

   @Override
   public long timeoutSeconds() {
      return 600L;
   }

   private static <T> T server(Minecraft mc, Function<ServerPlayer, T> work) {
      try {
         return HageQa.onServer(mc, work);
      } catch (Exception var3) {
         throw new IllegalStateException(var3);
      }
   }

   private AABB arenaBox() {
      return new AABB(1642.0, this.arenaY - 6, -1300.0, 1678.0, this.arenaY + 26, -1260.0);
   }

   private static void waitTicksSoft(ClientAudit.Script s, String name, int maxTicks, float wallSeconds, Predicate<Minecraft> done) {
      long[] start = new long[]{Long.MIN_VALUE};
      s.waitFor(name, GAME, 0.0F, wallSeconds, mc -> {
         if (mc.level == null) {
            return false;
         } else {
            long now = mc.level.getGameTime();
            if (start[0] == Long.MIN_VALUE) {
               start[0] = now;
            }

            return done.test(mc) ? true : now - start[0] >= maxTicks;
         }
      });
   }

   private void buildArenaBlocks(ServerLevel level) {
      for (int x = 1648; x <= 1672; x++) {
         for (int z = -1294; z <= -1270; z++) {
            int step = x < 1650 || x > 1670 ? 0 : (z >= -1278 && z <= -1272 ? 2 : (z >= -1283 && z <= -1279 ? 1 : 0));

            for (int dy = -3; dy < step; dy++) {
               level.setBlockAndUpdate(
                  new BlockPos(x, this.arenaY + dy, z), dy == step - 1 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState()
               );
            }

            for (int h = step; h < 14; h++) {
               level.setBlockAndUpdate(new BlockPos(x, this.arenaY + h, z), Blocks.AIR.defaultBlockState());
            }
         }
      }

      for (int z = -1283; z <= -1278; z++) {
         for (int h = 1; h <= 3; h++) {
            level.setBlockAndUpdate(new BlockPos(1663, this.arenaY + h, z), Blocks.STONE_BRICKS.defaultBlockState());
         }
      }
   }

   private Mob spawnDummy(ServerPlayer p) {
      Mob m = (Mob)EntityTypes.HUSK.create(p.level(), EntitySpawnReason.COMMAND);
      m.setNoAi(true);
      m.setPersistenceRequired();
      m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200.0);
      m.getAttribute(Attributes.ARMOR).setBaseValue(0.0);
      m.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1.0);
      m.setHealth(200.0F);
      double x = 1660.5;
      double y = this.arenaY + 1.0;
      double z = -1282.5;
      m.snapTo(x, y, z, 180.0F, 0.0F);
      p.level().addFreshEntity(m);
      Combat.claim(m, "road_mage_fire", 11, null);
      this.dummyStart = new Vec3(x, y, z);
      this.dummyBody = new Vec3(x, y + 0.9, z);
      return m;
   }

   private void aimPlayer(Minecraft mc, Vec3 target) {
      float[] rot = server(mc, p -> {
         float[] r = CloverAimMath.rotation(target.subtract(p.getEyePosition()));
         p.teleportTo(p.level(), p.getX(), p.getY(), p.getZ(), Set.of(), r[0], r[1], true);
         return r;
      });
      if (mc.player != null) {
         mc.player.setYRot(rot[0]);
         mc.player.setXRot(rot[1]);
         mc.player.yRotO = rot[0];
         mc.player.xRotO = rot[1];
         mc.player.setYHeadRot(rot[0]);
         CloverShoulderAim.resend(mc.player);
      }
   }

   private void forceCleanAll(ServerPlayer p) {
      ServerLevel level = p.level();
      List<UUID> ids = new ArrayList<>();
      ids.add(p.getUUID());
      if (this.dummy != null) {
         ids.add(this.dummy.getUUID());
      }

      CloverCastService.cancel(p);
      RelicSpells.onRunEntitiesDropped(ids);
      ScrollServer.clear();
      ScrollTrioRuntime.clear();
      GreatTreeSanctuarySpell.clearAll();
      LullabyOfDreamsSpell.clearAll();
      AbyssalWhirlpoolSpell.clearAll();
      TomePowersServer.clear();
      Tells.drop(p);
      Binds.free(p);
      if (this.dummy != null && !this.dummy.isRemoved()) {
         Binds.free(this.dummy);
         this.dummy.discard();
      }

      this.dummy = null;

      for (Entity e : level.getEntities(p, this.arenaBox())) {
         if (e != p && !(e instanceof RewardChestEntity) && !e.isRemoved()) {
            e.discard();
         }
      }

      p.setNoGravity(false);
   }

   @Nullable
   private static String checkMissing(RelicAllCastsScenario.Entry entry, RelicAllCastsScenario.SpellRun run) {
      RelicDefs defs = RelicData.defs();
      if (defs == null) {
         return "relic defs not loaded";
      } else {
         String moveId;
         if (entry.slot() == Slot.SCROLL) {
            ScrollDef def = defs.scrolls().get(entry.id());
            if (def == null) {
               return "missing scroll def";
            }

            moveId = def.move();
         } else {
            TomeDef def = defs.tomes().get(entry.id());
            if (def == null) {
               return "missing tome def";
            }

            moveId = def.move();
         }

         CloverGrimoires.Move move = CloverGrimoires.move(moveId);
         if (move == null) {
            return "missing CloverGrimoires move " + moveId;
         } else if (RelicAllCastsScenario.class.getResource("/assets/blockclover/moves/" + moveId + ".json") == null) {
            return "missing move asset json " + moveId;
         } else if (RelicSpells.get(moveId) == null) {
            return "missing RelicSpell handler " + moveId;
         } else {
            run.moveId = moveId;
            run.moveEndTick = move.endTick();
            run.moveLastTick = move.lastTick();
            return null;
         }
      }
   }

   private void observeServer(ServerPlayer p, RelicAllCastsScenario.SpellRun run) {
      long now = p.level().getServer().overworld().getGameTime();
      String id = run.entry.id();
      run.maxPlayerHp = Math.max(run.maxPlayerHp, p.getHealth());
      run.minPlayerHp = Math.min(run.minPlayerHp, p.getHealth());
      run.maxPlayerRise = Math.max(run.maxPlayerRise, p.getY() - this.arenaY);
      if (this.dummy != null) {
         float hp = this.dummy.isAlive() ? this.dummy.getHealth() : 0.0F;
         run.minDummyHp = Math.min(run.minDummyHp, hp);
         if (!this.dummy.isRemoved()) {
            run.maxDummyMove = Math.max(run.maxDummyMove, this.dummy.position().distanceTo(this.dummyStart));
            if (Binds.isBound(this.dummy)) {
               run.sawBound = true;
            }

            if (TomePowersServer.isBoundByTome(this.dummy.getUUID())) {
               run.sawTomeBound = true;
            }

            if (ScrollControlServer.qaIsFrozenByGlacier(this.dummy.getUUID())) {
               run.sawFrozen = true;
            }

            if (ScrollControlServer.isSilenced(this.dummy)) {
               run.sawSilenced = true;
            }

            if (LullabyOfDreamsSpell.isSleeping(this.dummy)) {
               run.sawSleeping = true;
            }

            if (FallingBellSpell.isStaggered(this.dummy)) {
               run.sawStaggered = true;
            }

            if (AbyssalWhirlpoolSpell.isSlowed(this.dummy) || SkySpearThunderfallSpell.isSlowed(this.dummy)) {
               run.sawSlowed = true;
            }
         }
      }

      if (run.entry.slot() == Slot.SCROLL) {
         int count = RelicService.get(p).count(id);
         run.endScrollCount = count;
         if (count == 0) {
            run.sawScrollConsumed = true;
         }
      } else {
         long cd = RelicService.get(p).cooldownLeft(Slot.TOME, now);
         run.maxTomeCooldownLeft = Math.max(run.maxTomeCooldownLeft, cd);
         run.endTomeCooldownLeft = cd;
      }

      switch (id) {
         case "scroll_steel_bulwark":
            SteelBulwarkSpell.QaView qax = SteelBulwarkSpell.qa(p);
            if (qax != null) {
               run.maxBulwarkStanding = Math.max(run.maxBulwarkStanding, qax.standing());
            }
            break;
         case "scroll_skyward_gale":
            if (SkywardGaleSpell.isFlying(p)) {
               run.sawFlying = true;
            }
            break;
         case "scroll_mirror_masquerade":
            if (MirrorMasqueradeSpell.isUntargetable(p)) {
               run.sawUntargetable = true;
            }

            run.maxMirrorCopies = Math.max(run.maxMirrorCopies, MirrorMasqueradeSpell.qaCopies(p).size());
            break;
         case "scroll_great_tree_sanctuary":
            if (GreatTreeSanctuarySpell.qaEntity(p.getUUID()) != null || GreatTreeSanctuarySpell.qaHasActive(p.getUUID())) {
               run.sawGreatTree = true;
            }

            Vec3 root = GreatTreeSanctuarySpell.qaRoot(p.getUUID());
            if (root != null) {
               run.treeRoot = root;
            }
            break;
         case "scroll_abyssal_whirlpool":
            Vec3 centre = AbyssalWhirlpoolSpell.qaCentre(p.getUUID());
            if (centre != null) {
               run.whirlpoolCentre = centre;
            }
            break;
         case "scroll_veil_of_night":
            VeilOfNightSpell.QaView qa = VeilOfNightSpell.qa(p);
            if (qa != null && qa.standing()) {
               run.sawVeilStanding = true;
               if (this.dummy != null && !this.dummy.isRemoved() && !VeilOfNightSpell.canTarget(this.dummy, p)) {
                  run.sawVeilBlinded = true;
               }
            }
            break;
         case "tome_confinement":
            run.maxConfinementSegments = Math.max(run.maxConfinementSegments, TomePowersServer.standingSegments(p.getUUID()));
            break;
         case "tome_reversal":
            run.maxReversalHeld = Math.max(run.maxReversalHeld, TomePowersServer.heldCount(p.getUUID()));
            run.maxReversalReleased = Math.max(run.maxReversalReleased, TomePowersServer.lastReleaseCount(p.getUUID()));
      }
   }

   private List<String> leftoverHelpers(ServerPlayer p, RelicAllCastsScenario.SpellRun run) {
      List<String> leftovers = new ArrayList<>();
      if (CloverCastService.casting(p) != null) {
         leftovers.add("cast_still_running");
      }

      ServerLevel level = p.level();

      for (Entity e : level.getEntities(p, this.arenaBox())) {
         if (e != p && e != this.dummy && !e.isRemoved() && !(e instanceof ItemEntity) && !(e instanceof ExperienceOrb) && !(e instanceof RewardChestEntity)) {
            leftovers.add("entity:" + e.getClass().getSimpleName());
         }
      }

      UUID pid = p.getUUID();
      UUID did = this.dummy == null ? null : this.dummy.getUUID();
      String var7 = run.entry.id();
      switch (var7) {
         case "scroll_crimson_meteor":
            if (CrimsonMeteorSpell.qaActive(pid)) {
               leftovers.add("meteor_active");
            }
            break;
         case "scroll_desert_coffin":
            if (DesertCoffinSpell.qaActive(pid)) {
               leftovers.add("coffin_active");
            }

            if (DesertCoffinSpell.qaRootedCount(pid) > 0) {
               leftovers.add("coffin_rooted");
            }
            break;
         case "scroll_ember_ash_storm":
            if (EmberAshStormSpell.qaActive(pid)) {
               leftovers.add("ash_storm_active");
            }
            break;
         case "scroll_steel_bulwark":
            if (SteelBulwarkSpell.qa(p) != null) {
               leftovers.add("bulwark_wall");
            }
            break;
         case "scroll_skyward_gale":
            if (SkywardGaleSpell.isFlying(p)) {
               leftovers.add("gale_flying");
            }

            if (SkywardGaleSpell.qa(p) != null) {
               leftovers.add("gale_live");
            }

            if (p.isNoGravity()) {
               leftovers.add("no_gravity_left");
            }
            break;
         case "scroll_sky_spear_thunderfall":
            if (SkySpearThunderfallSpell.qa(p) != null) {
               leftovers.add("sky_spear_live");
            }

            if (this.dummy != null && !this.dummy.isRemoved() && SkySpearThunderfallSpell.isSlowed(this.dummy)) {
               leftovers.add("sky_spear_slow");
            }
            break;
         case "scroll_mirror_masquerade":
            if (MirrorMasqueradeSpell.qa(p) != null) {
               leftovers.add("mirror_live");
            }

            if (!MirrorMasqueradeSpell.qaCopies(p).isEmpty()) {
               leftovers.add("mirror_copies");
            }
            break;
         case "scroll_glacier_breath":
            if (GlacierBreathSpell.qaActive(pid)) {
               leftovers.add("glacier_active");
            }

            if (did != null && ScrollControlServer.qaIsFrozenByGlacier(did)) {
               leftovers.add("glacier_frozen");
            }

            if (ScrollControlServer.qaFrostedWaterCount() > 0) {
               leftovers.add("frosted_water");
            }
            break;
         case "scroll_requiem_of_echoes":
            if (RequiemOfEchoesSpell.qaActive(pid)) {
               leftovers.add("requiem_active");
            }

            if (this.dummy != null && !this.dummy.isRemoved() && ScrollControlServer.isSilenced(this.dummy)) {
               leftovers.add("requiem_silenced");
            }
            break;
         case "scroll_murmuration":
            if (MurmurationSpell.qaActive(pid)) {
               leftovers.add("murmuration_active");
            }
            break;
         case "scroll_great_tree_sanctuary":
            if (GreatTreeSanctuarySpell.qaHasActive(pid)) {
               leftovers.add("great_tree_active");
            }

            if (GreatTreeSanctuarySpell.qaEntity(pid) != null) {
               leftovers.add("great_tree_entity");
            }
            break;
         case "scroll_lullaby_of_dreams":
            if (LullabyOfDreamsSpell.qaActive(pid)) {
               leftovers.add("lullaby_active");
            }

            if (this.dummy != null && !this.dummy.isRemoved() && LullabyOfDreamsSpell.isSleeping(this.dummy)) {
               leftovers.add("lullaby_sleeping");
            }
            break;
         case "scroll_abyssal_whirlpool":
            if (AbyssalWhirlpoolSpell.qaActive(pid)) {
               leftovers.add("whirlpool_active");
            }

            if (this.dummy != null && !this.dummy.isRemoved() && AbyssalWhirlpoolSpell.isSlowed(this.dummy)) {
               leftovers.add("whirlpool_slow");
            }
            break;
         case "scroll_falling_bell":
            if (FallingBellSpell.qa(p) != null) {
               leftovers.add("bell_live");
            }

            if (this.dummy != null && !this.dummy.isRemoved() && FallingBellSpell.isStaggered(this.dummy)) {
               leftovers.add("bell_stagger");
            }
            break;
         case "scroll_veil_of_night":
            if (VeilOfNightSpell.qa(p) != null) {
               leftovers.add("veil_live");
            }
            break;
         case "scroll_crimson_bloodthorn":
            if (CrimsonBloodthornSpell.qa(p) != null) {
               leftovers.add("bloodthorn_live");
            }
            break;
         case "tome_binding":
            if (did != null && TomePowersServer.isBoundByTome(did)) {
               leftovers.add("tome_binding_bound");
            }

            if (TomePowersServer.activeBindings() > 0) {
               leftovers.add("tome_binding_active");
            }
            break;
         case "tome_confinement":
            if (TomePowersServer.hasStandingConfinement(pid)) {
               leftovers.add("confinement_standing");
            }

            if (TomePowersServer.isConfinementFading(pid)) {
               leftovers.add("confinement_fading");
            }

            if (TomePowersServer.standingSegments(pid) > 0) {
               leftovers.add("confinement_segments");
            }

            if (TomePowersServer.activeConfinements() > 0) {
               leftovers.add("confinement_active");
            }
            break;
         case "tome_reversal":
            if (TomePowersServer.heldCount(pid) > 0) {
               leftovers.add("reversal_held");
            }

            if (TomePowersServer.reversalInPlay()) {
               leftovers.add("reversal_in_play");
            }

            if (TomePowersServer.activeReturnedFlights() > 0) {
               leftovers.add("reversal_flight");
            }
      }

      return leftovers;
   }

   private List<String> allLeftovers(Minecraft mc, RelicAllCastsScenario.SpellRun run) {
      List<String> leftovers = server(mc, p -> {
         this.observeServer(p, run);
         return this.leftoverHelpers(p, run);
      });
      if ("scroll_veil_of_night".equals(run.entry.id()) && ClientVeilOfNight.qaActiveCount() > 0) {
         leftovers.add("client_veil_dome");
      }

      return leftovers;
   }

   private void evaluateEffect(RelicAllCastsScenario.SpellRun run) {
      float dmg = Math.max(0.0F, 200.0F - run.minDummyHp);
      float heal = Math.max(0.0F, run.maxPlayerHp - 14.0F);
      String id = run.entry.id();
      switch (id) {
         case "scroll_crimson_meteor":
            run.effectLanded = dmg >= 1.0F;
            run.effectDetail = String.format(Locale.ROOT, "%.1f dmg", dmg);
            break;
         case "scroll_desert_coffin":
            run.effectLanded = dmg >= 5.0F && run.sawBound;
            run.effectDetail = String.format(Locale.ROOT, "%.1f dmg, bound=%s", dmg, run.sawBound);
            break;
         case "scroll_ember_ash_storm":
            run.effectLanded = dmg >= 1.0F;
            run.effectDetail = String.format(Locale.ROOT, "%.1f dmg", dmg);
            break;
         case "scroll_steel_bulwark":
            run.effectLanded = run.maxBulwarkStanding > 0 && dmg >= 5.0F;
            run.effectDetail = String.format(Locale.ROOT, "%d plates stood, %.1f topple dmg", run.maxBulwarkStanding, dmg);
            break;
         case "scroll_earthshaker_spires":
            run.effectLanded = dmg >= 10.0F;
            run.effectDetail = String.format(Locale.ROOT, "%.1f dmg", dmg);
            break;
         case "scroll_judgment_pillars":
            run.effectLanded = dmg >= 8.0F;
            run.effectDetail = String.format(Locale.ROOT, "%.1f dmg", dmg);
            break;
         case "scroll_skyward_gale":
            boolean noFallDmg = run.minPlayerHp >= 13.9F;
            run.effectLanded = run.sawFlying && run.maxPlayerRise >= 2.0 && noFallDmg;
            run.effectDetail = String.format(Locale.ROOT, "flew=%s, rise=%.2fb, noFallDmg=%s", run.sawFlying, run.maxPlayerRise, noFallDmg);
            break;
         case "scroll_sky_spear_thunderfall":
            run.effectLanded = dmg >= 10.0F;
            run.effectDetail = String.format(Locale.ROOT, "%.1f dmg, slow=%s", dmg, run.sawSlowed);
            break;
         case "scroll_mirror_masquerade":
            run.effectLanded = run.maxMirrorCopies >= 1 && run.sawUntargetable;
            run.effectDetail = String.format(Locale.ROOT, "%d copies, untargetable=%s", run.maxMirrorCopies, run.sawUntargetable);
            break;
         case "scroll_glacier_breath":
            run.effectLanded = dmg >= 1.0F && (run.sawFrozen || run.sawBound);
            run.effectDetail = String.format(Locale.ROOT, "%.1f dmg, frozen=%s", dmg, run.sawFrozen || run.sawBound);
            break;
         case "scroll_requiem_of_echoes":
            run.effectLanded = dmg >= 1.0F && run.sawSilenced;
            run.effectDetail = String.format(Locale.ROOT, "%.1f dmg, silenced=%s", dmg, run.sawSilenced);
            break;
         case "scroll_murmuration":
            run.effectLanded = dmg >= 1.0F;
            run.effectDetail = String.format(Locale.ROOT, "%.1f dmg", dmg);
            break;
         case "scroll_great_tree_sanctuary":
            run.effectLanded = run.sawGreatTree && heal >= 0.5F;
            String rootNote = run.treeRoot == null ? "" : String.format(Locale.ROOT, ", rootDist=%.1fb", run.treeRoot.distanceTo(this.dummyStart));
            run.effectDetail = String.format(Locale.ROOT, "tree=%s, +%.1f HP heal%s", run.sawGreatTree, heal, rootNote);
            break;
         case "scroll_lullaby_of_dreams":
            run.effectLanded = run.sawSleeping;
            run.effectDetail = String.format(Locale.ROOT, "slept=%s", run.sawSleeping);
            break;
         case "scroll_abyssal_whirlpool":
            run.effectLanded = dmg >= 1.0F && (run.sawSlowed || run.maxDummyMove >= 0.25);
            String posNote = run.whirlpoolCentre == null
               ? ""
               : String.format(
                  Locale.ROOT,
                  ", poolDist=%.1fb (pool z=%.1f vs dummy z=%.1f)",
                  run.whirlpoolCentre.distanceTo(this.dummyStart),
                  run.whirlpoolCentre.z,
                  this.dummyStart.z
               );
            run.effectDetail = String.format(Locale.ROOT, "%.1f dmg, slow=%s, pull=%.2fb%s", dmg, run.sawSlowed, run.maxDummyMove, posNote);
            break;
         case "scroll_falling_bell":
            run.effectLanded = dmg >= 10.0F && run.sawStaggered;
            run.effectDetail = String.format(Locale.ROOT, "%.1f dmg, staggered=%s, push=%.2fb", dmg, run.sawStaggered, run.maxDummyMove);
            break;
         case "scroll_veil_of_night":
            run.effectLanded = run.sawVeilStanding && run.sawVeilBlinded;
            run.effectDetail = String.format(Locale.ROOT, "dome=%s, foeBlinded=%s", run.sawVeilStanding, run.sawVeilBlinded);
            break;
         case "scroll_crimson_bloodthorn":
            run.effectLanded = dmg >= 8.0F && heal >= 0.5F;
            run.effectDetail = String.format(Locale.ROOT, "%.1f dmg, +%.1f HP heal", dmg, heal);
            break;
         case "tome_binding":
            run.effectLanded = dmg >= 1.0F && run.sawTomeBound;
            run.effectDetail = String.format(Locale.ROOT, "%.1f dmg, bound=%s", dmg, run.sawTomeBound);
            break;
         case "tome_confinement":
            run.effectLanded = run.maxConfinementSegments >= 4;
            run.effectDetail = String.format(Locale.ROOT, "%d wall segments", run.maxConfinementSegments);
            break;
         case "tome_reversal":
            run.effectLanded = run.maxReversalHeld >= 1 && run.maxReversalReleased >= 1 && dmg >= 1.0F;
            run.effectDetail = String.format(Locale.ROOT, "held=%d, released=%d, %.1f return dmg", run.maxReversalHeld, run.maxReversalReleased, dmg);
            break;
         default:
            run.effectLanded = dmg >= 1.0F || heal >= 0.5F || run.sawBound || run.sawSleeping || run.sawSilenced;
            run.effectDetail = String.format(Locale.ROOT, "%.1f dmg", dmg);
      }
   }

   private static Path latestLogPath(Minecraft mc) {
      return mc.gameDirectory.toPath().resolve("logs").resolve("latest.log");
   }

   private static long logFileSize(Minecraft mc) {
      Path p = latestLogPath(mc);

      try {
         return Files.exists(p) ? Files.size(p) : 0L;
      } catch (IOException var3) {
         return 0L;
      }
   }

   private static List<String> scanLogDelta(Minecraft mc, long fromOffset) {
      Path p = latestLogPath(mc);
      List<String> hits = new ArrayList<>();
      if (!Files.exists(p)) {
         return hits;
      } else {
         try {
            Object toRead;
            try (RandomAccessFile raf = new RandomAccessFile(p.toFile(), "r")) {
               long len = raf.length();
               if (len > fromOffset) {
                  long toReadx = Math.min(len - fromOffset, 1048576L);
                  byte[] buf = new byte[(int)toReadx];
                  raf.seek(fromOffset);
                  raf.readFully(buf);
                  String chunk = new String(buf, StandardCharsets.UTF_8);

                  for (String line : chunk.split("\\R")) {
                     if (isLogExceptionLine(line)) {
                        hits.add(line.length() > 180 ? line.substring(0, 180) + "..." : line);
                        if (hits.size() >= 6) {
                           return hits;
                        }
                     }
                  }

                  return hits;
               }

               toRead = hits;
            }

            return (List<String>)toRead;
         } catch (IOException var18) {
            hits.add("log read failed: " + var18.getMessage());
            return hits;
         }
      }
   }

   private static boolean isLogExceptionLine(String line) {
      if (line.contains("/ERROR]") || line.contains("/FATAL]")) {
         return true;
      } else if (line.contains("Caused by:") || line.contains("Throwable")) {
         return true;
      } else {
         return line.contains("Exception:") || line.contains("Exception ") || line.endsWith("Exception")
            ? true
            : line.startsWith("\tat ") || line.startsWith("    at ");
      }
   }

   @Override
   public void build(ClientAudit.Script s) {
      s.waitFor("in_world", ClientAudit.AnyScreen.class, 0.5F, 90.0F, mc -> mc.level != null && mc.player != null);
      s.waitFor("alive", ClientAudit.AnyScreen.class, 0.2F, 20.0F, mc -> {
         if (mc.gui.screen() instanceof DeathScreen) {
            mc.player.respawn();
            return false;
         } else if (mc.gui.screen() != null) {
            mc.gui.setScreen(null);
            return false;
         } else {
            return mc.player != null && mc.player.isAlive();
         }
      });
      int[] cmdIdx = new int[]{0};

      for (String c : new String[]{
         "tick unfreeze",
         "time set noon",
         "weather clear",
         "gamerule advance_time false",
         "gamerule spawn_mobs false",
         "kill @e[type=minecraft:slime]",
         "gamemode adventure @p",
         "clear @p",
         "effect clear @p"
      }) {
         s.command("stage_" + cmdIdx[0]++, GAME, 0.2F, c);
      }

      s.action("init_arena_and_camera", GAME, 0.4F, (mc, a) -> {
         server(mc, p -> {
            RelicSwitch.qaForceOff(false);
            ServerLevel level = p.level().getServer().overworld();
            this.arenaY = level.getChunk(103, -81).getHeight(Types.MOTION_BLOCKING, 1660, -1288) + 1;
            this.buildArenaBlocks(level);

            for (Entity e : level.getEntities(p, this.arenaBox().inflate(32.0))) {
               if (e != p && !(e instanceof RewardChestEntity) && !e.isRemoved()) {
                  e.discard();
               }
            }

            this.forceCleanAll(p);
            p.setGameMode(GameType.ADVENTURE);
            p.teleportTo(level, 1660.5, this.arenaY, -1286.5, Set.of(), 0.0F, 8.0F, true);
            return null;
         });
         CloverClientConfig.clearFramingPreview();
         mc.setCameraEntity(mc.player);
         mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
         if (mc.gui.hud.isHidden()) {
            mc.gui.hud.toggle();
         }

         mc.gui.hud.getChat().clearMessages(true);
      });

      for (RelicAllCastsScenario.Entry entry : this.entries) {
         RelicAllCastsScenario.SpellRun run = new RelicAllCastsScenario.SpellRun(entry);
         this.results.add(run);
         String id = entry.id();
         s.action("stage_" + id, GAME, 0.15F, (mc, a) -> {
            try {
               server(mc, p -> {
                  String missingReason = checkMissing(entry, run);
                  if (missingReason != null) {
                     run.missing = true;
                     run.missingReason = missingReason;
                     run.status = "missing";
                     return null;
                  } else {
                     ServerLevel level = p.level().getServer().overworld();
                     this.forceCleanAll(p);
                     this.buildArenaBlocks(level);
                     long now = level.getGameTime();
                     p.removeAllEffects();
                     p.setNoGravity(false);
                     p.teleportTo(level, 1660.5, this.arenaY, -1286.5, Set.of(), 0.0F, 8.0F, true);
                     p.setDeltaMovement(Vec3.ZERO);
                     p.resetFallDistance();
                     p.getFoodData().setFoodLevel(6);
                     p.getFoodData().setSaturation(0.0F);
                     p.setHealth(Math.min(14.0F, p.getMaxHealth()));
                     p.getInventory().clearContent();
                     this.dummy = this.spawnDummy(p);
                     if (entry.slot() == Slot.SCROLL) {
                        RelicService.set(p, RelicState.EMPTY.grant(id, 1).equip(Slot.SCROLL, id).startCooldown(Slot.SCROLL, now, 0));
                     } else {
                        RelicService.set(p, RelicState.EMPTY.grantTome(id).equip(Slot.TOME, id).startCooldown(Slot.TOME, now, 0));
                     }

                     return null;
                  }
               });
            } catch (RuntimeException var7x) {
               run.runtimeIssues.add("stage: " + var7x.getMessage());
            }
         });
         waitTicksSoft(
            s,
            "sync_" + id,
            40,
            8.0F,
            mc -> {
               if (run.missing) {
                  return true;
               } else if (mc.player != null && mc.player.onGround()) {
                  return entry.slot() != Slot.SCROLL
                     ? id.equals(RelicClientState.equippedTome())
                     : id.equals(RelicClientState.equippedScroll()) && RelicClientState.scrollCount(id) == 1;
               } else {
                  return false;
               }
            }
         );
         s.action("aim_init_" + id, GAME, 0.0F, (mc, a) -> {
            if (!run.missing) {
               this.aimStreak[0] = 0;
               this.aimPlayer(mc, this.dummyBody);
            }
         });
         waitTicksSoft(s, "aim_" + id, 30, 5.0F, mc -> run.missing ? true : ShoulderAimScenario.aimAt(mc, this.dummyBody, this.aimStreak));
         s.action("press_" + id, GAME, 0.05F, (mc, a) -> {
            if (!run.missing) {
               try {
                  if (mc.player != null) {
                     CloverShoulderAim.resend(mc.player);
                  }

                  run.logOffsetBefore = logFileSize(mc);
                  ClientAudit.Script.tapKey(mc, entry.slot() == Slot.SCROLL ? RelicKeys.SCROLL : RelicKeys.TOME);
               } catch (Exception var5) {
                  run.runtimeIssues.add("press: " + var5.getMessage());
               }
            }
         });
         waitTicksSoft(s, "start_" + id, 25, 6.0F, mc -> run.missing ? true : server(mc, p -> {
            CloverCastService.Running running = CloverCastService.casting(p);
            if (running != null && running.slot() == entry.slot() && running.moveId().equals(run.moveId)) {
               run.castAccepted = true;
               run.castStart = running.startTick();
               this.observeServer(p, run);
               return true;
            } else {
               return false;
            }
         }));
         if ("tome_reversal".equals(id)) {
            waitTicksSoft(s, "rev_open_" + id, 35, 8.0F, mc -> !run.missing && run.castAccepted ? server(mc, p -> {
               this.observeServer(p, run);
               long age = p.level().getServer().overworld().getGameTime() - run.castStart;
               if (age >= 23L && !run.reversalFired && this.dummy != null && this.dummy.isAlive()) {
                  run.reversalFired = true;
                  boolean ok = CloverCastService.tryCastNpc(this.dummy, "hage_three_leaf_mana_bolt", p::getEyePosition);
                  if (!ok) {
                     run.runtimeIssues.add("dummy bolt cast refused");
                  }
               }

               return run.reversalFired && (TomePowersServer.heldCount(p.getUUID()) >= 1 || age >= 46L);
            }) : true);
            s.action("capture_" + id, GAME, 0.0F, (mc, a) -> {
               if (!run.missing && run.castAccepted) {
                  a.captureFrame(mc, "relic_all_" + id);
                  run.captured = true;
                  run.screenshot = "screenshots/relic_all_" + id + ".png";
               }
            });
            s.action("rev_release_" + id, GAME, 0.05F, (mc, a) -> {
               if (!run.missing && run.castAccepted) {
                  try {
                     this.aimPlayer(mc, this.dummyBody);
                     ClientAudit.Script.tapKey(mc, RelicKeys.TOME);
                     run.reversalReleasedTap = true;
                  } catch (Exception var5) {
                     run.runtimeIssues.add("reversal release tap: " + var5.getMessage());
                  }
               }
            });
         } else {
            waitTicksSoft(
               s,
               "peak_" + id,
               entry.captureAge() + 25,
               Math.max(10.0F, entry.captureAge() * 0.25F + 8.0F),
               mc -> !run.missing && run.castAccepted ? server(mc, p -> {
                  this.observeServer(p, run);
                  long age = p.level().getServer().overworld().getGameTime() - run.castStart;
                  return age >= entry.captureAge();
               }) : true
            );
            s.action("capture_" + id, GAME, 0.0F, (mc, a) -> {
               if (!run.missing && run.castAccepted) {
                  a.captureFrame(mc, "relic_all_" + id);
                  run.captured = true;
                  run.screenshot = "screenshots/relic_all_" + id + ".png";
               }
            });
         }

         int waitBudget = Math.max(entry.maxWaitAge() + 30, 160);
         waitTicksSoft(s, "finish_" + id, waitBudget, Math.max(20.0F, waitBudget * 0.22F + 15.0F), mc -> {
            if (!run.missing && run.castAccepted) {
               long age = server(mc, p -> {
                  this.observeServer(p, run);
                  return p.level().getServer().overworld().getGameTime() - run.castStart;
               });
               if (age < entry.minWaitAge()) {
                  return false;
               } else {
                  return age >= entry.maxWaitAge() ? true : this.allLeftovers(mc, run).isEmpty();
               }
            } else {
               return true;
            }
         });
         s.action(
            "verdict_" + id,
            GAME,
            0.0F,
            (mc, a) -> {
               if (run.missing) {
                  a.log("relic_all " + id + " => MISSING (" + run.missingReason + ")");
               } else {
                  List<String> leftovers = this.allLeftovers(mc, run);
                  this.evaluateEffect(run);
                  List<String> logHits = scanLogDelta(mc, run.logOffsetBefore);
                  if (!run.runtimeIssues.isEmpty()) {
                     logHits.addAll(run.runtimeIssues);
                  }

                  run.noLogIssue = logHits.isEmpty();
                  run.logDetail = run.noLogIssue ? "clean" : String.join(" | ", logHits);
                  run.helpersCleanedUp = leftovers.isEmpty();
                  run.cleanupDetail = run.helpersCleanedUp ? "clean" : String.join(", ", leftovers);
                  if (entry.slot() == Slot.SCROLL) {
                     run.consumptionOk = run.sawScrollConsumed && run.endScrollCount == 0;
                     run.consumptionDetail = run.consumptionOk ? "used (1->0)" : "count=" + run.endScrollCount;
                  } else {
                     run.consumptionOk = run.maxTomeCooldownLeft > 0L;
                     run.consumptionDetail = run.consumptionOk
                        ? String.format(Locale.ROOT, "CD %dt (end %dt)", run.maxTomeCooldownLeft, run.endTomeCooldownLeft)
                        : "no CD";
                  }

                  List<String> problems = new ArrayList<>();
                  if (!run.castAccepted) {
                     problems.add("cast not accepted");
                  }

                  if (!run.effectLanded) {
                     problems.add("effect missed (" + run.effectDetail + ")");
                  }

                  if (!run.noLogIssue) {
                     problems.add("log issue (" + run.logDetail + ")");
                  }

                  if (!run.helpersCleanedUp) {
                     problems.add("leftovers (" + run.cleanupDetail + ")");
                  }

                  if (!run.consumptionOk) {
                     problems.add("spend/CD (" + run.consumptionDetail + ")");
                  }

                  if (!run.captured) {
                     problems.add("no screenshot");
                  }

                  if (problems.isEmpty()) {
                     run.status = "pass";
                  } else {
                     run.status = "fail";
                     a.fail(id + ": " + String.join("; ", problems));
                  }

                  a.log(
                     String.format(
                        Locale.ROOT,
                        "relic_all %s => %s | cast=%s | effect=%s (%s) | log=%s | cleanup=%s (%s) | cost=%s (%s) | frame=%s",
                        id,
                        run.status.toUpperCase(Locale.ROOT),
                        run.castAccepted,
                        run.effectLanded,
                        run.effectDetail,
                        run.logDetail,
                        run.helpersCleanedUp,
                        run.cleanupDetail,
                        run.consumptionOk,
                        run.consumptionDetail,
                        run.screenshot
                     )
                  );
                  server(mc, p -> {
                     this.forceCleanAll(p);
                     return null;
                  });
               }
            }
         );
      }

      s.action("write_summary_report", GAME, 0.1F, (mc, a) -> this.writeReports(a));
      s.action("final_cleanup", GAME, 0.1F, (mc, a) -> this.cleanup(mc));
      s.done(GAME, 0.2F);
   }

   private void writeReports(ClientAudit.Script audit) throws IOException {
      Path dir = audit.output();
      Files.createDirectories(dir);
      int pass = 0;
      int fail = 0;
      int missing = 0;
      List<Map<String, Object>> rows = new ArrayList<>();
      StringBuilder md = new StringBuilder();
      md.append("# Relic All Casts Report (`relic_all_casts`)\n\n");
      md.append(
         "| # | Spell | Type | Status | Cast accepted | Damage / effect landed | No log error | Helpers cleaned up | Scroll used / Tome CD | Shoulder frame |\n"
      );
      md.append("|---|---|---|---|---|---|---|---|---|---|\n");
      int idx = 1;

      for (RelicAllCastsScenario.SpellRun r : this.results) {
         String row = r.status;
         switch (row) {
            case "pass":
               pass++;
               break;
            case "missing":
               missing++;
               break;
            default:
               fail++;
         }

         Map<String, Object> row = new LinkedHashMap<>();
         row.put("index", idx);
         row.put("id", r.entry.id());
         row.put("slot", r.entry.slot().name().toLowerCase(Locale.ROOT));
         row.put("status", r.status);
         row.put("missingReason", r.missingReason);
         row.put("castAccepted", r.castAccepted);
         row.put("effectLanded", r.effectLanded);
         row.put("effectDetail", r.effectDetail);
         row.put("noLogException", r.noLogIssue);
         row.put("logDetail", r.logDetail);
         row.put("helpersCleanedUp", r.helpersCleanedUp);
         row.put("cleanupDetail", r.cleanupDetail);
         row.put("consumptionOk", r.consumptionOk);
         row.put("consumptionDetail", r.consumptionDetail);
         row.put("screenshot", r.screenshot);
         rows.add(row);
         if (r.missing) {
            md.append(
               String.format(
                  Locale.ROOT,
                  "| %d | `%s` | %s | **missing** | - | %s | - | - | - | - |\n",
                  idx,
                  r.entry.id(),
                  r.entry.slot().name().toLowerCase(Locale.ROOT),
                  esc(r.missingReason)
               )
            );
         } else {
            md.append(
               String.format(
                  Locale.ROOT,
                  "| %d | `%s` | %s | **%s** | %s | %s (%s) | %s (%s) | %s (%s) | %s (%s) | `%s` |\n",
                  idx,
                  r.entry.id(),
                  r.entry.slot().name().toLowerCase(Locale.ROOT),
                  r.status,
                  yn(r.castAccepted),
                  yn(r.effectLanded),
                  esc(r.effectDetail),
                  yn(r.noLogIssue),
                  esc(r.logDetail),
                  yn(r.helpersCleanedUp),
                  esc(r.cleanupDetail),
                  yn(r.consumptionOk),
                  esc(r.consumptionDetail),
                  r.screenshot
               )
            );
         }

         idx++;
      }

      md.append(String.format(Locale.ROOT, "\nSummary: %d pass, %d fail, %d missing (%d total).\n", pass, fail, missing, this.results.size()));
      Map<String, Object> json = new LinkedHashMap<>();
      json.put("scenario", "relic_all_casts");
      json.put("total", this.results.size());
      json.put("pass", pass);
      json.put("fail", fail);
      json.put("missing", missing);
      json.put("results", rows);
      Files.writeString(dir.resolve("relic-all-casts.json"), new GsonBuilder().setPrettyPrinting().create().toJson(json), StandardCharsets.UTF_8);
      Files.writeString(dir.resolve("relic-all-casts.md"), md.toString(), StandardCharsets.UTF_8);
      audit.log(String.format(Locale.ROOT, "relic_all summary: %d pass, %d fail, %d missing (%d total)", pass, fail, missing, this.results.size()));
   }

   private static String yn(boolean b) {
      return b ? "yes" : "no";
   }

   private static String esc(String s) {
      return s == null ? "" : s.replace("|", "/").replace("\n", " ").replace("\r", "");
   }

   @Override
   public void cleanup(Minecraft mc) {
      RelicSwitch.qaForceOff(false);
      if (mc.getSingleplayerServer() != null) {
         mc.getSingleplayerServer().execute(() -> {
            List<ServerPlayer> players = mc.getSingleplayerServer().getPlayerList().getPlayers();
            if (!players.isEmpty()) {
               this.forceCleanAll(players.getFirst());
            } else {
               ScrollServer.clear();
               ScrollTrioRuntime.clear();
               GreatTreeSanctuarySpell.clearAll();
               LullabyOfDreamsSpell.clearAll();
               AbyssalWhirlpoolSpell.clearAll();
               TomePowersServer.clear();
               if (this.dummy != null && !this.dummy.isRemoved()) {
                  this.dummy.discard();
               }

               this.dummy = null;
            }
         });
      }
   }

   private record Entry(String id, Slot slot, int captureAge, int minWaitAge, int maxWaitAge) {
   }

   private static final class SpellRun {
      final RelicAllCastsScenario.Entry entry;
      boolean missing;
      String missingReason = "";
      @Nullable
      String moveId;
      int moveEndTick;
      int moveLastTick;
      long logOffsetBefore;
      long castStart = Long.MIN_VALUE;
      boolean castAccepted;
      boolean reversalFired;
      boolean reversalReleasedTap;
      boolean captured;
      String screenshot = "-";
      float minDummyHp = 200.0F;
      float maxPlayerHp = 14.0F;
      float minPlayerHp = 14.0F;
      double maxPlayerRise;
      double maxDummyMove;
      boolean sawBound;
      boolean sawTomeBound;
      boolean sawFrozen;
      boolean sawSilenced;
      boolean sawSleeping;
      boolean sawStaggered;
      boolean sawSlowed;
      boolean sawFlying;
      boolean sawUntargetable;
      boolean sawGreatTree;
      boolean sawVeilStanding;
      boolean sawVeilBlinded;
      int maxBulwarkStanding;
      int maxMirrorCopies;
      int maxConfinementSegments;
      int maxReversalHeld;
      int maxReversalReleased;
      @Nullable
      Vec3 whirlpoolCentre;
      @Nullable
      Vec3 treeRoot;
      boolean sawScrollConsumed;
      long maxTomeCooldownLeft;
      long endTomeCooldownLeft;
      int endScrollCount = -1;
      String status = "fail";
      boolean effectLanded;
      String effectDetail = "";
      boolean noLogIssue = true;
      String logDetail = "clean";
      boolean helpersCleanedUp;
      String cleanupDetail = "";
      boolean consumptionOk;
      String consumptionDetail = "";
      final List<String> runtimeIssues = new ArrayList<>();

      SpellRun(RelicAllCastsScenario.Entry entry) {
         this.entry = entry;
      }
   }
}
