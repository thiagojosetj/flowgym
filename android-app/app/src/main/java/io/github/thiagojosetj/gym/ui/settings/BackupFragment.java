package io.github.thiagojosetj.gym.ui.settings;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import androidx.annotation.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.Arrays;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.databinding.FragmentBackupBinding;
import io.github.thiagojosetj.gym.databinding.DialogBackupPasswordBinding;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;

public class BackupFragment extends Fragment {
    private FragmentBackupBinding binding;
    private BackupViewModel model;
    private AlertDialog passwordDialog;
    private final ActivityResultLauncher<Intent> create = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), r -> selected(r.getResultCode(),
                    r.getData() == null ? null : r.getData().getData(), false));
    private final ActivityResultLauncher<Intent> open = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), r -> selected(r.getResultCode(),
                    r.getData() == null ? null : r.getData().getData(), true));
    @Override public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup parent, @Nullable Bundle state) {
        binding = FragmentBackupBinding.inflate(inflater, parent, false);
        return binding.getRoot();
    }
    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        AppContainer app = ViewModelFactories.container(this);
        model = new ViewModelProvider(this, ViewModelFactories.of(BackupViewModel.class,
                () -> new BackupViewModel(app.backups))).get(BackupViewModel.class);
        binding.backupExport.setOnClickListener(v -> choose(false));
        binding.backupRestore.setOnClickListener(v -> choose(true));
        model.busy.observe(getViewLifecycleOwner(), busy -> {
            binding.backupProgress.setVisibility(busy ? View.VISIBLE : View.GONE);
            if (busy) binding.backupStatus.setText(R.string.backup_working);
            binding.backupExport.setEnabled(!busy);
            binding.backupRestore.setEnabled(!busy);
        });
        model.result.observe(getViewLifecycleOwner(), result -> {
            if (result == null) return;
            int message = switch (result) {
                case SUCCESS -> model.restoring ? R.string.backup_restored : R.string.backup_exported;
                case OCCUPIED -> R.string.backup_occupied;
                case INVALID -> R.string.backup_invalid;
                case UNAVAILABLE -> R.string.backup_unavailable;
            };
            binding.backupStatus.setText(message);

        });
    }
    private void choose(boolean restore) {
        model.result.setValue(null);
        binding.backupStatus.setText(null);
        Intent intent = new Intent(restore ? Intent.ACTION_OPEN_DOCUMENT : Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(restore ? "*/*" : "application/octet-stream")
                .putExtra(Intent.EXTRA_LOCAL_ONLY, true);
        if (!restore) intent.putExtra(Intent.EXTRA_TITLE, "flowgym.flowgym");
        try { (restore ? open : create).launch(intent); }
        catch (android.content.ActivityNotFoundException e) { binding.backupStatus.setText(R.string.backup_unavailable); }
    }
    private void selected(int code, Uri uri, boolean restore) {
        if (code != Activity.RESULT_OK || uri == null || !isAdded() || binding == null) return;
        if (restore) {
            passwordDialog = new MaterialAlertDialogBuilder(requireContext())
                    .setMessage(R.string.backup_confirm)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.backup_restore, (d,w) -> password(uri, true)).show();
        } else password(uri, false);
    }
    private void password(Uri uri, boolean restore) {
        android.view.Window activityWindow = requireActivity().getWindow();
        boolean alreadySecure = (activityWindow.getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0;
        activityWindow.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        DialogBackupPasswordBinding fields = DialogBackupPasswordBinding.inflate(getLayoutInflater());
        fields.repeatField.setVisibility(restore ? View.GONE : View.VISIBLE);
        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.backup_password).setMessage(R.string.backup_password_hint)
                .setView(fields.getRoot()).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok, null).create();
        passwordDialog = dialog;
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.setOnCancelListener(d -> {
            if (!restore && binding != null) binding.backupStatus.setText(R.string.backup_cancelled);
        });
        dialog.setOnDismissListener(d -> {
            fields.passwordInput.setText(null);
            fields.repeatInput.setText(null);
            if (!alreadySecure) activityWindow.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
            if (passwordDialog == dialog) passwordDialog = null;
        });
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v -> dialog.cancel());
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            char[] pass = chars(fields.passwordInput.getText());
            char[] repeat = chars(fields.repeatInput.getText());
            boolean valid = !allSpaces(pass) && pass.length >= 12 && pass.length <= 128 && (restore || Arrays.equals(pass, repeat));
            Arrays.fill(repeat, '\0');
            if (!valid) {
                Arrays.fill(pass, '\0');
                fields.passwordField.setError(getString(R.string.backup_password_error));
                return;
            }
            dialog.dismiss();
            model.run(uri, pass, restore);
        });
    }
    private static boolean allSpaces(char[] value) {
        for (char c : value) if (!Character.isWhitespace(c)) return false;
        return true;
    }

    private static char[] chars(android.text.Editable text) {
        if (text == null) return new char[0];
        char[] chars = new char[text.length()];
        text.getChars(0, text.length(), chars, 0);
        return chars;
    }
    @Override public void onDestroyView() {
        if (passwordDialog != null) { passwordDialog.dismiss(); passwordDialog = null; }
        binding = null;
        super.onDestroyView();
    }
}
