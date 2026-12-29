package androidx.test.espresso;
import android.app.*;
import android.content.Intent;
import java.util.*;
public interface IdlingResource { String getName(); boolean isIdleNow(); void registerIdleTransitionCallback(ResourceCallback c); interface ResourceCallback { void onTransitionToIdle(); } }
