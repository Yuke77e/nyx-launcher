package dev.noir.launcher;
import android.graphics.*; import android.os.*; import android.view.*; import android.widget.*; import java.io.*; import java.lang.reflect.*; import java.time.Duration; import java.util.*; import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import static org.junit.Assert.*; import static org.robolectric.Shadows.shadowOf;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class DiagTest {
  static Object f(String n) throws Exception { Field x=Obd.class.getDeclaredField(n); x.setAccessible(true); return x.get(null); }
  static void set(String n,Object v) throws Exception { Field x=Obd.class.getDeclaredField(n); x.setAccessible(true); x.set(null,v); }
  static List<String> sent=new ArrayList<>(); static Map<String,String> says=new HashMap<>();
  static OutputStream elm() throws Exception { final StringBuffer sb=null; final Object rx=f("rx"); return new OutputStream(){ StringBuilder c=new StringBuilder();
    public void write(int b){ if(b!='\r'){c.append((char)b);return;} String q=c.toString(); c.setLength(0); sent.add(q); String a=says.containsKey(q)?says.get(q):"NO DATA"; synchronized(rx){ try{ rx.getClass().getMethod("append",String.class).invoke(rx,q+"\r"+a+"\r\r>"); }catch(Exception e){throw new RuntimeException(e);} rx.notifyAll(); } } }; }
  static void idle(){ shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(400)); }
  static void run(String m,Class[] t,Object... a) throws Exception { Method x=Obd.class.getDeclaredMethod(m,t); x.setAccessible(true); x.invoke(null,a); }
  static void job() throws Exception { run("runDtcJob",new Class[]{InputStream.class,OutputStream.class},null,elm()); idle(); }
  static void look(long since) throws Exception { run("look",new Class[]{InputStream.class,OutputStream.class,long.class},null,elm(),since); idle(); }
  static String words(View v){ if(v.getVisibility()!=0) return ""; if(v instanceof TextView) return ((TextView)v).getText()+"\n"; String s=""; if(v instanceof ViewGroup) for(int i=0;i<((ViewGroup)v).getChildCount();i++) s+=words(((ViewGroup)v).getChildAt(i)); return s; }
  static MainActivity a;
  static void live(int i) throws Exception { Field l=Diag.class.getDeclaredField("live"); l.setAccessible(true); ((Live)l.get(a.diag)).sample(i*1000L); }
  static Bitmap pic(File g) throws Exception { java.awt.image.BufferedImage i=javax.imageio.ImageIO.read(g); int w=i.getWidth(),h=i.getHeight(); int[] p=i.getRGB(0,0,w,h,null,0,w); Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888); b.setPixels(p,0,w,0,0,w,h); return b; }
  static String shot(String n) throws Exception { View d=a.getWindow().getDecorView(); d.measure(View.MeasureSpec.makeMeasureSpec(1280,1<<30),View.MeasureSpec.makeMeasureSpec(720,1<<30)); d.layout(0,0,1280,720);
    if(a.diag.car!=null&&a.diag.car.isAttachedToWindow()){ XDump.shot(a.diag.car,n); File g=new File("target/shots/"+n+".png"); if(g.exists()){ final Bitmap bm=pic(g); View q=new View(a){ protected void onDraw(Canvas c){ c.drawBitmap(bm,null,new Rect(0,0,getWidth(),getHeight()),new Paint(3)); } }; if(a.diag.car.getChildCount()>2) a.diag.car.removeViewAt(1); a.diag.car.addView(q,1); System.out.println("PIC "+n+" "+Integer.toHexString(bm.getPixel(bm.getWidth()/2,bm.getHeight()/2+40))); } a.diag.car.tags(a.diag.car.tags); }
 d.measure(View.MeasureSpec.makeMeasureSpec(1280,1<<30),View.MeasureSpec.makeMeasureSpec(720,1<<30)); d.layout(0,0,1280,720); idle(); d.measure(View.MeasureSpec.makeMeasureSpec(1280,1<<30),View.MeasureSpec.makeMeasureSpec(720,1<<30)); d.layout(0,0,1280,720); Bitmap b=Bitmap.createBitmap(1280,720,Bitmap.Config.ARGB_8888); d.draw(new Canvas(b)); try(OutputStream o=new FileOutputStream("target/shots/diag-"+n+".png")){b.compress(Bitmap.CompressFormat.PNG,100,o);} Field l=Diag.class.getDeclaredField("layer"); l.setAccessible(true); return l.get(a.diag)==null?"":words((View)l.get(a.diag)); }
  @Test public void all() throws Exception {
    RuntimeEnvironment.getApplication().getSharedPreferences("noir",0).edit().putBoolean("intro",false).commit();
    a=Robolectric.buildActivity(MainActivity.class).setup().visible().get(); idle();
    XDump.parts();
    Obd.status="non connecté"; a.showDtc(); assertTrue(shot("off").contains("OBD non connecté")); a.diag.hide();
    Obd.status="connecté"; set("rxAlive",true); set("running",true); boolean[] sup=(boolean[])f("sup"); for(int p:new int[]{1,4,5,0xb,0xc,0xd,0xf,0x10,0x13,0x1c,0x1f,0x21,0x23,0x30,0x31,0x33,0x42}) sup[p]=true; Obd.volts=14.1f; Obd.coolant=88; Obd.intake=31; Car.rpm=780; Car.speed=0; Obd.railBar=310; Obd.mapKpa=112; Obd.baroKpa=100; Obd.load=24; Obd.pedal=0; Obd.maf=11f; Obd.runtime=1200;
    says.put("03","43040102990000\r43000000000000"); says.put("07","47008704010000"); says.put("0101","4101820F8980"); says.put("0121","41210054"); says.put("0131","413104D2"); says.put("0130","413011");
    says.put("020200","4202000401"); says.put("020C00","420C001F40"); says.put("020D00","420D0058"); says.put("020400","42040080"); says.put("020500","4205007B"); says.put("020B00","420B00A0"); says.put("ATRV","12.5V");
    a.showDtc(); assertTrue(shot("wait").contains("Lecture en cours")); job(); String s=shot("0"); System.out.println(s); assertTrue(s.contains("3 défauts en mémoire")&&s.contains("Gravité importante"));
    String[] want={"","2000 tr/min","Environ","vérifications faites","Faire le tour","Terminé","Remettre à zéro","Mesurer"};
    for(int t=1;t<8;t++){ if(t==6) for(int i=0;i<118;i++){ Car.rpm=(int)(1500+900*Math.sin(i/9.)); Obd.load=(int)(45+30*Math.sin(i/9.+.6)); Obd.mapKpa=(int)(130+30*Math.sin(i/9.+.9)); Obd.railBar=(int)(700+350*Math.sin(i/9.+.3)); Obd.pedal=(int)Math.max(0,30+30*Math.sin(i/9.+1)); live(i); } a.diag.open(t); if(t==4) a.diag.car.home(false); s=shot(""+t); if(t==1) assertTrue(s,s.contains("P0401")||s.contains("P0299")); else assertTrue(t+s,s.contains(want[t])); }
    // battery: the voltage alone, then the verdict
    Method me=Diag.class.getDeclaredMethod("measure",int.class); me.setAccessible(true); me.invoke(a.diag,1); set("voltsUntil",System.currentTimeMillis()+60); says.put("ATRV","9.1V"); run("runVolts",new Class[]{InputStream.class,OutputStream.class},null,elm()); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(14)); s=shot("7b"); assertTrue(s,s.contains("Trop de chute")&&s.contains("9,1 V"));
    // a picked part, the lamps, back
    a.diag.open(4); a.diag.car.pick.zone(XrayParts.TURBO); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2)); a.diag.car.look(132f,26f,.62f,.19f,.48f,-1.09f,false); shot("4b");
    a.diag.look("p0087"); s=shot("search"); assertTrue(s.contains("P0087")&&s.contains("filtre")); a.diag.look("P1188"); assertTrue(shot("own").contains("P1188"));
    Field fl=Diag.class.getDeclaredField("red"); fl.setAccessible(true); fl.set(a.diag,true); a.diag.open(2); assertTrue(shot("2b").contains("Gravité critique"));
    a.onBackPressed(); assertTrue(shot("back").contains("Ma voiture")); a.onBackPressed(); assertEquals("",shot("closed"));
    Obd.volts=14.1f;
    // clear, then nothing left; then an answer that is no answer
    Field tyres=Esp.class.getDeclaredField("tyreAt"); tyres.setAccessible(true); tyres.set(null,0L);      // the flat tyre of the scenes above
    a.showDtc(); idle(); says.put("04","44"); says.put("03","43000000000000"); says.put("07","NO DATA"); says.put("0101","410100070000"); Obd.clearDtc(new Obd.DtcSink(){public void onDtc(Obd.Faults x){ assertNull(x.error); assertTrue(x.heard); Diag.note(a.prefs,x); a.diag.got(x);} }); job(); s=shot("none"); assertTrue(s,s.contains("Aucun défaut moteur")&&s.contains("Tout va bien")); assertEquals("{}",a.prefs.getString("dtcSeen",""));
    says.put("03","UNABLE TO CONNECT"); says.put("0101","NO DATA"); Obd.readDtc(new Obd.DtcSink(){public void onDtc(Obd.Faults x){a.diag.got(x);}}); job(); assertTrue(shot("bad").contains("Pas de réponse claire")); a.goHome(); assertEquals("",shot("closed"));
    // every code has a place
    // quiet look
    a.diag.watch(); final List<String> al=new ArrayList<>(); final Obd.DtcSink real=Obd.watcher; assertNotNull(real); Obd.watcher=new Obd.DtcSink(){public void onDtc(Obd.Faults x){ al.add(x.stored+""); real.onDtc(x);} };
    long now=System.currentTimeMillis(); says.put("03","43029900000000"); Obd.focus=0; look(now); assertEquals(0,al.size()); look(now-70000); assertEquals(1,al.size()); shot("alert"); System.out.println("ALERT "+words(a.getWindow().getDecorView()).contains("Nouveau défaut moteur")); look(now-70000); assertEquals(1,al.size()); Obd.watch=2; look(now-70000); assertEquals(1,al.size()); set("watchAt",now-601000); look(now-700000); assertEquals(2,al.size()); set("watchAt",0L); Obd.watch=0; look(now-70000); assertEquals(2,al.size());
    Obd.Faults again=new Obd.Faults(); again.heard=true; again.stored.add("P0299"); assertEquals(0,Diag.note(a.prefs,again).size());
    // every code reads
    Field lf=Dtc.class.getDeclaredField("lines"); lf.setAccessible(true); int n=0; for(Object k:((Map)lf.get(null)).keySet()){ Dtc.Info i=Dtc.info((String)k); int z=Dtc.zone(i); assertTrue(i.code,z>0&&z<16); Dtc.where(i); assertTrue(i.title.length()>2&&i.severity>=0&&i.severity<5&&i.advice.length()>5); n++; } System.out.println("codes "+n); assertTrue(n>9000);
    for(String q:sent) assertTrue(q,q.equals("04")||q.equals("ATRV")||q.matches("0[1237].*"));
      }
  static void scene(String n,String stored,String lamp,int coolant,String tyres) throws Exception {
    a.diag.hide(); Obd.coolant=coolant; says.put("03",stored); says.put("07","NO DATA"); says.put("0101",lamp);
    if(tyres!=null) assertTrue(Esp.parse(tyres,false)); else Esp.reset(0);
    a.prefs.edit().remove("dtcSeen").commit(); a.showDtc(); idle(); job(); idle();
    a.diag.open(Diag.XRAY); a.diag.car.home(false); System.out.println("SCENE "+n+" "+shot("s-"+n+"-xray")); a.diag.open(Diag.TODO); shot("s-"+n+"-todo"); a.diag.open(Diag.HOME); shot("s-"+n+"-home"); if(n.equals("melange")){ for(int z:new int[]{XrayParts.WHEELS,XrayParts.ENGINE}){ a.diag.car.pick.zone(z); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2)); assertTrue(shot("s-part"+z).length()>10); } a.diag.car.pick.zone(-1); idle(); } }
  @Test public void light() throws Exception {
    RuntimeEnvironment.getApplication().getSharedPreferences("noir",0).edit().putBoolean("intro",false).putString("theme","light").commit();
    a=Robolectric.buildActivity(MainActivity.class).setup().visible().get(); idle(); XDump.parts();
    Obd.status="connecté"; set("rxAlive",true); set("running",true); boolean[] sup=(boolean[])f("sup"); for(int p:new int[]{1,4,5,0xb,0xc,0xd,0xf,0x10,0x13,0x1c,0x1f,0x21,0x23,0x30,0x31,0x33,0x42}) sup[p]=true; Obd.volts=14.1f; Obd.coolant=88; Obd.intake=31; Car.rpm=780; Car.speed=0; Obd.railBar=310; Obd.mapKpa=112; Obd.baroKpa=100; Obd.runtime=1200;
    says.put("0121","41210054"); says.put("0131","413104D2"); says.put("0130","413011"); says.put("ATRV","14.1V"); says.put("020200","NO DATA"); says.put("03","43046304010524"); says.put("07","NO DATA"); says.put("0101","4101830F8900");
    assertTrue(Esp.parse("T:fl=2.2,fr=1.9,rl=2.4,rr=2.4",false)); a.showDtc(); idle(); job(); idle();
    for(int t=0;t<8;t++){ a.diag.open(t); if(t==4) a.diag.car.home(false); shot("l-"+t); }
    a.diag.open(0); idle(); a.diag.car.pick.zone(XrayParts.ENGINE); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2)); shot("l-part"); a.diag.look("P0524"); idle(); shot("l-code");
  }
  @Test public void scenes() throws Exception {
    RuntimeEnvironment.getApplication().getSharedPreferences("noir",0).edit().putBoolean("intro",false).commit();
    a=Robolectric.buildActivity(MainActivity.class).setup().visible().get(); idle(); XDump.parts();
    Obd.status="connecté"; set("rxAlive",true); set("running",true); boolean[] sup=(boolean[])f("sup"); for(int p:new int[]{1,4,5,0xb,0xc,0xd,0xf,0x10,0x13,0x1c,0x1f,0x21,0x23,0x30,0x31,0x33,0x42}) sup[p]=true; Obd.volts=14.1f; Obd.intake=31; Car.rpm=780; Car.speed=0; Obd.railBar=310; Obd.mapKpa=112; Obd.baroKpa=100; Obd.runtime=1200;
    says.put("0121","41210000"); says.put("0131","413104D2"); says.put("0130","413011"); says.put("ATRV","14.1V"); says.put("020200","NO DATA");
    scene("pneus","43000000000000","4101000F8900",88,"T:fl=1.4,fr=2.2,rl=2.4,rr=2.1");
    scene("vert","43012803800463","4101000F8900",72,null);
    scene("rouge","43052402170000","4101820F8900",118,null);
    scene("melange","43046304010524","4101830F8900",88,"T:fl=2.2,fr=1.9,rl=2.4,rr=2.4");
  }
  static View over() throws Exception { Field x=Over.class.getDeclaredField("shown"); x.setAccessible(true); return (View)x.get(null); }
  static void tap(View v,String word){ if(v instanceof TextView&&((TextView)v).getText().toString().equals(word)){ View t=v; while(!t.hasOnClickListeners()) t=(View)t.getParent(); t.performClick(); return; } if(v instanceof ViewGroup) for(int i=0;i<((ViewGroup)v).getChildCount();i++) tap(((ViewGroup)v).getChildAt(i),word); }
  static View root(){ return a.getWindow().getDecorView(); }
  @Test public void demo() throws Exception {
    RuntimeEnvironment.getApplication().getSharedPreferences("noir",0).edit().putBoolean("intro",false).commit();
    org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(false);
    a=Robolectric.buildActivity(MainActivity.class).setup().visible().get(); idle(); XDump.parts();
    Obd.status="non connecté"; Obd.coolant=Integer.MIN_VALUE; Obd.volts=-1; Car.rpm=-1; a.showDtc(); idle(); String s=shot("d-off"); assertTrue(s,s.contains("Voir la démo"));
    tap(root(),"Voir la démo"); idle(); s=shot("d-home"); assertTrue(s,s.contains("4 défauts en mémoire")&&s.contains("Gravité critique")&&s.contains("Démo  ·  quitter"));
    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(9)); a.diag.open(Diag.XRAY); a.diag.car.home(false); s=shot("d-xray"); assertTrue(s,s.contains("tr/min")||s.contains("Régime"));
    for(int t=2;t<8;t++){ a.diag.open(t); shot("d-"+t); } 
    Method me=Diag.class.getDeclaredMethod("measure",int.class); me.setAccessible(true); me.invoke(a.diag,2); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(8)); s=shot("d-7b"); assertTrue(s,s.contains("14,1 V"));
    a.diag.open(Diag.FAULTS); shot("d-faults"); tap(root(),"Historique"); s=shot("d-past"); assertTrue(s,s.contains("Revenu")&&s.contains("Effacé le")&&s.contains("214\u202f380 km")||s.contains("km"));
    a.onBackPressed(); assertTrue(shot("d-b").contains("Effacer"));
    tap(root(),"Effacer"); idle(); tap(root(),"Confirmer"); idle(); s=shot("d-clear"); assertTrue(s,s.contains("Aucun défaut moteur"));
    assertEquals("[]",a.prefs.getString("dtcLog","[]")); assertEquals("{}",a.prefs.getString("dtcSeen","{}"));
    tap(root(),"Démo  ·  quitter"); idle(); s=shot("d-quit"); assertTrue(s,!s.contains("P0524")&&!Demo.on);
    a.diag.demo(); idle(); Obd.status="connecté"; set("rxAlive",true); set("running",true); says.put("03","NO DATA"); says.put("07","NO DATA"); says.put("0101","NO DATA"); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3)); assertFalse(Demo.on);
    a.diag.hide(); assertFalse(Demo.on);
    // the real history: seen, erased, back
    a.prefs.edit().remove("dtcLog").remove("dtcSeen").putString("fills","[{\"t\":1,\"l\":50,\"odo\":120000}]").commit();
    Obd.Faults f=new Obd.Faults(); f.heard=true; f.stored.add("P0401"); f.pending.add("P0087"); Diag.note(a.prefs,f);
    History.clearing(a.prefs); Obd.Faults none=new Obd.Faults(); none.heard=true; Diag.note(a.prefs,none);
    Diag.note(a.prefs,f); Obd.Faults one=new Obd.Faults(); one.heard=true; one.stored.add("P0401"); a.prefs.edit().remove("dtcCleared").commit(); Diag.note(a.prefs,one); Diag.note(a.prefs,one);
    List<History.Entry> h=History.read(a.prefs); assertEquals(4,h.size()); int back=0,cl=0,open=0,gone=0; for(History.Entry e:h){ if(e.back) back++; if(e.to!=0&&e.cleared) cl++; if(e.to==0) open++; else if(!e.cleared) gone++; assertEquals(120000,e.km); assertTrue(e.about); } assertEquals(2,back); assertEquals(2,cl); assertEquals(1,open); assertEquals(1,gone);
    Obd.status="non connecté"; a.showDtc(); idle(); a.diag.open(Diag.FAULTS); tap(root(),"Historique"); s=shot("d-real"); assertTrue(s,s.contains("Disparu le")&&s.contains("≈ 120")); a.diag.hide();
    // tyre threshold
    Alerts al=new Alerts(); float[] bar={2.2f,1.7f,2.4f,Float.NaN}; assertEquals(1,al.tyre(bar,2.2f,2.4f)); assertEquals(-1,al.tyre(bar,2.2f,2.4f)); bar[1]=2.2f; assertEquals(-1,al.tyre(bar,2.2f,2.4f)); bar[1]=1f; assertEquals(1,al.tyre(bar,2.2f,2.4f));
    // over another app
    Field r=MainActivity.class.getDeclaredField("resumed"); r.setAccessible(true); r.set(a,false);
    a.extras.critical("Moteur très chaud","Liquide de refroidissement à 112 °C"); assertNull(over());
    org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true);
    a.extras.critical("Moteur très chaud","Liquide de refroidissement à 112 °C"); View o=over(); assertNotNull(o);
    o.measure(View.MeasureSpec.makeMeasureSpec(1280,View.MeasureSpec.AT_MOST),View.MeasureSpec.makeMeasureSpec(720,View.MeasureSpec.AT_MOST)); o.layout(0,0,o.getMeasuredWidth(),o.getMeasuredHeight()); Bitmap b=Bitmap.createBitmap(1280,o.getMeasuredHeight()+80,Bitmap.Config.ARGB_8888); Canvas c=new Canvas(b); c.drawColor(0xFF2A3442); c.translate((1280-o.getMeasuredWidth())/2,30); o.draw(c); try(OutputStream os=new FileOutputStream("target/shots/diag-d-over.png")){b.compress(Bitmap.CompressFormat.PNG,100,os);}
    o.performClick(); assertNull(over());
    r.set(a,true); a.extras.critical("x","y"); assertNull(over());
  }
}
