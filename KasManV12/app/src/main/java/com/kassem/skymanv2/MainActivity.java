package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import com.kassem.skymanv2.accounting.AccountLoginActivity;
import com.kassem.skymanv2.accounting.AccountingActivity;
import com.kassem.skymanv2.accounting.Fire;
import com.kassem.skymanv2.accounting.Session;
import com.kassem.skymanv2.accounting.StatementActivity;

import org.json.JSONObject;

/** الرئيسية: حالة الراوتر الآن، وحالة التفعيل، والأقسام. */
public class MainActivity extends Activity {
    private final Runnable licence = this::showLicence;
    private int asked; // نتجاهل رد راوتر سابق وصل بعد تغيير الشبكة

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        click(R.id.btnDashboard, v -> startActivity(new Intent(this, SavedNetworksActivity.class)));
        click(R.id.btnAddUser, v -> Routers.pick(this, AddCardsActivity.class));
        click(R.id.btnTools, v -> startActivity(new Intent(this, ToolsActivity.class)));
        click(R.id.btnSettings, v -> startActivity(new Intent(this, SettingsActivity.class)));
        click(R.id.licenceCard, v -> ActivationManager.showActivationDialog(this));
        click(R.id.btnLanguage, v -> com.kassem.skymanv2.accounting.Tr.choose(this));
        click(R.id.btnAccounting, v -> accounting());
        if (Session.isDistributor()) {
            ((TextView) findViewById(R.id.accountingTitle)).setText(t("حسابي"));
            ((TextView) findViewById(R.id.accountingInfo)).setText(t("رصيدك وكشف عملياتك"));
            findViewById(R.id.btnTools).setVisibility(View.GONE);
        }
        ActivationManager.watch(licence);
    }

    private void click(int id, View.OnClickListener l) { findViewById(id).setOnClickListener(l); }

    private void accounting() {
        if (Session.on()) startActivity(new Intent(this, Session.isManager() ? AccountingActivity.class : StatementActivity.class));
        else if (Fire.configured()) startActivity(new Intent(this, AccountLoginActivity.class));
        else new AlertDialog.Builder(this).setTitle(t("المحاسبة")).setMessage(t("هذه النسخة بُنيت بدون إعداد المحاسبة.")).setPositiveButton(t("حسناً"), null).show();
    }

    @Override protected void onResume() {
        super.onResume();
        showLicence();
        showRouter();
    }

    private void showLicence() {
        ActivationManager.Status s = ActivationManager.status(this);
        TextView t = findViewById(R.id.tvMainActivationStatus);
        t.setText(ActivationManager.getShortStatus(this));
        boolean calm = s.state == ActivationManager.State.FOREVER || s.state == ActivationManager.State.ACTIVE && s.days > 7;
        t.setTextColor(!s.allowed() ? 0xFFC62828 : calm ? 0xFF2E7D32 : 0xFF9A5B00);
        findViewById(R.id.licenceAction).setVisibility(calm ? View.GONE : View.VISIBLE);
    }

    private void showRouter() {
        TextView name = findViewById(R.id.routerName), big = findViewById(R.id.routerOnline), info = findViewById(R.id.routerInfo);
        String n = Routers.last(this);
        JSONObject j = n == null ? null : Routers.get(this, n);
        int turn = ++asked;
        big.setVisibility(View.GONE);
        if (j == null) {
            name.setText(t("ابدأ بإضافة شبكتك"));
            info.setText(t("أدخل عنوان الراوتر مرة واحدة، وستظهر حالته هنا كلما فتحت التطبيق."));
            click(R.id.routerCard, v -> startActivity(new Intent(this, MikrotikLoginActivity.class)));
            return;
        }
        name.setText(n);
        info.setText(t("جاري قراءة حالة الراوتر"));
        click(R.id.routerCard, v -> startActivity(Routers.open(this, n, DashboardActivity.class)));
        Routers.pulse(this, j.optString("ip"), j.optString("port"), j.optString("username"), j.optString("password"), p -> {
            if (turn != asked) return;
            info.setText(p.error != null ? p.error : p.line());
            big.setVisibility(p.error != null ? View.GONE : View.VISIBLE);
            big.setText(t("المتصلون الآن: {0}", p.online));
        });
    }

    @Override protected void onDestroy() { super.onDestroy(); ActivationManager.unwatch(licence); }
}
