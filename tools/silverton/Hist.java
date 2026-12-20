import java.io.*; import java.util.*;
public class Hist { public static void main(String[] a) throws Exception { DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream("crop.bin"))); int W=in.readInt(),L=in.readInt(),H=in.readInt(); short[] ids=new short[W*L*H]; for(int i=0;i<ids.length;i++)ids[i]=in.readShort();
 Map<String,Integer> m=new TreeMap<>(); for(int z=0;z<L;z++)for(int x=0;x<130;x++){ for(int y=H-1;y>=0;y--){ int id=ids[x+W*z+W*L*y]>>4; if(id!=0&&id!=31&&id!=175&&id!=38&&id!=37&&id!=32&&id!=78){ m.merge(id+"@"+y,1,Integer::sum); break;} } }
 m.entrySet().stream().filter(e->e.getValue()>250).forEach(e->System.out.print(e.getKey()+"="+e.getValue()+" ")); } }
