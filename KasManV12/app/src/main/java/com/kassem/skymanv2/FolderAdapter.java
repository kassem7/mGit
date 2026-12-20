package com.kassem.skymanv2;

import android.database.Cursor;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.cardview.widget.CardView;
import androidx.recyclerview.widget.RecyclerView;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class FolderAdapter extends RecyclerView.Adapter<FolderAdapter.ViewHolder> {

    private Cursor cursor;
    private OnFolderClickListener listener;

    public interface OnFolderClickListener {
        void onFolderClick(long id, String name);
        void onFolderDelete(long id, String name);
    }

    public FolderAdapter(Cursor cursor, OnFolderClickListener listener) {
        this.cursor = cursor;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_folder, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        if (cursor != null && cursor.moveToPosition(position)) {
            final long id = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
            final String name = cursor.getString(cursor.getColumnIndexOrThrow("name"));
            final String date = cursor.getString(cursor.getColumnIndexOrThrow("date"));

            // 1. تعيين النصوص
            holder.tvName.setText(name);
            holder.tvFullDate.setText(date); // التاريخ الكامل بجانب الاسم
            holder.tvTimeAgo.setText(getTimeAgo(date)); // الزمن المنقضي تحت الاسم

            // 2. تغيير لون الخلفية والأيقونة بناءً على نوع الملف
            if (name != null && name.contains("500")) {
                holder.cardFolder.setCardBackgroundColor(Color.parseColor("#F1F8E9")); // أخضر فاتح
                holder.imgFolder.setImageResource(android.R.drawable.ic_menu_save);
            } else {
                holder.cardFolder.setCardBackgroundColor(Color.parseColor("#E3F2FD")); // أزرق فاتح
                holder.imgFolder.setImageResource(android.R.drawable.ic_menu_agenda);
            }

            // 3. مستمعات الأحداث
            holder.itemView.setOnClickListener(v -> listener.onFolderClick(id, name));
            holder.btnDelete.setOnClickListener(v -> listener.onFolderDelete(id, name));
        }
    }

    @Override
    public int getItemCount() {
        return (cursor == null) ? 0 : cursor.getCount();
    }

    private String getTimeAgo(String dateString) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());
            Date date = sdf.parse(dateString);
            if (date == null) return "";

            long diff = System.currentTimeMillis() - date.getTime();
            long minutes = diff / (60 * 1000);
            long hours = minutes / 60;
            long days = hours / 24;

            if (minutes < 1) return "الآن";
            if (minutes < 60) return "منذ " + minutes + " دقيقة";
            if (hours < 24) return "منذ " + hours + " ساعة";
            if (days == 1) return "أمس";
            return "منذ " + days + " يوم";
        } catch (Exception e) {
            return "";
        }
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvName, tvFullDate, tvTimeAgo;
        ImageButton btnDelete;
        ImageView imgFolder;
        CardView cardFolder;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvFolderName);
            tvFullDate = itemView.findViewById(R.id.tvFullDate);
            tvTimeAgo = itemView.findViewById(R.id.tvTimeAgo);
            btnDelete = itemView.findViewById(R.id.btnDeleteFolder);
            imgFolder = itemView.findViewById(R.id.imgFolder);
            cardFolder = itemView.findViewById(R.id.cardFolder);
        }
    }
}
