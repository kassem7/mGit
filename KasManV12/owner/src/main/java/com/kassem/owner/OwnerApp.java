package com.kassem.owner;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import com.kassem.skymanv2.accounting.Fire;
import com.kassem.skymanv2.accounting.LockActivity;
import com.kassem.skymanv2.accounting.Press;

public class OwnerApp extends Application implements Application.ActivityLifecycleCallbacks {
    @Override public void onCreate() {
        super.onCreate();
        Fire.init(this);
        Store.init(this);
        registerActivityLifecycleCallbacks(this);
    }
    private static boolean ours(Activity a) { return a.getClass().getName().startsWith("com.kassem."); }
    @Override public void onActivityCreated(Activity a, Bundle b) {}
    @Override public void onActivityStarted(Activity a) { if (!ours(a)) return; Press.watch(a.getWindow().getDecorView()); LockActivity.started(a); }
    @Override public void onActivityResumed(Activity a) {}
    @Override public void onActivityPaused(Activity a) {}
    @Override public void onActivityStopped(Activity a) { if (ours(a)) LockActivity.stopped(); }
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
    @Override public void onActivityDestroyed(Activity a) {}
}
