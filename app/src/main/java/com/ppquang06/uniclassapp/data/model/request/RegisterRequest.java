
package com.ppquang06.uniclassapp.data.model.request;

import com.google.gson.annotations.SerializedName;

public class RegisterRequest implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    @SerializedName("academicUnitKey")
    private String academicUnitKey;
    @SerializedName("email")
    private String email;

    @SerializedName("password")
    private String password;

    @SerializedName("fullName")
    private String fullName;

    @SerializedName("phone")
    private String phone;

    @SerializedName("role")
    private String role;

    @SerializedName("purpose")
    private String purpose;

    public RegisterRequest() {}

    public RegisterRequest(String email, String password,
                           String fullName, String phone, String role, String academicUnitKey) {
        this.academicUnitKey = academicUnitKey;
        this.email = email;
        this.password = password;
        this.fullName = fullName;
        this.phone = phone;
        this.role = role;
        this.purpose = "REGISTER";
    }

    public String getAcademicUnitKey() {
        return academicUnitKey;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getPurpose() {
        return purpose;
    }

    public void setPurpose(String purpose) {
        this.purpose = purpose;
    }
}
