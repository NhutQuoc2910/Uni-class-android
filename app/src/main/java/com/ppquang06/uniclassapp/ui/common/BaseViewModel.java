package com.ppquang06.uniclassapp.ui.common;

import android.app.Application;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.ppquang06.uniclassapp.data.model.ApiResponse;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Base ViewModel that provides thread-safe Retrofit Call lifecycle management,
 * automatic UiState loading/success/error dispatching, and call cancellation on cleanup.
 */
public abstract class BaseViewModel extends AndroidViewModel {

    private final Set<Call<?>> activeCalls = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Gson gson = new Gson();

    public BaseViewModel(@NonNull Application application) {
        super(application);
    }

    /**
     * Executes a Retrofit Call with standard loading, success, and fallback error handling.
     *
     * @param call     Retrofit Call instance returning ApiResponse<T>.
     * @param liveData MutableLiveData target to receive UiState updates.
     * @param <T>      Type of data payload.
     */
    public <T> void executeCall(@NonNull Call<ApiResponse<T>> call,
                                @NonNull MutableLiveData<UiState<T>> liveData) {
        executeCall(call, liveData, null);
    }

    /**
     * Executes a Retrofit Call with standard loading, success, and customizable error fallback.
     *
     * @param call                Retrofit Call instance returning ApiResponse<T>.
     * @param liveData            MutableLiveData target to receive UiState updates.
     * @param defaultErrorMessage Fallback error message if the response error body cannot be parsed.
     * @param <T>                 Type of data payload.
     */
    public <T> void executeCall(@NonNull Call<ApiResponse<T>> call,
                                @NonNull MutableLiveData<UiState<T>> liveData,
                                @Nullable String defaultErrorMessage) {
        executeCall(call, liveData, defaultErrorMessage, false);
    }

    protected <T> void executeCall(@NonNull Call<ApiResponse<T>> call,
                                   @NonNull MutableLiveData<UiState<T>> liveData,
                                   @Nullable String defaultErrorMessage,
                                   boolean discardUnavailableData) {
        executeCall(call, liveData, defaultErrorMessage, discardUnavailableData, true);
    }

    protected <T> void executeMembershipChange(@NonNull Call<ApiResponse<T>> call,
                                               @NonNull MutableLiveData<UiState<T>> liveData) {
        // The repository still needs the response to update Room if the screen closes.
        executeCall(call, liveData, null, false, false);
    }

