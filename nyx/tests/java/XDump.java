package dev.noir.launcher;
import java.io.*; import java.util.*;
class XDump {
  static final File D=new File("target/shots");
  static void parts() throws Exception { try(DataOutputStream o=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(new File(D,"parts.bin"))))){ for(XrayParts.Part p:XrayView.parts()){ o.writeInt(p.layer); o.writeInt(p.v.length); for(float f:p.v) o.writeFloat(f); } } }
  static void shot(XrayView v,String n) throws Exception { XrayView.Shot s=v.shot(400); StringBuilder b=new StringBuilder("{\"w\":"+v.getWidth()+",\"h\":"+v.getHeight()+",\"light\":"+s.light+",\"scan\":"+s.scan+",\"mvp\":"+Arrays.toString(s.mvp)+",\"eye\":"+Arrays.toString(s.eye)+",\"bg\":"+Arrays.toString(s.bg)+",\"skin\":"+Arrays.toString(s.skin)+",\"layers\":"+Arrays.toString(s.layers)+",\"part\":"+Arrays.deepToString(s.part)+",\"glow\":{");
    boolean f=true; for(int m=0;m<=20;m++) for(int p=0;p<=15;p++) if(XrayView.skin(m,p)){ b.append(f?"":",").append("\""+m+","+p+"\":"+Arrays.toString(XrayView.glow(m))); f=false; } b.append("},\"tyre\":"+Arrays.deepToString(s.tyre)+",\"solid\":"+s.solid+",\"mat\":{"); for(int m=0;m<=20;m++) b.append(m>0?",":"").append("\""+m+"\":"+Arrays.toString(XrayView.look(m))); b.append("}}");
    try(Writer w=new FileWriter(new File(D,n+".json"))){w.write(b.toString());} }
}
