package com.kassem.skymanv2.usermanager;

import static com.kassem.skymanv2.accounting.Tr.t;

import com.kassem.skymanv2.R;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.content.Intent;
import android.app.Activity;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

public class CardPreviewUmAdapter extends RecyclerView.Adapter<CardPreviewUmAdapter.CardViewHolder> {

    private final List<CardDataUm> cards;

    public CardPreviewUmAdapter(List<CardDataUm> cards) {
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
        CardDataUm card = cards.get(position);

        holder.tvUsername.setText(formatField(t("اسم المستخدم"), card.getUsername(), null));
        holder.tvPassword.setText(formatField(t("كلمة السر"), card.getPassword(), null));
        holder.tvValidity.setText(formatField(t("مدة الصلاحية"), card.getValidity(), t("يوم")));
        holder.tvDataLimit.setText(formatField(t("حجم البيانات"), card.getDataLimit(), t("جيجا")));
        holder.tvProfile.setText(formatField(t("البروفايل"), card.getProfile(), null));
        holder.tvComment.setText(formatField(t("التعليق"), card.getComment(), null));
        holder.tvMikroComment.setText(formatField(t("ملاحظة الميكروتك"), card.getMikroComment(), null));
    }

    @Override
    public int getItemCount() {
        return cards.size();
    }

    private String formatField(String label, String value, String unit) {
        return label + ": " + (value == null || value.isEmpty() ? "-" : value + (unit != null ? " " + unit : ""));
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