    private <T> void executeCall(@NonNull Call<ApiResponse<T>> call,
                                 @NonNull MutableLiveData<UiState<T>> liveData,
                                 @Nullable String defaultErrorMessage,
                                 boolean discardUnavailableData,
                                 boolean cancelOnClear) {
        if (call == null || liveData == null) {
            return;
        }

        if (cancelOnClear) activeCalls.add(call);
        final T previousData = liveData.getValue() != null ? liveData.getValue().getData() : null;
        dispatchState(liveData, UiState.loading(previousData));

        call.enqueue(new Callback<ApiResponse<T>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<T>> c,
                                   @NonNull Response<ApiResponse<T>> response) {
                activeCalls.remove(c);
                if (c.isCanceled()) {
                    return;
                }

                if (response.isSuccessful() && response.body() != null && response.body().isSuccess()) {
                    dispatchState(liveData, UiState.success(response.body().getData()));
                } else {
                    String errorMessage = null;
                    int errorCode = response.body() != null ? response.body().getCode() : 0;

                    // 1. Try body message
                    if (response.body() != null && response.body().getMessage() != null
                            && !response.body().getMessage().trim().isEmpty()) {
                        errorMessage = response.body().getMessage();
                    }

                    // 2. Try errorBody JSON parsing if body message is not available
                    if (errorMessage == null) {
                        ParsedError parsedError = parseErrorBody(response.errorBody());
                        if (parsedError != null) {
                            if (errorCode == 0) {
                                errorCode = parsedError.code;
                            }
                            errorMessage = parsedError.message;
                        }
                    }

                    // 3. Fallback to defaultErrorMessage or generic message
                    if (errorMessage == null || errorMessage.trim().isEmpty()) {
                        errorMessage = (defaultErrorMessage != null && !defaultErrorMessage.trim().isEmpty())
                                ? defaultErrorMessage
                                : "Đã có lỗi xảy ra. Vui lòng thử lại.";
                    }

                    int status = response.code();
                    boolean unavailable = discardUnavailableData && (status == 403 || status == 404);
                    dispatchState(liveData, UiState.error(errorMessage,
                            unavailable ? status : errorCode, unavailable ? null : previousData));
                }
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<T>> c, @NonNull Throwable t) {
                activeCalls.remove(c);
                if (c.isCanceled()) {
                    return;
                }

                String errorMessage;
                if (t instanceof java.io.IOException) {
                    errorMessage = "Không thể kết nối đến máy chủ. Vui lòng kiểm tra kết nối mạng.";
                } else if (t.getMessage() != null && !t.getMessage().trim().isEmpty()) {
                    errorMessage = t.getMessage();
                } else if (defaultErrorMessage != null && !defaultErrorMessage.trim().isEmpty()) {
                    errorMessage = defaultErrorMessage;
                } else {
                    errorMessage = "Lỗi kết nối máy chủ";
                }

                dispatchState(liveData, UiState.error(errorMessage, t, previousData));
            }
        });
    }

    /**
     * Thread-safe LiveData state dispatcher supporting Main thread, worker threads, and test runners.
     */
    protected <V> void dispatchState(@NonNull MutableLiveData<V> liveData, @NonNull V value) {
        if (Looper.getMainLooper() != null) {
            if (Looper.myLooper() == Looper.getMainLooper()) {
                liveData.setValue(value);
            } else {
                liveData.postValue(value);
            }
        } else {
            // Headless unit tests or test executors
            try {
                liveData.setValue(value);
            } catch (IllegalStateException e) {
                liveData.postValue(value);
            }
        }
    }

    private static final class ParsedError {
        final int code;
        final String message;

        ParsedError(int code, String message) {
            this.code = code;
            this.message = message;
        }
    }

    @Nullable
    private ParsedError parseErrorBody(@Nullable ResponseBody errorBody) {
        if (errorBody == null) {
            return null;
        }
        try {
            String errorJson = errorBody.string();
            if (errorJson != null && !errorJson.trim().isEmpty()) {
                ApiResponse<?> errorResponse = gson.fromJson(errorJson, ApiResponse.class);
                if (errorResponse != null) {
                    int code = errorResponse.getCode();
                    String mappedMessage = null;
                    if (code == 40006) {
                        mappedMessage = "Mật khẩu hiện tại không chính xác";
                    } else if (code == 40007) {
                        mappedMessage = "Mật khẩu mới không được trùng mật khẩu cũ";
                    } else if (code == 40008) {
                        mappedMessage = "ALREADY_JOINED";
                    } else if (code == 40402) {
                        mappedMessage = "CLASS_NOT_FOUND";
                    } else if (errorResponse.getMessage() != null && !errorResponse.getMessage().trim().isEmpty()) {
                        mappedMessage = errorResponse.getMessage();
                    }

                    if (mappedMessage != null || code != 0) {
                        return new ParsedError(code, mappedMessage);
                    }
                }

                // Fallback check for standard Spring Boot "error" or "detail" fields
                JsonObject jsonObject = gson.fromJson(errorJson, JsonObject.class);
                if (jsonObject != null) {
                    if (jsonObject.has("error") && !jsonObject.get("error").isJsonNull()) {
                        String err = jsonObject.get("error").getAsString();
                        if (err != null && !err.trim().isEmpty()) {
                            return new ParsedError(0, err);
                        }
                    }
                    if (jsonObject.has("detail") && !jsonObject.get("detail").isJsonNull()) {
                        String detail = jsonObject.get("detail").getAsString();
                        if (detail != null && !detail.trim().isEmpty()) {
                            return new ParsedError(0, detail);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            // Error body not JSON or unreadable
        }
        return null;
    }

    /**
     * Returns an unmodifiable view of currently active Retrofit calls.
     */
    public Set<Call<?>> getActiveCalls() {
        return Collections.unmodifiableSet(activeCalls);
    }

    /**
     * Returns the mutable set of active Retrofit calls for subclasses delegating to repository methods.
     */
    protected Set<Call<?>> getActiveCallsMutable() {
        return activeCalls;
    }

    /**
     * Cancels all tracked active calls and clears the active set safely.
     */
    public void cancelAllCalls() {
        for (Call<?> call : activeCalls) {
            if (call != null && !call.isCanceled()) {
                try {
                    call.cancel();
                } catch (Exception ignored) {
                    // Suppress exceptions from mock/underlying transport cancellation
                }
            }
        }
        activeCalls.clear();
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        cancelAllCalls();
    }
}
