package com.blockclover.client.magic.book;

import com.blockclover.client.encounter.ClientFightGroups;
import com.blockclover.client.magic.ClientCasts;
import com.blockclover.client.magic.ClientLotusEffects;
import com.blockclover.client.magic.ClientModes;
import com.blockclover.client.magic.vfx.CloverMoveVfxRenderer;
import com.blockclover.client.npc.PersonFade;
import com.blockclover.combat.BanditMagic;
import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterPhase;
import com.blockclover.combat.FighterStance;
import com.blockclover.combat.magic.BanditRoll;
import com.blockclover.magic.CloverCastTable;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.network.CastStartPayload;
import com.blockclover.npc.CloverPerson;
import com.blockclover.registry.CloverAttachments;
import com.google.common.collect.MapMaker;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

public final class NpcBooks {
   private static final Map<CloverPerson, NpcBooks.View> VIEWS = new MapMaker().weakKeys().makeMap();
   private static final List<CloverPerson> VISIBLE = new ArrayList<>();
   private static final NpcBookBatch[] BATCHES = new NpcBookBatch[]{new NpcBookBatch(), new NpcBookBatch(), new NpcBookBatch()};
   private static final MutableBlockPos LIGHT_POS = new MutableBlockPos();
   private static final Map<CloverPerson, NpcBooks.Edition> LEARNED = new MapMaker().weakKeys().makeMap();
   private static final Int2ObjectOpenHashMap<NpcBooks.Carry> CARRIED = new Int2ObjectOpenHashMap();
   private static final boolean AUDIT = Boolean.getBoolean("blockclover.clientAudit");
   private static boolean baseline;
   private static int lastAnimated;
   private static NpcBookBatch last;
   private static long frame;

   private NpcBooks() {
   }

   static boolean auditing() {
      return AUDIT;
   }

   @Nullable
   public static NpcBooks.CoverFrame coverFrame(int id) {
      NpcBooks.Carry c = (NpcBooks.Carry)CARRIED.get(id);
      return AUDIT && c != null && c.sampled && c.mesh != null
         ? coverFrame(c.mesh, c.drawScale, c.rotation, c.bookX, c.bookY, c.bookZ, c.pageTurn, c.auraElement)
         : null;
   }

   static NpcBooks.CoverFrame coverFrame(NpcBookBatch.Mesh mesh, double scale, Quaternionf rotation, double x, double y, double z, double turn, String element) {
      float[] q = mesh.quads()[mesh.front()];
      Vector3f center = new Vector3f();

      for (int i = 3; i < q.length; i += 5) {
         center.add(q[i], q[i + 1], q[i + 2]);
      }

      center.mul((float)(scale * 0.25)).rotate(rotation);
      Vector3f normal = new Vector3f(q[0], q[1], q[2]).rotate(rotation);
      return new NpcBooks.CoverFrame(new Vec3(x + center.x, y + center.y, z + center.z), new Vec3(normal.x, normal.y, normal.z), turn, element);
   }

   @Nullable
   public static NpcBooks.Sample sample(int id) {
      NpcBooks.Carry carry = (NpcBooks.Carry)CARRIED.get(id);
      return carry != null && AUDIT && carry.sampled
         ? new NpcBooks.Sample(carry.edition.book(), carry.motion.state(), new Vec3(carry.bookX, carry.bookY, carry.bookZ), carry.alpha, carry.open, carry.aura)
         : null;
   }

   public static NpcBooks.Counts counts() {
      return last == null ? new NpcBooks.Counts(0, 0, 0, 0, 0L) : new NpcBooks.Counts(last.books, lastAnimated, last.batches, last.vertices, last.encodeNanos);
   }

   public static void auditBaseline(boolean enabled) {
      if (AUDIT) {
         baseline = enabled;
      }
   }

   public static boolean carriesTrialBook(int id) {
      NpcBooks.Carry carry = (NpcBooks.Carry)CARRIED.get(id);
      return carry != null && carry.motion.state().startsWith("knight_");
   }

   public static void visible(CloverPerson person, float bodyYaw) {
      NpcBooks.View view = VIEWS.computeIfAbsent(person, ignored -> new NpcBooks.View());
      view.yaw = bodyYaw;
      if (!view.queued) {
         VISIBLE.add(person);
         view.queued = true;
      }
   }

