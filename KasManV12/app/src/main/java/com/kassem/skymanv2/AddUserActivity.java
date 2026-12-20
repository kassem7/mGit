package com.kassem.skymanv2;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class AddUserActivity extends AppCompatActivity {

    EditText etUsername, etPassword;
    Button btnAdd;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_user);

        // header
        ImageView btnBack = findViewById(R.id.btnBack);
        TextView tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        tvHeaderTitle.setText("إضافة كرت");
        btnBack.setOnClickListener(v -> finish());
        ActivationManager.setupHeaderStatus(this);

        etUsername = findViewById(R.id.etUsername);
        etPassword = findViewById(R.id.etPassword);
        btnAdd = findViewById(R.id.btnAddUser);

        btnAdd.setOnClickListener(v -> {
            String user = etUsername.getText().toString().trim();
            String pass = etPassword.getText().toString().trim();
            if(user.isEmpty() || pass.isEmpty()){
                Toast.makeText(this, "اكمل بيانات المستخدم", Toast.LENGTH_SHORT).show();
                return;
            }
            // هنا تضع لوجيك اضافة الكرت مثلا إرسال API أو حفظ محلي
            Toast.makeText(this, "تم إضافة الكرت: " + user, Toast.LENGTH_SHORT).show();
            etUsername.setText("");
            etPassword.setText("");
        });
    }
}