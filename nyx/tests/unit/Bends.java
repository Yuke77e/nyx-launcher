package dev.noir.launcher;
import java.util.*;
/** The same dashed road in bends: is each line where the paint is, near and at 10 m? */
public class Bends {
  public static void main(String[] a){
    final int W=Dashes.W,H=Dashes.H;
    for(double radius:new double[]{0,400,200,100,-100,-200}) for(double[] how:new double[][]{{.15,200},{.10,122}}){
      Dashes.bend=radius==0?0:1/radius; DashLane l=new DashLane(); Random r=new Random(7); byte[] f=new byte[W*H*4];
      int n=0,L=0,R=0; double e0=0,e10=0; int m=0; double gone=0;
      for(float t=0;t<40;t+=.25f){ gone+=60/3.6/4; double off=.2*Math.sin(t/4); Dashes.draw(f,gone,off,r,2,how[0],how[1]); l.find(f,W,H,.5f,.5f,1.3f,.70f,t); if(t<3) continue; n++;
        double k=0; try{ k=DashLane.class.getDeclaredField("curve").getFloat(l);}catch(Exception e){}
        for(int s=-1;s<=1;s+=2){ float v=s<0?l.left:l.right; if(Float.isNaN(v)) continue; if(s<0)L++; else R++; double true0=s*1.75-off;
          e0+=Math.abs(v-true0); e10+=Math.abs(v+k*50-(true0+(radius==0?0:50/radius))); m++; } }
      System.out.printf("%-12s peinture %3.0f : gauche %3d%% droite %3d%%  ecart pres %.2f m, a 10 m %.2f m%n",radius==0?"tout droit":"rayon "+(int)radius,how[1],100*L/n,100*R/n,e0/Math.max(1,m),e10/Math.max(1,m));
    }
  }
}
