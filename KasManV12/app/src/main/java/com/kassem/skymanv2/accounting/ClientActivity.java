package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** شاشة العميل: يستعلم عن كرته ويعبئه فقط. */
public class ClientActivity extends AppCompatActivity {
    private static final int INK = 0xFF0F172A, SLATE = 0xFF64748B, INDIGO = 0xFF3B3FCF, PRICE = 0xFF3730A3, PANEL = 0xFFEEF1F9;
    private static final long WAIT_MS = 90_000;
    /** حجم الباقة ← وصفها ولونها. */
    private static final Object[][] TAGS = {
            {2, Tr.key("سريعة"), 0xFF0EA5E9}, {4, Tr.key("اقتصادية"), 0xFF0D9488}, {8, Tr.key("شائعة"), 0xFF2563EB}, {12, Tr.key("أسبوعية"), 0xFF4F46E5},
            {24, Tr.key("وفيرة"), 0xFF7C3AED}, {36, Tr.key("عائلية"), 0xFF9333EA}, {40, Tr.key("ممتازة"), 0xFFD97706}, {48, Tr.key("أكبر باقة"), 0xFF059669}};

    private LinearLayout details, packs, account, history, chips;
    private EditText number;
    private String svc = ""; // فارغ = تلقائي حسب الحساب
    private List<Op> ops = new ArrayList<>();
    private Set<String> open = new HashSet<>();
    private DocumentSnapshot answer;
    private long askedAt;
    private String failed = "";
    private ListenerRegistration reg, cardReg;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable refresh = this::render, late = this::render;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Session.on()) return;
        LinearLayout body = Ui.screen(this, t("تعبئة كرتي"));

        LinearLayout s = panel(PANEL, 0xFFE2E8F0);
        s.addView(Ui.text(this, t("أدخل رقم كرتك للاستعلام والتعبئة"), 16, INK, true));
        number = new EditText(this);
        number.setInputType(Ui.TEXT);
        number.setSingleLine(true);
        number.setText(Session.me.card);
        number.setContentDescription(t("رقم الكرت"));
        number.setTextSize(18);
        number.setTypeface(null, android.graphics.Typeface.BOLD);
        number.setTextColor(INK);
        number.setGravity(Gravity.CENTER_VERTICAL | Gravity.LEFT);
        number.setTextDirection(View.TEXT_DIRECTION_LTR);
        number.setBackground(box(Color.WHITE, 0xFFE2E8F0, 26));
        number.setPadding(dp(16), dp(12), dp(16), dp(12));
        number.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int x, int y, int z) {}
            @Override public void onTextChanged(CharSequence c, int x, int y, int z) {}
            @Override public void afterTextChanged(android.text.Editable e) { render(); }
        });
        Button go = Ui.button(this, t("استعلام"), INDIGO, v -> {
            if (mine()) ask(); else Ui.toast(this, t("هذا الكرت غير مرتبط بحسابك. تأكد من الرقم أو راجع المدير."));
        });
        go.setBackground(box(INDIGO, 0, 16));
        go.setTextSize(16);
        go.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(0, dp(10), 0, dp(8));
        line.addView(number, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(dp(104), dp(50));
        gp.setMarginStart(dp(8));
        line.addView(go, gp);
        s.addView(line);
        chips = new LinearLayout(this);
        s.addView(chips);
        body.addView(s);

        body.addView(details = Ui.column(this));
        body.addView(packs = Ui.column(this));
        body.addView(account = Ui.column(this));
        body.addView(history = Ui.column(this));
        body.addView(Ui.soft(this, "🌐 " + Tr.name(), v -> Tr.choose(this)));
        body.addView(Ui.legal(this));
        body.addView(Ui.button(this, t("تسجيل الخروج"), Ui.GREY, v -> Ui.confirm(this, t("تسجيل الخروج"),
                t("الدخول مرة أخرى يحتاج إنترنت."), t("خروج"), () -> {
                    Session.signOut(this);
                    startActivity(new Intent(this, AccountLoginActivity.class));
                    finish();
                })));
        TextView version = Ui.text(this, t("الإصدار {0}", com.kassem.skymanv2.BuildConfig.VERSION_NAME), 12, SLATE, false);
        version.setGravity(Gravity.CENTER);
        body.addView(version);
        body.addView(Ui.about(this));
        Session.watch(refresh);
        reg = Live.on(Fire.col("ops").whereEqualTo("account", Session.me.id), (x, e) -> {
            if (x == null) return;
            List<Op> l = new ArrayList<>();
            for (DocumentSnapshot d : x.getDocuments()) l.add(Op.from(d.getId(), d.getData()));
            l.sort((m, n) -> Long.compare(n.at, m.at));
            ops = l;
            // بعد اكتمال تعبئة نحدّث تفاصيل الكرت من تلقاء أنفسنا
            Set<String> now = new HashSet<>();
            boolean filled = false;
            for (Op o : l) {
                if (o.status.equals(Ledger.PENDING) || o.status.equals(Ledger.RUNNING)) now.add(o.id);
                else filled |= open.contains(o.id) && o.status.equals(Ledger.DONE);
            }
            open = now;
            if (filled && Session.on()) ask(); else render();
        });
        cardReg = Live.on(card(), (d, e) -> {
            if (d == null || !Session.on()) return;
            boolean first = answer == null;
            answer = d;
            // أول فتح للتطبيق: نجلب التفاصيل دون انتظار ضغطة
            if (first && d.getString("data") == null && mine()) ask(); else render();
        });
        Books.onError = m -> Ui.toast(getApplicationContext(), m);
        render();
    }

    private com.google.firebase.firestore.DocumentReference card() { return Fire.at("cards/" + Session.me.id); }

    private boolean mine() { return Ui.val(number).equals(Session.me.card) && !Session.me.card.isEmpty(); }

    private String service() { return svc.isEmpty() ? Session.me.svc : svc; }

    /** يرسل طلب استعلام، فيرد عليه الراوتر أو جهاز المدير. */
    private void ask() {
        Map<String, Object> m = new HashMap<>();
        m.put("network", Session.me.network); m.put("card", Session.me.card); m.put("svc", service());
        m.put("status", "ask"); m.put("askedAt", FieldValue.serverTimestamp());
        askedAt = System.currentTimeMillis();
        failed = "";
        card().set(m, SetOptions.merge()).addOnFailureListener(e -> { failed = t("تعذر إرسال الاستعلام: {0}", e.getMessage()); askedAt = 0; render(); });
        main.removeCallbacks(late);
        main.postDelayed(late, WAIT_MS + 500);
        render();
    }

    private void render() {
        if (!Session.on()) return;
        Acc me = Session.me;
        chips.removeAllViews();
        for (String[] c : new String[][]{{"", t("تلقائي")}, {"hotspot", t("هوتسبوت")}, {"um", t("يوزر منجر")}}) {
            boolean on = svc.equals(c[0]);
            TextView t = Ui.text(this, on ? "✓  " + c[1] : c[1], 13, INK, on);
            t.setGravity(Gravity.CENTER);
            t.setBackground(box(on ? 0xFFE8DEF8 : 0, on ? 0 : 0xFF79747E, 8));
            t.setPadding(dp(14), dp(8), dp(14), dp(8));
            t.setOnClickListener(v -> { svc = c[0]; render(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.setMarginEnd(dp(8));
            chips.addView(t, p);
        }
        details.removeAllViews();
        packs.removeAllViews();
        if (mine()) { showDetails(me); showPackages(me); }
        showAccount(me);
        showHistory();
    }

    private void showDetails(Acc me) {
        boolean waiting = askedAt > 0 && answer != null && "ask".equals(answer.getString("status"));
        boolean noReply = waiting && System.currentTimeMillis() - askedAt >= WAIT_MS;
        String data = answer == null ? null : answer.getString("data");
        CardInfo i = CardInfo.parse(data);
        if (i != null && !(i.card.equals(me.card) && i.svc.equals(service()))) i = null;
        String msg = !failed.isEmpty() ? failed
                : noReply ? t("لم يصل رد من الراوتر. حاول بعد قليل أو راجع المدير.")
                : waiting ? t("⏳ جاري جلب بيانات الكرت من الراوتر... قد يستغرق ثواني")
                : i == null && CardInfo.NONE.equals(data) && askedAt > 0 ? t("لم نجد هذا الكرت على الراوتر. جرّب نوعاً آخر أو راجع المدير.") : "";
        if (!msg.isEmpty()) {
            LinearLayout n = panel(Color.WHITE, 0xFFE2E8F0);
            n.addView(Ui.text(this, msg, 14, noReply || !waiting ? Ui.ORANGE : INDIGO, true));
            details.addView(n);
        }
        if (i == null) return;

        LinearLayout c = panel(0, 0);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF0F766E, 0xFF1E3A8A, 0xFF0F172A});
        g.setCornerRadius(dp(24));
        c.setBackground(g);
        c.setPadding(dp(18), dp(18), dp(18), dp(18));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout title = Ui.column(this);
        title.addView(Ui.text(this, t("كرت رقم: \u2066{0}\u2069", i.card), 19, Color.WHITE, true));
        title.addView(pill(i.state(), i.disabled || i.finished() ? 0xFFDC2626 : 0xFF0284C7, Color.WHITE, 13));
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView again = Ui.text(this, t("تحديث ↻"), 14, Color.WHITE, false);
        again.setGravity(Gravity.CENTER);
        again.setBackground(box(0x33FFFFFF, 0, 14));
        again.setPadding(dp(18), dp(12), dp(18), dp(12));
        again.setEnabled(!waiting || noReply);
        again.setAlpha(again.isEnabled() ? 1f : 0.5f);
        again.setOnClickListener(v -> ask());
        head.addView(again);
        c.addView(head);

        TextView l = Ui.text(this, t("الرصيد المتبقي من البيانات"), 13, 0xFFCBD5E1, false);
        l.setPadding(0, dp(16), 0, 0);
        c.addView(l);
        LinearLayout big = new LinearLayout(this);
        big.setGravity(Gravity.BOTTOM);
        big.addView(ltr(i.none() ? "0 B" : i.limit > 0 ? CardInfo.size(i.left()) : t("غير محدود"), 32, 0xFF6EE7B7), new LinearLayout.LayoutParams(0, -2, 1));
        if (i.limit > 0) big.addView(Ui.text(this, t("المستهلك {0}%", i.percent()), 14, 0xFFFDE68A, true));
        c.addView(big);
        if (i.limit > 0) {
            LinearLayout bar = new LinearLayout(this);
            bar.setBackground(box(0x40FFFFFF, 0, 5));
            View fill = new View(this);
            fill.setBackground(box(i.percent() >= 90 ? 0xFFF87171 : 0xFF6EE7B7, 0, 5));
            bar.addView(fill, new LinearLayout.LayoutParams(0, dp(9), i.percent()));
            bar.addView(new View(this), new LinearLayout.LayoutParams(0, dp(9), 100 - i.percent()));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(9));
            p.setMargins(0, dp(10), 0, 0);
            c.addView(bar, p);
        }
        c.addView(divider(0x33FFFFFF));
        c.addView(pair(t("إجمالي الباقة (الكلي)"), i.none() ? "0 B" : i.limit > 0 ? CardInfo.size(i.limit) : t("غير محدود"), Color.WHITE,
                t("إجمالي الاستهلاك"), CardInfo.size(i.used()), 0xFFFDE68A));
        TextView io = Ui.text(this, t("التحميل: \u2066{0}\u2069   •   الرفع: \u2066{1}\u2069", CardInfo.size(i.download), CardInfo.size(i.upload)), 13, 0xFFD1FAE5, false);
        io.setPadding(0, dp(8), 0, dp(12));
        c.addView(io);
        c.addView(pair(t("الوقت المستهلك / الحد"), CardInfo.time(i.seconds) + (i.maxSeconds > 0 ? " / " + CardInfo.time(i.maxSeconds) : ""), Color.WHITE,
                t("البروفايل / النظام"), ("um".equals(i.svc) ? t("يوزر منجر") : t("هوتسبوت")) + (i.profile.isEmpty() ? "" : " • " + i.profile), Color.WHITE));
        java.util.Date at = answer.getDate("at");
        String foot = (at == null ? "" : t("آخر تحديث: \u2066{0}\u2069", Ui.date(at.getTime()))) + (i.all ? t("\nالاستهلاك قد يشمل باقات سابقة لهذا الكرت.") : "");
        TextView f = Ui.text(this, foot, 12, 0xFFCBD5E1, false);
        f.setPadding(0, dp(12), 0, 0);
        c.addView(f);
        details.addView(c);
    }

    private void showPackages(Acc me) {
        long left = Math.max(0, Ledger.available(me.balance, me.creditLimit));
        String stop = !me.active ? t("حسابك موقوف. راجع المدير.") : !open.isEmpty() ? t("لديك تعبئة قيد التنفيذ. انتظر حتى تكتمل.") : "";
        packs.addView(Ui.text(this, stop.isEmpty() ? t("اختر الباقة  •  المتاح للتعبئة: {0}", Ledger.money(left)) : stop, 14, stop.isEmpty() ? SLATE : Ui.ORANGE, !stop.isEmpty()));
        List<View> cells = new ArrayList<>();
        for (Pkg p : Session.activePackages()) {
            if ("um".equals(me.svc) && p.umProfile.isEmpty()) continue;
            boolean ok = stop.isEmpty() && p.price <= left;
            View v = tile(p);
            v.setEnabled(ok);
            v.setAlpha(ok ? 1f : 0.5f);
            v.setOnClickListener(x -> buy(p));
            v.setClickable(ok);
            cells.add(v);
        }
        for (int k = 0; k < cells.size(); k += 2) {
            LinearLayout r = Ui.row(this, cells.get(k), k + 1 < cells.size() ? cells.get(k + 1) : new View(this));
            packs.addView(r);
        }
    }

    private View tile(Pkg p) {
        String tag = "";
        int color = 0xFF2563EB;
        for (Object[] t : TAGS) if (p.bytes == (int) t[0] * Pkg.GB) { tag = t((String) t[1]); color = (int) t[2]; }
        LinearLayout c = panel(PANEL, color);
        c.setContentDescription(t("تعبئة {0}", p.label()));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        if (!tag.isEmpty()) head.addView(pill(tag, color, Color.WHITE, 12), new LinearLayout.LayoutParams(-2, -2));
        head.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        head.addView(Ui.text(this, t("⚡ تعبئة"), 12, SLATE, false));
        c.addView(head);
        TextView n = Ui.text(this, Tr.show(p.name), 24, INK, true);
        n.setPadding(0, dp(12), 0, dp(10));
        c.addView(n);
        c.addView(pill(Ledger.money(p.price), 0xFFEEF2FF, PRICE, 16));
        return c;
    }

    private void showAccount(Acc me) {
        long sales = 0, paid = 0;
        for (Op o : ops) {
            if (Ledger.FAILED.equals(o.status)) continue;
            if (Ledger.isSale(o.kind)) sales += o.amount; else if (Ledger.PAYMENT.equals(o.kind)) paid += o.amount;
        }
        account.removeAllViews();
        LinearLayout c = panel(PANEL, 0xFFE2E8F0);
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout t = Ui.column(this);
        t.addView(Ui.text(this, t("رصيد حسابك المالي مع المدير"), 13, SLATE, false));
        t.addView(Ui.text(this, Ledger.money(Math.abs(me.balance)), 24, INK, true));
        head.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        TextView share = Ui.text(this, t("مشاركة"), 14, INK, false);
        share.setGravity(Gravity.CENTER);
        share.setBackground(box(0xFFE8DEF8, 0, 14));
        share.setPadding(dp(22), dp(12), dp(22), dp(12));
        String state = me.balance == 0 ? t("✓ حسابك خالص — لا توجد مبالغ مستحقة") : me.balance < 0 ? t("عليك للمدير {0}", Ledger.money(-me.balance)) : t("لك رصيد {0}", Ledger.money(me.balance));
        String totals = t("إجمالي التعبئة: {0}\nسندات القبض: {1}", Ledger.money(sales), Ledger.money(paid));
        share.setOnClickListener(v -> Ui.share(this, t("{0}\nالكرت: {1}\n{2}\n{3}", me.name, me.card, state, totals)));
        head.addView(share);
        c.addView(head);
        c.addView(pill(state, me.balance < 0 ? 0xFFFEE2E2 : 0xFFE0F2FE, me.balance < 0 ? Ui.RED : 0xFF0369A1, 13));
        c.addView(divider(0xFFDDE3EE));
        LinearLayout sums = new LinearLayout(this);
        sums.addView(Ui.text(this, t("إجمالي التعبئة: {0}", Ledger.money(sales)), 13, Ui.ORANGE, true), new LinearLayout.LayoutParams(0, -2, 1));
        sums.addView(Ui.text(this, t("سندات القبض: {0}", Ledger.money(paid)), 13, 0xFF047857, true));
        c.addView(sums);
        account.addView(c);
    }

    private void showHistory() {
        history.removeAllViews();
        if (!ops.isEmpty()) history.addView(Ui.text(this, t("آخر العمليات"), 16, Ui.BLUE, true));
        for (Op o : ops.subList(0, Math.min(30, ops.size()))) {
            LinearLayout c = Ui.card(this);
            c.addView(Ui.text(this, o.title(), 15, 0xFF222222, true));
            c.addView(Ui.text(this, Ledger.money(o.amount) + "  •  " + Ui.date(o.at) + "\n" + o.statusText(), 13, Ui.GREY, false));
            history.addView(c);
        }
    }

    // ---------- عناصر الشكل ----------
    private int dp(int v) { return Ui.dp(this, v); }

    private GradientDrawable box(int fill, int stroke, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radius));
        if (stroke != 0) g.setStroke(Math.max(1, dp(1)), stroke);
        return g;
    }

    private LinearLayout panel(int fill, int stroke) {
        LinearLayout l = Ui.card(this);
        l.setBackground(box(fill, stroke, 20));
        return l;
    }

    private TextView pill(String s, int fill, int color, int sp) {
        TextView t = Ui.text(this, s, sp, color, true);
        t.setBackground(box(fill, 0, 18));
        t.setPadding(dp(12), dp(5), dp(12), dp(5));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.topMargin = dp(4);
        t.setLayoutParams(p);
        return t;
    }

    /** رقم إنجليزي داخل شاشة عربية: يبقى ترتيبه صحيحاً ويُحاذى لليمين. */
    private TextView ltr(String s, int sp, int color) { return Ui.text(this, "\u2066" + s + "\u2069", sp, color, true); }

    private View divider(int color) {
        View v = new View(this);
        v.setBackgroundColor(color);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1)));
        p.setMargins(0, dp(12), 0, dp(12));
        v.setLayoutParams(p);
        return v;
    }

    private View pair(String a, String av, int ac, String b, String bv, int bc) {
        LinearLayout r = new LinearLayout(this);
        LinearLayout x = Ui.column(this), y = Ui.column(this);
        x.addView(Ui.text(this, a, 12, 0xFFCBD5E1, false));
        x.addView(ltr(av, 16, ac));
        y.addView(Ui.text(this, b, 12, 0xFFCBD5E1, false));
        y.addView(bv.equals(t("يوزر منجر")) || bv.equals(t("هوتسبوت")) ? Ui.text(this, bv, 16, bc, true) : ltr(bv, 16, bc));
        // العمود الثاني يلتصق بالحافة اليسرى
        for (int k = 0; k < y.getChildCount(); k++) ((TextView) y.getChildAt(k)).setGravity(Gravity.END);
        r.addView(x, new LinearLayout.LayoutParams(0, -2, 1));
        r.addView(y, new LinearLayout.LayoutParams(0, -2, 1));
        return r;
    }

    private void buy(Pkg p) {
        Acc me = Session.me;
        Ui.confirm(this, t("تأكيد التعبئة"), t("الكرت: {0}\nالباقة: {1}\nيُحسب عليك: {2}\nتصل الباقة خلال دقائق عند توفر الإنترنت.", me.card, Tr.show(p.name), Ledger.money(p.price)), t("تعبئة"), () -> {
            Op o = new Op();
            o.account = me.id; o.accountName = me.name; o.kind = Ledger.REFILL; o.svc = me.svc; o.network = me.network; o.card = me.card;
            o.packageId = p.id; o.packageName = p.name; o.umProfile = p.umProfile; o.bytes = p.bytes; o.days = p.days;
            o.price = p.price; o.count = 1; o.amount = p.price; o.status = Ledger.PENDING;
            Books.add(o);
        });
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        Session.unwatch(refresh);
        main.removeCallbacksAndMessages(null);
        if (reg != null) reg.remove();
        if (cardReg != null) cardReg.remove();
    }
}
