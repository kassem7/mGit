package com.kassem.skymanv2.usermanager;

import static com.kassem.skymanv2.accounting.Tr.t;

import com.kassem.skymanv2.R;
import android.graphics.Color; // مضاف لتغيير ألوان النصوص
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

public class UserManagerAdapter extends RecyclerView.Adapter<UserManagerAdapter.ViewHolder> {

    private List<UserManagerUser> userList;
    private final List<UserManagerUser> selectedUsers = new ArrayList<>();
    private OnSelectionChangeListener selectionChangeListener;
    private OnUserClickListener userClickListener;

    public interface OnSelectionChangeListener {
        void onSelectionChanged(int count);
    }

    public interface OnUserClickListener {
        void onUserClick(UserManagerUser user);
    }

    public UserManagerAdapter(List<UserManagerUser> userList,
                              OnSelectionChangeListener listener,
                              OnUserClickListener clickListener) {
        this.userList = userList;
        this.selectionChangeListener = listener;
        this.userClickListener = clickListener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = com.kassem.skymanv2.accounting.Tr.view(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_usermanager_user, parent, false));
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        UserManagerUser user = userList.get(position);

        /* ====== عرض البيانات الأساسية ====== */
        holder.name.setText(t("الاسم: {0}", safe(user.name)));
        holder.profile.setText(t("البروفايل: {0}", safe(user.profile)));
        holder.uptime.setText(t("الوقت: {0}", safe(user.uptime)));
        holder.limit.setText(t("حجم الباقة: {0}", safe(user.limit)));
        holder.used.setText(t("المستهلك: {0}", safe(user.used)));
        holder.remaining.setText(t("المتبقي: {0}", safe(user.remaining)));
        
        // عرض الملاحظة بشكل منسق
        holder.comment.setText(
                (user.comment == null || user.comment.isEmpty())
                        ? t("ملاحظة: -")
                        : t("ملاحظة: {0}", com.kassem.skymanv2.accounting.Um7.shown(user.comment))
        );

        /* ====== معالجة الـ Checkbox لضمان دقة التحديد الجماعي ====== */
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

        /* ====== أيقونة حالة التفعيل (نشط / معطل) ====== */
        if ("active".equalsIgnoreCase(user.statusEnable)) {
            holder.imgStatus.setImageResource(com.kassem.skymanv2.accounting.Tr.arabic() ? R.drawable.enable : R.drawable.state_on);
        } else {
            holder.imgStatus.setImageResource(com.kassem.skymanv2.accounting.Tr.arabic() ? R.drawable.disable : R.drawable.state_off);
        }

        /* ====== أيقونة حالة الاستخدام وتلوين النصوص بناءً على الحالة ====== */
        String usage = user.usageStatus == null ? "used" : user.usageStatus;

        switch (usage) {
            case "unused": // كرت جديد لم يستخدم
                holder.imgUsage.setImageResource(com.kassem.skymanv2.accounting.Tr.arabic() ? R.drawable.ic_usage_unused : R.drawable.state_unused);
                holder.tvHint.setVisibility(View.VISIBLE);
                holder.tvHint.setText(t("تجديد الاشتراك"));
                holder.name.setTextColor(Color.parseColor("#2E7D32")); // أخضر غامق
                break;

            case "expired": // كرت منتهي الصلاحية
                holder.imgUsage.setImageResource(com.kassem.skymanv2.accounting.Tr.arabic() ? R.drawable.ic_usage_expired : R.drawable.state_expired);
                holder.tvHint.setVisibility(View.VISIBLE);
                holder.tvHint.setText(t("انتهى الرصيد"));
                holder.name.setTextColor(0xFFC62828);
                break;

            case "loading": // الاستهلاك لم يُحسب بعد
                holder.imgUsage.setImageResource(com.kassem.skymanv2.accounting.Tr.arabic() ? R.drawable.ic_usage_used : R.drawable.state_used);
                holder.tvHint.setVisibility(View.GONE);
                holder.name.setTextColor(0xFF5F6B7A);
                break;

            case "used": // كرت قيد الاستخدام حالياً
            default:
                holder.imgUsage.setImageResource(com.kassem.skymanv2.accounting.Tr.arabic() ? R.drawable.ic_usage_used : R.drawable.state_used);
                holder.tvHint.setVisibility(View.GONE);
                holder.name.setTextColor(0xFF17324D);
                break;
        }

        /* ====== التعامل مع النقر لفتح القائمة المنبثقة ====== */
        holder.itemView.setOnClickListener(v -> {
            if (userClickListener != null) {
                userClickListener.onUserClick(user);
            }
        });
    }

    @Override
    public int getItemCount() {
        return userList == null ? 0 : userList.size();
    }

    // --- دوال مساعدة للتحكم ---

    public List<UserManagerUser> getSelectedUsers() {
        return new ArrayList<>(selectedUsers);
    }

    public int getSelectedCount() {
        return selectedUsers.size();
    }

    public void selectAll(boolean select) {
        selectedUsers.clear();
        if (select && userList != null) {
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
        return (s == null || s.trim().isEmpty()) ? "-" : s;
    }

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
