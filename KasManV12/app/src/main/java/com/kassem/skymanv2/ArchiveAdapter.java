package com.kassem.skymanv2;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;

public class ArchiveAdapter extends RecyclerView.Adapter<ArchiveAdapter.ViewHolder> {

    private List<CardModel> fullList; 
    private List<CardModel> displayList; 
    private OnSelectionChangeListener listener;

    public interface OnSelectionChangeListener {
        void onSelectionChanged();
    }

    public ArchiveAdapter(List<CardModel> cardList, OnSelectionChangeListener listener) {
        this.fullList = new ArrayList<>(cardList);
        this.displayList = new ArrayList<>(cardList);
        this.listener = listener;
    }

    // دالة التحديث الاحترافي: تقوم بتصفير القوائم وجلب الجديد
    public void updateData(List<CardModel> newList) {
        this.fullList.clear();
        this.fullList.addAll(newList);
        this.displayList.clear();
        this.displayList.addAll(newList);
        notifyDataSetChanged();
    }

    public void filter(String query) {
        displayList.clear();
        if (query.isEmpty()) {
            displayList.addAll(fullList);
        } else {
            for (CardModel item : fullList) {
                if (item.getName().toLowerCase().contains(query.toLowerCase()) || 
                    item.getComment().toLowerCase().contains(query.toLowerCase())) {
                    displayList.add(item);
                }
            }
        }
        notifyDataSetChanged();
    }

    public void selectAll(boolean isSelected) {
        for (CardModel item : displayList) {
            item.setSelected(isSelected);
        }
        notifyDataSetChanged();
        if (listener != null) listener.onSelectionChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_card_archive, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        CardModel card = displayList.get(position);
        holder.tvName.setText(card.getName());
        holder.tvComment.setText(card.getComment());
        holder.tvProfile.setText("بروفايل: " + card.getProfile());
        
        try {
            long bytes = Long.parseLong(card.getRemain());
            holder.tvRemain.setText("الرصيد: " + formatSize(bytes));
        } catch (Exception e) { holder.tvRemain.setText("الرصيد: 0 B"); }

        holder.checkBox.setOnCheckedChangeListener(null); 
        holder.checkBox.setChecked(card.isSelected());
        
        holder.itemView.setOnClickListener(v -> {
            card.setSelected(!card.isSelected());
            notifyItemChanged(position);
            if (listener != null) listener.onSelectionChanged();
        });

        holder.checkBox.setOnClickListener(v -> {
            card.setSelected(((CheckBox)v).isChecked());
            if (listener != null) listener.onSelectionChanged();
        });
    }

    @Override
    public int getItemCount() { return displayList.size(); }

    public List<CardModel> getSelectedCards() {
        List<CardModel> selected = new ArrayList<>();
        for (CardModel c : displayList) {
            if (c.isSelected()) selected.add(c);
        }
        return selected;
    }

    public int getSelectedCount() {
        int count = 0;
        for (CardModel c : displayList) {
            if (c.isSelected()) count++;
        }
        return count;
    }

    public int getDisplayCount() { return displayList.size(); }

    private String formatSize(long bytes) {
        if (bytes <= 0) return "0 B";
        final String[] units = new String[] { "B", "KB", "MB", "GB", "TB" };
        int digitGroups = (int) (Math.log10(bytes)/Math.log10(1024));
        return new java.text.DecimalFormat("#,##0.#").format(bytes/Math.pow(1024, digitGroups)) + " " + units[digitGroups];
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvName, tvRemain, tvComment, tvProfile;
        CheckBox checkBox;
        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvCardName);
            tvRemain = itemView.findViewById(R.id.tvCardRemain);
            tvComment = itemView.findViewById(R.id.tvCardComment);
            tvProfile = itemView.findViewById(R.id.tvCardProfile); 
            checkBox = itemView.findViewById(R.id.chkSelect);
        }
    }
}
