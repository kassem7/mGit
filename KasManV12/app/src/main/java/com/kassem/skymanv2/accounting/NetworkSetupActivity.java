package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.gms.auth.api.identity.AuthorizationRequest;
import com.google.android.gms.auth.api.identity.AuthorizationResult;
import com.google.android.gms.auth.api.identity.Identity;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.common.api.Scope;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Collections;

/** يربط المدير شبكته بحساب جوجله: تلقائياً بإذن منه، أو يدوياً من لوحة Firebase. */
public class NetworkSetupActivity extends AppCompatActivity {
    private static final String SCOPE = "https://www.googleapis.com/auth/cloud-platform";
    private static final int ASK = 1, FILE = 2;

    // الربط يستمر إذا أُغلقت الشاشة وأعيد فتحها
    private static boolean running;
    private static int step = -1;
    private static Exception error;
    private static Cloud.Ready ready;
    private static NetworkSetupActivity shown;

    private LinearLayout body;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Session.appRole.equals(Ledger.MANAGER) || !Fire.configured()) { finish(); return; }
        body = Ui.screen(this, t("ربط شبكتك بحساب جوجل"));
        shown = this;
        render();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (shown == this) shown = null;
    }

    private void render() {
        if (ready != null) { finishSetup(); return; }
        body.removeAllViews();
        if (running) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout c = Ui.card(this);
        if (running) {
            c.addView(Ui.text(this, t("جاري تجهيز قاعدتك. يستغرق ذلك نحو 3 دقائق، فلا تغلق التطبيق."), 15, Ui.INK, true));
            for (int i = 0; i < Cloud.STEPS.length; i++)
                c.addView(Ui.text(this, (i < step ? "✅ " : i == step ? "⏳ " : "▫️ ") + t(Cloud.STEPS[i]), 15, i == step ? Ui.BLUE : Ui.GREY, i == step));
            body.addView(c);
            return;
        }
        if (error instanceof Cloud.Terms) {
            String url = ((Cloud.Terms) error).url;
            c.addView(Ui.text(this, t("بقيت موافقتك على شروط جوجل"), 17, Ui.BLUE, true));
            c.addView(Ui.text(this, t("1. افتح الصفحة وادخل بحساب جوجل نفسه.\n2. وافق على الشروط.\n3. ارجع إلى هنا واضغط «متابعة»."), 15, Ui.INK, false));
            c.addView(Ui.button(this, t("فتح صفحة الشروط"), Ui.BLUE, v -> browse(url)));
            c.addView(Ui.button(this, t("متابعة"), Ui.GREEN, v -> authorize()));
            body.addView(c);
        } else {
            if (error != null) c.addView(Ui.text(this, t("لم يكتمل الربط: {0}\nأعد المحاولة، وسيكمل التطبيق من حيث توقف.", error.getMessage()), 14, Ui.RED, true));
            c.addView(Ui.text(this, t("ينشئ التطبيق قاعدة بيانات مجانية داخل حساب جوجل الخاص بك. حساباتك وعملياتك تبقى عندك وحدك.\n\nإن سبق أن ربطت شبكتك فاختر الحساب نفسه، وسيستعيدها التطبيق."), 15, Ui.INK, false));
            c.addView(Ui.text(this, t("ستطلب جوجل إذناً لإدارة مشاريع Google Cloud في حسابك. يستعمله التطبيق لتجهيز القاعدة فقط ولا يحفظه."), 13, Ui.GREY, false));
            c.addView(Ui.button(this, t("الربط بحساب جوجل"), Ui.GREEN, v -> authorize()));
            body.addView(c);
        }
        body.addView(Ui.soft(this, t("ربط يدوي من لوحة Firebase"), v -> manual()));
    }

    private void browse(String url) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception e) { Ui.toast(this, t("لا يوجد متصفح على هذا الهاتف")); }
    }

    // ---------------- الإذن ----------------

    private void authorize() {
        Identity.getAuthorizationClient(this).authorize(AuthorizationRequest.builder().setRequestedScopes(Collections.singletonList(new Scope(SCOPE))).build())
                .addOnSuccessListener(this::granted).addOnFailureListener(this::refused);
    }

    private void granted(AuthorizationResult r) {
        if (r.hasResolution()) {
            try { startIntentSenderForResult(r.getPendingIntent().getIntentSender(), ASK, null, 0, 0, 0); } catch (Exception e) { refused(e); }
        } else if (r.getAccessToken() == null || !r.getGrantedScopes().contains(SCOPE)) refused(new Exception(t("لم يُمنح الإذن المطلوب")));
        else start(r.getAccessToken());
    }

    private void refused(Exception e) {
        int code = e instanceof ApiException ? ((ApiException) e).getStatusCode() : 0;
        if (code == 16) return; // أغلق النافذة بنفسه
        error = new Exception(code == 7 ? t("تأكد من الإنترنت.") : t("تعذر أخذ إذن جوجل ({0}).", (code == 0 ? e.getMessage() : t("رمز {0}", code))));
        render();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == ASK && data != null) {
            try { granted(Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data)); } catch (ApiException e) { refused(e); }
        }
        if (request == FILE && result == RESULT_OK && data != null && data.getData() != null) load(data.getData());
    }

    // ---------------- الربط التلقائي ----------------

    void start(String token) {
        if (running) return;
        String rules;
        try { rules = rules(); } catch (Exception e) { refused(e); return; }
        running = true; error = null; step = 0;
        Net.background(() -> new Cloud(token, rules, i -> runOnUiThread(() -> { step = i; if (shown != null) shown.render(); })).run(), (v, e) -> {
            running = false;
            error = e;
            ready = (Cloud.Ready) v;
            if (shown != null) shown.render();
        });
        render();
    }

    private String rules() throws Exception { try (InputStream in = getAssets().open("network.rules")) { return read(in); } }

    private static String read(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        for (int n; (n = in.read(b)) > 0; ) { out.write(b, 0, n); if (out.size() > 1_000_000) throw new Exception(t("ملف كبير")); }
        return out.toString("UTF-8");
    }

    private void finishSetup() {
        Cloud.Ready r = ready;
        ready = null; error = null; step = -1;
        Net.leave(this);
        Net.set(this, r.project, r.key, r.app, r.code);
        Ui.toast(getApplicationContext(), r.code.isEmpty() ? t("قاعدتك جاهزة. أنشئ حساب المدير.") : t("استُعيدت شبكتك. ادخل بحساب المدير."));
        startActivity(new Intent(this, AccountLoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
        finish();
    }

    // ---------------- الربط اليدوي ----------------

    private void manual() {
        LinearLayout c = Ui.column(this);
        c.addView(Ui.text(this, t("لمن لا يريد إعطاء التطبيق إذناً. من لوحة Firebase بحسابك:\n\n1. أنشئ مشروعاً جديداً (Create a project).\n2. من Authentication ثم Sign-in method فعّل Email/Password.\n3. من Firestore Database أنشئ قاعدة بوضع Production.\n4. في تبويب Rules امسح الموجود والصق القواعد، ثم Publish.\n5. من Project settings أضف تطبيق Android باسم com.kassem.kasmanpro ونزّل ملف google-services.json.\n6. اختر الملف من هنا."), 14, Ui.INK, false));
        c.addView(Ui.button(this, t("فتح لوحة Firebase"), Ui.BLUE, v -> browse("https://console.firebase.google.com/")));
        c.addView(Ui.button(this, t("نسخ قواعد الحماية"), Ui.BLUE, v -> {
            try { getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("rules", rules())); Ui.toast(this, t("نُسخت القواعد")); }
            catch (Exception e) { Ui.toast(this, t("تعذر النسخ: {0}", e.getMessage())); }
        }));
        Ui.form(this, t("الربط اليدوي"), c, t("اختيار الملف"), () -> {
            try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), FILE); }
            catch (Exception e) { Ui.toast(this, t("لا يوجد تطبيق ملفات على هذا الهاتف")); return false; }
            return true;
        });
    }

    private void load(Uri file) {
        try (InputStream in = getContentResolver().openInputStream(file)) {
            ready = parse(read(in));
            render();
        } catch (Exception e) {
            new AlertDialog.Builder(this).setMessage(t("هذا ليس ملف google-services.json صحيحاً.")).setPositiveButton(t("حسناً"), null).show();
        }
    }

    static Cloud.Ready parse(String json) throws Exception {
        JSONObject o = new JSONObject(json), c = o.getJSONArray("client").getJSONObject(0);
        Cloud.Ready r = new Cloud.Ready();
        r.project = o.getJSONObject("project_info").getString("project_id");
        r.app = c.getJSONObject("client_info").getString("mobilesdk_app_id");
        r.key = c.getJSONArray("api_key").getJSONObject(0).getString("current_key");
        if (r.project.equals(Fire.centralProjectId())) throw new Exception("central");
        return r;
    }
}
