package androidx.test.platform.app;
import android.app.*;
import android.content.Intent;
import java.util.*;
public final class InstrumentationRegistry { static Instrumentation i; public static Instrumentation getInstrumentation() { return i; }
  public static void registerInstance(Instrumentation x, android.os.Bundle b) { i = x; } }
