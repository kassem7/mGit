package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.List;

public class BackupAdapter extends RecyclerView.Adapter<BackupAdapter.ViewHolder> {

    private List<BackupFile> backupList;

    public BackupAdapter(List<BackupFile> backupList) {
        this.backupList = backupList;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = com.kassem.skymanv2.accounting.Tr.view(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_backup_file, parent, false));
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        BackupFile file = backupList.get(position);
        holder.tvFileName.setText(t("الاسم: {0}", file.name));
        holder.tvFileSize.setText(t("الحجم: {0}", file.size));
        holder.tvFileDate.setText(t("تاريخ الإنشاء: {0}", file.creationTime));
    }

    @Override
    public int getItemCount() {
        return backupList.size();
    }
    
    // دالة لتحديث البيانات في الـ Adapter
    public void updateData(List<BackupFile> newList) {
        this.backupList.clear();
        this.backupList.addAll(newList);
        notifyDataSetChanged();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvFileName, tvFileSize, tvFileDate;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvFileName = itemView.findViewById(R.id.tvFileName);
            tvFileSize = itemView.findViewById(R.id.tvFileSize);
            tvFileDate = itemView.findViewById(R.id.tvFileDate);
        }
    }
}
