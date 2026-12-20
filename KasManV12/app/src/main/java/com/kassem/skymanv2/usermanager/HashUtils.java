package com.kassem.skymanv2;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public class HashUtils {

    public static String sha256(final String textToHash) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            
            // ⚠️ تأكد من وجود "UTF-8" لضمان التجزئة الصحيحة
            byte[] hash = digest.digest(textToHash.getBytes("UTF-8"));
            
            final StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }
            
            // 💡 ملاحظة: يجب أن تكون النتيجة بالأحرف الصغيرة (lowercase)
            return hexString.toString(); 

        } catch (NoSuchAlgorithmException e) {
            e.printStackTrace();
            return null;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
}
