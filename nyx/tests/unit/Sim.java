package dev.noir.launcher;
import java.util.*;
public class Sim {
  static DashAdas.Setup s=new DashAdas.Setup(); static float asp=9/16f; static Random rnd=new Random(3);
  static DashBox car(float d,float side,int kind,float wid){ float f=DashAdas.focal(s),D=d+s.nose; DashBox b=new DashBox(); b.kind=kind; b.score=.8f; float x=s.vanish+side*f/D, w=wid*f/D; float j=(float)(rnd.nextGaussian()*.015*w); b.x0=x-w/2-j; b.x1=x+w/2+j; b.y1=s.horizon+s.height*f/D/asp+(float)rnd.nextGaussian()*.002f; b.y0=b.y1-w*.8f/asp; return b; }
  interface Dist { float at(float t); }
  static String run(String name,float secs,float kmh,Dist d,float side,int kind,float wid){ DashAdas a=new DashAdas(); StringBuilder o=new StringBuilder(); String[] nm={"","CRASH","PERSON","GAP","LEFT","RIGHT","GO"};
    for(float t=0;t<secs;t+=.1f){ float x=d.at(t); List<DashBox> l=new ArrayList<>(); if(x>0) l.add(car(x,side,kind,wid)); int k=a.step(l,s,asp,t,kmh); if(k!=0) o.append(String.format(" %s@%.1fs(%.0fm)",nm[k],t,x)); }
    System.out.println(name+":"+(o.length()==0?" nothing":o)); return o.toString(); }
  static void need(boolean b){ if(!b) throw new AssertionError(); }
  public static void main(String[] z){
    need(run("follow 90 km/h at 40 m",60,90,t->40+(float)Math.sin(t)*2,0,2,1.8f).isEmpty());
    need(run("closing 50 km/h from 90 m",6,70,t->90-13.9f*t,0,2,1.8f).contains("CRASH"));
    need(run("same, next lane",6,70,t->90-13.9f*t,3.5f,2,1.8f).isEmpty());
    need(run("slow approach 15 km/h",20,70,t->Math.max(35,60-4*t),0,2,1.8f).isEmpty());
    need(run("too close at 110",10,110,t->15,0,2,1.8f).contains("GAP"));
    need(run("person ahead 40 km/h",6,40,t->50-11*t,0,0,.5f).contains("PERSON"));
    need(run("person on pavement",6,40,t->50-11*t,3.5f,0,.5f).isEmpty());
    need(run("traffic light",14,0,t->t<8?4:4+(t-8)*2,0,2,1.8f).contains("GO"));
    need(run("standing still",60,0,t->4,0,2,1.8f).isEmpty());
    s.bonnet=.70f; DashBox hood=new DashBox(); hood.kind=2; hood.score=.8f; hood.x0=.02f; hood.x1=.99f; hood.y0=.62f; hood.y1=.72f; need(DashAdas.own(hood,s));
    need(!DashAdas.own(car(2.5f,0,2,1.8f),s)); need(!DashAdas.own(car(20,0,2,1.8f),s));
    DashAdas a=new DashAdas(); for(float t=0;t<3;t+=.1f){ a.step(new ArrayList<>(List.of(hood,car(15,0,2,1.8f))),s,asp,t,90); } need(a.lead!=null&&a.lead!=hood&&a.lead.dist>10&&a.boxes.size()==1);
    System.out.println("ok");
  } }
