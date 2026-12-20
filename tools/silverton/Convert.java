import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Converts crop.bin (legacy ids) to a 1.20.1 structure .nbt. Usage: java Convert.java baseY out.nbt */
public class Convert {
    static int W, L, H;
    static short[] ids;
    static Map<String, Integer> unknown = new TreeMap<>();

    static int id(int x, int y, int z) { if (x < 0 || z < 0 || y < 0 || x >= W || z >= L || y >= H) return 0; return ids[x + W * z + W * L * y] >> 4; }
    static int dat(int x, int y, int z) { if (x < 0 || z < 0 || y < 0 || x >= W || z >= L || y >= H) return 0; return ids[x + W * z + W * L * y] & 15; }

    static final String[] COLORS = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"};
    static final String[] WOODS = {"oak", "spruce", "birch", "jungle", "acacia", "dark_oak"};
    static final String[] DIRS4 = {"east", "south", "west", "north"};

    static String s(String name, String... kv) {
        StringBuilder sb = new StringBuilder("minecraft:" + name);
        for (int i = 0; i < kv.length; i += 2) sb.append(i == 0 ? "[" : ",").append(kv[i]).append("=").append(kv[i + 1]);
        if (kv.length > 0) sb.append("]");
        return sb.toString();
    }

    static boolean solid(int id) {
        switch (id) { case 1: case 2: case 3: case 4: case 5: case 7: case 12: case 13: case 14: case 15: case 16: case 17: case 21: case 24: case 35: case 41: case 42: case 43: case 45: case 47: case 48: case 49: case 57: case 58: case 82: case 87: case 98: case 112: case 121: case 125: case 133: case 155: case 159: case 162: case 172: case 173: case 170: case 61: case 62: case 54: case 146: case 97: case 80: case 3 + 1000: return true; }
        return false;
    }

    static String slabMat(int d) {
        switch (d & 7) { case 0: return "smooth_stone_slab"; case 1: return "sandstone_slab"; case 2: return "oak_slab"; case 3: return "cobblestone_slab"; case 4: return "brick_slab"; case 5: return "stone_brick_slab"; case 6: return "nether_brick_slab"; default: return "quartz_slab"; }
    }

    static String stairs(String mat, int d) {
        String[] f = {"east", "west", "south", "north"};
        return s(mat + "_stairs", "facing", f[d & 3], "half", (d & 4) != 0 ? "top" : "bottom", "shape", "straight", "waterlogged", "false");
    }

