import java.io.*; import java.util.*;
public class Street { public static void main(String[] a) throws Exception { DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream("crop.bin"))); int W=in.readInt(),L=in.readInt(),H=in.readInt(); short[] ids=new short[W*L*H]; for(int i=0;i<ids.length;i++)ids[i]=in.readShort();
 int[][] top=new int[W][L]; boolean[][] ok=new boolean[W][L];
 for(int z=0;z<L;z++)for(int x=0;x<W;x++){ int t=-1; for(int y=H-1;y>=0;y--){ int id=ids[x+W*z+W*L*y]>>4; if(id!=0&&id!=31&&id!=175&&id!=38&&id!=37&&id!=32&&id!=78){t=y;break;} } top[x][z]=t; int id=t<0?0:ids[x+W*z+W*L*t]>>4; ok[x][z]=(t>=52&&t<=54)&&(id==12||id==3||id==172||id==13||id==2||id==159||id==44||id==126);}
 for(int z=0;z<L;z+=4){ StringBuilder sb=new StringBuilder(); for(int x=0;x<W;x+=2){ int c=0; for(int dz=0;dz<4&&z+dz<L;dz++)for(int dx=0;dx<2;dx++) if(ok[x+dx][z+dz])c++; sb.append(c>=6?'.':c>=2?',':top[x][z]>=70?'#':' ');} System.out.printf("%3d %s%n",z,sb);} } }
