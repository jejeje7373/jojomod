import java.io.*; import java.util.*;
public class Spots3 { public static void main(String[] a) throws Exception { DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream("crop.bin"))); int W=in.readInt(),L=in.readInt(),H=in.readInt(); short[] ids=new short[W*L*H]; for(int i=0;i<ids.length;i++)ids[i]=in.readShort();
 boolean[][] ok=new boolean[W][L]; int[][] top=new int[W][L];
 for(int z=0;z<L;z++)for(int x=0;x<W;x++){ int t=-1; for(int y=H-1;y>=0;y--){ int id=ids[x+W*z+W*L*y]>>4; if(id!=0&&id!=31&&id!=175&&id!=38&&id!=37&&id!=32&&id!=78){t=y;break;} } top[x][z]=t; int id=t<0?0:ids[x+W*z+W*L*t]>>4; ok[x][z]=(t>=52&&t<=54)&&(id==12||id==3||id==172||id==13||id==2||id==159||id==24||id==98||id==1||id==4||id==5);}
 long sx=0,sz=0,n=0; for(int z=0;z<L;z++)for(int x=0;x<W;x++) if(ok[x][z]){sx+=x;sz+=z;n++;} double cx=sx/(double)n, cz=sz/(double)n; System.out.println("centroid "+cx+","+cz+" n="+n);
 List<int[]> c=new ArrayList<>();
 for(int z=3;z<L-3;z++)for(int x=3;x<W-3;x++){ if(!ok[x][z])continue; int k=0; for(int dz=-3;dz<=3;dz++)for(int dx=-3;dx<=3;dx++) if(ok[x+dx][z+dz]&&top[x+dx][z+dz]==top[x][z])k++; if(k>=33) c.add(new int[]{x,top[x][z],z}); }
 c.sort(Comparator.comparingDouble(p->Math.hypot(p[0]-cx,p[2]-cz)));
 List<int[]> pick=new ArrayList<>(); for(int[] p:c){ boolean f=true; for(int[] q:pick) if(Math.hypot(p[0]-q[0],p[2]-q[2])<9){f=false;break;} if(f)pick.add(p); if(pick.size()>=40)break; }
 StringBuilder sb=new StringBuilder(); for(int[] p:pick) sb.append("{"+p[0]+", "+(p[1]+1-38)+", "+p[2]+"}, "); System.out.println(pick.size()+" spots"); System.out.println(sb); } }

