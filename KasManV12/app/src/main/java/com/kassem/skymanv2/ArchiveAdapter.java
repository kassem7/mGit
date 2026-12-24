package com.kassem.skymanv2;

import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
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

    public ArchiveAdapter(Listener listener) { this.listener = listener; }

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
        return new ViewHolder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_card_archive, parent, false));
    }

    /** يثبت ترتيب "1.52 GB" وسط النص العربي. */
    private static String ltr(String s) { return "\u2066" + s + "\u2069"; }

    private static String size(long b, String zero) {
        return b == CardModel.UNKNOWN ? "غير معروف" : b == 0 && zero != null ? zero : ltr(CardInfo.size(b));
    }

    @Override public void onBindViewHolder(@NonNull ViewHolder h, int position) {
        CardModel c = shown.get(position);
        CardModel.State s = c.state();
        h.name.setText(ltr(c.name));
        h.profile.setText("البروفايل: " + ltr(c.profile));
        h.uptime.setText("مدة التشغيل: " + (s == CardModel.State.OLD ? "غير معروف" : ltr(CardInfo.time(c.seconds) + (c.maxSeconds > 0 ? " / " + CardInfo.time(c.maxSeconds) : ""))));
        h.limit.setText("الباقة: " + size(c.limit, "بلا حد") + " | المستهلك: " + size(c.used, null));
        h.remain.setText("المتبقي: " + (c.limit == 0 ? "بلا حد" : c.limit == CardModel.UNKNOWN ? "غير معروف" : ltr(CardInfo.size(c.left()))));
        h.remain.setTextColor(s == CardModel.State.DONE ? s.color : CardModel.State.NEW.color);
        h.comment.setText("ملاحظة: " + (c.comment.isEmpty() ? "-" : ltr(c.comment)));
        h.badge.setText(s.label);
        h.badge.setBackgroundTintList(ColorStateList.valueOf(s.color));
        h.stripe.setBackgroundColor(s.color);
        h.status.setImageResource(c.disabled ? R.drawable.disable : R.drawable.enable);
        h.status.setContentDescription(c.disabled ? "معطل" : "مفعل");
        h.usage.setImageResource(s == CardModel.State.DONE ? R.drawable.ic_usage_expired : s == CardModel.State.USED ? R.drawable.ic_usage_used : R.drawable.ic_usage_unused);
        h.usage.setVisibility(s == CardModel.State.OLD ? View.INVISIBLE : View.VISIBLE);
        h.check.setChecked(c.selected);
        h.itemView.setOnClickListener(v -> {
            c.selected = !c.selected;
            h.check.setChecked(c.selected);
            listener.onSelectionChanged();
        });
        h.menu.setOnClickListener(v -> listener.onMenu(h.menu, c));
        h.itemView.setOnLongClickListener(v -> { listener.onMenu(h.menu, c); return true; });
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView name, profile, uptime, limit, remain, comment, badge;
        final ImageView status, usage;
        final View stripe, menu;
        final CheckBox check;

        ViewHolder(@NonNull View v) {
            super(v);
            name = v.findViewById(R.id.tvCardName);
            profile = v.findViewById(R.id.tvCardProfile);
            uptime = v.findViewById(R.id.tvCardUptime);
            limit = v.findViewById(R.id.tvCardLimit);
            remain = v.findViewById(R.id.tvCardRemain);
            comment = v.findViewById(R.id.tvCardComment);
            badge = v.findViewById(R.id.tvCardBadge);
            status = v.findViewById(R.id.imgStatus);
            usage = v.findViewById(R.id.imgUsage);
            stripe = v.findViewById(R.id.viewTypeIndicator);
            menu = v.findViewById(R.id.btnCardMenu);
            check = v.findViewById(R.id.chkSelect);
        }
    }
}
