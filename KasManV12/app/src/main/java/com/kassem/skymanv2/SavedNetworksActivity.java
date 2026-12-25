package com.kassem.skymanv2;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Arrays;

public class SavedNetworksActivity extends Activity {
    private RecyclerView list;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_saved_networks);
        ((TextView) findViewById(R.id.tvHeaderTitle)).setText("شبكاتي");
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        ActivationManager.setupHeaderStatus(this);
        findViewById(R.id.btnAddNetwork).setOnClickListener(v -> startActivity(new Intent(this, MikrotikLoginActivity.class)));
        list = findViewById(R.id.recyclerViewNetworks);
        list.setLayoutManager(new LinearLayoutManager(this));
    }

    @Override protected void onResume() { super.onResume(); load(); }

    private void load() {
        ArrayList<String> names = new ArrayList<>(Arrays.asList(Routers.names(this)));
        findViewById(R.id.tvEmpty).setVisibility(names.isEmpty() ? View.VISIBLE : View.GONE);
        list.setAdapter(new SavedNetworksAdapter(this, names, this::delete));
    }

    private void delete(String name) {
        new AlertDialog.Builder(this).setTitle("حذف " + name)
                .setMessage("تُحذف بيانات الاتصال من هذا الهاتف فقط، ولا يتغير شيء في الراوتر.")
                .setPositiveButton("حذف", (d, w) -> { Routers.prefs(this).edit().remove(name).apply(); load(); })
                .setNegativeButton("إلغاء", null).show();
    }
}
