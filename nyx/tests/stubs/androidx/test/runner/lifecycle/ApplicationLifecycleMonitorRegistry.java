package androidx.test.runner.lifecycle;
import android.app.*;
import android.content.Intent;
import java.util.*;
public final class ApplicationLifecycleMonitorRegistry { static ApplicationLifecycleMonitor i; public static ApplicationLifecycleMonitor getInstance() { return i; } public static void registerInstance(ApplicationLifecycleMonitor m) { i = m; } }
