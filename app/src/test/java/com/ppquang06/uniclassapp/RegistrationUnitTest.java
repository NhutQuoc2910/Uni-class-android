package com.ppquang06.uniclassapp;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.ppquang06.uniclassapp.data.api.AuthApiService;
import com.ppquang06.uniclassapp.data.model.request.ForgotPasswordRequest;
import com.ppquang06.uniclassapp.data.model.request.RegisterRequest;
import com.ppquang06.uniclassapp.data.model.response.AcademicUnit;
import com.ppquang06.uniclassapp.ui.auth.RegistrationUnitSelection;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.Arrays;
import java.util.Collections;

import okio.Buffer;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

import static org.junit.Assert.*;

public class RegistrationUnitTest {
    @Test public void catalogRefreshPreservesRejectedUnitErrorUntilUserSelects() {
        RegistrationUnitSelection selection = new RegistrationUnitSelection("major");
        AcademicUnit major = unit("major", "Ngành thử", null);
        selection.setCatalog(Collections.singletonList(major));
        selection.setError("Ngành đã bị vô hiệu hóa");
        selection.setCatalog(Collections.emptyList());
        assertEquals("Ngành đã bị vô hiệu hóa", selection.error());
        selection.setCatalog(Collections.singletonList(major));
        assertEquals("Ngành đã bị vô hiệu hóa", selection.error());
        selection.select("major");
        assertNull(selection.error());
    }

    private final Gson gson = new Gson();
    private final AuthApiService api = new Retrofit.Builder().baseUrl("https://example.test/api/v1/")
            .addConverterFactory(GsonConverterFactory.create()).build().create(AuthApiService.class);

    @Test public void catalogQueryAndOtpPayloadUseBackendContract() throws Exception {
        assertEquals("https://example.test/api/v1/auth/academic-units?role=ROLE_LECTURER",
                api.academicUnits("ROLE_LECTURER").request().url().toString());
        RegisterRequest request = new RegisterRequest("a@b.vn", "password", "An", null,
                "ROLE_STUDENT", "major-math");
        Buffer body = new Buffer();
        api.sendOtp(request).request().body().writeTo(body);
        JsonObject json = gson.fromJson(body.readUtf8(), JsonObject.class);
        assertEquals("major-math", json.get("academicUnitKey").getAsString());
        assertEquals("REGISTER", json.get("purpose").getAsString());
        assertFalse(json.has("facultyName"));
        api.forgotPassword(new ForgotPasswordRequest("a@b.vn")).request().body().writeTo(body);
        assertEquals("{\"email\":\"a@b.vn\"}", body.readUtf8());
    }

    @Test public void restoredOtpScreenCanResendTheOriginalSelectionAndCredentials() throws Exception {
        RegisterRequest submitted = new RegisterRequest("an@example.vn", "pass", "An", null,
                "ROLE_STUDENT", "major-math");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(submitted);
        }
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            RegisterRequest resend = (RegisterRequest) in.readObject();
            Buffer sent = new Buffer();
            Buffer resent = new Buffer();
            api.sendOtp(submitted).request().body().writeTo(sent);
            api.sendOtp(resend).request().body().writeTo(resent);
            assertEquals(sent.readUtf8(), resent.readUtf8());
            assertEquals("major-math", resend.getAcademicUnitKey());
        }
    }

    @Test public void restoredKeyResolvesOnlyAgainstLoadedRoleCatalog() {
        AcademicUnit math = unit("math", "Toán tin", "Khoa học và Kỹ thuật thông tin");
        AcademicUnit faculty = unit("faculty", "Bộ môn Toán - Lý", null);
        RegistrationUnitSelection selection = new RegistrationUnitSelection("math");
        assertNull(selection.selected());
        selection.setCatalog(Collections.singletonList(math));
        assertEquals("Khoa học và Kỹ thuật thông tin", selection.selected().getFacultyName());
        selection.setCatalog(Collections.singletonList(faculty));
        assertNull(selection.selected());
        selection.select("math");
        assertNull(selection.selected());
        selection.select("faculty");
        assertEquals("faculty", selection.selected().getKey());
    }

    @Test public void searchReturnsEveryMatchingProgramWithFullNameAndVietnameseD() {
        RegistrationUnitSelection selection = new RegistrationUnitSelection(null);
        AcademicUnit base = unit("a", "Kỹ thuật máy tính", "Kỹ thuật máy tính");
        AcademicUnit international = unit("b", "Kỹ thuật máy tính chương trình liên kết quốc tế", "Kỹ thuật máy tính");
        AcademicUnit talent = unit("c", "Kỹ thuật máy tính chương trình tài năng", "Kỹ thuật máy tính");
        AcademicUnit trade = unit("e", "Thương mại điện tử", "Hệ thống thông tin");
        selection.setCatalog(Arrays.asList(base, international, talent, trade));
        assertEquals(Arrays.asList(base, international, talent), selection.filter("  KY THUAT MAY TINH "));
        assertEquals(Arrays.asList(trade), selection.filter("ĐIỆN TỬ"));
        assertEquals(Arrays.asList(trade), selection.filter("dien tu"));
        assertEquals("Kỹ thuật máy tính chương trình liên kết quốc tế", international.toString());
    }

    private AcademicUnit unit(String key, String name, String faculty) {
        JsonObject json = new JsonObject();
        json.addProperty("key", key);
        json.addProperty("code", "01");
        json.addProperty("name", name);
        json.addProperty("facultyName", faculty);
        return gson.fromJson(json, AcademicUnit.class);
    }
}
