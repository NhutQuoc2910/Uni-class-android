package com.ppquang06.uniclassapp.ui.common.profile;

import android.app.Application;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.ppquang06.uniclassapp.data.model.request.ChangePasswordRequest;
import com.ppquang06.uniclassapp.data.model.request.RequestChangePasswordOtpRequest;
import com.ppquang06.uniclassapp.data.model.request.UpdateProfileRequest;
import com.ppquang06.uniclassapp.data.model.response.ChangePasswordOtpResponse;
import com.ppquang06.uniclassapp.data.model.response.FileUploadResponse;
import com.ppquang06.uniclassapp.data.model.response.UserResponse;
import com.ppquang06.uniclassapp.data.repository.UserRepository;
import com.ppquang06.uniclassapp.ui.common.BaseViewModel;
import com.ppquang06.uniclassapp.ui.common.UiState;

import java.util.function.LongSupplier;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;

/**
 * ViewModel managing user profile retrieval, profile update, and password change.
 */
public class ProfileViewModel extends BaseViewModel {

    private final UserRepository userRepository;
    private final MutableLiveData<UiState<ChangePasswordOtpResponse>> passwordOtpState;
    private long passwordOtpReceivedAt;

    private final MutableLiveData<UiState<UserResponse>> profileState = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<UserResponse>> updateProfileState = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<Void>> changePasswordState = new MutableLiveData<>(UiState.idle());
    private final MutableLiveData<UiState<FileUploadResponse>> uploadAvatarState = new MutableLiveData<>(UiState.idle());

    public ProfileViewModel(@NonNull Application application) {
        this(application, new UserRepository(application));
    }

    public ProfileViewModel(@NonNull UserRepository userRepository) {
        this(new Application(), userRepository);
    }

    public ProfileViewModel(@NonNull Application application, @NonNull UserRepository userRepository) {
        this(application, userRepository, SystemClock::elapsedRealtime);
    }

    ProfileViewModel(@NonNull Application application, @NonNull UserRepository userRepository,
                     @NonNull LongSupplier elapsedRealtime) {
        super(application);
        this.userRepository = userRepository;
        this.passwordOtpState = new MutableLiveData<>(UiState.idle()) {
            @Override
            public void setValue(UiState<ChangePasswordOtpResponse> state) {
                // The sheet may resume after the response has already been recorded.
                if (state.isSuccess()) passwordOtpReceivedAt = elapsedRealtime.getAsLong();
                super.setValue(state);
            }
        };
    }

    public LiveData<UiState<UserResponse>> getProfileState() {
        return profileState;
    }

    public LiveData<UiState<UserResponse>> getUpdateProfileState() {
        return updateProfileState;
    }

    public LiveData<UiState<Void>> getChangePasswordState() {
        return changePasswordState;
    }

    public LiveData<UiState<ChangePasswordOtpResponse>> getPasswordOtpState() {
        return passwordOtpState;
    }

    long getPasswordOtpReceivedAt() {
        return passwordOtpReceivedAt;
    }

    public LiveData<UiState<FileUploadResponse>> getUploadAvatarState() {
        return uploadAvatarState;
    }

    public void loadProfile() {
        executeCall(
                userRepository.getCurrentUser(),
                profileState,
                "Không thể tải thông tin cá nhân"
        );
    }

    public void updateProfile(String fullName, String phone) {
        updateProfile(new UpdateProfileRequest(fullName, phone));
    }

    public void updateProfile(@NonNull UpdateProfileRequest request) {
        executeCall(
                userRepository.updateCurrentUser(request),
                updateProfileState,
                "Không thể cập nhật thông tin. Vui lòng thử lại."
        );
    }

    public void requestPasswordOtp(@NonNull String currentPassword) {
        if (isPasswordRequestPending() || currentPassword.isEmpty()) return;
        executeCall(userRepository.requestPasswordOtp(new RequestChangePasswordOtpRequest(currentPassword)), passwordOtpState);
    }

    public void changePassword(String currentPassword, String newPassword, String otpCode) {
        if (isPasswordRequestPending() || !isValidPasswordOtp(otpCode)) return;
        ChangePasswordRequest request = new ChangePasswordRequest(currentPassword, newPassword, otpCode);
        executeCall(userRepository.changePassword(request), changePasswordState);
    }

    static boolean isValidPasswordOtp(String code) {
        return code != null && code.matches("[0-9]{6}");
    }

    boolean isPasswordRequestPending() {
        return passwordOtpState.getValue().isLoading() || isPasswordConfirmationPending();
    }

    boolean isPasswordConfirmationPending() {
        return changePasswordState.getValue().isLoading();
    }

    public void uploadAvatar(@NonNull MultipartBody.Part file) {
        RequestBody folder = RequestBody.create(MediaType.parse("text/plain"), "avatars");
        executeCall(
                userRepository.uploadFile(file, folder),
                uploadAvatarState,
                "Tải lên ảnh đại diện thất bại"
        );
    }

    public void resetUpdateProfileState() {
        dispatchState(updateProfileState, UiState.idle());
    }

    void closePasswordForm() {
        cancelAllCalls();
        dispatchState(passwordOtpState, UiState.idle());
        dispatchState(changePasswordState, UiState.idle());
    }

    public void resetUploadAvatarState() {
        dispatchState(uploadAvatarState, UiState.idle());
    }
}
