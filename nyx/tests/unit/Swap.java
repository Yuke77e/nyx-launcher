package dev.noir.launcher;
import java.util.*;
/** The search for the rear against pretend cameras that all answer OK. */
public class Swap {
  static Random rnd=new Random(1);
  static float[] view(int seed,boolean dark){ Random r=new Random(seed); float[] v=new float[DashLook.W*DashLook.H]; for(int i=0;i<v.length;i++) v[i]=dark?20:(float)(r.nextInt(200)+20); return v; }
  static class Cam extends DashSwap { final int works; final boolean stuck,moving,dark; boolean asked,shown; int sent,opened,n; String cmd="";
    Cam(int works,boolean stuck,boolean moving,boolean dark,int way){ super(DashCam_ways(),way); this.works=works; this.stuck=stuck; this.moving=moving; this.dark=dark; }
    float[] glance(int ms){ n++; float[] v=view(moving?1000+n:shown?2:1,dark).clone(); for(int i=0;i<v.length;i++) v[i]+=rnd.nextGaussian()*2; return v; }
    boolean send(DashCam.Way w,boolean back){ sent++; if(works>=0&&w==ways[works]&&!(stuck&&!back)) asked=back; if(w.when==DashCam.KEEP) shown=asked; return true; }
    boolean reopen(DashCam.Way c,boolean back,DashCam.Way u){ opened++; if(c!=null) send(c,back); if(u!=null){ if(!u.rear.equals("av5")) return false; shown=works>=0&&ways[works]==u; return true; } shown=asked; return true; }
    void found(int w){} void trying(int i,int of){} boolean wanted(){return true;} void nap(int ms){} }
  static DashCam.Way[] DashCam_ways(){ DashCam c=new DashCam(null,"h"); c.kind=DashCam.AIT; return c.ways(); }
  static void is(String s,int got,int want){ System.out.println((got==want?"ok   ":"BAD  ")+s+" "+got); if(got!=want) System.exit(1); }
  public static void main(String[] a){
    int n=DashCam_ways().length;
    for(int i=0;i<n;i++){ DashCam.Way w=DashCam_ways()[i]; if(w.when==DashCam.URL&&!w.rear.equals("av5")) continue;
      Cam c=new Cam(i,false,false,false,-1); float[] f=c.glance(0); is("finds "+w.name,c.go(true,f),DashSwap.DONE); is("  way",c.way,i); is("  shows rear",c.shown?1:0,1);
      is("  back",c.go(false,c.glance(0)),DashSwap.DONE); is("  shows front",c.shown?1:0,0); is("  again",c.go(true,c.glance(0)),DashSwap.DONE); is("  rear",c.shown?1:0,1); }
    Cam c=new Cam(-1,false,false,false,-1); is("camera that only pretends",c.go(true,c.glance(0)),DashSwap.FAILED); is("  way",c.way,-1); 
    c=new Cam(-1,false,false,false,3); is("known way stopped working",c.go(true,c.glance(0)),DashSwap.FAILED);
    c=new Cam(-1,false,true,false,-1); is("driving",c.go(true,c.glance(0)),DashSwap.MOVING);
    c=new Cam(-1,false,false,true,-1); is("dark",c.go(true,c.glance(0)),DashSwap.DARK);
    c=new Cam(3,true,false,false,-1); is("never comes back",c.go(true,c.glance(0)),DashSwap.MOVING);
  } }
