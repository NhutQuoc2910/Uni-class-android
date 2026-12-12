package com.ppquang06.uniclassapp.data.model.response;

/** A backend catalog entry scoped to the requested registration role. */
public class AcademicUnit {
    private String key;
    private String code;
    private String name;
    private String facultyName;

    public String getKey() { return key; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getFacultyName() { return facultyName; }

    @Override
    public String toString() { return name; }
}
