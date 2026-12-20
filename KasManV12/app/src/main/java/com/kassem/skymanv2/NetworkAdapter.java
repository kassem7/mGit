package com.kassem.skymanv2;

import android.app.AlertDialog;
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

public class NetworkAdapter extends RecyclerView.Adapter<NetworkAdapter.ViewHolder> {

    private Context context;
    private ArrayList<String> networkNames;
    private SharedPreferences prefs;

    public NetworkAdapter(Context context, ArrayList<String> networkNames) {
        this.context = context;
        this.networkNames = networkNames;
        this.prefs = context.getSharedPreferences("MikrotikNetworks", Context.MODE_PRIVATE);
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

        // جلب عنوان الـ IP من البيانات
        try {
            JSONObject json = new JSONObject(prefs.getString(networkName, ""));
            holder.tvNetworkIp.setText("IP: " + json.optString("ip", "غير معروف"));
        } catch (JSONException e) {
            holder.tvNetworkIp.setText("IP: غير معروف");
        }

        // فتح الشبكة عند الضغط على العنصر
        holder.itemView.setOnClickListener(v -> openNetwork(networkName));

        // تعديل الشبكة
        holder.btnEdit.setOnClickListener(v -> editNetwork(networkName));

        // حذف الشبكة
        holder.btnDelete.setOnClickListener(v -> deleteNetwork(networkName, position));
    }

    private void openNetwork(String name) {
        String jsonData = prefs.getString(name, null);
        if (jsonData != null) {
            try {
                JSONObject json = new JSONObject(jsonData);
                String ip = json.optString("ip", "");
                String username = json.optString("username", "");
                String password = json.optString("password", "");

                if (!ip.isEmpty() && !username.isEmpty() && !password.isEmpty()) {
                    Intent dashIntent = new Intent(context, DashboardActivity.class);
                    dashIntent.putExtra("ip", ip);
                    dashIntent.putExtra("username", username);
                    dashIntent.putExtra("password", password);
                    context.startActivity(dashIntent);
                } else {
                    Toast.makeText(context, "بيانات الشبكة غير كاملة", Toast.LENGTH_SHORT).show();
                }
            } catch (JSONException e) {
                e.printStackTrace();
                Toast.makeText(context, "خطأ في قراءة بيانات الشبكة", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void editNetwork(String name) {
        Toast.makeText(context, "ميزة تعديل الشبكة سيتم إضافتها لاحقًا", Toast.LENGTH_SHORT).show();
    }

    private void deleteNetwork(String name, int position) {
        new AlertDialog.Builder(context)
                .setTitle("حذف الشبكة")
                .setMessage("هل أنت متأكد أنك تريد حذف هذه الشبكة؟")
                .setPositiveButton("نعم", (dialog, which) -> {
                    prefs.edit().remove(name).apply();
                    networkNames.remove(position);
                    notifyItemRemoved(position);
                    Toast.makeText(context, "تم الحذف", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    @Override
    public int getItemCount() {
        return networkNames.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvNetworkName, tvNetworkIp;
        ImageView imgWifi;
        ImageButton btnEdit, btnDelete;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            imgWifi = itemView.findViewById(R.id.imgWifi);
            tvNetworkName = itemView.findViewById(R.id.tvNetworkName);
            tvNetworkIp = itemView.findViewById(R.id.tvNetworkIp);
            btnEdit = itemView.findViewById(R.id.btnEdit);
            btnDelete = itemView.findViewById(R.id.btnDelete);
        }
    }
}