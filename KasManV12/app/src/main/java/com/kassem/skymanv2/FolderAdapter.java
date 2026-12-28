package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.database.Cursor;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class FolderAdapter extends RecyclerView.Adapter<FolderAdapter.ViewHolder> {
    public interface OnFolderClickListener {
        void onFolderClick(long id, String name);
        void onFolderDelete(long id, String name);
    }

    private final Cursor cursor;
    private final OnFolderClickListener listener;

    public FolderAdapter(Cursor cursor, OnFolderClickListener listener) { this.cursor = cursor; this.listener = listener; }

    @NonNull @Override public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(com.kassem.skymanv2.accounting.Tr.view(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_folder, parent, false)));
    }

    @Override public void onBindViewHolder(@NonNull ViewHolder h, int position) {
        if (!cursor.moveToPosition(position)) return;
        long id = cursor.getLong(0);
        String name = cursor.getString(1);
        h.name.setText(name);
        h.info.setText(info(cursor));
        h.itemView.setOnClickListener(v -> listener.onFolderClick(id, name));
        h.delete.setOnClickListener(v -> listener.onFolderDelete(id, name));
    }

    @Override public int getItemCount() { return cursor.getCount(); }

    /** وصف مجلد من صف getAllFolders: عدد كروته ومتى سُحب. */
    static String info(Cursor c) {
        String date = c.getString(2), ago = ago(date);
        return t("{0} كرت، {1}", c.getInt(3), (ago.isEmpty() ? date : ago));
    }

    private static String ago(String date) {
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(date);
            long minutes = (System.currentTimeMillis() - d.getTime()) / 60000, hours = minutes / 60, days = hours / 24;
            if (minutes < 1) return t("الآن");
            if (minutes < 60) return t("منذ {0} دقيقة", minutes);
            if (hours < 24) return t("منذ {0} ساعة", hours);
            if (days == 1) return t("أمس");
            return days < 30 ? t("منذ {0} يوم", days) : "";
        } catch (Exception e) { return ""; }
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView name, info;
        final View delete;

        ViewHolder(@NonNull View v) {
            super(v);
            name = v.findViewById(R.id.tvFolderName);
            info = v.findViewById(R.id.tvFullDate);
            delete = v.findViewById(R.id.btnDeleteFolder);
        }
    }
}
