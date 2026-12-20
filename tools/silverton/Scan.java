import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public class Scan {
    // minimal NBT: returns Map for compounds, List for lists, byte[]/int[] arrays, boxed prims
    static Object read(DataInputStream in, int type) throws IOException {
        switch (type) {
            case 1: return in.readByte();
            case 2: return in.readShort();
            case 3: return in.readInt();
            case 4: return in.readLong();
            case 5: return in.readFloat();
            case 6: return in.readDouble();
            case 7: { byte[] b = new byte[in.readInt()]; in.readFully(b); return b; }
            case 8: return in.readUTF();
            case 9: { int t = in.readByte(); int n = in.readInt(); List<Object> l = new ArrayList<>(); for (int i = 0; i < n; i++) l.add(read(in, t)); return l; }
            case 10: { Map<String, Object> m = new HashMap<>(); while (true) { int t = in.readByte(); if (t == 0) break; String k = in.readUTF(); m.put(k, read(in, t)); } return m; }
            case 11: { int[] a = new int[in.readInt()]; for (int i = 0; i < a.length; i++) a[i] = in.readInt(); return a; }
            case 12: { long[] a = new long[in.readInt()]; for (int i = 0; i < a.length; i++) a[i] = in.readLong(); return a; }
        }
        throw new IOException("bad tag " + type);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> readChunk(RandomAccessFile f, int idx) throws IOException {
        f.seek(idx * 4L);
        int off = f.readInt();
        if (off == 0) return null;
        long pos = (off >> 8) * 4096L;
        f.seek(pos);
        int len = f.readInt();
        int comp = f.readByte();
        byte[] b = new byte[len - 1];
        f.readFully(b);
        InputStream is = comp == 2 ? new InflaterInputStream(new ByteArrayInputStream(b)) : new GZIPInputStream(new ByteArrayInputStream(b));
        DataInputStream in = new DataInputStream(new BufferedInputStream(is));
        in.readByte(); in.readUTF();
        return (Map<String, Object>) read(in, 10);
    }

    static boolean manMade(int id) {
        switch (id) { case 5: case 53: case 134: case 135: case 136: case 163: case 164: case 85: case 188: case 189: case 190: case 191: case 192: case 64: case 193: case 194: case 195: case 196: case 197: case 102: case 160:
            return true; }
        return false;
    }

    @SuppressWarnings("unchecked")
    public static void main(String[] a) throws Exception {
        Map<String, Integer> grid = new TreeMap<>();
        int minX = 1 << 30, maxX = -(1 << 30), minZ = 1 << 30, maxZ = -(1 << 30);
        for (File rf : new File(a[0]).listFiles((d, n) -> n.endsWith(".mca"))) {
            String[] p = rf.getName().split("\\.");
            int rx = Integer.parseInt(p[1]), rz = Integer.parseInt(p[2]);
            try (RandomAccessFile f = new RandomAccessFile(rf, "r")) {
                for (int i = 0; i < 1024; i++) {
                    Map<String, Object> c = readChunk(f, i);
                    if (c == null) continue;
                    Map<String, Object> lvl = (Map<String, Object>) c.get("Level");
                    List<Object> secs = (List<Object>) lvl.get("Sections");
                    int count = 0;
                    if (secs != null) for (Object so : secs) {
                        byte[] bl = (byte[]) ((Map<String, Object>) so).get("Blocks");
                        for (byte x : bl) if (manMade(x & 255)) count++;
                    }
                    int cx = rx * 32 + (i & 31), cz = rz * 32 + (i >> 5);
                    grid.put(cx + "," + cz, count);
                }
            }
        }
        // print grid of chunks with >40 man-made blocks
        int mnx = 1 << 30, mxx = -(1 << 30), mnz = 1 << 30, mxz = -(1 << 30), tot = 0;
        for (var e : grid.entrySet()) if (e.getValue() > 20) {
            String[] s = e.getKey().split(","); int x = Integer.parseInt(s[0]), z = Integer.parseInt(s[1]);
            mnx = Math.min(mnx, x); mxx = Math.max(mxx, x); mnz = Math.min(mnz, z); mxz = Math.max(mxz, z); tot++;
        }
        System.out.println("chunks=" + grid.size() + " manmade chunks=" + tot + " chunkX " + mnx + ".." + mxx + " chunkZ " + mnz + ".." + mxz);
        for (int z = mnz; z <= mxz; z++) {
            StringBuilder sb = new StringBuilder();
            for (int x = mnx; x <= mxx; x++) { Integer v = grid.get(x + "," + z); sb.append(v == null ? ' ' : v > 150 ? '#' : v > 20 ? '+' : '.'); }
            System.out.println(String.format("%5d ", z) + sb);
        }
    }
}

