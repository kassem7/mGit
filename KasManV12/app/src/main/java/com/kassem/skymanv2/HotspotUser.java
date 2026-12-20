package com.kassem.skymanv2;

public class HotspotUser {
    public String name;
    public String profile;
    public String uptime;
    public String limit;
    public String used;
    public String remaining;
    public String comment;
    public String statusEnable; // "active" / "inactive"
    public String usageStatus;  // "used" / "unused" / "expired"
    public String id; // the .id returned by RouterOS (e.g. *1)
    public String starlinkPath; // الاضافة الجديدة
    public String macAddress; // أضف هذا السطر فقط


    public HotspotUser(String name, String profile, String uptime,
                       String limit, String used, String remaining,
                       String comment, String statusEnable, String usageStatus,
                       String id, String starlinkPath) { // تم إضافة المعامل الجديد هنا
        this.name = name;
        this.profile = profile;
        this.uptime = uptime;
        this.limit = limit;
        this.used = used;
        this.remaining = remaining;
        this.comment = comment;
        this.statusEnable = statusEnable;
        this.usageStatus = usageStatus;
        this.id = id;
        this.starlinkPath = starlinkPath; // تم إضافة التعيين هنا
    }
}
