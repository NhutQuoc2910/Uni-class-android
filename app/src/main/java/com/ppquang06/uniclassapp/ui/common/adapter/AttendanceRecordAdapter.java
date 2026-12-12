package com.ppquang06.uniclassapp.ui.common.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.response.ClassDetailResponse;
import com.ppquang06.uniclassapp.ui.common.attendance.AttendanceStatus;
import com.ppquang06.uniclassapp.databinding.ItemAttendanceRowBinding;
import com.ppquang06.uniclassapp.ui.common.UiBadgeHelper;

import java.util.ArrayList;
import java.util.List;

public class AttendanceRecordAdapter extends RecyclerView.Adapter<AttendanceRecordAdapter.AttendanceViewHolder> {

    private final List<ClassDetailResponse.AttendanceSessionRecordItem> items = new ArrayList<>();

    public AttendanceRecordAdapter() {}

    public void submitList(List<ClassDetailResponse.AttendanceSessionRecordItem> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        notifyDataSetChanged();
    }

    public void setItems(List<ClassDetailResponse.AttendanceSessionRecordItem> newItems) {
        submitList(newItems);
    }

    @NonNull
    @Override
    public AttendanceViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemAttendanceRowBinding binding = ItemAttendanceRowBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new AttendanceViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull AttendanceViewHolder holder, int position) {
        ClassDetailResponse.AttendanceSessionRecordItem item = items.get(position);
        holder.bind(item);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class AttendanceViewHolder extends RecyclerView.ViewHolder {
        private final ItemAttendanceRowBinding binding;

        AttendanceViewHolder(ItemAttendanceRowBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(ClassDetailResponse.AttendanceSessionRecordItem item) {
            binding.tvSessionTitle.setText(binding.getRoot().getContext().getString(
                    R.string.attendance_history_session, item.getSessionNumber()));

            String dateText = UiBadgeHelper.formatIsoDateShort(item.getDate());
            String scannedAt = item.getScannedAt() != null ? item.getScannedAt().trim() : "";
            if (!scannedAt.isEmpty()) {
                String formattedScannedAt = UiBadgeHelper.formatIsoDateShort(scannedAt);
                String recordedAt = binding.getRoot().getContext().getString(R.string.attendance_record_time, formattedScannedAt);
                dateText = dateText.isEmpty() ? recordedAt : dateText + " · " + recordedAt;
            }
            int sourceLabel = AttendanceStatus.sourceLabel(item.getSource());
            if (sourceLabel != 0) {
                String source = binding.getRoot().getContext().getString(sourceLabel);
                dateText = dateText.isEmpty() ? source : dateText + " · " + source;
            }
            binding.tvSessionDate.setText(dateText);

            AttendanceStatus status = AttendanceStatus.from(item.getStatus());
            UiBadgeHelper.applyBadge(binding.tvAttendanceStatusBadge, status.badge,
                    binding.getRoot().getContext().getString(status.label));
        }
    }
}
