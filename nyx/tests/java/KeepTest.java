package dev.noir.launcher;
import android.content.*; import org.junit.Test; import org.junit.runner.RunWith; import org.robolectric.*; import org.robolectric.annotation.*; import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 34, qualifiers = "w1280dp-h720dp-land-mdpi")
public class KeepTest {
  SharedPreferences p=RuntimeEnvironment.getApplication().getSharedPreferences("noir",0);
  void start(){ Robolectric.buildActivity(MainActivity.class).setup(); }
  void is(int a,int b,int c,float x,float y,float z){ DashMarks m=new DashMarks(p); assertArrayEquals(new int[]{a,b,c},m.d); assertArrayEquals(new float[]{x,y,z},m.y,.0001f); }
  @Test public void lines(){ p.edit().putInt("dashGuideX",7).putInt("dashGuideW",55).putInt("dashGuideT",30).putInt("dashGuideB",90).putInt("dashGuideH",35).commit(); start(); DashMarks m=new DashMarks(p);
    assertEquals(.57f,m.mid,.001f); assertEquals(.275f,m.half,.001f); assertEquals(.9f,m.bottom,.001f); assertEquals(.65f,m.top,.001f); is(20,30,50,.80f,.65f,.51f); }
  @Test public void placed(){ p.edit().putFloat("dashMarkY1",.7f).commit(); start(); is(10,20,30,.80f,.7f,.505f); start(); is(10,20,30,.80f,.7f,.505f); }
  @Test public void fresh(){ start(); is(20,30,50,.80f,.65f,.51f); }
}