   static void clear() {
      VISIBLE.clear();
      VIEWS.clear();
      LEARNED.clear();
      CARRIED.clear();
      last = null;
      baseline = false;
   }

   static boolean handles(Entity caster) {
      if (!(caster instanceof CloverPerson)) {
         return false;
      } else {
         NpcBooks.Carry carry = (NpcBooks.Carry)CARRIED.get(caster.getId());
         return carry == null || carry.person != caster || carry.seen != frame || carry.own;
      }
   }

   @Nullable
   private static NpcBooks.Edition identify(CloverPerson p, String kit, BanditRoll roll) {
      if (roll.present()) {
         return new NpcBooks.Edition(roll.cover(), roll.element(), false);
      } else {
         NpcBooks.Edition named = identity(p.npcId());
         if (named == null) {
            named = identity(kit);
         }

         if (named == null) {
            named = identity(p.look());
         }

         return named;
      }
   }

   @Nullable
   private static NpcBooks.Edition identity(String id) {
      return switch (id) {
         case "asta", "asta_ally", "hage_may_asta" -> new NpcBooks.Edition("asta", "anti_magic", true);
         case "yuno", "yuno_ally" -> new NpcBooks.Edition("yuno", "wind", true);
         case "chain_bandit", "revchi" -> new NpcBooks.Edition("revchi", "chain", true);
         case "lily" -> new NpcBooks.Edition("lily", "water", true);
         case "magna" -> new NpcBooks.Edition("magna", "fire", true);
         case "luck" -> new NpcBooks.Edition("luck", "lightning", true);
         case "noelle" -> new NpcBooks.Edition("noelle", "water", true);
         case "mars" -> new NpcBooks.Edition("mars", "mineral", true);
         case "heath" -> new NpcBooks.Edition("heath", "ice", true);
         case "lotus" -> new NpcBooks.Edition("lotus", "smoke", true);
         case "mimosa" -> new NpcBooks.Edition("mimosa", "plant", true);
         case "sekke" -> new NpcBooks.Edition("sekke", "bronze", true);
         case "hage_final_knight", "hage_trial_knight", "knight_light" -> new NpcBooks.Edition("knight_light", "light", true);
         case "road_mage_fire", "hage_camp_ember", "hage_stronghold_boss" -> new NpcBooks.Edition("hedge_one_leaf", "fire", true);
         case "road_mage_gale", "hage_camp_gale" -> new NpcBooks.Edition("hedge_one_leaf", "wind", true);
         case "road_mage_water" -> new NpcBooks.Edition("hedge_one_leaf", "water", true);
         default -> null;
      };
   }