    static String convert(int x, int y, int z, int i, int d) {
        switch (i) {
            case 0: return null;
            case 1: { String[] n = {"stone", "granite", "polished_granite", "diorite", "polished_diorite", "andesite", "polished_andesite"}; return s(n[Math.min(d, 6)]); }
            case 2: return s("grass_block", "snowy", "false");
            case 3: return s(d == 1 ? "coarse_dirt" : d == 2 ? "podzol" : "dirt");
            case 4: return s("cobblestone");
            case 5: return s(WOODS[Math.min(d, 5)] + "_planks");
            case 6: return s(WOODS[Math.min(d & 7, 5)] + "_sapling", "stage", "0");
            case 7: return s("bedrock");
            case 8: case 9: return s("water", "level", String.valueOf(d));
            case 10: case 11: return s("lava", "level", String.valueOf(d));
            case 12: return s(d == 1 ? "red_sand" : "sand");
            case 13: return s("gravel");
            case 14: return s("gold_ore");
            case 15: return s("iron_ore");
            case 16: return s("coal_ore");
            case 17: { int t = d & 3, a = d & 12; String w = WOODS[t]; if (a == 12) return s(w + "_wood", "axis", "y"); return s(w + "_log", "axis", a == 4 ? "x" : a == 8 ? "z" : "y"); }
            case 162: { int t = d & 1, a = d & 12; String w = WOODS[4 + t]; if (a == 12) return s(w + "_wood", "axis", "y"); return s(w + "_log", "axis", a == 4 ? "x" : a == 8 ? "z" : "y"); }
            case 18: return s(WOODS[d & 3] + "_leaves", "distance", "1", "persistent", "true", "waterlogged", "false");
            case 161: return s(WOODS[4 + (d & 1)] + "_leaves", "distance", "1", "persistent", "true", "waterlogged", "false");
            case 20: return s("glass");
            case 21: return s("lapis_ore");
            case 24: return s(d == 1 ? "chiseled_sandstone" : d == 2 ? "cut_sandstone" : "sandstone");
            case 30: return s("cobweb");
            case 31: return d == 2 ? s("fern") : d == 0 ? s("dead_bush") : s("grass");
            case 32: return s("dead_bush");
            case 35: return s(COLORS[d] + "_wool");
            case 37: return s("dandelion");
            case 38: { String[] n = {"poppy", "blue_orchid", "allium", "azure_bluet", "red_tulip", "orange_tulip", "white_tulip", "pink_tulip", "oxeye_daisy"}; return s(n[Math.min(d, 8)]); }
            case 39: return s("brown_mushroom");
            case 40: return s("red_mushroom");
            case 41: return s("gold_block");
            case 42: return s("iron_block");
            case 43: { String[] n = {"smooth_stone", "sandstone", "oak_planks", "cobblestone", "bricks", "stone_bricks", "nether_bricks", "quartz_block"}; return s(n[d & 7]); }
            case 44: if ((d & 7) == 2) { return s("oak_slab", "type", (d & 8) != 0 ? "top" : "bottom", "waterlogged", "false"); } return s(slabMat(d), "type", (d & 8) != 0 ? "top" : "bottom", "waterlogged", "false");
            case 45: return s("bricks");
            case 46: return s("tnt");
            case 47: return s("bookshelf");
            case 48: return s("mossy_cobblestone");
            case 49: return s("obsidian");
            case 50: { if (d == 5 || d == 0) return s("torch"); String[] f = {"", "east", "west", "south", "north"}; return s("wall_torch", "facing", f[d]); }
            case 51: return null;
            case 53: return stairs("oak", d);
            case 134: return stairs("spruce", d);
            case 135: return stairs("birch", d);
            case 136: return stairs("jungle", d);
            case 163: return stairs("acacia", d);
            case 164: return stairs("dark_oak", d);
            case 67: return stairs("cobblestone", d);
            case 108: return stairs("brick", d);
            case 109: return stairs("stone_brick", d);
            case 114: return stairs("nether_brick", d);
            case 128: return stairs("sandstone", d);
            case 156: return stairs("quartz", d);
            case 54: case 146: { String[] f = {"", "", "north", "south", "west", "east"}; return s(i == 54 ? "chest" : "trapped_chest", "facing", f[Math.max(2, Math.min(5, d))], "type", "single", "waterlogged", "false"); }
            case 58: return s("crafting_table");
            case 59: return s("wheat", "age", String.valueOf(d & 7));
            case 60: return s("farmland", "moisture", "7");
            case 61: case 62: { String[] f = {"", "", "north", "south", "west", "east"}; return s("furnace", "facing", f[Math.max(2, Math.min(5, d))], "lit", i == 62 ? "true" : "false"); }
            case 63: return s("oak_sign", "rotation", String.valueOf(d), "waterlogged", "false");
            case 68: { String[] f = {"", "", "north", "south", "west", "east"}; return s("oak_wall_sign", "facing", f[Math.max(2, Math.min(5, d))], "waterlogged", "false"); }
            case 64: case 193: case 194: case 195: case 196: case 197: case 71: {
                String mat = i == 64 ? "oak" : i == 71 ? "iron" : new String[]{"spruce", "birch", "jungle", "acacia", "dark_oak"}[i - 193];
                if ((d & 8) != 0) return null; // handled together with lower
                int up = dat(x, y + 1, z);
                String hinge = (up & 1) != 0 ? "right" : "left";
                return s(mat + "_door", "facing", DIRS4[d & 3], "half", "lower", "hinge", hinge, "open", (d & 4) != 0 ? "true" : "false", "powered", "false");
            }
            case 65: { String[] f = {"", "", "north", "south", "west", "east"}; return s("ladder", "facing", f[Math.max(2, Math.min(5, d))], "waterlogged", "false"); }
            case 66: { String[] sh = {"north_south", "east_west", "ascending_east", "ascending_west", "ascending_north", "ascending_south", "south_east", "south_west", "north_west", "north_east"}; return s("rail", "shape", sh[Math.min(d, 9)], "waterlogged", "false"); }
            case 27: { String[] sh = {"north_south", "east_west", "ascending_east", "ascending_west", "ascending_north", "ascending_south"}; return s("powered_rail", "shape", sh[Math.min(d & 7, 5)], "powered", "false", "waterlogged", "false"); }
            case 69: return s("lever", "face", "wall", "facing", "north", "powered", "false");
            case 70: return s("stone_pressure_plate", "powered", "false");
            case 72: return s("oak_pressure_plate", "powered", "false");
            case 77: case 143: return s(i == 77 ? "stone_button" : "oak_button", "face", "wall", "facing", "north", "powered", "false");
            case 75: case 76: return s("redstone_wall_torch", "facing", "north", "lit", "false");
            case 78: return s("snow", "layers", String.valueOf(Math.min(8, (d & 7) + 1)));
            case 80: return s("snow_block");
            case 81: return s("cactus", "age", String.valueOf(d));
            case 82: return s("clay");
            case 83: return s("sugar_cane", "age", "0");
            case 85: case 188: case 189: case 190: case 191: case 192: {
                String mat = i == 85 ? new String[]{"oak", "spruce", "birch", "jungle", "acacia", "dark_oak"}[Math.min(d, 5)] : new String[]{"spruce", "birch", "jungle", "dark_oak", "acacia"}[i - 188];
                return s(mat + "_fence", "north", fc(x, y, z - 1, i), "south", fc(x, y, z + 1, i), "east", fc(x + 1, y, z, i), "west", fc(x - 1, y, z, i), "waterlogged", "false");
            }
            case 107: case 183: case 184: case 185: case 186: case 187: {
                String mat = i == 107 ? "oak" : new String[]{"spruce", "birch", "jungle", "dark_oak", "acacia"}[i - 183];
                String[] f = {"south", "west", "north", "east"};
                return s(mat + "_fence_gate", "facing", f[d & 3], "open", (d & 4) != 0 ? "true" : "false", "in_wall", "false", "powered", "false");
            }
            case 87: return s("netherrack");
            case 88: return s("soul_sand");
            case 92: return s("cake", "bites", String.valueOf(Math.min(d, 6)));
            case 96: { String[] f = {"north", "south", "west", "east"}; return s("oak_trapdoor", "facing", f[d & 3], "half", (d & 8) != 0 ? "top" : "bottom", "open", (d & 4) != 0 ? "true" : "false", "powered", "false", "waterlogged", "false"); }
            case 97: return s("stone");
            case 98: { String[] n = {"stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks", "chiseled_stone_bricks"}; return s(n[d & 3]); }
            case 101: return pane("iron_bars", x, y, z, i);
            case 102: return pane("glass_pane", x, y, z, i);
            case 160: return pane(COLORS[d] + "_stained_glass_pane", x, y, z, i);
            case 95: return s(COLORS[d] + "_stained_glass");
            case 106: return s("vine", "north", (d & 4) != 0 ? "true" : "false", "south", (d & 1) != 0 ? "true" : "false", "east", (d & 8) != 0 ? "true" : "false", "west", (d & 2) != 0 ? "true" : "false", "up", "false");
            case 112: return s("nether_bricks");
            case 113: return s("nether_brick_fence", "north", "false", "south", "false", "east", "false", "west", "false", "waterlogged", "false");
            case 117: return s("brewing_stand", "has_bottle_0", "false", "has_bottle_1", "false", "has_bottle_2", "false");
            case 118: return d == 0 ? s("cauldron") : s("water_cauldron", "level", String.valueOf(Math.min(3, d)));
            case 121: return s("end_stone");
            case 125: return s(WOODS[Math.min(d, 5)] + "_planks");
            case 126: return s(WOODS[Math.min(d & 7, 5)] + "_slab", "type", (d & 8) != 0 ? "top" : "bottom", "waterlogged", "false");
            case 131: return s("tripwire_hook", "attached", "false", "facing", DIRS4[(d & 3 + 3) % 4].equals("") ? "north" : new String[]{"south", "west", "north", "east"}[d & 3], "powered", "false");
            case 133: return s("emerald_block");
            case 139: return wall("cobblestone_wall", x, y, z, d);
            case 140: return s("flower_pot");
            case 145: { String[] f = {"south", "west", "north", "east"}; int dm = d >> 2; return s(dm == 0 ? "anvil" : dm == 1 ? "chipped_anvil" : "damaged_anvil", "facing", f[d & 3]); }
            case 155: return s(d == 1 ? "chiseled_quartz_block" : d >= 2 ? "quartz_pillar" : "quartz_block");
            case 158: return s("dropper", "facing", "north", "triggered", "false");
            case 159: return s(COLORS[d] + "_terracotta");
            case 171: return s(COLORS[d] + "_carpet");
            case 172: return s("terracotta");
            case 173: return s("coal_block");
            case 170: return s("hay_block", "axis", (d & 12) == 4 ? "x" : (d & 12) == 8 ? "z" : "y");
            case 174: return s("packed_ice");
            case 175: {
                if ((d & 8) != 0) return null; // upper half handled with lower
                String[] n = {"sunflower", "lilac", "tall_grass", "large_fern", "rose_bush", "peony"};
                return s(n[Math.min(d & 7, 5)], "half", "lower");
            }
            case 23: return s("dispenser", "facing", "north", "triggered", "false");
            case 25: return s("note_block", "instrument", "harp", "note", "0", "powered", "false");
            case 26: { String[] f = {"south", "west", "north", "east"}; return s("red_bed", "facing", f[d & 3], "occupied", "false", "part", (d & 8) != 0 ? "head" : "foot"); }
            case 29: case 33: return s(i == 29 ? "sticky_piston" : "piston", "extended", "false", "facing", "up");
            case 55: return s("redstone_wire", "east", "none", "north", "none", "power", "0", "south", "none", "west", "none");
            case 56: return s("diamond_ore");
            case 57: return s("diamond_block");
            case 73: case 74: return s("redstone_ore", "lit", "false");
            case 79: return s("ice");
            case 84: return s("jukebox", "has_record", "false");
            case 86: return s("carved_pumpkin", "facing", "south");
            case 91: return s("jack_o_lantern", "facing", "south");
            case 103: return s("melon");
            case 100: return s("red_mushroom_block", "north", "true", "south", "true", "east", "true", "west", "true", "up", "true", "down", "true");
            case 99: return s("brown_mushroom_block", "north", "true", "south", "true", "east", "true", "west", "true", "up", "true", "down", "true");
            case 129: return s("emerald_ore");
            case 130: return s("ender_chest", "facing", "north", "waterlogged", "false");
            case 22: return s("lapis_block");
            case 19: return s("sponge");
            case 52: return s("spawner");
            case 89: return s("glowstone");
            case 169: return s("sea_lantern");
            case 152: return s("redstone_block");
            case 153: return s("nether_quartz_ore");
            case 165: return s("slime_block");
            case 166: return s("barrier");
            case 168: return s(d == 1 ? "prismarine_bricks" : d == 2 ? "dark_prismarine" : "prismarine");
            case 179: return s(d == 1 ? "chiseled_red_sandstone" : d == 2 ? "cut_red_sandstone" : "red_sandstone");
            case 180: return stairs("red_sandstone", d);
            case 181: case 182: return s("red_sandstone_slab", "type", i == 181 ? "double" : (d & 8) != 0 ? "top" : "bottom", "waterlogged", "false");
            case 198: return s("end_rod", "facing", "up");
            case 201: return s("purpur_block");
            case 206: return s("end_stone_bricks");
            case 213: return s("magma_block");
            case 214: return s("nether_wart_block");
            case 215: return s("red_nether_bricks");
            case 216: return s("bone_block", "axis", "y");
            case 251: return s(COLORS[d] + "_concrete");
            case 252: return s(COLORS[d] + "_concrete_powder");
            case 154: return s("hopper", "enabled", "true", "facing", "down");
            case 147: return s("light_weighted_pressure_plate", "power", "0");
            case 148: return s("heavy_weighted_pressure_plate", "power", "0");
            case 149: case 150: return s("comparator", "facing", "north", "mode", "compare", "powered", "false");
            case 93: case 94: return s("repeater", "delay", "1", "facing", "north", "locked", "false", "powered", "false");
            case 151: case 178: return s("daylight_detector", "inverted", "false", "power", "0");
            case 144: case 34: case 36: case 122: case 138: case 137: case 120: case 141: case 142: case 28: case 109 + 1000: return null;
            case 119: case 90: case 115: return null;
            default: unknown.merge(i + ":" + d, 1, Integer::sum); return null;
        }
    }

