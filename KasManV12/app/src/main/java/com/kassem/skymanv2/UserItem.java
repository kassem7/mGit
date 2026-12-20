package com.kassem.skymanv2;

public class UserItem {
    private String username;
    private String status;
    private String uptime;
    private String usage;

    public UserItem(String username, String status, String uptime, String usage) {
        this.username = username;
        this.status = status;
        this.uptime = uptime;
        this.usage = usage;
    }

    public String getUsername() { return username; }
    public String getStatus() { return status; }
    public String getUptime() { return uptime; }
    public String getUsage() { return usage; }
}
