package com.kassem.skymanv2;

public class CardModel {
    private String name, remain, profile, comment;
    private boolean isSelected = false;

    public CardModel(String name, String remain, String profile, String comment) {
        this.name = name;
        this.remain = remain;
        this.profile = profile;
        this.comment = comment;
    }

    public String getName() { return name; }
    public String getRemain() { return remain; }
    public String getProfile() { return profile; }
    public String getComment() { return comment; }
    
    // الدالة المطلوبة لحل مشكلة الـ Compile Error
    public void setProfile(String profile) { 
        this.profile = profile; 
    }

    public boolean isSelected() { return isSelected; }
    public void setSelected(boolean selected) { isSelected = selected; }
}
