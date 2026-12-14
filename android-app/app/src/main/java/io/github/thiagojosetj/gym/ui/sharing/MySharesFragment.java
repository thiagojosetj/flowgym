package io.github.thiagojosetj.gym.ui.sharing;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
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
import io.github.thiagojosetj.gym.data.repository.ShareRepository.ShareFailure;
import io.github.thiagojosetj.gym.databinding.FragmentMySharesBinding;
import io.github.thiagojosetj.gym.domain.sharing.ShareLinkParser;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;
import io.github.thiagojosetj.gym.ui.sharing.MySharesViewModel.ShareRow;
import io.github.thiagojosetj.gym.ui.sharing.MySharesViewModel.UiState;

/**
 * Lists and manages every share link created by the signed-in user (copy code/link, share via
 * Android sheet, or revoke active links with explicit confirmation).
 */
public class MySharesFragment extends Fragment implements MySharesAdapter.Listener {

    private FragmentMySharesBinding binding;
    private MySharesViewModel viewModel;
    private MySharesAdapter adapter;
    @Nullable
    private AlertDialog confirmDialog;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentMySharesBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        AppContainer app = ViewModelFactories.container(this);
        viewModel = new ViewModelProvider(this, ViewModelFactories.of(
                MySharesViewModel.class, () -> new MySharesViewModel(app.sharing, app.clock)))
                .get(MySharesViewModel.class);

        adapter = new MySharesAdapter(this, app.executors.diskIO());
        binding.mySharesList.setAdapter(adapter);
        if (binding.mySharesList.getItemAnimator() instanceof SimpleItemAnimator animator) {
            animator.setSupportsChangeAnimations(false);
        }

        binding.buttonMySharesRetry.setOnClickListener(v -> viewModel.load());

        requireActivity().addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                menuInflater.inflate(R.menu.menu_my_shares, menu);
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem item) {
                if (item.getItemId() == R.id.action_refresh_shares) {
                    viewModel.load();
                    return true;
                }
                return false;
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);

        viewModel.state().observe(getViewLifecycleOwner(), this::render);
        viewModel.feedback().observe(getViewLifecycleOwner(), event -> {
            String message = event == null ? null : event.consume();
            if (message != null && binding != null) {
                Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
            }
        });

        viewModel.ensureLoaded();
    }

    private void render(UiState state) {
        boolean hasItems = !state.items.isEmpty();
        boolean showLoading = state.loading && !hasItems;
        boolean showError = !state.loading && state.error != null;
        boolean showEmpty = !state.loading && state.error == null && !hasItems;
        boolean showList = !showLoading && !showError && hasItems;

        binding.mySharesLoadingContainer.setVisibility(showLoading ? View.VISIBLE : View.GONE);
        binding.mySharesErrorContainer.setVisibility(showError ? View.VISIBLE : View.GONE);
        binding.mySharesEmptyContainer.setVisibility(showEmpty ? View.VISIBLE : View.GONE);
        binding.mySharesList.setVisibility(showList ? View.VISIBLE : View.GONE);
        binding.mySharesSummary.setVisibility(showList ? View.VISIBLE : View.GONE);

        if (showError && state.error != null) {
            binding.mySharesErrorText.setText(mapError(state.error));
        }

        if (showList) {
            int total = state.items.size();
            String totalText = getResources().getQuantityString(
                    R.plurals.my_shares_total_count, total, total);
            String activeText = getResources().getQuantityString(
                    R.plurals.my_shares_active_count, state.activeCount, state.activeCount);
            String inactiveText = getResources().getQuantityString(
                    R.plurals.my_shares_inactive_count, state.inactiveCount, state.inactiveCount);
            binding.mySharesSummary.setText(getString(
                    R.string.my_shares_summary_counts, totalText, activeText, inactiveText));
            adapter.submitList(state.items);
        } else {
            adapter.submitList(java.util.Collections.emptyList());
        }
    }

    @Override
    public void onCopyCode(ShareRow row) {
        copyToClipboard("flowgym_share_code", ShareLinkParser.formatCodeForDisplay(row.record.code));
        showSnackbar(getString(R.string.share_code_copied));
    }

    @Override
    public void onCopyLink(ShareRow row) {
        copyToClipboard("flowgym_share_link", row.record.shareUrl);
        showSnackbar(getString(R.string.share_link_copied));
    }

    @Override
    public void onSendShare(ShareRow row) {
        String formattedCode = ShareLinkParser.formatCodeForDisplay(row.record.code);
        String body = getString(R.string.share_send_message,
                row.record.title, row.record.shareUrl, formattedCode);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, body);
        startActivity(Intent.createChooser(send, getString(R.string.share_send_chooser_title)));
    }

    @Override
    public void onRevokeShare(ShareRow row) {
        dismissConfirmDialog();
        String code = ShareLinkParser.formatCodeForDisplay(row.record.code);
        String shareId = row.record.id;
        confirmDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.share_revoke_confirm_title)
                .setMessage(getString(R.string.share_revoke_confirm_message, code))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.share_revoke_button, (d, w) -> viewModel.revoke(
                        shareId,
                        getString(R.string.share_revoked_feedback),
                        getString(R.string.share_error_server)))
                .show();
    }

    private void copyToClipboard(String label, String value) {
        ClipboardManager cm = (ClipboardManager) requireContext()
                .getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, value));
        }
    }

    private void showSnackbar(String message) {
        if (binding != null) {
            Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
        }
    }

    private String mapError(ShareFailure failure) {
        return mapError(getResources(), failure);
    }

    static String mapError(android.content.res.Resources resources, ShareFailure failure) {
        if (failure == ShareFailure.AUTH_REQUIRED) {
            return resources.getString(R.string.my_shares_error_auth);
        }
        if (failure == ShareFailure.RATE_LIMITED) {
            return resources.getString(R.string.share_error_rate_limited);
        }
        if (failure == ShareFailure.OFFLINE) {
            return resources.getString(R.string.share_error_offline);
        }
        return resources.getString(R.string.share_error_server);
    }

    private void dismissConfirmDialog() {
        if (confirmDialog != null && confirmDialog.isShowing()) {
            confirmDialog.dismiss();
        }
        confirmDialog = null;
    }

    @Override
    public void onDestroyView() {
        dismissConfirmDialog();
        binding.mySharesList.setAdapter(null);
        adapter = null;
        binding = null;
        super.onDestroyView();
    }
}
