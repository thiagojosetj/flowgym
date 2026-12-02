package io.github.thiagojosetj.gym.ui.routines;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.SimpleItemAnimator;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.repository.RoutineRepository;
import io.github.thiagojosetj.gym.databinding.FragmentRoutineListBinding;
import io.github.thiagojosetj.gym.ui.common.SafeNavigation;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;
import io.github.thiagojosetj.gym.ui.sharing.ShareImportFragment;
import io.github.thiagojosetj.gym.ui.sharing.SharePublishSheet;

/** Manages weekly and cyclic workout routines (ROU-01, ROU-02, ROU-04). */
public class RoutineListFragment extends Fragment implements RoutineListAdapter.Listener {

    private FragmentRoutineListBinding binding;
    private RoutineListViewModel viewModel;
    private RoutineListAdapter adapter;
    @Nullable
    private AlertDialog openDialog;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentRoutineListBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        AppContainer app = ViewModelFactories.container(this);
        viewModel = new ViewModelProvider(this,
                ViewModelFactories.of(RoutineListViewModel.class,
                        () -> new RoutineListViewModel(app.routines)))
                .get(RoutineListViewModel.class);

        adapter = new RoutineListAdapter(this, app.executors.diskIO());
        binding.list.setAdapter(adapter);
        if (binding.list.getItemAnimator() instanceof SimpleItemAnimator animator) {
            animator.setSupportsChangeAnimations(false);
        }
        binding.fabNewRoutine.setOnClickListener(v -> SafeNavigation.navigate(
                this, R.id.action_routines_to_editor, RoutineEditorFragment.args(null)));

        viewModel.routines().observe(getViewLifecycleOwner(), items -> {
            boolean empty = items == null || items.isEmpty();
            binding.emptyContainer.setVisibility(empty ? View.VISIBLE : View.GONE);
            binding.list.setVisibility(empty ? View.GONE : View.VISIBLE);
            adapter.submitList(items);
        });
        viewModel.message().observe(getViewLifecycleOwner(), event -> {
            Integer msg = event.consume();
            if (msg != null && binding != null) {
                Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_LONG).show();
            }
        });

        requireActivity().addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menuInflater.inflate(R.menu.menu_routine_list, menu);
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem item) {
                if (item.getItemId() == R.id.action_import_share) {
                    SafeNavigation.navigate(RoutineListFragment.this,
                            R.id.action_routines_to_share_import, ShareImportFragment.args(null));
                    return true;
                }
                if (item.getItemId() == R.id.action_manage_shares) {
                    SafeNavigation.navigate(RoutineListFragment.this,
                            R.id.action_routines_to_my_shares);
                    return true;
                }
                return false;
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
    }

    @Override
    public void onToggleActive(RoutineRepository.SavedRoutine item) {
        viewModel.setActive(item.routine().id(), !item.active());
    }

    @Override
    public void onEdit(RoutineRepository.SavedRoutine item) {
        SafeNavigation.navigate(this, R.id.action_routines_to_editor,
                RoutineEditorFragment.args(item.routine().id()));
    }

    @Override
    public void onShare(RoutineRepository.SavedRoutine item) {
        SharePublishSheet.forRoutine(item.routine().id(), item.routine().name())
                .show(getChildFragmentManager(), "share_publish_routine");
    }

    @Override
    public void onDelete(RoutineRepository.SavedRoutine item) {
        dismissDialog();
        openDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.routine_delete_title)
                .setMessage(getString(R.string.routine_delete_message, item.routine().name()))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_delete,
                        (dialog, which) -> viewModel.delete(item.routine().id()))
                .show();
    }

    private void dismissDialog() {
        if (openDialog != null && openDialog.isShowing()) {
            openDialog.dismiss();
        }
        openDialog = null;
    }

    @Override
    public void onDestroyView() {
        dismissDialog();
        binding.list.setAdapter(null);
        adapter = null;
        binding = null;
        super.onDestroyView();
    }
}
