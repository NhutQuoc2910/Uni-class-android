package com.ppquang06.uniclassapp.ui.student.classes;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.response.ClassGradesResponse;
import com.ppquang06.uniclassapp.databinding.FragmentStudentGradesBinding;
import com.ppquang06.uniclassapp.ui.common.UiState;
import com.ppquang06.uniclassapp.ui.common.adapter.GradeAdapter;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class StudentGradesFragment extends Fragment {

    private FragmentStudentGradesBinding binding;
    private GradeAdapter adapter;
    private ClassDetailViewModel viewModel;

    private String classId = "";
    private String classCode = "";
    private String className = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentStudentGradesBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(ClassDetailViewModel.class);

        readArguments();
        setupTopAppBar();
        setupRecyclerView();
        setupListeners();
        observeViewModel();
        loadGradesData();
    }

    private void readArguments() {
        if (getArguments() != null) {
            classId = getArguments().getString("classId", "");
            classCode = getArguments().getString("classCode", "");
            className = getArguments().getString("className", "");
        }
    }

    private void setupTopAppBar() {
        binding.topAppBar.tvTitle.setText(R.string.grades_screen_title);
        binding.topAppBar.ivBack.setVisibility(View.VISIBLE);
        binding.topAppBar.ivBack.setOnClickListener(v -> {
            try {
                Navigation.findNavController(v).navigateUp();
            } catch (Exception ignored) {}
        });
        binding.topAppBar.tvRoleBadge.setVisibility(View.GONE);
        binding.topAppBar.ivAvatar.setVisibility(View.GONE);
    }

    private void setupRecyclerView() {
        adapter = new GradeAdapter();
        binding.rvGrades.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvGrades.setAdapter(adapter);
    }

    private void setupListeners() {
        binding.swipeRefresh.setColorSchemeResources(R.color.color_primary);
        binding.swipeRefresh.setOnRefreshListener(this::loadGradesData);
        binding.btnRetryGrades.setOnClickListener(v -> loadGradesData());
    }

    private void showLoadError(String message) {
        binding.tvGradesLoadError.setText(message);
        binding.tvGradesLoadError.setVisibility(View.VISIBLE);
        binding.btnRetryGrades.setVisibility(View.VISIBLE);
    }

    private void observeViewModel() {
        viewModel.getClassGradesState().observe(getViewLifecycleOwner(), state -> {
            if (state == null || binding == null) return;
            switch (state.getStatus()) {
                case LOADING:
                    binding.tvGradesLoadError.setVisibility(View.GONE);
                    binding.btnRetryGrades.setVisibility(View.GONE);
                    binding.swipeRefresh.setRefreshing(true);
                    break;
                case SUCCESS:
                    binding.swipeRefresh.setRefreshing(false);
                    if (state.getData() != null) bindData(state.getData());
                    else showLoadError(getString(R.string.error_grades_load));
                    break;
                case ERROR:
                    binding.swipeRefresh.setRefreshing(false);
                    showLoadError(state.getMessage() == null ? getString(R.string.error_grades_load) : state.getMessage());
                    break;
                case IDLE:
                    break;
            }
        });
    }

    private void loadGradesData() {
        if (getContext() == null) return;

        if (classId == null || classId.trim().isEmpty()) {
            binding.swipeRefresh.setRefreshing(false);
            showLoadError(getString(R.string.error_grades_load));
            return;
        }

        viewModel.loadClassGrades(classId);
    }

    private void bindData(@NonNull ClassGradesResponse data) {
        if (binding == null || getContext() == null) return;

        var grades = data.getGrades() == null ? Collections.<ClassGradesResponse.GradeItem>emptyList() : data.getGrades();
        var publishedScores = grades.stream().map(ClassGradesResponse.GradeItem::getScore)
                .filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.toList());
        int total = Math.max(data.getTotalAssignments(), grades.size());
        var average = publishedScores.stream().mapToDouble(Double::doubleValue).average();

        binding.tvAverageScore.setText(average.isPresent() ? formatAverageScore(average.getAsDouble())
                : getString(R.string.grades_unknown_average));
        binding.tvGradingScale.setText(R.string.grades_scale);
        binding.tvGradesOverviewTitle.setText(R.string.grades_published_average);
        binding.tvGradesOverviewDesc.setText(getString(R.string.grades_overview_count, publishedScores.size(), total));
        adapter.submitList(grades);

        boolean isEmpty = (grades == null || grades.isEmpty());
        binding.rvGrades.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        binding.tvEmptyGrades.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
    }

    public static String formatAverageScore(double averageScore) {
        return String.format(Locale.getDefault(), "%.1f", averageScore);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
