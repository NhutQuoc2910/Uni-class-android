package com.ppquang06.uniclassapp.ui.student.classes;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.ui.common.UiState;
import com.ppquang06.uniclassapp.ui.common.notifications.NotificationNavigation;
import com.ppquang06.uniclassapp.data.model.response.ClassDetailResponse;
import com.ppquang06.uniclassapp.databinding.FragmentClassMaterialsTabBinding;
import com.ppquang06.uniclassapp.ui.common.adapter.MaterialAdapter;
import com.ppquang06.uniclassapp.utils.StoredFileDownloader;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class ClassMaterialsTabFragment extends Fragment {

    public enum MaterialFilter {
        ALL,
        PDF,
        WORD,
        POWERPOINT
    }

    private FragmentClassMaterialsTabBinding binding;
    private MaterialAdapter adapter;
    private ClassDetailViewModel viewModel;
    private boolean handledNotificationItem;
    private final List<ClassDetailResponse.MaterialItem> masterMaterials = new ArrayList<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentClassMaterialsTabBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        setupRecyclerView();
        setupListeners();
        setupViewModel();
    }

    private void setupRecyclerView() {
        adapter = new MaterialAdapter(item -> {
            if (item != null) StoredFileDownloader.open(this, item.getFileUrl(), () -> viewModel.refresh());
        });
        binding.rvTabItems.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvTabItems.setAdapter(adapter);
    }

    private void setupListeners() {
        binding.swipeRefresh.setColorSchemeResources(R.color.color_primary);
        binding.swipeRefresh.setOnRefreshListener(() -> {
            if (viewModel != null && getContext() != null) {
                viewModel.refresh(requireContext());
            } else {
                binding.swipeRefresh.setRefreshing(false);
            }
        });

        binding.chipGroupFilter.setOnCheckedStateChangeListener((group, checkedIds) -> applyCurrentFilter());
    }

    private void setupViewModel() {
        viewModel = new ViewModelProvider(requireParentFragment()).get(ClassDetailViewModel.class);
        viewModel.getClassDetail().observe(getViewLifecycleOwner(), detail -> {
            masterMaterials.clear();
            if (detail != null && detail.getMaterials() != null) {
                masterMaterials.addAll(filterMaterials(detail.getMaterials(), MaterialFilter.ALL));
            }
            applyCurrentFilter();
        });

        viewModel.getIsLoading().observe(getViewLifecycleOwner(), loading -> {
            if (loading != null) {
                binding.swipeRefresh.setRefreshing(loading);
            }
        });
    }

    private void applyCurrentFilter() {
        if (binding == null) return;

        int checkedId = binding.chipGroupFilter.getCheckedChipId();
        MaterialFilter filter = MaterialFilter.ALL;
        if (checkedId == R.id.chipPdf) {
            filter = MaterialFilter.PDF;
        } else if (checkedId == R.id.chipWord) {
            filter = MaterialFilter.WORD;
        } else if (checkedId == R.id.chipPowerPoint) {
            filter = MaterialFilter.POWERPOINT;
        }

        List<ClassDetailResponse.MaterialItem> filtered = filterMaterials(masterMaterials, filter);
        adapter.submitList(filtered);
        UiState<ClassDetailResponse> state = viewModel == null ? null : viewModel.getClassDetailState().getValue();
        Bundle args = requireParentFragment().getArguments();
        if (!handledNotificationItem && state != null && state.isSuccess() && args != null
                && NotificationNavigation.MATERIAL.equals(args.getString(NotificationNavigation.TARGET_TYPE))) {
            String itemId = args.getString(NotificationNavigation.ITEM_ID);
            if (NotificationNavigation.revealItem(binding.rvTabItems, filtered, itemId,
                    ClassDetailResponse.MaterialItem::getId)) {
                handledNotificationItem = true;
            } else if (itemId == null || masterMaterials.stream().noneMatch(item -> itemId.equals(item.getId()))) {
                handledNotificationItem = true;
                NotificationNavigation.showUnavailable(this);
            }
        }

        if (masterMaterials.isEmpty()) {
            binding.tvEmptyMessage.setText(R.string.empty_materials);
            binding.tvEmptyMessage.setVisibility(View.VISIBLE);
        } else if (filtered.isEmpty()) {
            binding.tvEmptyMessage.setText(R.string.empty_materials_filtered);
            binding.tvEmptyMessage.setVisibility(View.VISIBLE);
        } else {
            binding.tvEmptyMessage.setVisibility(View.GONE);
        }
    }

    public static List<ClassDetailResponse.MaterialItem> filterMaterials(List<ClassDetailResponse.MaterialItem> items, MaterialFilter filter) {
        if (items == null) {
            return Collections.emptyList();
        }

        List<ClassDetailResponse.MaterialItem> result = new ArrayList<>();
        for (ClassDetailResponse.MaterialItem item : items) {
            if (item == null) {
                continue;
            }
            String lowerType = item.getFileType() == null ? "" : item.getFileType().trim().toLowerCase(Locale.ROOT);
            if (!isDocument(item)) continue;
            if (filter == null || filter == MaterialFilter.ALL) { result.add(item); continue; }
            switch (filter) {
                case PDF:
                    if (lowerType.contains("pdf")) {
                        result.add(item);
                    }
                    break;
                case WORD:
                    if (lowerType.contains("word") || lowerType.contains("doc")) {
                        result.add(item);
                    }
                    break;
                case POWERPOINT:
                    if (lowerType.contains("ppt") || lowerType.contains("powerpoint") || lowerType.contains("slide")) {
                        result.add(item);
                    }
                    break;
            }
        }
        return result;
    }

    public static boolean isDocument(ClassDetailResponse.MaterialItem item) {
        if (item == null) return false;
        String type = item.getFileType();
        return !"ANNOUNCEMENT".equalsIgnoreCase(type) && !"URGENT_ANNOUNCEMENT".equalsIgnoreCase(type);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
