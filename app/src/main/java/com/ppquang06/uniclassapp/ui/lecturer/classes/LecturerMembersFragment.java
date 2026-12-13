package com.ppquang06.uniclassapp.ui.lecturer.classes;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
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

import com.google.gson.Gson;
import com.ppquang06.uniclassapp.R;
import com.ppquang06.uniclassapp.data.model.response.ClassMemberItemResponse;
import com.ppquang06.uniclassapp.databinding.FragmentLecturerMembersBinding;

import java.util.ArrayList;
import java.util.List;

public class LecturerMembersFragment extends Fragment {

    private FragmentLecturerMembersBinding binding;
    private LecturerManagementViewModel viewModel;
    private ClassMemberAdapter adapter;
    private final List<ClassMemberItemResponse> allMembers = new ArrayList<>();
    private final List<ClassMemberItemResponse> displayedMembers = new ArrayList<>();

    private String classId = "";
    private String classCode = "";
    private String className = "";
    private int enrolledCount = 0;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentLecturerMembersBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(LecturerManagementViewModel.class);

        readArguments();
        setupTopAppBar();
        setupHeader();
        setupRecyclerView();
        setupSearch();
        setupSwipeRefresh();
        observeViewModel();
        loadMembers();
    }

    private void readArguments() {
        if (getArguments() != null) {
            classId = getArguments().getString("classId", "");
            classCode = getArguments().getString("classCode", "");
            className = getArguments().getString("className", "");
            enrolledCount = getArguments().getInt("enrolledCount", 0);
        }
    }

    private void setupHeader() {
        if (!className.isEmpty()) {
            binding.tvMembersClassName.setText(className);
        }
        if (!classCode.isEmpty()) {
            binding.tvMembersClassCode.setText(classCode);
        }
        updateEnrolledBadge(enrolledCount > 0 ? enrolledCount : allMembers.size());
    }

    private void updateEnrolledBadge(int count) {
        if (binding != null && binding.tvEnrolledCountBadge != null) {
            binding.tvEnrolledCountBadge.setText(count + " SV");
        }
    }

    private void setupTopAppBar() {
        binding.topAppBar.tvTitle.setText(R.string.lecturer_members_title);
        binding.topAppBar.tvRoleBadge.setVisibility(View.GONE);
        binding.topAppBar.ivAvatar.setVisibility(View.GONE);
        binding.topAppBar.ivBack.setVisibility(View.VISIBLE);
        binding.topAppBar.ivBack.setOnClickListener(v -> {
            try {
                Navigation.findNavController(v).navigateUp();
            } catch (Exception ignored) {}
        });
    }

    private void setupRecyclerView() {
        adapter = new ClassMemberAdapter(this::onMemberClick);
        binding.rvMembers.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvMembers.setAdapter(adapter);
    }

    private void setupSearch() {
        binding.etSearchMember.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String query = s != null ? s.toString().trim() : "";
                binding.btnClearSearch.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
                filterMembers(query);
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        binding.btnClearSearch.setOnClickListener(v -> binding.etSearchMember.setText(""));
    }

    private void setupSwipeRefresh() {
        binding.swipeRefresh.setOnRefreshListener(this::loadMembers);
    }

    private void observeViewModel() {
        viewModel.getMembersState().observe(getViewLifecycleOwner(), state -> {
            if (state == null || binding == null) return;
            switch (state.getStatus()) {
                case LOADING:
                    if (!binding.swipeRefresh.isRefreshing()) {
                        binding.pbLoading.setVisibility(View.VISIBLE);
                    }
                    break;
                case SUCCESS:
                    binding.pbLoading.setVisibility(View.GONE);
                    binding.swipeRefresh.setRefreshing(false);
                    setMembersList(state.getData());
                    break;
                case ERROR:
                    binding.pbLoading.setVisibility(View.GONE);
                    binding.swipeRefresh.setRefreshing(false);
                    String msg = (state.getMessage() != null && !state.getMessage().trim().isEmpty())
                            ? state.getMessage() : "Không thể tải danh sách sinh viên";
                    Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show();
                    break;
                case IDLE:
                    break;
            }
        });
    }

    private void loadMembers() {
        if (getContext() == null || binding == null) return;
        viewModel.loadClassMembers(classId);
    }

    private void setMembersList(List<ClassMemberItemResponse> list) {
        allMembers.clear();
        if (list != null) {
            allMembers.addAll(list);
        }
        updateEnrolledBadge(enrolledCount > 0 ? enrolledCount : allMembers.size());
        filterMembers(binding != null && binding.etSearchMember != null ? binding.etSearchMember.getText().toString().trim() : "");
    }

    public void filterMembers(String query) {
        displayedMembers.clear();
        if (query == null || query.isEmpty()) {
            displayedMembers.addAll(allMembers);
        } else {
            String lower = query.toLowerCase();
            for (ClassMemberItemResponse item : allMembers) {
                boolean matchName = item.getFullName() != null && item.getFullName().toLowerCase().contains(lower);
                boolean matchCode = item.getStudentCode() != null && item.getStudentCode().toLowerCase().contains(lower);
                boolean matchEmail = item.getEmail() != null && item.getEmail().toLowerCase().contains(lower);
                if (matchName || matchCode || matchEmail) {
                    displayedMembers.add(item);
                }
            }
        }

        if (binding != null) {
            binding.tvMemberCount.setText(String.format(getString(R.string.format_member_count), displayedMembers.size()));
            adapter.submitList(displayedMembers);

            if (displayedMembers.isEmpty()) {
                binding.layoutEmptyState.setVisibility(View.VISIBLE);
                binding.rvMembers.setVisibility(View.GONE);
            } else {
                binding.layoutEmptyState.setVisibility(View.GONE);
                binding.rvMembers.setVisibility(View.VISIBLE);
            }
        }
    }

    private void onMemberClick(ClassMemberItemResponse member) {
        if (member == null) return;
        Bundle bundle = new Bundle();
        bundle.putString("classId", classId);
        bundle.putString("studentId", member.getStudentId());
        bundle.putSerializable("member", member);
        bundle.putString("memberJson", new Gson().toJson(member));

        try {
            Navigation.findNavController(requireView()).navigate(R.id.nav_lecturer_member_profile, bundle);
        } catch (Exception e) {
            if (getContext() != null) {
                Toast.makeText(requireContext(), member.getFullName(), Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
