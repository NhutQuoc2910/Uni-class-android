package com.ppquang06.uniclassapp.utils;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.ppquang06.uniclassapp.data.model.response.UserResponse;

public class SessionManager {
    private static final String PROFILE_KEY = "user_profile";
    private static final Gson GSON = new Gson();
    private static volatile SessionManager instance;
    private final SharedPreferences pref;

    // Dùng cho phiên đăng nhập không chọn "Duy trì đăng nhập" (mất khi kill process)
    private volatile String inMemoryToken;
    private volatile UserResponse inMemoryUser;

    private SessionManager(Context context) {
        pref = context.getApplicationContext().getSharedPreferences(Constants.PREF_NAME, Context.MODE_PRIVATE);
    }

    public static synchronized SessionManager getInstance(Context context) {
        if (instance == null) {
            instance = new SessionManager(context);
        }
        return instance;
    }

    public void saveAuth(String token, UserResponse user) {
        saveAuth(token, user, true);
    }

    public void saveAuth(String token, UserResponse user, boolean rememberMe) {
        this.inMemoryToken = token;
        this.inMemoryUser = user;

        SharedPreferences.Editor editor = pref.edit();
        if (rememberMe) {
            editor.putString(Constants.KEY_TOKEN, token);
            writeUserToEditor(editor, user);
        } else {
            removePersistedAuthKeys(editor);
        }
        editor.apply();
    }

    public void saveUser(UserResponse user) {
        if (user == null) {
            return;
        }
        this.inMemoryUser = user;
        // Chỉ ghi xuống SharedPreferences nếu đang có token được lưu bền vững
        String persistedToken = pref.getString(Constants.KEY_TOKEN, null);
        if (persistedToken != null && !persistedToken.trim().isEmpty()) {
            SharedPreferences.Editor editor = pref.edit();
            writeUserToEditor(editor, user);
            editor.apply();
        }
    }

    private void writeUserToEditor(SharedPreferences.Editor editor, UserResponse user) {
        editor.putString(PROFILE_KEY, user == null ? null : GSON.toJson(user));
        removeLegacyUserKeys(editor);
    }

    private void removePersistedAuthKeys(SharedPreferences.Editor editor) {
        editor.remove(Constants.KEY_TOKEN);
        editor.remove(PROFILE_KEY);
        removeLegacyUserKeys(editor);
    }

    private void removeLegacyUserKeys(SharedPreferences.Editor editor) {
        editor.remove(Constants.KEY_USER_ID);
        editor.remove(Constants.KEY_USER_NAME);
        editor.remove(Constants.KEY_USER_EMAIL);
        editor.remove(Constants.KEY_USER_ROLE);
        editor.remove(Constants.KEY_USER_AVATAR);
        editor.remove(Constants.KEY_USER_PHONE);
    }

    public void saveFcmToken(String token) {
        pref.edit().putString(Constants.KEY_FCM_TOKEN, token).apply();
    }

    public String getFcmToken() {
        return pref.getString(Constants.KEY_FCM_TOKEN, null);
    }

    public String getToken() {
        if (inMemoryToken != null && !inMemoryToken.trim().isEmpty()) {
            return inMemoryToken;
        }
        return pref.getString(Constants.KEY_TOKEN, null);
    }

    public boolean isLoggedIn() {
        String token = getToken();
        return token != null && !token.trim().isEmpty();
    }

    public UserResponse getUser() {
        if (!isLoggedIn()) {
            return null;
        }
        if (inMemoryUser != null) {
            return inMemoryUser;
        }
        String profileJson = pref.getString(PROFILE_KEY, null);
        if (profileJson != null) {
            return GSON.fromJson(profileJson, UserResponse.class);
        }
        // Restore sessions saved before full profiles were persisted.
        UserResponse user = new UserResponse();
        String id = pref.getString(Constants.KEY_USER_ID, null);
        if (id != null) {
            user.setId(id);
        }
        user.setFullName(pref.getString(Constants.KEY_USER_NAME, ""));
        user.setEmail(pref.getString(Constants.KEY_USER_EMAIL, ""));
        user.setRole(pref.getString(Constants.KEY_USER_ROLE, "STUDENT"));
        user.setAvatarUrl(pref.getString(Constants.KEY_USER_AVATAR, null));
        user.setPhone(pref.getString(Constants.KEY_USER_PHONE, ""));
        return user;
    }

    public void clearSession() {
        this.inMemoryToken = null;
        this.inMemoryUser = null;
        String fcmToken = getFcmToken();
        SharedPreferences.Editor editor = pref.edit();
        editor.clear();
        if (fcmToken != null) {
            editor.putString(Constants.KEY_FCM_TOKEN, fcmToken);
        }
        editor.apply();
    }
}
