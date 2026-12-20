package com.kassem.skymanv2;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Map;

public class SavedNetworksActivity extends AppCompatActivity {

    private ArrayList<String> networkNames = new ArrayList<>();
    private SharedPreferences prefs;
    private Button btnAddNetwork;
    private RecyclerView recyclerView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_saved_networks);

        ImageView btnBack = findViewById(R.id.btnBack);
        TextView tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        tvHeaderTitle.setText("الشبكات المحفوظة");
        btnBack.setOnClickListener(v -> finish());
        ActivationManager.setupHeaderStatus(this);

        recyclerView = findViewById(R.id.recyclerViewNetworks);
        btnAddNetwork = findViewById(R.id.btnAddNetwork);
        prefs = getSharedPreferences("MikrotikNetworks", Context.MODE_PRIVATE);

        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        loadNetworks();

        btnAddNetwork.setOnClickListener(v -> {
            Intent intent = new Intent(SavedNetworksActivity.this, MikrotikLoginActivity.class);
            startActivity(intent);
        });
    }
   @Override
protected void onResume() {
    super.onResume();
    loadNetworks();
}

    private void loadNetworks() {
        networkNames.clear();
        Map<String, ?> allNetworks = prefs.getAll();
        for (String key : allNetworks.keySet()) {
            networkNames.add(key);
        }

        if (networkNames.isEmpty()) {
            Toast.makeText(this, "لا توجد شبكات محفوظة", Toast.LENGTH_SHORT).show();
        }

        SavedNetworksAdapter adapter = new SavedNetworksAdapter(this, networkNames, prefs);
        recyclerView.setAdapter(adapter);
    }
}