    static String fc(int x, int y, int z, int self) {
        int n = id(x, y, z);
        boolean c = n == self || n == 107 || (n >= 183 && n <= 187) || solid(n) && n != 5 + 1000;
        if (n == 85 && self != 85) c = false;
        return c ? "true" : "false";
    }

    static String pane(String name, int x, int y, int z, int self) {
        return s(name, "north", pc(x, y, z - 1), "south", pc(x, y, z + 1), "east", pc(x + 1, y, z), "west", pc(x - 1, y, z), "waterlogged", "false");
    }

    static String pc(int x, int y, int z) { int n = id(x, y, z); return (n == 101 || n == 102 || n == 160 || n == 20 || n == 95 || solid(n)) ? "true" : "false"; }

    static String wall(String name, int x, int y, int z, int d) {
        boolean n = wcn(x, y, z - 1), so = wcn(x, y, z + 1), e = wcn(x + 1, y, z), w = wcn(x - 1, y, z);
        boolean up = !((n && so && !e && !w) || (!n && !so && e && w)) || id(x, y + 1, z) != 0;
        return s(name, "east", e ? "low" : "none", "north", n ? "low" : "none", "south", so ? "low" : "none", "west", w ? "low" : "none", "up", up ? "true" : "false", "waterlogged", "false");
    }

