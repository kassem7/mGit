package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

/** إضافة شبكة أو تعديلها. نجرب الاتصال قبل الحفظ حتى يظهر الخطأ هنا لا لاحقاً. */
public class MikrotikLoginActivity extends Activity {
    private String editing;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE); // كلمة مرور الراوتر لا تظهر في لقطات الشاشة
        setContentView(R.layout.activity_mikrotik_login);
        editing = getIntent().getStringExtra("editNetwork");
        ((TextView) findViewById(R.id.tvHeaderTitle)).setText(editing == null ? t("إضافة شبكة") : t("تعديل الشبكة"));
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        ActivationManager.setupHeaderStatus(this);
        JSONObject j = editing == null ? null : Routers.get(this, editing);
        if (j != null && b == null) {
            field(R.id.etNetworkName).setText(editing);
            field(R.id.etIp).setText(j.optString("ip"));
            field(R.id.etUsername).setText(j.optString("username"));
            field(R.id.etPassword).setText(j.optString("password"));
            field(R.id.etPort).setText(j.optString("port"));
        }
        // حسابات العملاء مربوطة باسم الشبكة، فتغييره يقطعها
        if (editing != null) field(R.id.etNetworkName).setEnabled(false);
        findViewById(R.id.btnSave).setOnClickListener(v -> save());
    }

    private EditText field(int id) { return findViewById(id); }
    private String val(int id) { return field(id).getText().toString().trim(); }

    private void save() {
        String name = editing != null ? editing : val(R.id.etNetworkName), ip = val(R.id.etIp), user = val(R.id.etUsername), pass = field(R.id.etPassword).getText().toString();
        String port = val(R.id.etPort).isEmpty() ? "8728" : val(R.id.etPort);
        int required = name.isEmpty() ? R.id.etNetworkName : ip.isEmpty() ? R.id.etIp : user.isEmpty() ? R.id.etUsername : pass.isEmpty() ? R.id.etPassword : 0;
        if (required != 0) { field(required).setError(t("مطلوب")); field(required).requestFocus(); return; }
        int n = port.length() > 5 ? 0 : Integer.parseInt(port);
        if (n < 1 || n > 65535) { field(R.id.etPort).setError(t("بين 1 و65535")); return; }
        if (editing == null && Routers.prefs(this).contains(name)) { field(R.id.etNetworkName).setError(t("لديك شبكة بهذا الاسم")); return; }
        Button go = findViewById(R.id.btnSave);
        go.setEnabled(false);
        go.setText(t("جاري تجربة الاتصال"));
        Routers.pulse(this, ip, port, user, pass, p -> {
            go.setEnabled(true);
            go.setText(t("حفظ"));
            if (p.error == null) { store(name, ip, port, user, pass, t("تم الحفظ. الراوتر متصل، الإصدار {0}", p.version)); return; }
            new AlertDialog.Builder(this).setTitle(t("لم ينجح الاتصال")).setMessage(p.error)
                    .setPositiveButton(t("مراجعة البيانات"), null)
                    .setNegativeButton(t("حفظ على أي حال"), (d, w) -> store(name, ip, port, user, pass, t("تم الحفظ"))).show();
        });
    }

    private void store(String name, String ip, String port, String user, String pass, String message) {
        try {
            Routers.prefs(this).edit().putString(name, new JSONObject().put("ip", ip).put("username", user).put("password", pass).put("port", port).toString()).apply();
        } catch (JSONException e) { throw new IllegalStateException(e); }
        getSharedPreferences("Routers", MODE_PRIVATE).edit().putString("last", name).apply();
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        finish();
    }
}
