package com.kassem.skymanv2.usermanager;

public class UserManagerUser {

    public String name;
    public String profile;
    public String uptime;
    public String limit;
    public String used;
    public String remaining;
    public String comment;

    // active / inactive
    public String statusEnable;

    // used / unused / expired
    public String usageStatus;

    // MikroTik .id
    public String id;

    public UserManagerUser(String name,
                           String profile,
                           String uptime,
                           String limit,
                           String used,
                           String remaining,
                           String comment,
                           String statusEnable,
                           String usageStatus,
                           String id) {

        this.name = safe(name);
        this.profile = safe(profile);
        this.uptime = safe(uptime);
        this.limit = safe(limit);
        this.used = safe(used);
        this.remaining = safe(remaining);
        this.comment = safe(comment);

        this.statusEnable = safe(statusEnable);
        this.usageStatus = safe(usageStatus);
        this.id = safe(id);
    }

    private String safe(String s) {
        return s == null ? "" : s;
    }
}