   static void submit(ClientLevel level, SubmitCustomGeometryEvent event) {
      frame++;
      Vec3 eye = event.getLevelRenderState().cameraRenderState.pos;
      float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
      double now = (double)level.getGameTime() + partial;
      double cull = NpcBookMotion.DATA.cullBlocks();
      NpcBookBatch batch = BATCHES[(int)(frame % BATCHES.length)];
      batch.reset();
      lastAnimated = 0;

      for (int i = 0; i < VISIBLE.size(); i++) {
         CloverPerson p = VISIBLE.get(i);
         NpcBooks.View view = VIEWS.get(p);
         view.queued = false;
         if (p.level() == level
            && !p.isInvisible()
            && p.bearsGrimoire("")
            && !(p.distanceToSqr(eye) > cull * cull)
            && !ClientLotusEffects.cloaked(p)
            && ClientFightGroups.visibility(p) == ClientFightGroups.Visibility.FULL) {
            FighterStance stance = (FighterStance)p.getExistingDataOrNull(CloverAttachments.FIGHTER_STANCE);
            CastStartPayload cast = ClientCasts.active(p.getId(), level.getGameTime());
            ClientModes.Mode mode = ClientModes.get(p.getId(), now);
            NpcBooks.Carry c = (NpcBooks.Carry)CARRIED.get(p.getId());
            BanditRoll roll = BanditMagic.roll(p);
            String kit = stance != null && !stance.kit().isEmpty() ? stance.kit() : Combat.claimOf(p).kit();
            boolean same = c != null && c.person == p && c.roll == roll && kit.equals(c.kit) && p.npcId().equals(c.npc) && p.look().equals(c.look);
            NpcBooks.Edition edition = same ? c.edition : identify(p, kit, roll);
            if (edition == null && (cast != null || mode != null)) {
               CloverCastTable.CastRow row = CloverCastTable.get().cast(cast != null ? cast.moveId() : mode.state().moveId());
               if (row != null && NpcBookBatch.DATA.meshes().containsKey(row.grimoire())) {
                  edition = identity(row.grimoire());
                  if (edition == null) {
                     edition = new NpcBooks.Edition(row.grimoire(), "chain", true);
                  }

                  LEARNED.put(p, edition);
               }
            }

            if (edition == null) {
               edition = LEARNED.get(p);
            }

            if (edition != null) {
               if (c == null || c.person != p || !c.edition.equals(edition)) {
                  c = new NpcBooks.Carry(p, edition);
                  CARRIED.put(p.getId(), c);
               }

               if (!same) {
                  c.roll = roll;
                  c.kit = kit;
                  c.npc = p.npcId();
                  c.look = p.look();
               }

               c.seen = frame;
               c.sampled = false;
               if (!c.motion.defeated()) {
                  c.x = Mth.lerp(partial, p.xOld, p.getX());
                  c.y = Mth.lerp(partial, p.yOld, p.getY());
                  c.z = Mth.lerp(partial, p.zOld, p.getZ());
                  c.yaw = (float)CloverBookFollowState.labYaw(view.yaw);
                  c.cos = Math.cos(c.yaw);
                  c.sin = Math.sin(c.yaw);
               }

               CloverMoveDef def = cast == null ? null : CloverMoveVfxRenderer.def(cast.moveId());
               double castTick = cast == null ? -1.0 : now - cast.startTick();
               boolean casting = def != null && castTick >= def.beat("summon") && castTick < def.beat("dissipate");
               FighterPhase phase = FighterPhase.of(p);
               boolean trial = phase != null && ("hage_trial_knight".equals(phase.kit()) || "hage_final_knight".equals(phase.kit()));
               boolean authored = !trial && edition.authored() && (mode != null || casting && !CloverCastTable.bookless(cast.moveId()));
               c.own = baseline || !authored || p.isDeadOrDying();
               if (p.isDeadOrDying() && !c.motion.defeated()) {
                  NpcBookMotion.Pose before = c.motion.at(now);
                  Vec3 start = world(c, before.at());
                  Vec3 bottom = new Vec3(start.x, level.getMinY(), start.z);
                  BlockHitResult hit = level.clip(new ClipContext(start, bottom, Block.COLLIDER, Fluid.NONE, p));
                  c.motion.change("defeat", 0L, now);
                  c.motion.ground(((hit.getType() == Type.BLOCK ? hit.getLocation().y : bottom.y) - c.y) / p.getScale());
               } else if (!c.motion.defeated()) {
                  String state = !casting && mode == null ? (stance != null && stance.engaged() ? "alert" : "calm") : "cast";
                  if (trial) {
                     state = phase.index() >= 2 ? "knight_enraged" : (casting ? "knight_cast" : (phase.index() == 1 ? "knight_serious" : "knight_measured"));
                  }

                  long start = casting ? cast.startTick() : (mode == null ? 0L : mode.state().startTick());
                  double changed = casting ? Math.min(now, cast.startTick() + def.beat("summon")) : now;
                  c.motion.change(state, start, changed);
               }

               if (c.own && !baseline) {
                  draw(c, level, event, batch, eye, now, PersonFade.of(p));
               }
            }
         }
      }

      VISIBLE.clear();
      ObjectIterator<NpcBooks.Carry> iter = CARRIED.values().iterator();

      while (iter.hasNext()) {
         NpcBooks.Carry cx = (NpcBooks.Carry)iter.next();
         if (cx.seen != frame) {
            if (!cx.motion.defeated() || cx.motion.at(now).alpha() <= 0.0 || eye.distanceToSqr(cx.x, cx.y, cx.z) > cull * cull) {
               iter.remove();
            } else if (!baseline) {
               draw(cx, level, event, batch, eye, now, 1.0F);
            }
         }
      }

      batch.submit(event.getPoseStack(), event.getSubmitNodeCollector());
      last = batch;
   }

   private static Vec3 world(NpcBooks.Carry c, Vec3 local) {
      float scale = c.person.getScale();
      return new Vec3(c.x + (local.x * c.cos + local.z * c.sin) * scale, c.y + local.y * scale, c.z + (local.z * c.cos - local.x * c.sin) * scale);
   }

