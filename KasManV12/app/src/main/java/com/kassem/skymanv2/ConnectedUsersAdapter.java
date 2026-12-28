package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;

public class ConnectedUsersAdapter extends RecyclerView.Adapter<ConnectedUsersAdapter.ViewHolder> {

    private List<HotspotUser> userList;
    private List<HotspotUser> selectedUsers = new ArrayList<>();
    private OnDisconnectClickListener disconnectListener;
    private OnSelectionChangeListener selectionListener;

    public interface OnDisconnectClickListener {
        void onDisconnectClick(HotspotUser user);
    }
    
    public interface OnSelectionChangeListener {
        void onSelectionChanged(int count);
    }

    public ConnectedUsersAdapter(List<HotspotUser> userList, OnDisconnectClickListener disconnectListener, OnSelectionChangeListener selectionListener) {
        this.userList = userList;
        this.disconnectListener = disconnectListener;
        this.selectionListener = selectionListener;
    }
    
    public ConnectedUsersAdapter(List<HotspotUser> userList, OnDisconnectClickListener disconnectListener) {
        this(userList, disconnectListener, null);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = com.kassem.skymanv2.accounting.Tr.view(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_connected_user, parent, false));
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        HotspotUser user = userList.get(position);
        
        holder.tvConnectedUserName.setText(safe(user.name));
        holder.tvConnectedUserIp.setText("IP: " + safe(user.profile));
        holder.tvConnectedUserUptime.setText(t("مدة الاتصال: {0}", safe(user.uptime)));
        
        // عرض الماك أدريس
        holder.tvMacAddress.setText("MAC: " + safe(user.macAddress));
        
        // منطق عرض المسار
        if (user.starlinkPath != null && !user.starlinkPath.isEmpty()) {
            holder.tvStarlinkPath.setText(t("مسار: {0}", user.starlinkPath));
            holder.tvStarlinkPath.setVisibility(View.VISIBLE);
        } else {
            holder.tvStarlinkPath.setVisibility(View.GONE);
        }

        // منطق التحديد
        holder.checkbox.setOnCheckedChangeListener(null);
        holder.checkbox.setChecked(selectedUsers.contains(user));
        holder.checkbox.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                if (!selectedUsers.contains(user)) selectedUsers.add(user);
            } else {
                selectedUsers.remove(user);
            }
            if (selectionListener != null) {
                selectionListener.onSelectionChanged(selectedUsers.size());
            }
        });

        holder.btnDisconnect.setOnClickListener(v -> {
            if (disconnectListener != null) {
                disconnectListener.onDisconnectClick(user);
            }
        });
    }

    @Override
    public int getItemCount() {
        return userList.size();
    }
    
    public void updateData(List<HotspotUser> newList) {
        this.userList.clear();
        this.userList.addAll(newList);
        notifyDataSetChanged();
    }
    
    private String safe(String s) {
        return s == null ? "" : s;
    }
    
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
        if (selectionListener != null) {
            selectionListener.onSelectionChanged(selectedUsers.size());
        }
    }

    public void clearSelection() {
        selectedUsers.clear();
        notifyDataSetChanged();
        if (selectionListener != null) {
            selectionListener.onSelectionChanged(0);
        }
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        // تم إضافة tvMacAddress للتعريفات
        TextView tvConnectedUserName, tvConnectedUserIp, tvConnectedUserUptime, tvStarlinkPath, tvMacAddress;
        ImageButton btnDisconnect;
        CheckBox checkbox;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            checkbox = itemView.findViewById(R.id.checkboxSelectConnected);
            tvConnectedUserName = itemView.findViewById(R.id.tvConnectedUserName);
            tvConnectedUserIp = itemView.findViewById(R.id.tvConnectedUserIp);
            tvConnectedUserUptime = itemView.findViewById(R.id.tvConnectedUserUptime);
            btnDisconnect = itemView.findViewById(R.id.btnDisconnect);
            tvStarlinkPath = itemView.findViewById(R.id.tvStarlinkPath);
            // التأكد من أن معرف الـ XML هو tvMacAddress
            tvMacAddress = itemView.findViewById(R.id.tvMacAddress); 
        }
    }
}
