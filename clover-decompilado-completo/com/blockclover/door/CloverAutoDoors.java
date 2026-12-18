package com.blockclover.door;

import com.blockclover.ceremony.CloverCeremony;
import com.blockclover.combat.CloverTaskLock;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.registry.CloverWideDoorBlock;
import com.blockclover.stats.CloverRaceRoll;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.core.Direction.Axis;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.TriState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent.Post;
import org.jspecify.annotations.Nullable;

@EventBusSubscriber(
   modid = "blockclover"
)
public final class CloverAutoDoors {
   private static final Map<GlobalPos, CloverAutoDoors.Entry> DOORS = new HashMap<>();
   private static final Map<ServerPlayer, double[]> LAST_SCAN = new WeakHashMap<>();
   private static long costNanos;
   private static long toggleNanos;
   private static long playerTicks;
   private static long scanNanos;
   private static long tickNanos;
   private static long maxOpNanos;
   private static int toggles;
   private static int scanRuns;
   public static volatile boolean qaSuspended;
   private static final EntityTypeTest<Entity, ServerPlayer> SERVER_PLAYER_TYPE = EntityTypeTest.forClass(ServerPlayer.class);
   private static final EntityTypeTest<Entity, LivingEntity> LIVING_TYPE = EntityTypeTest.forClass(LivingEntity.class);

   private CloverAutoDoors() {
   }

   private static boolean enabled() {
      return CloverServerConfig.autoDoorsEnabled() && !qaSuspended;
   }

   @SubscribeEvent
   static void onPlayerTick(Post event) {
      if (event.getEntity() instanceof ServerPlayer player) {
         long var10 = System.nanoTime();
         long togBefore = toggleNanos;
         playerTicks++;
         if (enabled()) {
            scan(player);
         }

         long dt = System.nanoTime() - var10;
         costNanos += dt;
         long own = dt - (toggleNanos - togBefore);
         scanNanos += own;
         if (own > maxOpNanos) {
            maxOpNanos = own;
         }
      }
   }

   @Nullable
   private static LevelChunkSection nonEmptySection(LevelChunk chunk, int y) {
      int idx = chunk.getSectionIndex(y);
      if (idx >= 0 && idx < chunk.getSectionsCount()) {
         LevelChunkSection section = chunk.getSection(idx);
         return section.hasOnlyAir() ? null : section;
      } else {
         return null;
      }
   }

