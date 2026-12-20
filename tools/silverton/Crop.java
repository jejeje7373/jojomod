import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public class Crop {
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

    static final int CX0=128, CX1=139, CZ0=104, CZ1=120;
    @SuppressWarnings("unchecked")
    public static void main(String[] a) throws Exception {
        int W=(CX1-CX0+1)*16, L=(CZ1-CZ0+1)*16, H=256;
        short[] ids = new short[W*H*L]; // id<<4|data
        Map<Integer,RandomAccessFile> files = new HashMap<>();
        for (int cx=CX0; cx<=CX1; cx++) for (int cz=CZ0; cz<=CZ1; cz++) {
            int rx=Math.floorDiv(cx,32), rz=Math.floorDiv(cz,32);
            RandomAccessFile f = files.computeIfAbsent(rx*1000+rz, k->{ try { return new RandomAccessFile(a[0]+"/r."+rx+"."+rz+".mca","r"); } catch(Exception e){ return null; }});
            Map<String,Object> c = readChunk(f, (cx&31)+(cz&31)*32);
            if (c==null) continue;
            Map<String,Object> lvl=(Map<String,Object>)c.get("Level");
            for (Object so : (List<Object>)lvl.get("Sections")) {
                Map<String,Object> sec=(Map<String,Object>)so;
                int sy=((Number)sec.get("Y")).intValue();
                byte[] bl=(byte[])sec.get("Blocks"), dt=(byte[])sec.get("Data"), add=(byte[])sec.get("Add");
                for (int i=0;i<4096;i++){
                    int id=bl[i]&255; if (add!=null) id |= ((i&1)==0? add[i>>1]&15 : (add[i>>1]>>4)&15)<<8;
                    int d=(i&1)==0? dt[i>>1]&15 : (dt[i>>1]>>4)&15;
                    int y=sy*16+(i>>8), z=(i>>4)&15, x=i&15;
                    ids[((cx-CX0)*16+x) + W*((cz-CZ0)*16+z) + W*L*y] = (short)(id<<4|d);
                }
            }
        }
        // histogram + y range
        TreeMap<Integer,Integer> hist=new TreeMap<>(); int minY=999,maxY=0;
        for (int y=0;y<H;y++) for (int i=0;i<W*L;i++){ int v=ids[i+W*L*y]; if ((v>>4)!=0){ hist.merge(v,1,Integer::sum); minY=Math.min(minY,y); maxY=Math.max(maxY,y);} }
        System.out.println("W="+W+" L="+L+" y "+minY+".."+maxY);
        StringBuilder sb=new StringBuilder(); for (var e:hist.entrySet()) sb.append((e.getKey()>>4)+":"+(e.getKey()&15)+"="+e.getValue()+" ");
        System.out.println(sb);
        // top-down image and height
        java.awt.image.BufferedImage img=new java.awt.image.BufferedImage(W*3,L*3,1);
        for (int z=0;z<L;z++) for (int x=0;x<W;x++){
            int top=0, ty=0; for (int y=H-1;y>=0;y--){ int v=ids[x+W*z+W*L*y]>>4; if (v!=0 && v!=18 && v!=161 && v!=31 && v!=175){ top=v; ty=y; break; } }
            int col; switch(top){case 2:col=0x4a8a3a;break;case 3:col=0x7a5a3a;break;case 12:col=0xd8c88a;break;case 5:case 53:case 134:case 135:case 136:case 126:case 125:case 85:col=0xa0723a;break;case 1:col=0x888888;break;case 8:case 9:col=0x3060d0;break;case 159:case 172:col=0xc08060;break;case 4:col=0x606060;break;case 17:case 162:col=0x5a3a1a;break;default: col=top==0?0:0xff00ff;}
            int sh=Math.min(255,Math.max(0,100+ty*2)); int r=((col>>16)&255)*sh/160, g=((col>>8)&255)*sh/160, b=(col&255)*sh/160; col=(Math.min(255,r)<<16)|(Math.min(255,g)<<8)|Math.min(255,b);
            for(int dx=0;dx<3;dx++)for(int dz=0;dz<3;dz++) img.setRGB(x*3+dx,z*3+dz,col);
        }
        javax.imageio.ImageIO.write(img,"png",new File("top.png"));
        try (DataOutputStream o=new DataOutputStream(new BufferedOutputStream(new FileOutputStream("crop.bin")))){ o.writeInt(W);o.writeInt(L);o.writeInt(H); for(short s:ids)o.writeShort(s);} 
    }
}
