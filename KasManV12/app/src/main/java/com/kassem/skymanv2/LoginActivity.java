package com.kassem.skymanv2;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

import com.kassem.skymanv2.accounting.AccountLoginActivity;
import com.kassem.skymanv2.accounting.Session;

/** نقطة البداية. تطبيق المدير يفتح مباشرة، والموزع والعميل يدخلان بحسابهما لأنه يحدد رصيدهما وكرتهما. */
public class LoginActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        startActivity(new Intent(this, Session.needsLogin() ? AccountLoginActivity.class : MainActivity.class));
        finish();
    }
}