   private static void scan(ServerPlayer player) {
      double[] last = LAST_SCAN.get(player);
      if (last == null) {
         last = new double[]{Double.NaN, 0.0, 0.0, 0.0};
         LAST_SCAN.put(player, last);
      }

      double px = player.getX();
      double py = player.getY();
      double pz = player.getZ();
      double moved;
      if (Double.isNaN(last[0])) {
         moved = Double.MAX_VALUE;
      } else {
         double dx = px - last[0];
         double dy = py - last[1];
         double dz = pz - last[2];
         moved = dx * dx + dy * dy + dz * dz;
      }

      int ticks = (int)(++last[3]);
      if (AutoDoorRules.rescan(moved, ticks) && opener(player)) {
         last[0] = px;
         last[1] = py;
         last[2] = pz;
         last[3] = 0.0;
         scanRuns++;
         ServerLevel level = player.level();
         ServerChunkCache chunkSource = level.getChunkSource();
         double maxR = Math.max(1.8, 2.8);
         double wideColRSq = AutoDoorRules.scanColumnRadiusSq();
         double normalColRSq = 3.24;
         int minX = (int)Math.ceil(px - maxR - 0.5 - 1.0E-6);
         int maxX = (int)Math.floor(px + maxR - 0.5 + 1.0E-6);
         int minZ = (int)Math.ceil(pz - maxR - 0.5 - 1.0E-6);
         int maxZ = (int)Math.floor(pz + maxR - 0.5 + 1.0E-6);
         int baseY = Mth.floor(py + 0.25);
         int topY = baseY + 1;
         int baseLocalY = baseY & 15;
         int topLocalY = topY & 15;
         boolean sameSection = baseY >> 4 == topY >> 4;
         int minChunkX = minX >> 4;
         int maxChunkX = maxX >> 4;
         int minChunkZ = minZ >> 4;
         int maxChunkZ = maxZ >> 4;
         MutableBlockPos cursor = null;

         for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            int x0 = Math.max(minX, chunkX << 4);
            int x1 = Math.min(maxX, chunkX << 4 | 15);

            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
               LevelChunk chunk = chunkSource.getChunkNow(chunkX, chunkZ);
               if (chunk != null) {
                  LevelChunkSection sec0 = nonEmptySection(chunk, baseY);
                  LevelChunkSection sec1 = sameSection ? sec0 : nonEmptySection(chunk, topY);
                  if (sec0 != null || sec1 != null) {
                     int z0 = Math.max(minZ, chunkZ << 4);
                     int z1 = Math.min(maxZ, chunkZ << 4 | 15);

                     for (int cx = x0; cx <= x1; cx++) {
                        double cdx = cx + 0.5 - px;
                        double cdx2 = cdx * cdx;
                        int lx = cx & 15;

                        for (int cz = z0; cz <= z1; cz++) {
                           double cdz = cz + 0.5 - pz;
                           double d2 = cdx2 + cdz * cdz;
                           if (!(d2 > wideColRSq)) {
                              boolean inNormalRange = d2 <= normalColRSq;
                              int lz = cz & 15;
                              boolean skipUpperSameColumn = false;
                              if (sec0 != null) {
                                 BlockState state = sec0.getBlockState(lx, baseLocalY, lz);
                                 Block block = state.getBlock();
                                 if (inNormalRange && block instanceof DoorBlock door) {
                                    if (state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                                       skipUpperSameColumn = true;
                                    }

                                    if (!door.isOpen(state) && door.type().canOpenByHand()) {
                                       if (cursor == null) {
                                          cursor = new MutableBlockPos();
                                       }

                                       cursor.set(cx, baseY, cz);
                                       tryOpenDoor(level, player, cursor, state, door);
                                    }
                                 } else if (block instanceof CloverWideDoorBlock wide) {
                                    if ((Integer)state.getValue(wide.sectionProperty()) % 6 < 3) {
                                       skipUpperSameColumn = true;
                                    }

                                    if (!CloverWideDoorBlock.isOpen(state)) {
                                       if (cursor == null) {
                                          cursor = new MutableBlockPos();
                                       }

                                       cursor.set(cx, baseY, cz);
                                       tryOpenWide(level, player, cursor, state, wide);
                                    }
                                 }
                              }

                              if (sec1 != null && !skipUpperSameColumn) {
                                 BlockState state = sec1.getBlockState(lx, topLocalY, lz);
                                 Block block = state.getBlock();
                                 if (inNormalRange && block instanceof DoorBlock door) {
                                    if (!door.isOpen(state) && door.type().canOpenByHand()) {
                                       if (cursor == null) {
                                          cursor = new MutableBlockPos();
                                       }

                                       cursor.set(cx, topY, cz);
                                       tryOpenDoor(level, player, cursor, state, door);
                                    }
                                 } else if (block instanceof CloverWideDoorBlock wide && !CloverWideDoorBlock.isOpen(state)) {
                                    if (cursor == null) {
                                       cursor = new MutableBlockPos();
                                    }

                                    cursor.set(cx, topY, cz);
                                    tryOpenWide(level, player, cursor, state, wide);
                                 }
                              }
                           }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static void tryOpenDoor(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, DoorBlock door) {
      BlockPos lower = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? pos.immutable() : pos.below();
      BlockState lowerState = lower.equals(pos) ? state : level.getBlockState(lower);
      if (lowerState.getBlock() instanceof DoorBlock lowerDoor
         && lowerState.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER
         && !lowerDoor.isOpen(lowerState)
         && !(Boolean)lowerState.getValue(DoorBlock.POWERED)
         && near(player, lower, 1.8)
         && !DOORS.containsKey(GlobalPos.of(level.dimension(), lower))
         && player.mayInteract(level, lower)) {
         BlockPos partner = partner(level, lower, lowerState);
         if (partner != null) {
            BlockState pState = level.getBlockState(partner);
            if ((Boolean)pState.getValue(DoorBlock.OPEN)
               || (Boolean)pState.getValue(DoorBlock.POWERED)
               || DOORS.containsKey(GlobalPos.of(level.dimension(), partner))
               || !player.mayInteract(level, partner)) {
               partner = null;
            }
         }

         boolean pair = partner != null && open(level, partner, lower);
         open(level, lower, pair ? partner : null);
      }
   }

   private static void tryOpenWide(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, CloverWideDoorBlock wide) {
      Direction facing = (Direction)state.getValue(CloverWideDoorBlock.FACING);
      BlockPos midBot = wide.canonicalBottom(pos, state);
      if (nearWide(player, midBot, facing, 2.8)
         && !DOORS.containsKey(GlobalPos.of(level.dimension(), midBot))
         && player.mayInteract(level, midBot)
         && !CloverWideDoorBlock.hasNeighborSignal(level, midBot, facing)) {
         openWide(level, midBot, wide, facing);
      }
   }

   private static boolean open(ServerLevel level, BlockPos pos, @Nullable BlockPos partner) {
      BlockState state = level.getBlockState(pos);
      if (state.getBlock() instanceof DoorBlock door && !door.isOpen(state)) {
         toggle(door, level, state, pos, true);
         DOORS.put(GlobalPos.of(level.dimension(), pos), new CloverAutoDoors.Entry(level, partner, null, false));
         return true;
      } else {
         return false;
      }
   }

   private static boolean openWide(ServerLevel level, BlockPos midBot, CloverWideDoorBlock wide, Direction facing) {
      BlockState state = level.getBlockState(midBot);
      if (state.is(wide) && !CloverWideDoorBlock.isOpen(state) && state.getValue(CloverWideDoorBlock.FACING) == facing) {
         toggleWide(wide, level, state, midBot, true);
         DOORS.put(GlobalPos.of(level.dimension(), midBot), new CloverAutoDoors.Entry(level, null, facing, false));
         return true;
      } else {
         return false;
      }
   }

   private static boolean opener(ServerPlayer player) {
      return player.isAlive() && !player.isSpectator() && !CloverTaskLock.active(player) && !CloverRaceRoll.held(player) && !CloverCeremony.planted(player);
   }

   private static boolean near(Player player, BlockPos lower, double radius) {
      return AutoDoorRules.within(player.getX() - lower.getX() - 0.5, player.getY() - lower.getY(), player.getZ() - lower.getZ() - 0.5, radius);
   }

   private static boolean nearWide(Player player, BlockPos midBot, Direction facing, double radius) {
      return AutoDoorRules.withinWide(player.getX() - midBot.getX() - 0.5, player.getY() - midBot.getY(), player.getZ() - midBot.getZ() - 0.5, facing, radius);
   }

   @Nullable
   private static BlockPos partner(ServerLevel level, BlockPos lower, BlockState state) {
      boolean right = state.getValue(DoorBlock.HINGE) == DoorHingeSide.RIGHT;
      BlockPos other = lower.relative(AutoDoorRules.partnerSide((Direction)state.getValue(DoorBlock.FACING), right));
      BlockState o = level.getBlockState(other);
      return o.getBlock() instanceof DoorBlock door
            && door.type().canOpenByHand()
            && o.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER
            && AutoDoorRules.pairs(
               (Direction)state.getValue(DoorBlock.FACING), right, (Direction)o.getValue(DoorBlock.FACING), o.getValue(DoorBlock.HINGE) == DoorHingeSide.RIGHT
            )
         ? other
         : null;
   }

   private static boolean anyoneNear(ServerLevel level, BlockPos lower, @Nullable BlockPos partner) {
      List<ServerPlayer> players = level.players();
      if (players.size() > 8) {
         double pad = 3.5;
         int minX = partner == null ? lower.getX() : Math.min(lower.getX(), partner.getX());
         int maxX = partner == null ? lower.getX() : Math.max(lower.getX(), partner.getX());
         int minZ = partner == null ? lower.getZ() : Math.min(lower.getZ(), partner.getZ());
         int maxZ = partner == null ? lower.getZ() : Math.max(lower.getZ(), partner.getZ());
         AABB box = new AABB(minX + 0.5 - pad, lower.getY() - 1.0 - 0.5, minZ + 0.5 - pad, maxX + 0.5 + pad, lower.getY() + 1.0 + 2.5, maxZ + 0.5 + pad);
         List<ServerPlayer> hit = new ArrayList<>(1);
         level.getEntities(
            SERVER_PLAYER_TYPE, box, px -> px.isAlive() && !px.isSpectator() && (near(px, lower, 3.0) || partner != null && near(px, partner, 3.0)), hit, 1
         );
         return !hit.isEmpty();
      } else {
         for (int i = 0; i < players.size(); i++) {
            ServerPlayer p = players.get(i);
            if (p.isAlive() && !p.isSpectator() && (near(p, lower, 3.0) || partner != null && near(p, partner, 3.0))) {
               return true;
            }
         }

         return false;
      }
   }

   private static boolean anyoneNearWide(ServerLevel level, BlockPos midBot, Direction facing) {
      List<ServerPlayer> players = level.players();
      if (players.size() <= 8) {
         for (int i = 0; i < players.size(); i++) {
            ServerPlayer p = players.get(i);
            if (p.isAlive() && !p.isSpectator() && nearWide(p, midBot, facing, 4.0)) {
               return true;
            }
         }

         return false;
      } else {
         double pad = 4.5;
         double xPad = facing.getAxis() == Axis.Z ? pad + 1.0 : pad;
         double zPad = facing.getAxis() == Axis.X ? pad + 1.0 : pad;
         AABB box = new AABB(
            midBot.getX() + 0.5 - xPad,
            midBot.getY() + -1.25 - 0.5,
            midBot.getZ() + 0.5 - zPad,
            midBot.getX() + 0.5 + xPad,
            midBot.getY() + 1.5 + 2.5,
            midBot.getZ() + 0.5 + zPad
         );
         List<ServerPlayer> hit = new ArrayList<>(1);
         level.getEntities(SERVER_PLAYER_TYPE, box, px -> px.isAlive() && !px.isSpectator() && nearWide(px, midBot, facing, 4.0), hit, 1);
         return !hit.isEmpty();
      }
   }

   private static boolean doorwayClear(ServerLevel level, BlockPos lower) {
      List<LivingEntity> hit = new ArrayList<>(1);
      level.getEntities(LIVING_TYPE, new AABB(lower).expandTowards(0.0, 1.0, 0.0), e -> e.isAlive() && !e.isSpectator(), hit, 1);
      return hit.isEmpty();
   }

   public static boolean wideDoorwayClear(ServerLevel level, BlockPos midBot, Direction facing) {
      List<LivingEntity> hit = new ArrayList<>(1);
      level.getEntities(LIVING_TYPE, CloverWideDoorBlock.doorwayBox(midBot, facing), e -> e.isAlive() && !e.isSpectator(), hit, 1);
      return hit.isEmpty();
   }

   @SubscribeEvent
   static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
      if (!DOORS.isEmpty()) {
         long start = System.nanoTime();
         long togBefore = toggleNanos;
         if (!enabled()) {
            DOORS.clear();
         } else {
            int tick = event.getServer().getTickCount();
            boolean checkWaiting = (tick & 7) == 0;
            if (DOORS.size() > 1) {
               for (Map.Entry<GlobalPos, CloverAutoDoors.Entry> e : DOORS.entrySet()) {
                  CloverAutoDoors.Entry entry = e.getValue();
                  boolean near = entry.isWide()
                     ? anyoneNearWide(entry.level, e.getKey().pos(), entry.wideFacing)
                     : anyoneNear(entry.level, e.getKey().pos(), entry.partner);
                  entry.idle = AutoDoorRules.idle(entry.idle, near);
               }
            }

            Iterator<Map.Entry<GlobalPos, CloverAutoDoors.Entry>> it = DOORS.entrySet().iterator();
            boolean singlePass = DOORS.size() == 1;

            while (it.hasNext()) {
               Map.Entry<GlobalPos, CloverAutoDoors.Entry> e = it.next();
               CloverAutoDoors.Entry entry = e.getValue();
               ServerLevel level = entry.level;
               BlockPos pos = e.getKey().pos();
               if (singlePass) {
                  boolean near = entry.isWide() ? anyoneNearWide(level, pos, entry.wideFacing) : anyoneNear(level, pos, entry.partner);
                  entry.idle = AutoDoorRules.idle(entry.idle, near);
               }

               if (entry.manual) {
                  if (entry.idle > 0) {
                     it.remove();
                  }
               } else {
                  boolean due = entry.idle >= 15;
                  boolean dueCheck = due && (entry.idle - 15 & 3) == 0;
                  if (dueCheck || checkWaiting) {
                     LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                     if (chunk == null) {
                        it.remove();
                     } else {
                        BlockState state = chunk.getBlockState(pos);
                        if (entry.isWide()) {
                           if (!(state.getBlock() instanceof CloverWideDoorBlock wide && state.getValue(CloverWideDoorBlock.FACING) == entry.wideFacing)) {
                              it.remove();
                           } else if (dueCheck && CloverWideDoorBlock.hasNeighborSignal(level, pos, entry.wideFacing)) {
                              it.remove();
                           } else {
                              boolean clear = !dueCheck || wideDoorwayClear(level, pos, entry.wideFacing);
                              switch (AutoDoorRules.step(false, CloverWideDoorBlock.isOpen(state), dueCheck ? entry.idle : 0, clear)) {
                                 case KEEP:
                                 default:
                                    break;
                                 case FORGET:
                                    it.remove();
                                    break;
                                 case CLOSE:
                                    toggleWide(wide, level, state, pos, false);
                                    it.remove();
                              }
                           }
                        } else if (!(state.getBlock() instanceof DoorBlock door)) {
                           it.remove();
                        } else {
                           boolean pPowered = (Boolean)state.getValue(DoorBlock.POWERED);
                           if (!pPowered && entry.partner != null) {
                              LevelChunk pChunk = entry.partner.getX() >> 4 == pos.getX() >> 4 && entry.partner.getZ() >> 4 == pos.getZ() >> 4
                                 ? chunk
                                 : level.getChunkSource().getChunkNow(entry.partner.getX() >> 4, entry.partner.getZ() >> 4);
                              pPowered = pChunk != null && (Boolean)pChunk.getBlockState(entry.partner).getValueOrElse(DoorBlock.POWERED, false);
                           }

                           if (pPowered) {
                              it.remove();
                           } else {
                              boolean clear = !dueCheck || doorwayClear(level, pos) && (entry.partner == null || doorwayClear(level, entry.partner));
                              switch (AutoDoorRules.step(false, door.isOpen(state), dueCheck ? entry.idle : 0, clear)) {
                                 case KEEP:
                                 default:
                                    break;
                                 case FORGET:
                                    it.remove();
                                    break;
                                 case CLOSE:
                                    toggle(door, level, state, pos, false);
                                    it.remove();
                              }
                           }
                        }
                     }
                  }
               }
            }

            long dt = System.nanoTime() - start;
            costNanos += dt;
            long own = dt - (toggleNanos - togBefore);
            tickNanos += own;
            if (own > maxOpNanos) {
               maxOpNanos = own;
            }
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   static void onUse(RightClickBlock event) {
      if (event.getLevel() instanceof ServerLevel level && event.getUseBlock() != TriState.FALSE && enabled()) {
         BlockState state = level.getBlockState(event.getPos());
         Player player = event.getEntity();
         if (!player.isSpectator()) {
            if (event.getUseBlock() == TriState.TRUE
               || !player.isSecondaryUseActive()
               || player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty()) {
               if (state.getBlock() instanceof CloverWideDoorBlock wide) {
                  BlockPos midBot = wide.canonicalBottom(event.getPos(), state);
                  Direction facing = (Direction)state.getValue(CloverWideDoorBlock.FACING);
                  DOORS.put(GlobalPos.of(level.dimension(), midBot), new CloverAutoDoors.Entry(level, null, facing, true));
               } else if (state.getBlock() instanceof DoorBlock door && door.type().canOpenByHand()) {
                  BlockPos lower = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER ? event.getPos().immutable() : event.getPos().below();
                  BlockPos partner = partner(level, lower, level.getBlockState(lower));
                  DOORS.put(GlobalPos.of(level.dimension(), lower), new CloverAutoDoors.Entry(level, partner, null, true));
                  if (partner != null) {
                     DOORS.put(GlobalPos.of(level.dimension(), partner), new CloverAutoDoors.Entry(level, lower, null, true));
                  }
               }
            }
         }
      }
   }

   public static boolean residentHandsOver(ServerLevel level, BlockPos pos) {
      if (!enabled()) {
         return false;
      } else {
         BlockState state = level.getBlockState(pos);
         if (state.getBlock() instanceof CloverWideDoorBlock wide) {
            BlockPos midBot = wide.canonicalBottom(pos, state);
            Direction facing = (Direction)state.getValue(CloverWideDoorBlock.FACING);
            GlobalPos key = GlobalPos.of(level.dimension(), midBot);
            CloverAutoDoors.Entry held = DOORS.get(key);
            if (held != null) {
               return !held.manual;
            } else if (!anyoneNearWide(level, midBot, facing)) {
               return false;
            } else {
               DOORS.put(key, new CloverAutoDoors.Entry(level, null, facing, false));
               return true;
            }
         } else {
            BlockPos lower = state.hasProperty(DoorBlock.HALF) && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos.immutable();
            GlobalPos key = GlobalPos.of(level.dimension(), lower);
            CloverAutoDoors.Entry held = DOORS.get(key);
            if (held != null) {
               return !held.manual;
            } else if (!anyoneNear(level, lower, null)) {
               return false;
            } else {
               DOORS.put(key, new CloverAutoDoors.Entry(level, null, null, false));
               return true;
            }
         }
      }
   }

   public static boolean tracked(ServerLevel level, BlockPos lower) {
      return DOORS.containsKey(GlobalPos.of(level.dimension(), lower));
   }

   private static void toggle(DoorBlock door, ServerLevel level, BlockState state, BlockPos pos, boolean open) {
      long start = System.nanoTime();
      door.setOpen(null, level, state, pos, open);
      toggleNanos = toggleNanos + (System.nanoTime() - start);
      toggles++;
   }

   private static void toggleWide(CloverWideDoorBlock wide, ServerLevel level, BlockState state, BlockPos midBot, boolean open) {
      long start = System.nanoTime();
      wide.setOpen(null, level, state, midBot, open);
      toggleNanos = toggleNanos + (System.nanoTime() - start);
      toggles++;
   }

   public static double costPerPlayerTickNanos() {
      return playerTicks == 0L ? 0.0 : (double)(costNanos - toggleNanos) / playerTicks;
   }

   public static String costReport() {
      return String.format(
         "%.0f ns own work per player tick over %d player ticks (scan %.0f us / %d runs, tick %.0f us, max %.0f us); %d door setOpen calls, %.0f us each",
         costPerPlayerTickNanos(),
         playerTicks,
         scanNanos / 1000.0,
         scanRuns,
         tickNanos / 1000.0,
         maxOpNanos / 1000.0,
         toggles,
         toggles == 0 ? 0.0 : toggleNanos / 1000.0 / toggles
      );
   }

   public static void resetCost() {
      costNanos = 0L;
      toggleNanos = 0L;
      playerTicks = 0L;
      toggles = 0;
      scanNanos = 0L;
      tickNanos = 0L;
      maxOpNanos = 0L;
      scanRuns = 0;
   }

   @SubscribeEvent
   static void onStopping(ServerStoppingEvent event) {
      for (Map.Entry<GlobalPos, CloverAutoDoors.Entry> e : DOORS.entrySet()) {
         ServerLevel level = event.getServer().getLevel(e.getKey().dimension());
         BlockPos pos = e.getKey().pos();
         CloverAutoDoors.Entry entry = e.getValue();
         if (!entry.manual && level != null && level.isLoaded(pos)) {
            BlockState state = level.getBlockState(pos);
            if (entry.isWide()) {
               if (state.getBlock() instanceof CloverWideDoorBlock wide
                  && CloverWideDoorBlock.isOpen(state)
                  && state.getValue(CloverWideDoorBlock.FACING) == entry.wideFacing
                  && wideDoorwayClear(level, pos, entry.wideFacing)) {
                  wide.setOpen(null, level, state, pos, false);
               }
            } else if (state.getBlock() instanceof DoorBlock door && door.isOpen(state) && doorwayClear(level, pos)) {
               door.setOpen(null, level, state, pos, false);
            }
         }
      }

      DOORS.clear();
      LAST_SCAN.clear();
   }

   private static final class Entry {
      final ServerLevel level;
      @Nullable
      final BlockPos partner;
      @Nullable
      final Direction wideFacing;
      boolean manual;
      int idle;

      Entry(ServerLevel level, @Nullable BlockPos partner, @Nullable Direction wideFacing, boolean manual) {
         this.level = level;
         this.partner = partner;
         this.wideFacing = wideFacing;
         this.manual = manual;
      }

      boolean isWide() {
         return this.wideFacing != null;
      }
   }
}
