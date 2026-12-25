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
    private static final Set<Class<?>> PUBLIC = set(LoginActivity.class, NetworkSetupActivity.class, AccountLoginActivity.class, ActivationActivity.class, LockActivity.class);
    private static final Set<Class<?>> CLIENT = set(ClientActivity.class);
    private static final Set<Class<?>> MANAGER_ONLY = set(AccountingActivity.class, BackupFilesActivity.class, ToolsActivity.class,
            ArchiveHotspotActivity.class, ImportCardsActivity.class, ImportUMCardsActivity.class);
    /** لا معنى لها دون حساب محاسبة. */
    private static final Set<Class<?>> ACCOUNT = set(AccountingActivity.class, StatementActivity.class, ClientActivity.class);

    private static Set<Class<?>> set(Class<?>... c) { return new HashSet<>(Arrays.asList(c)); }

    @Override public void onCreate() {
        super.onCreate();
        Fire.init(this);
        Net.restore(this);
        Books.onError = m -> Ui.toast(this, m);
        if (!Session.appRole.equals(Ledger.CLIENT)) ActivationManager.sync(this, false, null);
        registerActivityLifecycleCallbacks(this);
    }

    static boolean allowed(Class<?> c) {
        if (!Fire.configured() || PUBLIC.contains(c)) return true;
        // المدير يستعمل التطبيق دون حساب، والمحاسبة وحدها تطلب الدخول. من دخل بحسابه تبقى عملياته مسجلة.
        if (!Session.on()) return Session.appRole.equals(Ledger.MANAGER) && !Session.signedIn() && !ACCOUNT.contains(c);
        if (Session.isManager()) return true;
        if (Session.isClient()) return CLIENT.contains(c);
        return !MANAGER_ONLY.contains(c);
    }

    private static boolean ours(Activity a) { return a.getClass().getName().startsWith("com.kassem."); }

    @Override public void onActivityCreated(Activity a, Bundle b) {
        if (!ours(a) || allowed(a.getClass())) return;
        if (Session.on()) Ui.toast(a, "هذه الشاشة للمدير فقط");
        else a.startActivity(new Intent(a, AccountLoginActivity.class));
        a.finish();
    }
    @Override public void onActivityStarted(Activity a) { if (ours(a)) LockActivity.started(a); }
    @Override public void onActivityResumed(Activity a) {}
    @Override public void onActivityPaused(Activity a) {}
    @Override public void onActivityStopped(Activity a) { if (ours(a)) LockActivity.stopped(); }
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
    @Override public void onActivityDestroyed(Activity a) {}
}
