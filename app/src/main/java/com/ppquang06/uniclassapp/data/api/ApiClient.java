package com.ppquang06.uniclassapp.data.api;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.ppquang06.uniclassapp.BuildConfig;
import com.ppquang06.uniclassapp.utils.Constants;
import com.ppquang06.uniclassapp.utils.SessionManager;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class ApiClient {
    private static volatile Retrofit retrofit = null;
    private static OkHttpClient storageClient;
    private static AuthApiService authApiService = null;
    private static UserClassApiService userClassApiService = null;

    private ApiClient() {}

    public static Retrofit getRetrofit(Context context) {
        if (retrofit == null) {
            synchronized (ApiClient.class) {
                if (retrofit == null) {
                    HttpLoggingInterceptor loggingInterceptor = new HttpLoggingInterceptor();
                    loggingInterceptor.setLevel(BuildConfig.DEBUG
                            ? HttpLoggingInterceptor.Level.BASIC
                            : HttpLoggingInterceptor.Level.NONE);

                    OkHttpClient client = getStorageClient(context).newBuilder()
                            .followRedirects(true)
                            .followSslRedirects(true)
                            .addInterceptor(loggingInterceptor)
                            .build();

                    Gson gson = new GsonBuilder()
                            .setLenient()
                            .create();

                    retrofit = new Retrofit.Builder()
                            .baseUrl(Constants.BASE_URL)
                            .client(client)
                            .addConverterFactory(GsonConverterFactory.create(gson))
                            .build();
                }
            }
        }
        return retrofit;
    }

    public static synchronized OkHttpClient getStorageClient(Context context) {
        if (storageClient == null) {
            storageClient = new OkHttpClient.Builder()
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .writeTimeout(30, TimeUnit.SECONDS)
                    .followRedirects(false)
                    .followSslRedirects(false)
                    .addInterceptor(new AuthInterceptor(context))
                    .build();
        }
        return storageClient;
    }

    public static synchronized AuthApiService getAuthApiService(Context context) {
        if (authApiService == null) {
            authApiService = getRetrofit(context).create(AuthApiService.class);
        }
        return authApiService;
    }

    public static synchronized UserClassApiService getUserClassApiService(Context context) {
        if (userClassApiService == null) {
            userClassApiService = getRetrofit(context).create(UserClassApiService.class);
        }
        return userClassApiService;
    }
    private static SessionManager.AuthSnapshot cacheAuth;
    private static UserClassApiService cacheApi;

    public static synchronized UserClassApiService getScopedUserClassApiService(
            Context context, SessionManager.AuthSnapshot auth) {
        if (cacheAuth != auth) {
            Retrofit base = getRetrofit(context);
            OkHttpClient.Builder client = ((OkHttpClient) base.callFactory()).newBuilder();
            client.interceptors().removeIf(interceptor -> interceptor instanceof AuthInterceptor);
            client.interceptors().add(0, new AuthInterceptor(context, auth));
            cacheApi = base.newBuilder().client(client.build()).build().create(UserClassApiService.class);
            cacheAuth = auth;
        }
        return cacheApi;
    }
}
