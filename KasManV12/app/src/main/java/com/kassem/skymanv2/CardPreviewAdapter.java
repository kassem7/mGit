package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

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
        View view = com.kassem.skymanv2.accounting.Tr.view(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_card_preview, parent, false));
        return new CardViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull CardViewHolder holder, int position) {
        CardData card = cards.get(position);

        holder.tvUsername.setText(t("اسم المستخدم: {0}", card.getUsername()));
        holder.tvPassword.setText(t("كلمة السر: {0}", (card.getPassword().isEmpty() ? "-" : card.getPassword())));
        holder.tvValidity.setText(t("مدة الصلاحية: {0}", (card.getValidity().isEmpty() ? "-" : t("{0} يوم", card.getValidity()))));
        holder.tvDataLimit.setText(t("حجم البيانات: {0}", (card.getDataLimit().isEmpty() ? "-" : t("{0} جيجا", card.getDataLimit()))));
        holder.tvProfile.setText(t("البروفايل: {0}", (card.getProfile().isEmpty() ? "-" : card.getProfile())));
        holder.tvComment.setText(t("التعليق: {0}", (card.getComment().isEmpty() ? "-" : card.getComment())));
        holder.tvMikroComment.setText(t("ملاحظة الميكروتك: {0}", (card.getMikroComment().isEmpty() ? "-" : card.getMikroComment())));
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