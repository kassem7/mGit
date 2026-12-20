package com.kassem.skymanv2.usermanager;
import com.kassem.skymanv2.R;
public class CardDataUm {
    private String username;
    private String password;
    private String validity;
    private String dataLimit;
    private String networkName;
    private String comment;
    private String mikroComment;
    private String profile;

    public CardDataUm(String username, String password, String validity, String dataLimit,
                    String networkName, String comment, String mikroComment, String profile) {
        this.username = username;
        this.password = password;
        this.validity = validity;
        this.dataLimit = dataLimit;
        this.networkName = networkName;
        this.comment = comment;
        this.mikroComment = mikroComment;
        this.profile = profile;
    }

    public String getUsername() { return username; }
    public String getPassword() { return password; }
    public String getValidity() { return validity; }
    public String getDataLimit() { return dataLimit; }
    public String getNetworkName() { return networkName; }
    public String getComment() { return comment; }
    public String getMikroComment() { return mikroComment; }
    public String getProfile() { return profile; }
}