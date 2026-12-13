package com.ppquang06.uniclassapp.data.model.response;

import com.google.gson.annotations.SerializedName;

public class SemesterItem {
    @SerializedName("id") private String id;
    @SerializedName("name") private String name;
    @SerializedName("startDate") private String startDate;
    @SerializedName("endDate") private String endDate;
    @SerializedName("status") private String status;

    public String getId() { return id; }
    public String getName() { return name; }
    public String getStartDate() { return startDate; }
    public String getEndDate() { return endDate; }
    public String getStatus() { return status; }
}
