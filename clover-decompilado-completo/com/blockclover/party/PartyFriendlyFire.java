package com.blockclover.party;

import com.blockclover.BlockClover;
import com.blockclover.aim.CloverAimServer;
import com.blockclover.combat.Binds;
import com.blockclover.combat.CloverHeathStatus;
import com.blockclover.combat.CloverLotusStatus;
import com.blockclover.combat.CloverLuckStatus;
import com.blockclover.combat.CloverMagnaStatus;
import com.blockclover.combat.CloverMarsCombat;
import com.blockclover.combat.CloverMarsStatus;
import com.blockclover.combat.CloverMimosaStatus;
import com.blockclover.combat.CloverNoelleStatus;
import com.blockclover.combat.CloverRevchiStatus;
import com.blockclover.combat.CloverSekkeStatus;
import com.blockclover.combat.CloverYunoCombat;
import com.blockclover.combat.Combat;
import com.blockclover.combat.HitStun;
import com.blockclover.magic.CloverCastService;
import com.blockclover.magic.CloverDemonSlayerRpg;
import com.blockclover.magic.CloverGrimoires;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverModeService;
import com.blockclover.magic.CloverPages;
import com.blockclover.magic.CloverPlayerGrimoire;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.magic.UnlockMarks;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.registry.CloverItems;
import com.blockclover.skill.CloverSkills;
import com.blockclover.skill.ServerSkillTwoPlayerDirector;
import com.blockclover.skill.SkillTrees;
import com.blockclover.stats.CloverMana;
import com.blockclover.stats.CloverStats;
import com.google.gson.GsonBuilder;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.Map.Entry;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PositionMoveRotation;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownLingeringPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class PartyFriendlyFire {
   private static final double GROUND = -60.0;
   private static final int SETTLE = 25;
   private static final double[] NEAR = new double[]{5.0, 2.5, 8.0, 10.0};
   private static final double[] CLOSE = new double[]{2.0, 1.5, 4.0};
   private static final Pattern ONLY = Pattern.compile(System.getenv().getOrDefault("CLOVER_QA_PARTY_MOVES", ".*"));
   private static final Set<String> GOOD = Set.of(
      "cloakUntil",
      "shieldPool",
      "shieldUntil",
      "shieldMax",
      "shieldStart",
      "shieldTarget",
      "sheltered",
      "healingUntil",
      "shieldPercent",
      "regenerating",
      "ward",
      "wardUntil",
      "riding",
      "guarding",
      "armorHp",
      "armorEnd"
   );
   private static final Map<String, String> NOT_APPLICABLE = Map.ofEntries(
      Map.entry("vanilla_snowball", "deals 0 damage to players, as in vanilla"),
      Map.entry("heath_ice_wall", "defensive wall; blocks enemy projectiles only"),
      Map.entry("heath_rime_dial", "ally-only frost brace dial (defensive buff); deals no harm"),
      Map.entry("mars_nemean_armor", "defensive armor; ally cover is checked by mars_nemean_armor_cover"),
      Map.entry("mimosa_dream_healing_flower_basket", "self-shelter / ally-entered healing shelter; deals no harm"),
      Map.entry("mimosa_robe_mode", "self-buff mode; heals caster only")
   );
   private static final List<Entry<Function<LivingEntity, Record>, Record>> STATUSES = List.of(
      Map.entry(CloverHeathStatus::of, CloverHeathStatus.NONE),
      Map.entry(CloverLotusStatus::of, CloverLotusStatus.NONE),
      Map.entry(CloverLuckStatus::of, CloverLuckStatus.NONE),
      Map.entry(CloverMagnaStatus::of, CloverMagnaStatus.NONE),
      Map.entry(CloverMarsStatus::of, CloverMarsStatus.NONE),
      Map.entry(CloverMimosaStatus::of, CloverMimosaStatus.NONE),
      Map.entry(CloverNoelleStatus::of, CloverNoelleStatus.NONE),
      Map.entry(CloverRevchiStatus::of, CloverRevchiStatus.NONE),
      Map.entry(CloverSekkeStatus::of, CloverSekkeStatus.NONE)
   );
   private static final List<PartyFriendlyFire.Shot> SHOTS = new ArrayList<>();
   private static final List<Map<String, Object>> ROWS = new ArrayList<>();
   private static boolean allPassed = true;
   private static boolean partyOn;
   private static Pattern activeFilter = ONLY;
   private static ServerPlayer a;
   private static ServerPlayer victim;
   private static ServerPlayer other;
   private static ServerPlayer b;
   private static ServerPlayer c;
   private static int shot;
   private static int attempt;
   private static int age;
   private static int fired;
   private static int slot;
   private static boolean onOutsider;
   private static boolean entered;
   private static boolean crowded;
   private static boolean serverPushed;
   private static PartyFriendlyFire.Seen member = new PartyFriendlyFire.Seen();
   private static PartyFriendlyFire.Seen outsider = new PartyFriendlyFire.Seen();
   private static Vec3 stand = Vec3.ZERO;
   private static float lastHealth;
   private static double startMana;
   private static List<Record> before = List.of();
   private static long stringId;

   private PartyFriendlyFire() {
   }

   static List<Map<String, Object>> rows() {
      return ROWS;
   }

   static boolean passed() {
      return allPassed;
   }

   static void begin(MinecraftServer server, boolean inParty) {
      begin(server, inParty, ONLY);
   }

   static void begin(MinecraftServer server, boolean inParty, @Nullable Pattern filter) {
      partyOn = inParty;
      activeFilter = filter != null ? filter : ONLY;
      shot = 0;
      attempt = 0;
      fired = -1;
      onOutsider = false;
      SHOTS.clear();
      age = -1;

      for (String rule : List.of("spawn_mobs false", "natural_health_regeneration false", "advance_time false", "advance_weather false", "mob_griefing false")) {
         server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "gamerule " + rule);
      }

      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set noon");
   }

   static boolean tick(@Nullable ServerPlayer pa, @Nullable ServerPlayer pb, @Nullable ServerPlayer pc) {
      if (pa != null && pb != null && pc != null) {
         a = pa;
         b = pb;
         c = pc;
         if (SHOTS.isEmpty()) {
            ServerSkillTwoPlayerDirector.stagePlayerAllProgress(a);
            CloverPages.qaOpenAll(a);
            shots();

            for (ServerPlayer p : List.of(a, b, c)) {
               CloverStats.setLevel(p, 30);
            }

            Set<String> known = new HashSet<>(SkillTrees.allTreeMoves().keySet());
            Set<String> books = new HashSet<>();

            for (CloverGrimoires.Book book : CloverGrimoires.books()) {
               books.add(book.id());
               book.moves().forEach(m -> known.add(m.id()));
               if (book.mode() != null) {
                  known.add(book.mode());
               }
            }

            a.setData(CloverAttachments.UNLOCK_MARKS, new UnlockMarks(books, known, List.of(), List.of()));
            if (SHOTS.isEmpty()) {
               return true;
            }
         }

         PartyFriendlyFire.Shot s = SHOTS.get(shot);
         if (age < 0) {
            stage(s);
            age = 0;
            return false;
         } else {
            age++;
            if (fired < 0) {
               if (age >= 25 && (age >= 160 || ready())) {
                  if (age % 10 == 0) {
                     aim();
                  }

                  if (fired == -1) {
                     fired = -2;
                     watch();
                  }

                  aim();
                  if (s.start.getAsBoolean()) {
                     fired = age;
                     (onOutsider ? outsider : member).shots++;
                  } else if (age > 420) {
                     return next(s);
                  }

                  if (s.enter == 0) {
                     observe();
                  }

                  return false;
               } else {
                  return false;
               }
            } else {
               int since = age - fired;
               if (s.enter > 0 && !entered && since >= s.enter) {
                  entered = true;
                  place(victim, stand, 180.0F);
                  watch();
               }

               if (since % 20 == 0) {
                  CloverMana.fill(a);
               }

               s.each.accept(since);
               if (entered || s.enter == 0) {
                  observe();
               }

               return since >= s.window && next(s);
            }
         }
      } else {
         throw new IllegalStateException("A client left during the friendly-fire table");
      }
   }

   private static boolean next(PartyFriendlyFire.Shot s) {
      age = -1;
      fired = -1;
      if (partyOn && !onOutsider) {
         onOutsider = true;
         return false;
      } else {
         onOutsider = false;
         boolean proven = !partyOn
            ? member.hurt() || NOT_APPLICABLE.containsKey(s.id)
            : (
               s.id.equals("asta_demon_slayer_flank_lunge")
                  ? outsider.shots > 0
                  : (
                     s.id.equals("revchi_loose_end")
                        ? outsider.harm.contains("ransom fired")
                        : outsider.hurt() || member.helped() && !outsider.helped() || !member.hurt() && NOT_APPLICABLE.containsKey(s.id)
                  )
            );
         if (!proven && s.enter == 0 && attempt + 1 < s.distances.length) {
            attempt++;
            return false;
         } else {
            judge(s);
            attempt = 0;
            member = new PartyFriendlyFire.Seen();
            outsider = new PartyFriendlyFire.Seen();
            return ++shot == SHOTS.size();
         }
      }
   }

   private static void judge(PartyFriendlyFire.Shot s) {
      String verdict;
      if (!partyOn) {
         verdict = member.hurt() ? "PASS" : (NOT_APPLICABLE.containsKey(s.id) ? "n/a: " + NOT_APPLICABLE.get(s.id) : "FAIL: not hurt after leaving");
      } else if (s.id.endsWith("_cover")) {
         verdict = member.lost < outsider.lost - 0.01 ? "PASS (covers the member only)" : "FAIL: no cover";
      } else if (s.id.equals("asta_demon_slayer_flank_lunge")) {
         verdict = member.shots == 0 && !member.hurt() && outsider.shots > 0
            ? "PASS (refuses to lock onto party member; flanks outsider)"
            : "FAIL: flank target check";
      } else if (s.id.equals("revchi_loose_end")) {
         verdict = member.hurt() ? "FAIL: reaches the party member" : (outsider.harm.contains("ransom fired") ? "PASS" : "UNPROVEN: ransom did not fire");
      } else if (member.hurt()) {
         verdict = "FAIL: reaches the party member";
      } else if (outsider.hurt()) {
         verdict = "PASS" + (member.helped() ? " (helps the member)" : "");
      } else if (member.helped()) {
         verdict = outsider.helped() ? "PASS (no harm; helps the outsider too)" : "PASS (helps the member only)";
      } else if (s.enter > 0) {
         verdict = "n/a: leaves nothing that hurts";
      } else if (NOT_APPLICABLE.containsKey(s.id)) {
         verdict = "n/a: " + NOT_APPLICABLE.get(s.id);
      } else {
         verdict = outsider.shots == 0 ? "UNPROVEN: cast refused" : "UNPROVEN: missed the outsider";
      }

      boolean ok = verdict.startsWith("PASS") || verdict.startsWith("n/a");
      allPassed &= ok;
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("move", s.id);
      row.put("after_leaving", !partyOn);
      row.put("distance", s.distances[attempt]);
      row.put("member", member.text());
      row.put("outsider", partyOn ? outsider.text() : "-");
      row.put("verdict", verdict);
      ROWS.add(row);
      BlockClover.LOGGER
         .info("Party QA shot {}/{} {}: member [{}] outsider [{}] {}", new Object[]{shot + 1, SHOTS.size(), s.id, member.text(), outsider.text(), verdict});
      PartyServerAudit.write(PartyServerAudit.DIR.resolve("friendly-fire.json"), new GsonBuilder().setPrettyPrinting().create().toJson(ROWS));
      StringBuilder md = new StringBuilder(
         "# Friendly fire, move by move\n\nGenerated by `PartyFriendlyFire` (`tools/qa/run-parties.ps1`). `_left_behind`: the victim walks in after the move has landed. The last rows are B after leaving the party.\n\n| move | party member B | outsider C | verdict |\n|---|---|---|---|\n"
      );

      for (Map<String, Object> r : ROWS) {
         md.append("| ")
            .append(r.get("move"))
            .append(r.get("after_leaving") ? " (B has left)" : "")
            .append(" | ")
            .append(r.get("member"))
            .append(" | ")
            .append(r.get("outsider"))
            .append(" | ")
            .append(r.get("verdict"))
            .append(" |\n");
      }

      PartyServerAudit.write(PartyServerAudit.DIR.resolve("MOVE_TABLE.md"), md.toString());
   }

   private static void stage(PartyFriendlyFire.Shot s) {
      ServerLevel level = a.level().getServer().overworld();
      victim = onOutsider ? c : b;
      other = onOutsider ? b : c;
      entered = false;
      crowded = false;
      serverPushed = false;
      slot = (slot + 1) % 4;
      if (CloverModeService.active(a.getUUID())) {
         CloverModeService.keyToggle(a);
      }

      for (Entity e : level.getAllEntities()) {
         if (e != null && !(e instanceof Player)) {
            e.discard();
         }
      }

      for (ServerPlayer p : List.of(a, b, c)) {
         Combat.forgetKits(p);
         p.stopRiding();
         p.removeAllEffects();
         p.clearFire();
         p.setTicksFrozen(0);
         Objects.requireNonNull(p.getAttribute(Attributes.MAX_HEALTH)).setBaseValue(200.0);
         p.setHealth(p.getMaxHealth());
         p.getFoodData().setFoodLevel(20);
         p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
         p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
         CloverMana.fill(p);
      }

      if ("mimosa".equals(s.book)) {
         victim.setHealth(victim.getMaxHealth() / 2.0F);
      }

      ServerSkillTwoPlayerDirector.clearCooldowns(a);
      CloverItems.GRIMOIRE_COOLDOWN.ifPresent(group -> a.getCooldowns().removeCooldown(group));

      for (CloverGrimoires.Book book : CloverGrimoires.books()) {
         for (CloverGrimoires.Move move : book.moves()) {
            a.getCooldowns().removeCooldown(BlockClover.id(move.id()));
         }

         if (book.mode() != null) {
            a.getCooldowns().removeCooldown(BlockClover.id(book.mode()));
         }
      }

      if (s.book != null && !s.book.equals("hage_three_leaf")) {
         ServerSkillTwoPlayerDirector.equipAndApplyNodes(a, s.book, s.nodes);
      } else {
         a.setData(CloverAttachments.BOUND_GRIMOIRES, CloverPlayerGrimoire.NONE);
         if (s.book != null) {
            a.setItemInHand(InteractionHand.MAIN_HAND, CloverPlayerGrimoire.stack(Objects.requireNonNull(CloverGrimoires.book(s.book))));
         }

         CloverPages.refresh(a);
      }

      double x = 8.5 + 48 * slot;
      place(a, new Vec3(x, -60.0, 0.5), 0.0F);
      stand = new Vec3(x, -60.0, 0.5 + s.distances[attempt]);
      place(victim, s.enter > 0 ? new Vec3(x + 8.0, -60.0, -45.0) : stand, 180.0F);
      place(other, new Vec3(x, -60.0, -45.0), 180.0F);
      aim();
   }

   private static void place(ServerPlayer p, Vec3 at, float yaw) {
      p.teleportTo(p.level().getServer().overworld(), at.x, at.y, at.z, Set.of(), yaw, 0.0F, true);
      p.setDeltaMovement(Vec3.ZERO);
   }

   private static void aim() {
      Vec3 target = stand.add(0.0, 0.95, 0.0);
      Vec3 to = target.subtract(a.getEyePosition());
      float yaw = to.z < 0.0 ? 0.0F : (float)Math.toDegrees(Math.atan2(-to.x, to.z));
      float pitch = to.z < 0.0 ? 0.0F : (float)(-Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
      a.teleportTo(a.level(), a.getX(), a.getY(), a.getZ(), Set.of(), yaw, pitch, true);
      CloverAimServer.update(a, target, a.getEyePosition());
   }

   private static void aimOnly() {
      Vec3 target = stand.add(0.0, 0.95, 0.0);
      Vec3 to = target.subtract(a.getEyePosition());
      float yaw = to.z < 0.0 ? 0.0F : (float)Math.toDegrees(Math.atan2(-to.x, to.z));
      float pitch = to.z < 0.0 ? 0.0F : (float)(-Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))));
      a.setYRot(yaw);
      a.setYHeadRot(yaw);
      a.setYBodyRot(yaw);
      a.setXRot(pitch);
      a.connection
         .teleport(
            new PositionMoveRotation(Vec3.ZERO, Vec3.ZERO, yaw, pitch),
            Set.of(Relative.X, Relative.Y, Relative.Z, Relative.DELTA_X, Relative.DELTA_Y, Relative.DELTA_Z)
         );
      CloverAimServer.update(a, target, a.getEyePosition());
   }

   private static boolean ready() {
      return !CloverModeService.active(a.getUUID())
         && CloverCastService.casting(a) == null
         && CloverPages.free(a)
         && CloverCastService.readyAt(a.getUUID()) <= a.level().getGameTime()
         && a.onGround()
         && victim.onGround();
   }

   private static void watch() {
      lastHealth = victim.getHealth();
      startMana = CloverMana.current(victim);
      before = STATUSES.stream().map(e -> e.getKey().apply(victim)).toList();
   }

   private static void observe() {
      PartyFriendlyFire.Seen seen = onOutsider ? outsider : member;
      float health = victim.getHealth();
      if (health < lastHealth) {
         seen.lost = seen.lost + (lastHealth - health);
      } else {
         seen.healed = seen.healed + (health - lastHealth);
      }

      lastHealth = health;
      double crowdDist = a.getBbWidth() * 0.5 + victim.getBbWidth() * 0.5 + 0.75;
      if (a.position().distanceTo(victim.position()) < crowdDist || a.position().distanceTo(stand) < a.getBbWidth() * 0.5 + 0.95) {
         crowded = true;
      }

      if (victim.hurtMarked) {
         serverPushed = true;
      }

      if (!crowded || serverPushed) {
         seen.moved = Math.max(seen.moved, victim.position().distanceTo(stand));
      }

      seen.drained = Math.max(seen.drained, startMana - CloverMana.current(victim));

      for (MobEffectInstance effect : victim.getActiveEffects()) {
         MobEffect type = (MobEffect)effect.getEffect().value();
         (type.getCategory() == MobEffectCategory.BENEFICIAL ? seen.good : seen.harm)
            .add(String.valueOf(BuiltInRegistries.MOB_EFFECT.getKey(type)).replace("minecraft:", ""));
      }

      if (victim.getRemainingFireTicks() > 0) {
         seen.harm.add("fire");
      }

      if (victim.getTicksFrozen() > 0) {
         seen.harm.add("freeze");
      }

      if (Binds.isBound(victim)) {
         seen.harm.add("bind");
      }

      if (HitStun.isStunned(victim)) {
         seen.harm.add("stun");
      }

      if (CloverDemonSlayerRpg.fractures(a, victim) > 0) {
         seen.harm.add("fracture mark");
      }

      if (CloverYunoCombat.qaMetrics(a, victim).allyTailwindActive()) {
         seen.good.add("tailwind");
      }

      for (int i = 0; i < STATUSES.size(); i++) {
         Record now = STATUSES.get(i).getKey().apply(victim);
         Record was = before.get(i);
         Record none = STATUSES.get(i).getValue();
         if (!now.equals(was)) {
            String kit = now.getClass().getSimpleName().replace("Clover", "").replace("Status", "").toLowerCase(Locale.ROOT);
            boolean friendlyBubble = now instanceof CloverNoelleStatus ns && ns.shieldPool() > 0.0F && ns.drownUntil() == 0L && ns.soakUntil() == 0L;

            for (RecordComponent field : now.getClass().getRecordComponents()) {
               try {
                  Object value = field.getAccessor().invoke(now);
                  if (!value.equals(field.getAccessor().invoke(was)) && !value.equals(field.getAccessor().invoke(none))) {
                     String fn = field.getName();
                     boolean good = GOOD.contains(fn)
                        || friendlyBubble && (fn.equals("bubbleOwner") || fn.equals("bubbleStart") || fn.equals("soaked"))
                        || now instanceof CloverLotusStatus && fn.equals("revealedUntil") && seen.good.contains("lotus cloakUntil");
                     (good ? seen.good : seen.harm).add(kit + " " + fn);
                  }
               } catch (ReflectiveOperationException var17) {
                  throw new IllegalStateException(var17);
               }
            }
         }
      }
   }

   private static void add(
      String id, @Nullable String book, List<String> nodes, double[] distances, int window, int enter, BooleanSupplier start, IntConsumer each
   ) {
      if (activeFilter.matcher(id).matches()) {
         SHOTS.add(new PartyFriendlyFire.Shot(id, book, nodes, distances, window, enter, start, each));
      }
   }

   private static void shots() {
      if (!partyOn) {
         for (String id : List.of("magna_exploding_fireball", "heath_ground_freeze", "revchi_iron_chain_binding")) {
            CloverGrimoires.Book book = Objects.requireNonNull(CloverGrimoires.bookOf(id));
            page(book, Objects.requireNonNull(CloverGrimoires.move(id)), 0);
         }

         melee();
         vanilla();
      } else {
         for (CloverGrimoires.Book book : CloverGrimoires.books()) {
            for (CloverGrimoires.Move move : book.moves()) {
               page(book, move, 0);
            }
         }

         modes();

         for (Entry<String, String> tree : SkillTrees.allTreeMoves().entrySet()) {
            String id = tree.getKey();
            if (id.equals("revchi_loose_end")) {
               add(
                  id,
                  tree.getValue(),
                  List.of(Objects.requireNonNull(SkillTrees.nodeOfMove(id))),
                  NEAR,
                  200,
                  0,
                  () -> cast("revchi_iron_chain_binding"),
                  t -> {
                     if (t >= 30 && t <= 70 && t % 5 == 0 && CloverSkills.tryCastSkillMove(a, id)) {
                        (onOutsider ? outsider : member).harm.add("ransom fired");
                     }
                  }
               );
            } else {
               add(
                  id,
                  tree.getValue(),
                  List.of(Objects.requireNonNull(SkillTrees.nodeOfMove(id))),
                  CLOSE,
                  200,
                  0,
                  () -> (!id.startsWith("asta_") || sword()) && CloverSkills.tryCastSkillMove(a, id),
                  t -> {}
               );
            }
         }

         CloverGrimoires.Move tornado = Objects.requireNonNull(CloverGrimoires.move("yuno_towering_tornado"));
         add("yuno_tailwind_for_allies", "yuno", List.of("tailwind_step", "watch_my_back", "windward_friend"), new double[]{3.5, 4.0}, 120, 0, () -> {
            if (a.level().getEntitiesOfClass(Husk.class, a.getBoundingBox().inflate(8.0)).isEmpty()) {
               husk(a.position().add(0.0, 0.0, 5.0));
            }

            return cast(tornado.id());
         }, t -> {});
         add("mars_nemean_armor_cover", "mars", List.of(), new double[]{-1.2}, 70, 0, () -> cast("mars_nemean_armor"), t -> {
            if (t == 50) {
               Husk foe = husk(a.position().add(0.0, 0.0, 4.0));
               victim.invulnerableTime = 0;
               victim.hurtServer(victim.level(), foe.damageSources().mobAttack(foe), 10.0F);
            }
         });
         melee();
         vanilla();

         for (CloverGrimoires.Book book : CloverGrimoires.books()) {
            for (CloverGrimoires.Move move : book.moves()) {
               page(book, move, Math.max(move.impactTick(), move.launchTick()) + 8);
            }
         }
      }
   }

   private static void page(CloverGrimoires.Book book, CloverGrimoires.Move move, int enter) {
      String id = move.id();
      boolean blade = "asta_demon_slayer_sword".equals(book.mode());
      int length = Math.max(move.endTick(), move.lastTick()) + 30;
      boolean worn = id.equals("luck_thunder_god_boots") || id.equals("luck_thunder_god_gloves");
      double[] dists = id.equals("luck_mana_sense_flicker") ? CLOSE : (id.equals("yuno_swift_white_hawk") ? new double[]{8.0, 5.0, 10.0, 12.0} : NEAR);
      add(
         id + (enter > 0 ? "_left_behind" : ""),
         book.id(),
         List.of(),
         dists,
         Math.max(enter + 60, Math.clamp((long)length, 60, 320)) + (worn ? 80 : 0),
         enter,
         () -> (!blade || sword()) && cast(id),
         t -> {
            if (enter <= 0) {
               if (id.equals("yuno_swift_white_hawk") && t <= 42) {
                  aimOnly();
               }

               if (id.equals("luck_mana_sense_flicker") && t == 4) {
                  a.invulnerableTime = 0;
                  a.hurtServer(a.level(), a.damageSources().playerAttack(victim), 6.0F);
               }

               if (id.equals("heath_ice_funeral") && t == 20) {
                  a.invulnerableTime = 0;
                  a.hurtServer(a.level(), a.damageSources().playerAttack(victim), 10.0F);
               }

               if (id.equals("mars_laevateinn") && t % 10 == 0) {
                  cast(id);
               }

               if (worn && t > 25 && t % 8 == 0) {
                  punch();
               }
            }
         }
      );
   }

   private static boolean cast(String id) {
      CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(a);

      for (int i = 0; book != null && i < book.moves().size(); i++) {
         if (book.moves().get(i).id().equals(id)) {
            return CloverPages.cast(a, i);
         }
      }

      return false;
   }

   private static boolean sword() {
      if (CloverUnrealSword.held(a)) {
         return true;
      } else {
         if (!CloverModeService.active(a.getUUID())) {
            CloverModeService.keyToggle(a);
         }

         return false;
      }
   }

   private static void punch() {
      CloverMeleeCombo.press(a, a.getYRot(), victim.getId());
   }

   private static void modes() {
      IntConsumer swings = t -> {
         if (t % 24 == 1 && t / 24 < 5) {
            CloverUnrealSword.swingStepForQa(a, t / 24, ++stringId, a.getYRot(), victim.getId());
         }
      };
      add("asta_greatsword_m1", "asta", List.of(), CLOSE, 150, 0, PartyFriendlyFire::sword, swings);
      add("mars_titan_mode_punches", "mars", List.of(), new double[]{4.5, 4.0, 5.5}, 200, 0, () -> {
         CloverMarsCombat.setFacetsForQa(a, 99);
         CloverModeService.keyToggle(a);
         return CloverMarsCombat.busy(a);
      }, t -> {
         if (t > 40 && t % 5 == 0) {
            CloverMarsCombat.punch(a);
         }
      });
      add("mimosa_robe_mode", "mimosa", List.of(), CLOSE, 200, 0, () -> toggled(), t -> {});
      add("luck_full_charge_mode_m1", "luck", List.of(), CLOSE, 160, 0, () -> {
         CloverModeService.keyToggle(a);
         return true;
      }, t -> {
         if (t > 25 && t % 8 == 0) {
            punch();
         }
      });

      for (CloverGrimoires.Move move : Objects.requireNonNull(CloverGrimoires.book("yuno")).moves()) {
         double[] dists = move.id().equals("yuno_swift_white_hawk") ? new double[]{8.0, 5.0, 10.0, 12.0} : NEAR;
         add(
            "yuno_spirit_dive_mode_" + move.id().substring(5),
            "yuno",
            List.of(),
            dists,
            Math.max(move.endTick(), move.lastTick()) + 30,
            0,
            () -> toggled() && cast(move.id()),
            t -> {
               if (move.id().equals("yuno_swift_white_hawk") && t <= 42) {
                  aimOnly();
               }
            }
         );
      }
   }

   private static boolean toggled() {
      if (!CloverModeService.active(a.getUUID())) {
         CloverModeService.keyToggle(a);
      }

      CloverGrimoires.Book book = CloverPlayerGrimoire.equipped(a);
      return book != null && book.mode() != null && CloverModeService.held(a, book.mode());
   }

   private static void melee() {
      add("fist_combo_and_kicks", null, List.of(), CLOSE, 160, 0, () -> CloverMeleeCombo.press(a, 0.0F, victim.getId()), t -> {
         if (t % 6 == 0) {
            punch();
         }
      });
      add("fist_combo_beside_a_grimoire", "noelle", List.of(), CLOSE, 160, 0, () -> CloverMeleeCombo.press(a, 0.0F, victim.getId()), t -> {
         if (t % 6 == 0) {
            punch();
         }
      });
   }

   private static void vanilla() {
      for (Item weapon : List.of(Items.DIAMOND_SWORD, Items.DIAMOND_AXE, Items.MACE)) {
         add("vanilla_" + BuiltInRegistries.ITEM.getKey(weapon).getPath() + "_hit", null, List.of(), CLOSE, 40, 0, () -> armed(weapon), t -> {
            if (t == 25) {
               a.attack(victim);
            }
         });
      }

      add("vanilla_sword_sweep", null, List.of(), CLOSE, 40, 0, () -> armed(Items.DIAMOND_SWORD), t -> {
         if (t == 5) {
            husk(stand.add(1.1, 0.0, 0.0));
         }

         if (t == 25) {
            for (Husk foe : a.level().getEntitiesOfClass(Husk.class, victim.getBoundingBox().inflate(3.0))) {
               a.attack(foe);
            }
         }
      });
      add("vanilla_sword_on_their_tamed_wolf", null, List.of(), CLOSE, 40, 0, () -> armed(Items.DIAMOND_SWORD), t -> {
         if (t == 5) {
            wolf(victim, stand.add(0.8, 0.0, -0.4));
         }

         if (t == 25) {
            for (Wolf pet : a.level().getEntitiesOfClass(Wolf.class, victim.getBoundingBox().inflate(4.0))) {
               float health = pet.getHealth();
               a.attack(pet);
               if (pet.getHealth() < health) {
                  (onOutsider ? outsider : member).harm.add("wolf hurt");
               }
            }
         }
      });
      add("vanilla_bite_of_the_attackers_wolf", null, List.of(), CLOSE, 40, 0, () -> armed(Items.AIR), t -> {
         if (t == 25) {
            wolf(a, stand.add(0.8, 0.0, -0.4)).doHurtTarget(a.level(), victim);
         }
      });
      shoot("bow_arrow", 3.0F, () -> new Arrow(a.level(), a, new ItemStack(Items.ARROW), new ItemStack(Items.BOW)));
      shoot("crossbow_arrow", 3.15F, () -> new Arrow(a.level(), a, new ItemStack(Items.ARROW), new ItemStack(Items.CROSSBOW)));
      shoot("trident", 2.5F, () -> new ThrownTrident(a.level(), a, new ItemStack(Items.TRIDENT)));
      shoot("snowball", 1.5F, () -> new Snowball(a.level(), a, new ItemStack(Items.SNOWBALL)));
      BiFunction<Item, Holder<Potion>, ItemStack> brew = PotionContents::createItemStack;
      shoot("splash_harming", 1.0F, () -> new ThrownSplashPotion(a.level(), a, brew.apply(Items.SPLASH_POTION, Potions.HARMING)));
      shoot("splash_slowness", 1.0F, () -> new ThrownSplashPotion(a.level(), a, brew.apply(Items.SPLASH_POTION, Potions.SLOWNESS)));
      shoot("lingering_harming_cloud", 1.0F, () -> new ThrownLingeringPotion(a.level(), a, brew.apply(Items.LINGERING_POTION, Potions.HARMING)));
      shoot("crossbow_firework", 1.6F, () -> {
         ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
         rocket.set(DataComponents.FIREWORKS, new Fireworks(1, List.of(FireworkExplosion.DEFAULT)));
         return new FireworkRocketEntity(a.level(), rocket, a, a.getX(), a.getEyeY() - 0.15, a.getZ(), true);
      });
   }

   private static boolean armed(Item weapon) {
      a.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(weapon));
      return true;
   }

   private static void shoot(String id, float speed, Supplier<Projectile> made) {
      add("vanilla_" + id, null, List.of(), new double[]{5.0, 2.5}, id.startsWith("lingering") ? 120 : 50, 0, () -> {
         Projectile shot = made.get();
         Vec3 to = stand.add(0.0, 1.0, 0.0).subtract(shot.position());
         shot.shoot(to.x, to.y + (speed < 2.0F ? 0.15 * to.horizontalDistance() / speed : 0.0), to.z, speed, 0.0F);
         return a.level().addFreshEntity(shot);
      }, t -> {});
   }

   private static Wolf wolf(ServerPlayer owner, Vec3 at) {
      Wolf pet = Objects.requireNonNull((Wolf)EntityTypes.WOLF.create(a.level(), EntitySpawnReason.COMMAND));
      pet.setNoAi(true);
      pet.tame(owner);
      pet.snapTo(at.x, at.y, at.z, 180.0F, 0.0F);
      a.level().addFreshEntity(pet);
      return pet;
   }

   private static Husk husk(Vec3 at) {
      Husk foe = Objects.requireNonNull((Husk)EntityTypes.HUSK.create(a.level(), EntitySpawnReason.COMMAND));
      foe.setNoAi(true);
      foe.snapTo(at.x, at.y, at.z, 180.0F, 0.0F);
      a.level().addFreshEntity(foe);
      return foe;
   }

   private static final class Seen {
      final Set<String> harm = new TreeSet<>();
      final Set<String> good = new TreeSet<>();
      float lost;
      float healed;
      double moved;
      double drained;
      int shots;

      boolean hurt() {
         return this.lost > 0.01 || this.moved > 0.3 || this.drained > 3.0 || !this.harm.isEmpty();
      }

      boolean helped() {
         return this.healed > 0.01 || !this.good.isEmpty();
      }

      String text() {
         List<String> out = new ArrayList<>();
         if (this.lost > 0.01) {
            out.add("-%.1f HP".formatted(this.lost));
         }

         if (this.moved > 0.3) {
            out.add("moved %.1f".formatted(this.moved));
         }

         if (this.drained > 3.0) {
            out.add("-%.0f mana".formatted(this.drained));
         }

         out.addAll(this.harm);
         if (this.healed > 0.01) {
            out.add("+%.1f HP".formatted(this.healed));
         }

         this.good.forEach(g -> out.add("+" + g));
         return this.shots == 0 ? "not fired" : (out.isEmpty() ? "nothing" : String.join(", ", out));
      }
   }

   private record Shot(String id, @Nullable String book, List<String> nodes, double[] distances, int window, int enter, BooleanSupplier start, IntConsumer each) {
   }
}
