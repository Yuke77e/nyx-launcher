package androidx.test.internal.runner.lifecycle;
import android.app.*;
import android.content.Intent;
import java.util.*;
import androidx.test.runner.lifecycle.*;
public final class ActivityLifecycleMonitorImpl implements ActivityLifecycleMonitor {
  private final List<ActivityLifecycleCallback> cbs = new ArrayList<>(); private final Map<Activity,Stage> st = new LinkedHashMap<>();
  public void addLifecycleCallback(ActivityLifecycleCallback c) { cbs.add(c); } public void removeLifecycleCallback(ActivityLifecycleCallback c) { cbs.remove(c); }
  public Stage getLifecycleStageOf(Activity a) { return st.get(a); }
  public Collection<Activity> getActivitiesInStage(Stage s) { List<Activity> l = new ArrayList<>(); for (Map.Entry<Activity,Stage> e : st.entrySet()) if (e.getValue() == s) l.add(e.getKey()); return l; }
  public void signalLifecycleChange(Stage s, Activity a) { st.put(a, s); for (ActivityLifecycleCallback c : new ArrayList<>(cbs)) c.onActivityLifecycleChanged(a, s); } }
