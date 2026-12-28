package com.kassem.skymanv2;

import android.app.Activity;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONObject;

import java.util.List;
import java.util.function.Consumer;

public class SavedNetworksAdapter extends RecyclerView.Adapter<SavedNetworksAdapter.ViewHolder> {
    private final Activity a;
    private final List<String> names;
    private final Consumer<String> delete;

    SavedNetworksAdapter(Activity a, List<String> names, Consumer<String> delete) { this.a = a; this.names = names; this.delete = delete; }

    @NonNull @Override public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        return new ViewHolder(com.kassem.skymanv2.accounting.Tr.view(LayoutInflater.from(a).inflate(R.layout.item_saved_network, parent, false)));
    }

    @Override public void onBindViewHolder(@NonNull ViewHolder h, int position) {
        String name = names.get(position);
        JSONObject j = Routers.get(a, name);
        h.name.setText(name);
        h.ip.setText(j == null ? "" : j.optString("ip") + ":" + j.optString("port", "8728"));
        h.itemView.setOnClickListener(v -> a.startActivity(Routers.open(a, name, DashboardActivity.class)));
        h.edit.setOnClickListener(v -> a.startActivity(new Intent(a, MikrotikLoginActivity.class).putExtra("editNetwork", name)));
        h.delete.setOnClickListener(v -> delete.accept(name));
    }

    @Override public int getItemCount() { return names.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView name, ip;
        final View edit, delete;
        ViewHolder(View v) {
            super(v);
            name = v.findViewById(R.id.tvNetworkName);
            ip = v.findViewById(R.id.tvNetworkIp);
            edit = v.findViewById(R.id.btnEdit);
            delete = v.findViewById(R.id.btnDelete);
        }
    }
}
