import java.io.*; import java.util.*;
public class Mode { public static void main(String[] a) throws Exception { DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream("crop.bin"))); int W=in.readInt(),L=in.readInt(),H=in.readInt(); short[] ids=new short[W*L*H]; for(int i=0;i<ids.length;i++)ids[i]=in.readShort();
 int[] h=new int[H]; for(int z=0;z<L;z++)for(int x=0;x<W;x++){ for(int y=H-1;y>=0;y--){ int id=ids[x+W*z+W*L*y]>>4; if(id==12||id==3||id==2||id==172||id==159){h[y]++;break;} if(id!=0&&id!=18&&id!=161&&id!=31&&id!=175&&id!=38&&id!=37&&id!=32&&id!=17&&id!=162) break;} }
 for(int y=0;y<H;y++) if(h[y]>200) System.out.println(y+": "+h[y]); } }
