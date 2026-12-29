package androidx.test.runner.lifecycle;
import android.app.*;
import android.content.Intent;
import java.util.*;
public final class ActivityLifecycleMonitorRegistry { static ActivityLifecycleMonitor i; public static ActivityLifecycleMonitor getInstance() { return i; } public static void registerInstance(ActivityLifecycleMonitor m) { i = m; } }
