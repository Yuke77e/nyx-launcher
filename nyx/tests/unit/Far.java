package dev.noir.launcher;
import java.util.*;
/** A car drawn where the true horizon is, read with a badly set one; and an approach seen at few pictures a second. */
public class Far {
  static final float ASP=9/16f, TRUE=.5f;
  static DashBox car(DashAdas.Setup s,float d,Random r){ float f=DashAdas.focal(s),D=d+s.nose,w=1.8f*f/D*(1+(float)r.nextGaussian()*.03f); DashBox b=new DashBox(); b.kind=2; b.score=.8f;
    b.x0=.5f-w/2; b.x1=.5f+w/2; b.y1=TRUE+s.height*f/D/ASP+(float)r.nextGaussian()*.002f; b.y0=b.y1-w*.8f/ASP; return b; }
  public static void main(String[] z){
    for(float wrong: new float[]{-.03f,.03f}){
      DashAdas.Setup s=new DashAdas.Setup(); s.horizon=TRUE+wrong; DashAdas a=new DashAdas(); Random r=new Random(4);
      float first=0,last=0; int n=0;
      for(float t=0;t<120;t+=.25f,n++){ float d=25+10*(float)Math.sin(t/9); a.step(new ArrayList<>(List.of(car(s,d,r))),s,ASP,t,70);
        
        if(a.lead!=null){ float e=Math.abs(a.lead.dist-d)/d; if(n<8) first=Math.max(first,e); if(t>100) last=Math.max(last,e); } }
      System.out.printf("horizon faux de %+.2f : erreur de distance %2.0f%% au debut, %2.0f%% apres 2 minutes, horizon %.3f%n",wrong,100*first,100*last,a.horizon(s));
    }
    for(float fps: new float[]{2.5f,3,4,8}){
      DashAdas.Setup s=new DashAdas.Setup(); DashAdas a=new DashAdas(); Random r=new Random(2); String said="jamais";
      for(float t=0;t<7;t+=1/fps){ float d=90-13.9f*t; if(d<2) break; if(a.step(new ArrayList<>(List.of(car(s,d,r))),s,ASP,t,50)==DashAdas.CRASH){ said=String.format("a %.0f m",d); break; } }
      System.out.println(fps+" images/s, approche a 50 km/h : alerte "+said);
    }
    for(float noise: new float[]{.03f,.06f}) for(float fps: new float[]{3,4,8}){
      DashAdas.Setup s=new DashAdas.Setup(); DashAdas a=new DashAdas(); Random r=new Random(7); int alarms=0; float d=22;
      for(float t=0;t<1800;t+=1/fps){ DashBox b=car(s,d,r); float e=(float)r.nextGaussian()*noise, c=(b.x0+b.x1)/2, w=(b.x1-b.x0)*(1+e)/2; b.x0=c-w; b.x1=c+w;
        if(a.step(new ArrayList<>(List.of(b)),s,ASP,t,70)==DashAdas.CRASH) alarms++; }
      System.out.printf("suivi stable 30 min, bruit %.0f%%, %.0f images/s : %d fausses alertes%n",100*noise,fps,alarms);
    }
    for(float wd: new float[]{1.65f,1.8f,2.05f}){
      DashAdas.Setup s=new DashAdas.Setup(); DashAdas a=new DashAdas(); Random r=new Random(9); double err=0; int n=0;
      for(float t=0;t<600;t+=.25f){ float d=8+40*(float)Math.abs(Math.sin(t/40)); DashBox b=car(s,d,r); float c=.5f,w=(b.x1-b.x0)*wd/1.8f/2; b.x0=c-w; b.x1=c+w; b.y0=b.y1-w*1.6f/ASP;
        a.step(new ArrayList<>(List.of(b)),s,ASP,t,70); if(t>60&&a.lead!=null){ err+=Math.abs(a.lead.dist-d)/d; n++; } }
      System.out.printf("voiture de %.2f m : erreur moyenne %.0f%%, horizon %.3f%n",wd,100*err/n,a.horizon(s));
    }
    // traffic as it is: a new vehicle every 20 s, 1.65 to 2.0 m wide, horizon set right or wrong
    for(float wrong: new float[]{0,-.015f,.015f,-.03f,.03f}){
      DashAdas.Setup s=new DashAdas.Setup(); s.horizon=TRUE+wrong; DashAdas a=new DashAdas(); Random r=new Random(11); double err=0; int n=0; float wd=1.8f,hz=0;
      for(float t=0;t<1200;t+=.25f){ float u=t%23; if(u>20){ a.step(new ArrayList<>(),s,ASP,t,70); continue; }
        if(u==0||u<.25f) wd=1.65f+.35f*r.nextFloat(); float d=8+30*(float)Math.abs(Math.sin(t/13));
        DashBox b=car(s,d,r); float w=(b.x1-b.x0)*wd/1.8f/2; b.x0=.5f-w; b.x1=.5f+w; b.y0=b.y1-w*1.6f/ASP;
        a.step(new ArrayList<>(List.of(b)),s,ASP,t,70); if(t>300&&a.lead!=null){ err+=Math.abs(a.lead.dist-d)/d; n++; hz=a.horizon(s);} }
      System.out.printf("trafic varie, horizon regle a %+.3f : erreur moyenne %.0f%%, horizon trouve %.3f%n",wrong,100*err/n,hz);
    }
  }
}