   private static void draw(NpcBooks.Carry c, ClientLevel level, SubmitCustomGeometryEvent event, NpcBookBatch batch, Vec3 eye, double now, float shown) {
      if (!(shown <= 0.0F) && c.mesh != null) {
         NpcBookMotion.Rest settled = c.motion.settled(now);
         if (settled != null) {
            NpcBookMotion.Position s = settled.pose();
            double[] at = s.at();
            double bob = s.bob() == null ? 0.0 : s.bob().amp() * Math.sin((Math.PI * 2) * now / s.bob().periodTicks());
            double scale = c.person.getScale();
            double x = c.x + (at[0] * c.cos + at[2] * c.sin) * scale;
            double y = c.y + (at[1] + bob) * scale;
            double z = c.z + (at[2] * c.cos - at[0] * c.sin) * scale;
            c.rotation.rotationY(c.yaw).mul(settled.rotation());
            save(c, x, y, z, shown, 0.0, 0.0, s.scale() * scale, -1.0);
            batch.add(c.mesh, x - eye.x, y - eye.y, z - eye.z, c.rotation, s.scale() * scale, light(level, x, y, z), shown, true);
         } else {
            NpcBookMotion.Pose p = c.motion.at(now);
            if (!(p.alpha() <= 0.0)) {
               Vec3 at = world(c, p.at());
               Quaternionf q = new Quaternionf().rotationY(c.yaw).mul(p.rotation());
               double scale = p.scale() * c.person.getScale();
               if (AUDIT) {
                  c.rotation.set(q);
               }

               save(c, at.x, at.y, at.z, shown * p.alpha(), p.open(), p.aura(), scale, p.flip());
               if (!(p.open() > 0.0) && !(p.aura() > 0.0)) {
                  batch.add(c.mesh, at.x - eye.x, at.y - eye.y, at.z - eye.z, q, scale, light(level, at.x, at.y, at.z), p.alpha() * shown, !c.motion.defeated());
               } else {
                  CloverBookFloatRenderer.npcCast(
                     c.edition.book(), c.person, at, q, scale, p, c.auraElement, c.edition.book().startsWith("common_three_leaf_") ? c.mesh : null, event, now
                  );
                  lastAnimated++;
               }
            }
         }
      }
   }

   private static int light(ClientLevel level, double x, double y, double z) {
      LIGHT_POS.set(x, y, z);
      return LightCoordsUtil.pack(level.getBrightness(LightLayer.BLOCK, LIGHT_POS), level.getBrightness(LightLayer.SKY, LIGHT_POS));
   }

   private static void save(NpcBooks.Carry c, double x, double y, double z, double alpha, double open, double aura, double scale, double flip) {
      if (AUDIT) {
         c.sampled = true;
         c.bookX = x;
         c.bookY = y;
         c.bookZ = z;
         c.alpha = alpha;
         c.open = open;
         c.aura = aura;
         c.drawScale = scale;
         c.pageTurn = flip;
      }
   }

   private static final class Carry {
      final CloverPerson person;
      final NpcBookMotion motion = new NpcBookMotion();
      final NpcBooks.Edition edition;
      final String auraElement;
      final NpcBookBatch.Mesh mesh;
      String kit;
      String npc;
      String look;
      BanditRoll roll;
      final Quaternionf rotation = new Quaternionf();
      double x;
      double y;
      double z;
      double cos;
      double sin;
      double bookX;
      double bookY;
      double bookZ;
      double alpha;
      double open;
      double aura;
      double drawScale;
      double pageTurn;
      boolean sampled;
      float yaw;
      long seen;
      boolean own = true;

      Carry(CloverPerson person, NpcBooks.Edition edition) {
         this.person = person;
         this.edition = edition;
         this.auraElement = NpcBookMotion.DATA.auraElement(edition.element(), edition.authored());
         Map<String, NpcBookBatch.Mesh> meshes = NpcBookBatch.DATA.meshes();
         this.mesh = meshes.getOrDefault(edition.book() + "/" + edition.element(), meshes.get(edition.book()));
      }
   }

   public record Counts(int closed, int animated, int batches, int vertices, long encodeNanos) {
   }

   public record CoverFrame(Vec3 center, Vec3 normal, double turn, String auraElement) {
   }

   private record Edition(String book, String element, boolean authored) {
   }

   public record Sample(String edition, String state, Vec3 position, double alpha, double open, double aura) {
   }

   private static final class View {
      float yaw;
      boolean queued;
   }
}