    static boolean wcn(int x, int y, int z) { int n = id(x, y, z); return n == 139 || solid(n) || n == 107; }

    // upper halves
    static String upper(int x, int y, int z, int i, int d) {
        if (i == 64 || i == 71 || (i >= 193 && i <= 197)) {
            if ((d & 8) == 0) return null;
            int lo = id(x, y - 1, z), ld = dat(x, y - 1, z);
            String mat = lo == 64 ? "oak" : lo == 71 ? "iron" : lo >= 193 && lo <= 197 ? new String[]{"spruce", "birch", "jungle", "acacia", "dark_oak"}[lo - 193] : "oak";
            return s(mat + "_door", "facing", DIRS4[ld & 3], "half", "upper", "hinge", (d & 1) != 0 ? "right" : "left", "open", (ld & 4) != 0 ? "true" : "false", "powered", "false");
        }
        if (i == 175 && (d & 8) != 0) {
            int lo = id(x, y - 1, z), ld = dat(x, y - 1, z);
            String[] n = {"sunflower", "lilac", "tall_grass", "large_fern", "rose_bush", "peony"};
            if (lo != 175) return null;
            return s(n[Math.min(ld & 7, 5)], "half", "upper");
        }
        return null;
    }

    static void wInt(DataOutputStream o, int v) throws IOException { o.writeInt(v); }

