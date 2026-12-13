package com.ppquang06.uniclassapp.ui.student.classes;

import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.response.OpenCourseClassItem;
import com.ppquang06.uniclassapp.databinding.ItemStudentOpenClassBinding;
import com.ppquang06.uniclassapp.ui.common.UiBadgeHelper;

import java.util.Objects;

final class StudentOpenClassAdapter extends ListAdapter<OpenCourseClassItem, StudentOpenClassAdapter.ViewHolder> {

    interface OnActionListener {
        void onAction(OpenCourseClassItem item);
    }

    private final OnActionListener listener;
    private boolean actionsEnabled;

    StudentOpenClassAdapter(OnActionListener listener) {
        super(new DiffUtil.ItemCallback<OpenCourseClassItem>() {
            @Override
            public boolean areItemsTheSame(@NonNull OpenCourseClassItem oldItem, @NonNull OpenCourseClassItem newItem) {
                return Objects.equals(oldItem.getId(), newItem.getId());
            }

            @Override
            public boolean areContentsTheSame(@NonNull OpenCourseClassItem oldItem, @NonNull OpenCourseClassItem newItem) {
                return oldItem == newItem;
            }
        });
        this.listener = listener;
    }

    void setActionsEnabled(boolean enabled) {
        if (actionsEnabled != enabled) {
            actionsEnabled = enabled;
            notifyItemRangeChanged(0, getItemCount());
        }
    }

    @StringRes
    static int actionLabel(OpenCourseClassItem item) {
        if (item.isEnrolled()) {
            return R.string.student_enrollment_registered;
        }
        return item.isFull() ? R.string.student_enrollment_full : R.string.student_enrollment_register;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(ItemStudentOpenClassBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        OpenCourseClassItem item = getItem(position);
        ItemStudentOpenClassBinding binding = holder.binding;
        binding.tvCourseCode.setText(item.getCode());
        binding.tvClassName.setText(item.getName());
        setOptionalText(binding.tvSemester, item.getSemester());
        setOptionalText(binding.tvLecturer, item.getLecturerName());
        String roomOrSchedule = item.getScheduleSummary();
        if (TextUtils.isEmpty(roomOrSchedule) && !TextUtils.isEmpty(item.getRoom())) {
            roomOrSchedule = binding.getRoot().getContext().getString(
                    R.string.student_enrollment_room, item.getRoom());
        }
        setOptionalText(binding.tvRoomOrSchedule, roomOrSchedule);
        binding.tvSeats.setText(binding.getRoot().getContext().getString(
                R.string.student_enrollment_seats, item.getEnrolledCount(), item.getMaxStudents()));
        if ("FORCE_PUBLIC".equals(item.getVisibilityOverride())) {
            binding.tvEnrollmentDeadline.setVisibility(View.VISIBLE);
            binding.tvEnrollmentDeadline.setText(R.string.student_enrollment_force_public);
        } else {
            String deadline = UiBadgeHelper.formatIsoDateShort(item.getEnrollmentCloseAt());
            setOptionalText(binding.tvEnrollmentDeadline, TextUtils.isEmpty(deadline) ? null
                    : binding.getRoot().getContext().getString(R.string.student_enrollment_closes_at, deadline));
        }

        boolean enrolled = item.isEnrolled();
        boolean canEnroll = !enrolled && !item.isFull();
        binding.btnRegister.setVisibility(canEnroll ? View.VISIBLE : View.GONE);
        binding.btnRegister.setEnabled(actionsEnabled);
        binding.btnRegister.setAlpha(actionsEnabled ? 1f : 0.55f);
        binding.btnRegister.setOnClickListener(v -> listener.onAction(item));

        binding.btnRegistered.setVisibility(canEnroll ? View.GONE : View.VISIBLE);
        binding.btnRegistered.setEnabled(enrolled);
        binding.btnRegistered.setText(actionLabel(item));
        binding.btnRegistered.setOnClickListener(v -> listener.onAction(item));
    }

    private static void setOptionalText(TextView view, String text) {
        view.setText(text);
        view.setVisibility(TextUtils.isEmpty(text) ? View.GONE : View.VISIBLE);
    }

    static final class ViewHolder extends RecyclerView.ViewHolder {
        final ItemStudentOpenClassBinding binding;

        ViewHolder(ItemStudentOpenClassBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
