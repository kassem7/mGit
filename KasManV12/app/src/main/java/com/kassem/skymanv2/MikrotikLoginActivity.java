package com.kassem.skymanv2;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONException;
import org.json.JSONObject;

public class MikrotikLoginActivity extends AppCompatActivity {

    EditText etIp, etUsername, etPassword, etNetworkName, etPort;
    Button btnSave;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_mikrotik_login);

        // header
        ImageView btnBack = findViewById(R.id.btnBack);
        TextView tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        tvHeaderTitle.setText("اضافة شبكة جديدة");
        btnBack.setOnClickListener(v -> finish());

        etIp = findViewById(R.id.etIp);
        etUsername = findViewById(R.id.etUsername);
        etPassword = findViewById(R.id.etPassword);
        etNetworkName = findViewById(R.id.etNetworkName);
        etPort = findViewById(R.id.etPort);
        btnSave = findViewById(R.id.btnSave);

        btnSave.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String ip = etIp.getText().toString().trim();
                String username = etUsername.getText().toString().trim();
                String password = etPassword.getText().toString().trim();
                String networkName = etNetworkName.getText().toString().trim();
                String port = etPort.getText().toString().trim();

                if (ip.isEmpty() || username.isEmpty() || password.isEmpty() || networkName.isEmpty()) {
                    Toast.makeText(MikrotikLoginActivity.this, "يرجى تعبئة جميع الحقول", Toast.LENGTH_SHORT).show();
                    return;
                }

                if (port.isEmpty()) {
                    port = "8728";
                }

                try {
                    JSONObject json = new JSONObject();
                    json.put("ip", ip);
                    json.put("username", username);
                    json.put("password", password);
                    json.put("port", port);

                    SharedPreferences prefs = getSharedPreferences("MikrotikNetworks", Context.MODE_PRIVATE);
                    prefs.edit().putString(networkName, json.toString()).apply();

                    Toast.makeText(MikrotikLoginActivity.this, "تم حفظ البيانات بنجاح", Toast.LENGTH_SHORT).show();

                    finish();

                } catch (JSONException e) {
                    e.printStackTrace();
                    Toast.makeText(MikrotikLoginActivity.this, "حدث خطأ أثناء الحفظ", Toast.LENGTH_SHORT).show();
                }
            }
        });
    }
}
