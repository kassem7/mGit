package com.kassem.skymanv2.accounting;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.os.Bundle;

import com.kassem.skymanv2.*;
import com.kassem.skymanv2.usermanager.ImportUMCardsActivity;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** يهيئ النظام ويحرس الشاشات حسب الدور في مكان واحد. */
public class App extends Application implements Application.ActivityLifecycleCallbacks {
    private static final Set<Class<?>> PUBLIC = set(LoginActivity.class, AccountLoginActivity.class);
    private static final Set<Class<?>> CLIENT = set(ClientActivity.class);
    private static final Set<Class<?>> MANAGER_ONLY = set(AccountingActivity.class, BackupFilesActivity.class, ToolsActivity.class,
            ArchiveHotspotActivity.class, ImportCardsActivity.class, ImportUMCardsActivity.class, ChangePasswordActivity.class);

    private static Set<Class<?>> set(Class<?>... c) { return new HashSet<>(Arrays.asList(c)); }

    @Override public void onCreate() {
        super.onCreate();
        Fire.init(this);
        Books.onError = m -> Ui.toast(this, m);
        registerActivityLifecycleCallbacks(this);
    }

    static boolean allowed(Class<?> c) {
        if (!Fire.configured() || PUBLIC.contains(c)) return true;
        if (!Session.on()) return false;
        if (Session.isManager()) return true;
        if (Session.isClient()) return CLIENT.contains(c);
        return !MANAGER_ONLY.contains(c);
    }

    @Override public void onActivityCreated(Activity a, Bundle b) {
        if (!a.getClass().getName().startsWith("com.kassem.") || allowed(a.getClass())) return;
        if (Session.on()) Ui.toast(a, "هذه الشاشة للمدير فقط");
        else a.startActivity(new Intent(a, AccountLoginActivity.class));
        a.finish();
    }
    @Override public void onActivityStarted(Activity a) {}
    @Override public void onActivityResumed(Activity a) {}
    @Override public void onActivityPaused(Activity a) {}
    @Override public void onActivityStopped(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
    @Override public void onActivityDestroyed(Activity a) {}
}
