package com.kassem.skymanv2;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class CardPreviewAdapter extends RecyclerView.Adapter<CardPreviewAdapter.CardViewHolder> {

    private final List<CardData> cards;

    public CardPreviewAdapter(List<CardData> cards) {
        this.cards = cards;
    }

    @NonNull
    @Override
    public CardViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_card_preview, parent, false);
        return new CardViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull CardViewHolder holder, int position) {
        CardData card = cards.get(position);

        holder.tvUsername.setText("اسم المستخدم: " + card.getUsername());
        holder.tvPassword.setText("كلمة السر: " + (card.getPassword().isEmpty() ? "-" : card.getPassword()));
        holder.tvValidity.setText("مدة الصلاحية: " + (card.getValidity().isEmpty() ? "-" : card.getValidity() + " يوم"));
        holder.tvDataLimit.setText("حجم البيانات: " + (card.getDataLimit().isEmpty() ? "-" : card.getDataLimit() + " جيجا"));
        holder.tvProfile.setText("البروفايل: " + (card.getProfile().isEmpty() ? "-" : card.getProfile()));
        holder.tvComment.setText("التعليق: " + (card.getComment().isEmpty() ? "-" : card.getComment()));
        holder.tvMikroComment.setText("ملاحظة الميكروتك: " + (card.getMikroComment().isEmpty() ? "-" : card.getMikroComment()));
    }

    @Override
    public int getItemCount() {
        return cards.size();
    }

    static class CardViewHolder extends RecyclerView.ViewHolder {

        TextView tvUsername, tvPassword, tvValidity, tvDataLimit, tvProfile, tvComment, tvMikroComment;

        public CardViewHolder(@NonNull View itemView) {
            super(itemView);
            tvUsername = itemView.findViewById(R.id.tvUsername);
            tvPassword = itemView.findViewById(R.id.tvPassword);
            tvValidity = itemView.findViewById(R.id.tvValidity);
            tvDataLimit = itemView.findViewById(R.id.tvDataLimit);
            tvProfile = itemView.findViewById(R.id.tvProfile);
            tvComment = itemView.findViewById(R.id.tvComment);
            tvMikroComment = itemView.findViewById(R.id.tvMikroComment);
        }
    }
}