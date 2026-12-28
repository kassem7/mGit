package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class BackgroundDropdownHelper {

    public interface OnBackgroundSelectedListener {
        void onSelected(String backgroundName);
    }

    public static void setup(Context context, AutoCompleteTextView autoComplete, OnBackgroundSelectedListener listener) {
        List<String> bgs = new ArrayList<>();
        
        // 1. جلب القوالب المرفوعة من الذاكرة الداخلية
        File directory = context.getFilesDir();
        File[] files = directory.listFiles((dir, name) -> name.startsWith("template_") && name.endsWith(".png"));
        if (files != null) {
            Arrays.sort(files, (f1, f2) -> Long.compare(f2.lastModified(), f1.lastModified()));
            for (File file : files) {
                bgs.add(file.getName());
            }
        }

        // 2. إضافة القوالب الافتراضية
        bgs.add("card18");
        bgs.add("card13");
        bgs.add("card16");
        bgs.add("card10");

        CustomAdapter adapter = new CustomAdapter(context, bgs);
        autoComplete.setAdapter(adapter);

        // القيمة الافتراضية عند التشغيل
        if (!bgs.isEmpty()) {
            autoComplete.setText(bgs.get(0), false);
            if (listener != null) listener.onSelected(bgs.get(0));
        }

        autoComplete.setOnItemClickListener((parent, view, position, id) -> {
            if (listener != null) {
                listener.onSelected(bgs.get(position));
            }
        });
    }

    private static class CustomAdapter extends ArrayAdapter<String> {
        public CustomAdapter(Context context, List<String> items) {
            super(context, R.layout.dropdown_item_with_icon, items);
        }

        @NonNull
        @Override
        public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
            if (convertView == null) {
                convertView = com.kassem.skymanv2.accounting.Tr.view(LayoutInflater.from(getContext()).inflate(R.layout.dropdown_item_with_icon, parent, false));
            }

            ImageView imageView = convertView.findViewById(R.id.itemIcon);
            TextView textView = convertView.findViewById(R.id.itemText);
            ImageView btnDelete = convertView.findViewById(R.id.btnDeleteTemplate);

            String itemName = getItem(position);

            if (itemName != null && itemName.startsWith("template_")) {
                textView.setText(t("قالب محفوظ ✅"));
                btnDelete.setVisibility(View.VISIBLE); // إظهار زر الحذف للقوالب المرفوعة

                File imgFile = new File(getContext().getFilesDir(), itemName);
                if (imgFile.exists()) {
                    imageView.setImageBitmap(BitmapFactory.decodeFile(imgFile.getAbsolutePath()));
                }

                // --- برمجة زر الحذف ---
                btnDelete.setOnClickListener(v -> {
                    if (imgFile.delete()) {
                        remove(itemName);
                        notifyDataSetChanged();
                        Toast.makeText(getContext(), t("تم حذف القالب"), Toast.LENGTH_SHORT).show();
                    }
                });
            } else {
                textView.setText(itemName);
                btnDelete.setVisibility(View.GONE); // إخفاء زر الحذف للقوالب الأساسية
                
                int resId = getContext().getResources().getIdentifier(itemName, "drawable", getContext().getPackageName());
                if (resId != 0) {
                    imageView.setImageResource(resId);
                }
            }

            return convertView;
        }
    }
}
