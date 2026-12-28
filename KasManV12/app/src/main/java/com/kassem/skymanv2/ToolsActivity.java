package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.os.Bundle;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.kassem.skymanv2.accounting.RouterOps;

import org.json.JSONObject;

import java.util.Map;
import java.util.TreeMap;

import me.legrange.mikrotik.ApiConnection;

public class ToolsActivity extends AppCompatActivity {
    /** بيانات دخول راوتر. */
    private static final class Router {
        final String ip, user, pass, port;
        Router(String ip, String user, String pass, String port) { this.ip = ip; this.user = user; this.pass = pass; this.port = port.isEmpty() ? "8728" : port; }
    }

    private interface Use { void with(Router r); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_tools);
        ((TextView) findViewById(R.id.tvHeaderTitle)).setText(t("أدوات"));
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        ActivationManager.setupHeaderStatus(this);

        tile(R.id.btnBackup, R.drawable.hotspot_1, R.drawable.bg_arc_hotspot, t("أرشيف الهوتسبوت"), () -> pick(r -> archive(r, false)));
        tile(R.id.btnBackupUm, R.drawable.team_2, R.drawable.bg_arc_um, t("أرشيف اليوزر منجر"), () -> pick(r -> archive(r, true)));
        tile(R.id.btnPing, R.drawable.ic_router, R.drawable.bg_arc_ping, t("اختبار الاتصال"), () -> pick(this::ping));
        ((TextView) findViewById(R.id.btnPing).findViewById(R.id.toolInfo)).setText(t("تأكد أن الراوتر يرد وكم يستغرق"));
    }

    @Override protected void onResume() {
        super.onResume();
        latest(R.id.btnBackup, false);
        latest(R.id.btnBackupUm, true);
    }

    private void tile(int id, int icon, int back, String title, Runnable click) {
        View t = findViewById(id);
        ImageView i = t.findViewById(R.id.toolIcon);
        i.setImageResource(icon);
        i.setBackgroundResource(back);
        ((TextView) t.findViewById(R.id.toolTitle)).setText(title);
        t.setOnClickListener(v -> click.run());
    }

    /** آخر سحب وتوزيع كروته حسب الحالة. */
    private void latest(int id, boolean um) {
        View t = findViewById(id);
        TextView info = t.findViewById(R.id.toolInfo), legend = t.findViewById(R.id.toolLegend);
        ShareBar bar = t.findViewById(R.id.toolBar);
        try (ArchiveDatabaseHelper db = new ArchiveDatabaseHelper(this, um); Cursor c = db.getAllFolders()) {
            boolean any = c.moveToFirst();
            bar.setVisibility(any ? View.VISIBLE : View.GONE);
            legend.setVisibility(any ? View.VISIBLE : View.GONE);
            if (!any) { info.setText(t("لا توجد نسخة بعد. اضغط لسحب الكروت")); return; }
            info.setText(t("آخر سحب: {0}", FolderAdapter.info(c)));
            CardModel.State[] states = CardModel.State.values();
            int[] n = new int[states.length], colors = new int[states.length];
            for (CardModel k : db.getCardsByFolder(c.getLong(0))) n[k.state().ordinal()]++;
            SpannableStringBuilder s = new SpannableStringBuilder();
            for (CardModel.State x : states) {
                colors[x.ordinal()] = x.color;
                if (n[x.ordinal()] == 0) continue;
                if (s.length() > 0) s.append("   ");
                int from = s.length();
                s.append(x.label()).append(" ").append(String.valueOf(n[x.ordinal()]));
                s.setSpan(new ForegroundColorSpan(x.color), from, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            bar.show(n, colors);
            legend.setText(s);
        }
    }

    private void archive(Router r, boolean um) {
        startActivity(new Intent(this, ArchiveHotspotActivity.class).putExtra("um", um)
                .putExtra("ip", r.ip).putExtra("username", r.user).putExtra("password", r.pass).putExtra("port", r.port));
    }

    private void ping(Router r) {
        Toast.makeText(this, t("جاري الاتصال..."), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String title, text;
            ApiConnection c = null;
            try {
                c = RouterOps.connect(r.ip, r.port, r.user, r.pass);
                long best = Long.MAX_VALUE;
                Map<String, String> m = null;
                for (int i = 0; i < 4; i++) {
                    long t = System.nanoTime();
                    m = c.execute("/system/resource/print").get(0);
                    best = Math.min(best, (System.nanoTime() - t) / 1000000);
                }
                title = t("الراوتر متصل ✅");
                text = t("زمن الرد: {0} مللي ثانية\nالإصدار: {1}\nيعمل منذ: {2}\nالمعالج: {3}%", Math.max(1, best), m.get("version"), m.get("uptime"), m.get("cpu-load"));
            } catch (Exception e) {
                title = t("لا يوجد اتصال");
                text = t("تعذر الوصول إلى {0}:{1}\n\n{2}\n\nتأكد أن الجوال على شبكة الراوتر، وأن خدمة API مفعلة فيه.", r.ip, r.port, e.getMessage());
            } finally {
                if (c != null) try { c.close(); } catch (Exception ignored) {}
            }
            String a = title, b = text;
            runOnUiThread(() -> { if (!isFinishing()) new AlertDialog.Builder(this).setTitle(a).setMessage(b).setPositiveButton(t("حسناً"), null).show(); });
        }).start();
    }

    // ---------------- اختيار الراوتر ----------------

    /** الشبكات المحفوظة بضغطة واحدة، أو إدخال عنوان آخر. */
    private void pick(Use use) {
        Map<String, Router> saved = new TreeMap<>();
        for (Map.Entry<String, ?> e : com.kassem.licence.Vault.prefs(this, "MikrotikNetworks").getAll().entrySet()) {
            try {
                JSONObject o = new JSONObject(String.valueOf(e.getValue()));
                saved.put(e.getKey(), new Router(o.getString("ip"), o.getString("username"), o.getString("password"), o.optString("port", "8728")));
            } catch (Exception ignored) {}
        }
        BottomSheetDialog d = new BottomSheetDialog(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(com.kassem.skymanv2.accounting.Tr.direction());
        box.setPadding(dp(16), dp(20), dp(16), dp(20));
        box.addView(text(t("اختر الراوتر"), 18, 0xFF17324D, true));
        for (Map.Entry<String, Router> e : saved.entrySet()) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackgroundResource(R.drawable.bg_arc_field);
            row.setPadding(dp(14), dp(10), dp(14), dp(10));
            row.addView(text(e.getKey(), 16, 0xFF17324D, true));
            row.addView(text("\u2066" + e.getValue().ip + ":" + e.getValue().port + "\u2069", 13, 0xFF46566A, false));
            row.setOnClickListener(v -> { d.dismiss(); use.with(e.getValue()); });
            box.addView(row, gap());
        }
        LinearLayout form = form(d, use);
        if (!saved.isEmpty()) {
            TextView other = text(t("إدخال عنوان آخر"), 15, 0xFF0B5FB8, true);
            other.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            other.setBackgroundResource(R.drawable.btn_arc_tint);
            other.setPadding(dp(14), dp(14), dp(14), dp(14));
            form.setVisibility(View.GONE);
            other.setOnClickListener(v -> { other.setVisibility(View.GONE); form.setVisibility(View.VISIBLE); d.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED); });
            box.addView(other, gap());
        }
        box.addView(form);
        ScrollView s = new ScrollView(this);
        s.addView(box);
        d.setContentView(com.kassem.skymanv2.accounting.Press.watch(s));
        d.show();
    }

    private LinearLayout form(BottomSheetDialog d, Use use) {
        SharedPreferences last = com.kassem.licence.Vault.prefs(this, "MikrotikArchivePrefs");
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        EditText ip = field(f, t("عنوان الراوتر (IP)"), last.getString("last_ip", ""), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText user = field(f, t("اسم المستخدم"), last.getString("last_user", ""), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        EditText pass = field(f, t("كلمة المرور"), last.getString("last_pass", ""), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText port = field(f, t("المنفذ"), last.getString("last_port", "8728"), InputType.TYPE_CLASS_NUMBER);
        AppCompatButton go = new AppCompatButton(this);
        go.setText(t("حفظ ومتابعة"));
        go.setTextSize(15);
        go.setTextColor(0xFFFFFFFF);
        go.setBackgroundResource(R.drawable.btn_arc_blue);
        go.setOnClickListener(v -> {
            Router r = new Router(ip.getText().toString().trim(), user.getText().toString().trim(), pass.getText().toString().trim(), port.getText().toString().trim());
            if (r.ip.isEmpty() || r.user.isEmpty()) { (r.ip.isEmpty() ? ip : user).setError(t("مطلوب")); return; }
            last.edit().putString("last_ip", r.ip).putString("last_user", r.user).putString("last_pass", r.pass).putString("last_port", r.port).apply();
            d.dismiss();
            use.with(r);
        });
        LinearLayout.LayoutParams p = gap();
        p.height = dp(50);
        f.addView(go, p);
        return f;
    }

    private EditText field(LinearLayout box, String label, String value, int type) {
        TextView t = text(label, 13, 0xFF46566A, false);
        box.addView(t, gap());
        EditText e = new EditText(this);
        e.setInputType(type);
        e.setText(value);
        e.setTextSize(15);
        e.setBackgroundResource(R.drawable.bg_arc_field);
        e.setPadding(dp(12), 0, dp(12), 0);
        box.addView(e, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        return e;
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD);
        return t;
    }

    private LinearLayout.LayoutParams gap() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(10);
        return p;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
