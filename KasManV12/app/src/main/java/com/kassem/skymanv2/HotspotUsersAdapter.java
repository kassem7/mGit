package com.kassem.skymanv2;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;

public class HotspotUsersAdapter extends RecyclerView.Adapter<HotspotUsersAdapter.ViewHolder> {

    private List<HotspotUser> userList;
    private List<HotspotUser> selectedUsers = new ArrayList<>();
    private OnSelectionChangeListener selectionChangeListener;
    private OnRenewRequestListener renewRequestListener;

    public interface OnSelectionChangeListener {
        void onSelectionChanged(int count);
    }

    // يُستعمل إذا تريد فقط الاستماع للتحديد (الخيار القديم)
    public HotspotUsersAdapter(List<HotspotUser> userList, OnSelectionChangeListener listener) {
        this(userList, listener, null);
    }

    // الكونستركتور النهائي الذي يستقبل أيضاً مستمع لطلب التجديد عند النقر على البطاقة
    public HotspotUsersAdapter(List<HotspotUser> userList, OnSelectionChangeListener listener, OnRenewRequestListener renewListener) {
        this.userList = userList;
        this.selectionChangeListener = listener;
        this.renewRequestListener = renewListener;
    }

    public interface OnRenewRequestListener {
        void onRenewRequest(HotspotUser user);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_hotspot_user, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        HotspotUser user = userList.get(position);

        holder.name.setText("الاسم: " + safe(user.name));
        holder.profile.setText("البروفايل: " + safe(user.profile));
        holder.uptime.setText("مدة التشغيل: " + safe(user.uptime));
        holder.limit.setText("حجم الباقة: " + safe(user.limit));
        holder.used.setText("الاستهلاك: " + safe(user.used));
        holder.remaining.setText("المتبقي: " + safe(user.remaining));
        holder.comment.setText("ملاحظة: " + safe(user.comment));

        // منع تفعيل المستمع أثناء إعادة التدوير
        holder.checkbox.setOnCheckedChangeListener(null);
        holder.checkbox.setChecked(selectedUsers.contains(user));

        holder.checkbox.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                if (!selectedUsers.contains(user)) selectedUsers.add(user);
            } else {
                selectedUsers.remove(user);
            }
            if (selectionChangeListener != null) {
                selectionChangeListener.onSelectionChanged(selectedUsers.size());
            }
        });

        // عند الضغط على البطاقة (غير على الـ checkbox) نطلب التجديد من الـ Activity
        holder.itemView.setOnClickListener(v -> {
            if (renewRequestListener != null) {
                renewRequestListener.onRenewRequest(user);
            }
        });

        // حالة التفعيل: ✅ أو ❌
        if ("active".equalsIgnoreCase(user.statusEnable)) {
            holder.imgStatus.setImageResource(R.drawable.enable);
        } else {
            holder.imgStatus.setImageResource(R.drawable.disable);
        }

        // أيقونة الاستخدام (عرض نصي/دائري موجود في drawable: ic_usage_used/ic_usage_unused/ic_usage_expired)
        switch (user.usageStatus == null ? "used" : user.usageStatus) {
            case "unused":
                holder.imgUsage.setImageResource(R.drawable.ic_usage_unused);
                break;
            case "expired":
                holder.imgUsage.setImageResource(R.drawable.ic_usage_expired);
                break;
            case "used":
            default:
                holder.imgUsage.setImageResource(R.drawable.ic_usage_used);
                break;
        }

        // تلميح "اضغط لتعبئه الكرت" يظهر فقط للعناصر غير منتهية (expired مخفي)
        if (!"expired".equals(user.usageStatus)) {
            holder.tvHint.setVisibility(View.VISIBLE);
        } else {
            holder.tvHint.setVisibility(View.GONE);
        }
    }

    @Override
    public int getItemCount() {
        return userList.size();
    }

    // --- وظائف مفيدة للتفاعل من الـ Activity ---
    public List<HotspotUser> getSelectedUsers() {
        return new ArrayList<>(selectedUsers);
    }

    public int getSelectedCount() {
        return selectedUsers.size();
    }

    public void selectAll(boolean select) {
        selectedUsers.clear();
        if (select) {
            selectedUsers.addAll(userList);
        }
        notifyDataSetChanged();
        if (selectionChangeListener != null) {
            selectionChangeListener.onSelectionChanged(selectedUsers.size());
        }
    }

    public void clearSelection() {
        selectedUsers.clear();
        notifyDataSetChanged();
        if (selectionChangeListener != null) {
            selectionChangeListener.onSelectionChanged(0);
        }
    }

    private String safe(String s) {
        return s == null ? "" : s;
    }

    // --- ViewHolder ---
    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView name, profile, uptime, limit, used, remaining, comment, tvHint;
        ImageView imgStatus, imgUsage;
        CheckBox checkbox;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            checkbox = itemView.findViewById(R.id.checkboxSelect);
            name = itemView.findViewById(R.id.tvName);
            profile = itemView.findViewById(R.id.tvProfile);
            uptime = itemView.findViewById(R.id.tvUptime);
            limit = itemView.findViewById(R.id.tvLimit);
            used = itemView.findViewById(R.id.tvUsed);
            remaining = itemView.findViewById(R.id.tvRemaining);
            comment = itemView.findViewById(R.id.tvComment);
            imgStatus = itemView.findViewById(R.id.imgStatus);
            imgUsage = itemView.findViewById(R.id.imgUsage);
            tvHint = itemView.findViewById(R.id.tvHint);
        }
    }
}