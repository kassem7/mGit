package com.kassem.skymanv2;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;

public class SavedNetworksAdapter extends RecyclerView.Adapter<SavedNetworksAdapter.ViewHolder> {

    private Context context;
    private ArrayList<String> networkNames;
    private SharedPreferences prefs;

    public SavedNetworksAdapter(Context context, ArrayList<String> networkNames, SharedPreferences prefs) {
        this.context = context;
        this.networkNames = networkNames;
        this.prefs = prefs;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_saved_network, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        String networkName = networkNames.get(position);
        holder.tvNetworkName.setText(networkName);

        String jsonData = prefs.getString(networkName, null);
        if (jsonData != null) {
            try {
                JSONObject json = new JSONObject(jsonData);
                holder.tvNetworkIp.setText("IP: " + json.optString("ip", "غير محدد"));
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }

        // فتح الشبكة
        holder.itemView.setOnClickListener(v -> {
            if (jsonData != null) {
                try {
                    JSONObject json = new JSONObject(jsonData);
                    Intent intent = new Intent(context, DashboardActivity.class);
                    intent.putExtra("ip", json.optString("ip", ""));
                    intent.putExtra("username", json.optString("username", ""));
                    intent.putExtra("password", json.optString("password", ""));
                    intent.putExtra("port", json.optString("port", ""));
                    context.startActivity(intent);
                } catch (JSONException e) {
                    e.printStackTrace();
                }
            }
        });

        // تعديل الشبكة
        holder.btnEdit.setOnClickListener(v -> {
            Intent intent = new Intent(context, MikrotikLoginActivity.class);
            intent.putExtra("editNetwork", networkName);
            context.startActivity(intent);
        });

        // حذف الشبكة
        holder.btnDelete.setOnClickListener(v -> {
            prefs.edit().remove(networkName).apply();
            networkNames.remove(position);
            notifyItemRemoved(position);
        });
    }

    @Override
    public int getItemCount() {
        return networkNames.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvNetworkName, tvNetworkIp;
        ImageButton btnEdit, btnDelete;
        ImageView imgWifi;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvNetworkName = itemView.findViewById(R.id.tvNetworkName);
            tvNetworkIp = itemView.findViewById(R.id.tvNetworkIp);
            btnEdit = itemView.findViewById(R.id.btnEdit);
            btnDelete = itemView.findViewById(R.id.btnDelete);
            imgWifi = itemView.findViewById(R.id.imgWifi);
        }
    }
}
