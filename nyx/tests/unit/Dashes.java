package dev.noir.launcher;
import java.util.*;
/** A drawn road: solid line on the left, French T1 dashes (3 m paint, 10 m gap) on the right. How steady is each line? */
public class Dashes {
  static final int W=832,H=468; static final float HZ=.5f,CAM=1.3f;
  static double bend=0;
  static void draw(byte[] f,double gone,double offset,Random r,int lines,double width,double paint){
    float yh=HZ*H;
    for(int y=0;y<H;y++) for(int x=0;x<W;x++){
      int g=y<=yh?170:80+r.nextInt(14);
      if(y>yh+2){ double m=CAM/(y-yh), X=(x-W/2)*m+offset, Z=.35*W*m; X-=bend*Z*Z/2;
        if(Math.abs(X+1.75)<width/2) g=(int)paint;
        long dash=(long)((Z+gone)/13); if(Math.abs(X-1.75)<width/2 && (Z+gone)%13<3 && dash%5!=3) g=(int)paint; }
      int p=(y*W+x)*4; f[p]=f[p+1]=f[p+2]=(byte)g; f[p+3]=-1; }
    // the soft picture of the Wi-Fi stream
    for(int y=(int)yh;y<H;y++) for(int x=1;x<W-1;x++){ int p=(y*W+x)*4; int g=((f[p-4]&255)+2*(f[p]&255)+(f[p+4]&255))/4; f[p]=f[p+1]=f[p+2]=(byte)g; }
    // patches and repairs that a histogram could take for a line
    for(int i=0;i<60;i++){ int y=(int)yh+8+r.nextInt(H-(int)yh-20), x=r.nextInt(W-30), n=4+r.nextInt(14); for(int k=0;k<n;k++){ int p=(y*W+x+k)*4; f[p]=f[p+1]=f[p+2]=(byte)170; } }
  }
  public static void main(String[] a){
    // name, line width m, paint grey, error on the horizon
    Object[][] how={{"ligne neuve",.15,200.0,0.0},{"ligne usee",.10,122.0,0.0},{"horizon mal regle",.12,160.0,-.03},{"usee + mal regle",.10,130.0,.025}};
    int tf=0,ts=0,tn=0;
    for(Object[] h:how) for(float kmh: new float[]{30,80}){ float fps=4;
      DashLane l=new DashLane(); Random r=new Random(7); byte[] f=new byte[W*H*4];
      int n=0,seenL=0,seenR=0,flips=0,wrong=0; boolean was=false; double gone=0;
      for(float t=0;t<60;t+=1/fps){ gone+=kmh/3.6/fps; double off=.25*Math.sin(t/4); draw(f,gone,off,r,2,(Double)h[1],(Double)h[2]);
        float hz=HZ+(float)(double)(Double)h[3];
        l.find(f,W,H,hz,.5f,CAM,.70f,t);
        if(t<3) continue; n++;
        boolean right=!Float.isNaN(l.right); if(!Float.isNaN(l.left)) seenL++; if(right){seenR++; if(Math.abs(l.right-(1.75f-off))>.45f) wrong++;} if(right!=was&&n>1) flips++; was=right; }
      System.out.printf("%-18s %3.0f km/h : gauche %3d%%  droite %3d%%  apparitions/disparitions %2d  mal placee %2d%%%n",h[0],kmh,100*seenL/n,100*seenR/n,flips,100*wrong/Math.max(1,seenR));
      tf+=flips; ts+=100*seenR/n; tn++;
    }
    System.out.println("droite en moyenne "+ts/tn+"%, "+tf+" apparitions/disparitions");
    // a line that moves over is followed within a second; a road without paint forgets it
    DashLane l=new DashLane(); Random r=new Random(5); byte[] f=new byte[W*H*4];
    for(float t=0;t<5;t+=.25f){ draw(f,0,0,r,2,.15,200); l.find(f,W,H,HZ,.5f,CAM,.70f,t); }
    for(float t=5;t<6.25f;t+=.25f){ draw(f,0,.8,r,2,.15,200); l.find(f,W,H,HZ,.5f,CAM,.70f,t); }
    if(Math.abs(l.left-(-2.55f))>.2f && Math.abs(l.right-.95f)>.2f) throw new AssertionError("suivi "+l.left+" "+l.right);
    for(float t=6.25f;t<11;t+=.25f){ draw(f,0,.8,r,0,0,0); l.find(f,W,H,HZ,.5f,CAM,.70f,t); if(t>7.5f && (l.leftFresh||l.rightFresh)) throw new AssertionError("vieille ligne encore active"); }
    if(!Float.isNaN(l.left)||!Float.isNaN(l.right)) throw new AssertionError("ligne gardee "+l.left+" "+l.right);
    System.out.println("suivi et oubli ok");
  }
}
