package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.kassem.skymanv2.accounting.CardInfo;

import java.util.ArrayList;
import java.util.List;

public class ArchiveAdapter extends RecyclerView.Adapter<ArchiveAdapter.ViewHolder> {
    /** أزرار الحالة. المعطل قد يكون مستعملاً أو منتهياً أيضاً، فيُعد في الاثنين. */
    public enum Filter { ALL, USED, NEW, DONE, DISABLED }

    public interface Listener {
        void onSelectionChanged();
        void onMenu(View anchor, CardModel card);
    }

    private final List<CardModel> all = new ArrayList<>(), shown = new ArrayList<>();
    private final Listener listener;
    private String query = "";
    private Filter filter = Filter.ALL;

    private final boolean um;
    private final String label;

    public ArchiveAdapter(Listener listener, boolean um) { this.listener = listener; this.um = um; label = um ? t("الباقة") : t("البروفايل"); }

    public void setCards(List<CardModel> cards) { all.clear(); all.addAll(cards); refresh(); }
    public void setQuery(String q) { query = q.trim().toLowerCase(); refresh(); }
    public void setFilter(Filter f) { filter = f; refresh(); }
    public Filter getFilter() { return filter; }
    public List<CardModel> cards() { return all; }
    public CardModel at(int position) { return shown.get(position); }

    /** يعيد حساب المعروض. الكرت المخفي يفقد تحديده حتى لا يُحذف أو يُستعاد كرت لا يراه المستخدم. */
    public void refresh() {
        shown.clear();
        for (CardModel c : all) {
            if (matches(c, filter) && c.matches(query)) shown.add(c);
            else c.selected = false;
        }
        notifyDataSetChanged();
        listener.onSelectionChanged();
    }

    private static boolean matches(CardModel c, Filter f) {
        switch (f) {
            case USED: return c.state() == CardModel.State.USED;
            case NEW: return c.state() == CardModel.State.NEW;
            case DONE: return c.state() == CardModel.State.DONE;
            case DISABLED: return c.disabled;
            default: return true;
        }
    }

    public int count(Filter f) {
        int n = 0;
        for (CardModel c : all) if (matches(c, f)) n++;
        return n;
    }

    public void selectAll(boolean on) {
        for (CardModel c : shown) c.selected = on;
        notifyDataSetChanged();
        listener.onSelectionChanged();
    }

    public List<CardModel> selected() {
        List<CardModel> out = new ArrayList<>();
        for (CardModel c : shown) if (c.selected) out.add(c);
        return out;
    }

    @Override public int getItemCount() { return shown.size(); }

    @NonNull @Override public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(com.kassem.skymanv2.accounting.Tr.view(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_card_archive, parent, false)));
    }

    /** يثبت ترتيب "1.52 GB" وسط النص العربي. */
    private static String ltr(String s) { return "\u2066" + s + "\u2069"; }

    private static String size(long b, String zero) {
        return b == CardModel.UNKNOWN ? t("غير معروف") : b == 0 && zero != null ? zero : ltr(CardInfo.size(b));
    }

    @Override public void onBindViewHolder(@NonNull ViewHolder h, int position) {
        CardModel c = shown.get(position);
        CardModel.State s = c.state();
        h.name.setText(ltr(c.name));
        h.remain.setText(s == CardModel.State.DONE ? t("انتهى الرصيد") : c.limit == CardModel.UNKNOWN || (um && s == CardModel.State.OLD) ? t("المتبقي غير معروف")
                : c.limit == 0 ? t("حجم بلا حد") : t("المتبقي {0}", ltr(CardInfo.size(c.left()))));
        h.remain.setTextColor(s.color);
        // كرت منتهٍ أعيد من الأرشيف حده بايت واحد، ولا معنى لعرضه
        h.limit.setText(c.limit == 1 ? label + ": " + pack(c) : t("{0}: {1}، استهلك {2}{3}", label, pack(c), size(c.used, null), (c.limit > 0 ? t(" من {0}", ltr(CardInfo.size(c.limit))) : "")));
        h.uptime.setText(t("مدة التشغيل: {0}", (s == CardModel.State.OLD ? t("غير معروفة") : ltr(CardInfo.time(c.seconds)) + (c.maxSeconds > 0 ? t(" من {0}", ltr(CardInfo.time(c.maxSeconds))) : ""))));
        h.comment.setVisibility(c.comment.isEmpty() ? View.GONE : View.VISIBLE);
        h.comment.setText(t("ملاحظة: {0}", ltr(c.comment)));
        h.badge.setText(s.label());
        h.badge.setTextColor(s.color);
        h.badge.setBackgroundTintList(ColorStateList.valueOf(CardModel.tint(s.color)));
        h.off.setVisibility(c.disabled ? View.VISIBLE : View.GONE);
        paint(h, c);
        h.itemView.setOnClickListener(v -> {
            c.selected = !c.selected;
            paint(h, c);
            listener.onSelectionChanged();
        });
        h.menu.setOnClickListener(v -> listener.onMenu(h.menu, c));
        h.itemView.setOnLongClickListener(v -> { listener.onMenu(h.menu, c); return true; });
    }

    private static String pack(CardModel c) { return c.profile.isEmpty() ? t("بلا باقة") : ltr(c.profile); }

    private static void paint(ViewHolder h, CardModel c) {
        int p = c.percentLeft();
        h.gauge.show(p, p >= 0 ? p + "%" : c.state() == CardModel.State.OLD ? t("؟") : t("بلا حد"), c.disabled ? 0xFF5F6B7A : c.state().color, c.selected);
        float d = h.itemView.getResources().getDisplayMetrics().density;
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(14 * d);
        g.setColor(c.selected ? 0xFFE3F0FE : 0xFFFFFFFF);
        g.setStroke(Math.round(d * (c.selected ? 2 : 1)), c.selected ? 0xFF157EED : 0xFFE1E8F0);
        h.itemView.setBackground(g);
        h.itemView.setSelected(c.selected);
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView name, uptime, limit, remain, comment, badge;
        final View off, menu;
        final GaugeView gauge;

        ViewHolder(@NonNull View v) {
            super(v);
            name = v.findViewById(R.id.tvCardName);
            uptime = v.findViewById(R.id.tvCardUptime);
            limit = v.findViewById(R.id.tvCardLimit);
            remain = v.findViewById(R.id.tvCardRemain);
            comment = v.findViewById(R.id.tvCardComment);
            badge = v.findViewById(R.id.tvCardBadge);
            off = v.findViewById(R.id.tvCardOff);
            menu = v.findViewById(R.id.btnCardMenu);
            gauge = v.findViewById(R.id.gauge);
        }
    }
}