    static void name(DataOutputStream o, int type, String n) throws IOException { o.writeByte(type); o.writeUTF(n); }

    public static void main(String[] a) throws Exception {
        int baseY = Integer.parseInt(a[0]);
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream("crop.bin")))) {
            W = in.readInt(); L = in.readInt(); H = in.readInt();
            ids = new short[W * L * H];
            for (int i = 0; i < ids.length; i++) ids[i] = in.readShort();
        }
        int topY = 0;
        for (int i = 0; i < ids.length; i++) if ((ids[i] >> 4) != 0) topY = Math.max(topY, i / (W * L));
        int sizeY = topY - baseY + 1;
        int R = 3; int sx = W, sy = sizeY, sz = L;
        boolean[] open = new boolean[sx * sy * sz];
        for (int y = 0; y < sy; y++) for (int z = 0; z < sz; z++) for (int x = 0; x < sx; x++) { int n = id(x, y + baseY, z); open[x + sx * z + sx * sz * y] = !(solid(n) && n != 0) && !(y == 0); }
        boolean[] cur = open;
        for (int axis = 0; axis < 3; axis++) { boolean[] nx = new boolean[cur.length]; for (int y = 0; y < sy; y++) for (int z = 0; z < sz; z++) for (int x = 0; x < sx; x++) { boolean f = false; for (int k = -R; k <= R && !f; k++) { int xx = x + (axis == 0 ? k : 0), yy = y + (axis == 1 ? k : 0), zz = z + (axis == 2 ? k : 0); if (xx < 0 || yy < 0 || zz < 0 || xx >= sx || yy >= sy || zz >= sz) { continue; } if (cur[xx + sx * zz + sx * sz * yy]) f = true; } nx[x + sx * z + sx * sz * y] = f; } cur = nx; }
        final boolean[] keep = cur;
        Map<String, Integer> pal = new LinkedHashMap<>();
        List<int[]> blocks = new ArrayList<>();
        for (int y = baseY; y <= topY; y++) for (int z = 0; z < L; z++) for (int x = 0; x < W; x++) {
            int v = ids[x + W * z + W * L * y];
            int i = v >> 4, d = v & 15;
            if (y - baseY > 16 && (i == 1 || i == 2 || i == 3 || i == 12 || i == 13 || ((i == 159 || i == 172) && y - baseY > 36))) continue;
            if (i == 0 || !keep[x + sx * z + sx * sz * (y - baseY)]) continue;
            String st = upper(x, y, z, i, d);
            if (st == null) st = convert(x, y, z, i, d);
            if (st == null) continue;
            if (st.equals("minecraft:stone") && i == 1 && d == 3 && false) continue;
            int p = pal.computeIfAbsent(st, k -> pal.size());
            blocks.add(new int[]{x, y - baseY, z, p});
        }
        System.out.println("size " + W + "x" + sizeY + "x" + L + " blocks=" + blocks.size() + " palette=" + pal.size());
        System.out.println("unknown=" + unknown);
        try (DataOutputStream o = new DataOutputStream(new GZIPOutputStream(new BufferedOutputStream(new FileOutputStream(a[1]))))) {
            name(o, 10, ""); 
            name(o, 3, "DataVersion"); o.writeInt(3465);
            name(o, 9, "size"); o.writeByte(3); o.writeInt(3); o.writeInt(W); o.writeInt(sizeY); o.writeInt(L);
            name(o, 9, "entities"); o.writeByte(10); o.writeInt(0);
            name(o, 9, "palette"); o.writeByte(10); o.writeInt(pal.size());
            for (String st : pal.keySet()) {
                int br = st.indexOf('[');
                String nm = br < 0 ? st : st.substring(0, br);
                name(o, 8, "Name"); o.writeUTF(nm);
                if (br >= 0) {
                    name(o, 10, "Properties");
                    for (String kv : st.substring(br + 1, st.length() - 1).split(",")) { String[] p = kv.split("="); name(o, 8, p[0]); o.writeUTF(p[1]); }
                    o.writeByte(0);
                }
                o.writeByte(0);
            }
            name(o, 9, "blocks"); o.writeByte(10); o.writeInt(blocks.size());
            for (int[] b : blocks) {
                name(o, 3, "state"); o.writeInt(b[3]);
                name(o, 9, "pos"); o.writeByte(3); o.writeInt(3); o.writeInt(b[0]); o.writeInt(b[1]); o.writeInt(b[2]);
                o.writeByte(0);
            }
            o.writeByte(0);
        }
    }
}


