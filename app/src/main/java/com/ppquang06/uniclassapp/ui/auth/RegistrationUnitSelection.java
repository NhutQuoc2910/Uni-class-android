package com.ppquang06.uniclassapp.ui.auth;

import com.ppquang06.uniclassapp.data.model.response.AcademicUnit;
import com.ppquang06.uniclassapp.utils.VietnameseSearch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class RegistrationUnitSelection {
    private List<AcademicUnit> catalog = Collections.emptyList();
    private String selectedKey;
    private String error;

    public RegistrationUnitSelection(String restoredKey) {
        selectedKey = restoredKey;
    }

    public void setCatalog(List<AcademicUnit> units) {
        catalog = units == null ? Collections.emptyList() : units;
        if (selected() == null) selectedKey = null;
    }

    public void select(String key) {
        selectedKey = key;
        if (selected() != null) error = null;
        else selectedKey = null;
    }

    public AcademicUnit selected() {
        for (AcademicUnit unit : catalog) {
            if (selectedKey != null && selectedKey.equals(unit.getKey())) return unit;
        }
        return null;
    }

    public void setError(String error) { this.error = error; }

    public String error() { return error; }

    public boolean hasCatalog() { return !catalog.isEmpty(); }

    public String savedKey() { return selectedKey; }

    public List<AcademicUnit> filter(String query) {
        String term = VietnameseSearch.normalize(query).trim();
        List<AcademicUnit> matches = new ArrayList<>();
        for (AcademicUnit unit : catalog) {
            if (VietnameseSearch.normalize(unit.getName()).contains(term)) matches.add(unit);
        }
        return matches;
    }
}
