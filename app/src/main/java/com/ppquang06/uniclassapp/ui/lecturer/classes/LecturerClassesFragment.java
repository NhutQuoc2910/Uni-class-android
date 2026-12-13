package com.ppquang06.uniclassapp.ui.lecturer.classes;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.tabs.TabLayout;
import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.response.CourseClassItem;
import com.ppquang06.uniclassapp.data.model.response.SemesterItem;
import com.ppquang06.uniclassapp.databinding.FragmentLecturerClassesBinding;
import com.ppquang06.uniclassapp.ui.common.UiState;
import com.ppquang06.uniclassapp.ui.common.adapter.CourseClassAdapter;
import com.ppquang06.uniclassapp.ui.lecturer.LecturerMainActivity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public class LecturerClassesFragment extends Fragment {

    private FragmentLecturerClassesBinding binding;
    private CourseClassAdapter adapter;
    private LecturerManagementViewModel viewModel;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentLecturerClassesBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(LecturerManagementViewModel.class);

        setupTopBar();
        setupTabs();
        setupRecyclerView();
        setupStatusViews();
        viewModel.getClassesState().observe(getViewLifecycleOwner(), this::renderClasses);
        viewModel.getSemestersState().observe(getViewLifecycleOwner(), this::renderSemesterFilter);
        reload();
    }

    @Override
    public void onResume() {
        super.onResume();
        updateTopBarAvatar();
    }

    private void setupTopBar() {
        binding.topAppBar.tvTitle.setText(R.string.nav_classes);
        binding.topAppBar.tvRoleBadge.setText(R.string.role_badge_lecturer);
        binding.topAppBar.ivAvatar.setOnClickListener(v -> {
            if (getActivity() instanceof LecturerMainActivity) {
                ((LecturerMainActivity) getActivity()).switchToTab(R.id.nav_lecturer_profile);
            }
        });
        updateTopBarAvatar();
    }

    private void updateTopBarAvatar() {
        if (getContext() != null && binding != null) {
            com.ppquang06.uniclassapp.data.model.response.UserResponse user =
                    com.ppquang06.uniclassapp.utils.SessionManager.getInstance(requireContext()).getUser();
            com.ppquang06.uniclassapp.utils.AvatarUiHelper.loadTopBarAvatar(
                    binding.topAppBar.ivAvatar, user != null ? user.getAvatarUrl() : null);
        }
    }

    private void setupTabs() {
        binding.tabLayoutClassStatus.selectTab(
                binding.tabLayoutClassStatus.getTabAt(viewModel.isShowingArchived() ? 1 : 0));
        binding.tabLayoutClassStatus.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                viewModel.setShowArchived(tab.getPosition() == 1);
                renderClasses(viewModel.getClassesState().getValue());
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });
    }

    private void setupRecyclerView() {
        adapter = new CourseClassAdapter(this::onClassItemClicked);
        binding.rvClasses.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvClasses.setAdapter(adapter);
    }

    private void onClassItemClicked(CourseClassItem item) {
        Bundle args = new Bundle();
        args.putString("classId", item.getId() != null ? item.getId() : "");
        args.putString("classCode", item.getCode() != null ? item.getCode() : "");
        args.putString("className", item.getName() != null ? item.getName() : "");
        args.putString("semester", item.getSemester() != null ? item.getSemester() : "");

        try {
            NavHostFragment.findNavController(this)
                    .navigate(R.id.nav_lecturer_class_detail, args);
        } catch (Exception e) {
            if (getContext() != null) {
                Toast.makeText(requireContext(), item.getCode() + " - " + item.getName(), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void setupStatusViews() {
        binding.emptyState.tvEmptyMessage.setVisibility(View.GONE);
        binding.bannerError.tvBannerTitle.setText(R.string.classes_load_error);
        binding.bannerError.btnBannerAction.setVisibility(View.VISIBLE);
        binding.bannerError.btnBannerAction.setText(R.string.action_retry);
        binding.bannerError.btnBannerAction.setOnClickListener(v -> viewModel.loadClasses());

        binding.swipeRefresh.setColorSchemeResources(R.color.color_primary);
        binding.swipeRefresh.setOnRefreshListener(this::reload);
        binding.btnRetrySemesters.setOnClickListener(v -> viewModel.loadSemesters());
    }

    private void reload() {
        viewModel.loadSemesters();
        viewModel.loadClasses();
    }

    private void renderSemesterFilter(UiState<List<SemesterItem>> state) {
        List<SemesterItem> semesters = state.getData();
        List<String> labels = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        String selectedId = viewModel.getSelectedSemesterId();
        String selectedLabel = getString(selectedId == null
                ? R.string.lecturer_all_semesters : R.string.lecturer_selected_semester);

        labels.add(getString(R.string.lecturer_all_semesters));
        ids.add(null);
        Instant now = Instant.now();
        if (semesters != null) {
            for (SemesterItem semester : semesters) {
                if (semester.getId() == null || semester.getName() == null) continue;
                String label = LecturerManagementViewModel.isCurrentSemester(semester, now)
                        ? getString(R.string.lecturer_current_semester_format, semester.getName())
                        : semester.getName();
                labels.add(label);
                ids.add(semester.getId());
                if (semester.getId().equals(selectedId)) selectedLabel = label;
            }
        }

        binding.semesterFilter.setAdapter(new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_dropdown_item_1line, labels));
        binding.semesterFilter.setText(selectedLabel, false);
        binding.semesterFilter.setOnItemClickListener((parent, view, position, id) ->
                viewModel.selectSemester(ids.get(position)));
        binding.btnRetrySemesters.setVisibility(state.isError() ? View.VISIBLE : View.GONE);
    }

    private void renderClasses(@Nullable UiState<List<CourseClassItem>> state) {
        if (state == null || state.isIdle()) return;

        if (!state.isLoading()) binding.swipeRefresh.setRefreshing(false);
        List<CourseClassItem> visibleClasses = viewModel.getVisibleClasses();
        adapter.submitList(visibleClasses);

        List<CourseClassItem> loadedClasses = state.getData();
        boolean hasData = loadedClasses != null && !loadedClasses.isEmpty();
        if (state.isError() && hasData) {
            String message = state.getMessage() == null ? getString(R.string.classes_load_error) : state.getMessage();
            Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show();
        }
        boolean showError = state.isError() && !hasData;
        boolean showProgress = state.isLoading() && !hasData && !binding.swipeRefresh.isRefreshing();
        boolean showEmpty = !state.isLoading() && !showError && visibleClasses.isEmpty();
        binding.swipeRefresh.setVisibility(showError || showProgress ? View.GONE : View.VISIBLE);
        binding.progressLoading.setVisibility(showProgress ? View.VISIBLE : View.GONE);
        binding.emptyState.getRoot().setVisibility(showEmpty ? View.VISIBLE : View.GONE);
        binding.bannerError.getRoot().setVisibility(showError ? View.VISIBLE : View.GONE);
        binding.tvClassCount.setVisibility(showError || (state.isLoading() && !hasData) ? View.GONE : View.VISIBLE);

        binding.tvClassCount.setText(getString(R.string.lecturer_class_count_format, visibleClasses.size()));
        binding.emptyState.tvEmptyTitle.setText(viewModel.isShowingArchived()
                ? R.string.lecturer_empty_archived_classes : R.string.lecturer_empty_active_classes);
        binding.bannerError.tvBannerSubtitle.setText(state.getMessage());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
