package com.ppquang06.uniclassapp.ui.lecturer.attendance;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.response.LiveAttendanceSessionResponse.AttendeeItem;
import com.ppquang06.uniclassapp.databinding.ItemLiveAttendeeRowBinding;
import com.ppquang06.uniclassapp.ui.common.UiBadgeHelper;
import com.ppquang06.uniclassapp.ui.common.attendance.AttendanceStatus;

import java.util.Objects;

public final class LiveAttendeeAdapter extends ListAdapter<LiveAttendeeAdapter.Row, LiveAttendeeAdapter.ViewHolder> {
    interface OnEditListener { void onEdit(AttendeeItem attendee); }

    static final class Row {
        final AttendeeItem attendee;
        final boolean editable;

        Row(AttendeeItem attendee, boolean editable) {
            this.attendee = attendee;
            this.editable = editable;
        }
    }

    private final OnEditListener listener;

    LiveAttendeeAdapter(OnEditListener listener) {
        super(new DiffUtil.ItemCallback<Row>() {
            @Override
            public boolean areItemsTheSame(@NonNull Row oldRow, @NonNull Row newRow) {
                return oldRow.attendee.getStudentId().equals(newRow.attendee.getStudentId());
            }

            @Override
            public boolean areContentsTheSame(@NonNull Row oldRow, @NonNull Row newRow) {
                AttendeeItem old = oldRow.attendee;
                AttendeeItem next = newRow.attendee;
                return oldRow.editable == newRow.editable
                        && Objects.equals(old.getStatus(), next.getStatus())
                        && Objects.equals(old.getSource(), next.getSource())
                        && Objects.equals(old.getStudentName(), next.getStudentName())
                        && Objects.equals(old.getStudentCode(), next.getStudentCode())
                        && Objects.equals(old.getAvatarInitial(), next.getAvatarInitial());
            }
        });
        this.listener = listener;
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(ItemLiveAttendeeRowBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Row row = getItem(position);
        AttendeeItem item = row.attendee;
        ItemLiveAttendeeRowBinding binding = holder.binding;
        binding.tvStudentName.setText(item.getStudentName());
        binding.tvStudentCode.setText(item.getStudentCode());
        int sourceLabel = AttendanceStatus.sourceLabel(item.getSource());
        binding.tvSource.setVisibility(sourceLabel == 0 ? View.GONE : View.VISIBLE);
        if (sourceLabel != 0) binding.tvSource.setText(sourceLabel);
        binding.tvAvatarInitial.setText(item.getAvatarInitial());
        AttendanceStatus status = AttendanceStatus.from(item.getStatus());
        UiBadgeHelper.applyBadge(binding.tvStatusPill, status.badge, holder.itemView.getContext().getString(status.label));
        binding.btnEditAttendee.setVisibility(row.editable ? View.VISIBLE : View.GONE);
        binding.btnEditAttendee.setContentDescription(holder.itemView.getContext().getString(
                R.string.attendance_edit_student, item.getStudentName(), item.getStudentCode()));
        binding.btnEditAttendee.setOnClickListener(row.editable ? view -> listener.onEdit(item) : null);
    }

    static final class ViewHolder extends RecyclerView.ViewHolder {
        final ItemLiveAttendeeRowBinding binding;

        ViewHolder(ItemLiveAttendeeRowBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
