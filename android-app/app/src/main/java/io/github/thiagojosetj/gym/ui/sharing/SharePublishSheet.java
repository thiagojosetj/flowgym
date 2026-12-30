package io.github.thiagojosetj.gym.ui.sharing;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;

import io.github.thiagojosetj.gym.AppContainer;
import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient.ShareLinkRecord;
import io.github.thiagojosetj.gym.data.repository.ShareRepository;
import io.github.thiagojosetj.gym.data.repository.ShareRepository.ShareException;
import io.github.thiagojosetj.gym.data.repository.ShareRepository.ShareFailure;
import io.github.thiagojosetj.gym.databinding.SheetSharePublishBinding;
import io.github.thiagojosetj.gym.domain.sharing.ShareKind;
import io.github.thiagojosetj.gym.domain.sharing.ShareLinkParser;
import io.github.thiagojosetj.gym.ui.common.ViewModelFactories;

/**
 * Bottom sheet to publish, display QR/code/link, copy/send, and revoke a shared workout template
 * or routine (PRODUCT_SPEC §14 & Q4: weights and notes off by default).
 */
public class SharePublishSheet extends BottomSheetDialogFragment {

    private static final String ARG_KIND = "kind";
    private static final String ARG_SOURCE_ID = "sourceId";
    private static final String ARG_TITLE = "title";

    private SheetSharePublishBinding binding;
    private AppContainer app;
    private ShareKind kind;
    private String sourceId;
    private String itemTitle;
    @Nullable
    private ShareLinkRecord currentShare;
    @Nullable
    private AlertDialog confirmDialog;
    private boolean busy;
    private long shareGeneration;

    public static SharePublishSheet forTemplate(String templateId, String title) {
        return create(ShareKind.WORKOUT_TEMPLATE, templateId, title);
    }

    public static SharePublishSheet forRoutine(String routineId, String title) {
        return create(ShareKind.ROUTINE, routineId, title);
    }

    private static SharePublishSheet create(ShareKind kind, String sourceId, String title) {
        SharePublishSheet sheet = new SharePublishSheet();
        Bundle args = new Bundle();
        args.putString(ARG_KIND, kind.name());
        args.putString(ARG_SOURCE_ID, sourceId);
        args.putString(ARG_TITLE, title);
        sheet.setArguments(args);
        return sheet;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        dialog.getBehavior().setSkipCollapsed(true);
        return dialog;
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = SheetSharePublishBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        app = ViewModelFactories.container(requireParentFragment());
        Bundle args = requireArguments();
        kind = ShareKind.valueOf(args.getString(ARG_KIND, ShareKind.WORKOUT_TEMPLATE.name()));
        sourceId = args.getString(ARG_SOURCE_ID, "");
        itemTitle = args.getString(ARG_TITLE, "");

        binding.shareTitle.setText(getString(R.string.share_publish_title, itemTitle));
        // PRODUCT_SPEC §14 & Q4: planned weights and permanent notes are off by default.
        binding.switchIncludeWeights.setChecked(false);
        binding.switchIncludeNotes.setChecked(false);

        binding.buttonGenerateShare.setOnClickListener(v -> publish());
        binding.buttonCopyCode.setOnClickListener(v -> copyCode());
        binding.buttonCopyLink.setOnClickListener(v -> copyLink());
        binding.buttonSendShare.setOnClickListener(v -> sendViaIntent());
        binding.buttonRevokeShare.setOnClickListener(v -> confirmRevoke());

        loadExistingActiveShare();
    }

    ShareRepository shareRepository() {
        return app.sharing;
    }

    private void loadExistingActiveShare() {
        final long generation = ++shareGeneration;
        shareRepository().listActiveShares(kind, sourceId, items -> {
            if (!isAdded() || binding == null || generation != shareGeneration || busy) {
                return;
            }
            if (!items.isEmpty()) {
                renderShare(items.get(0));
            }
        }, error -> {
            // Silent on initial lookup when offline or unauthenticated; user can still see the sheet
            // and tap "Gerar link e código" to receive the explicit actionable message.
        });
    }

    private void publish() {
        if (busy) {
            return;
        }
        busy = true;
        final long generation = ++shareGeneration;
        setBusy(true);
        clearMessage();
        boolean includeWeights = binding.switchIncludeWeights.isChecked();
        boolean includeNotes = binding.switchIncludeNotes.isChecked();
        if (kind == ShareKind.WORKOUT_TEMPLATE) {
            shareRepository().publishTemplate(sourceId, includeWeights, includeNotes, null,
                    record -> onPublished(generation, record),
                    error -> onError(generation, error));
        } else {
            shareRepository().publishRoutine(sourceId, includeWeights, includeNotes, null,
                    record -> onPublished(generation, record),
                    error -> onError(generation, error));
        }
    }

    private void onPublished(long generation, ShareLinkRecord record) {
        if (!isAdded() || binding == null || generation != shareGeneration) {
            busy = false;
            return;
        }
        busy = false;
        setBusy(false);
        renderShare(record);
    }

    private void onError(long generation, Throwable throwable) {
        if (!isAdded() || binding == null || generation != shareGeneration) {
            busy = false;
            return;
        }
        busy = false;
        setBusy(false);
        showError(mapErrorMessage(throwable));
    }

    private void renderShare(@Nullable ShareLinkRecord record) {
        this.currentShare = record;
        if (record == null) {
            binding.shareActiveContainer.setVisibility(View.GONE);
            binding.shareQrView.setPayload(null, null);
            return;
        }
        String formattedCode = ShareLinkParser.formatCodeForDisplay(record.code);
        binding.shareCodeText.setText(formattedCode);
        binding.shareUrlText.setText(record.shareUrl);
        binding.shareQrView.setPayload(
                record.shareUrl,
                getString(R.string.share_qr_description, record.title));
        binding.shareActiveContainer.setVisibility(View.VISIBLE);
    }

    private void copyCode() {
        if (currentShare == null) {
            return;
        }
        copyToClipboard("flowgym_share_code", ShareLinkParser.formatCodeForDisplay(currentShare.code));
        showInfo(getString(R.string.share_code_copied));
    }

    private void copyLink() {
        if (currentShare == null) {
            return;
        }
        copyToClipboard("flowgym_share_link", currentShare.shareUrl);
        showInfo(getString(R.string.share_link_copied));
    }

    private void copyToClipboard(String label, String value) {
        ClipboardManager cm = (ClipboardManager) requireContext()
                .getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, value));
        }
    }

    private void sendViaIntent() {
        if (currentShare == null) {
            return;
        }
        String formattedCode = ShareLinkParser.formatCodeForDisplay(currentShare.code);
        String body = getString(R.string.share_send_message,
                currentShare.title, currentShare.shareUrl, formattedCode);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, body);
        startActivity(Intent.createChooser(send, getString(R.string.share_send_chooser_title)));
    }

    private void confirmRevoke() {
        if (currentShare == null) {
            return;
        }
        dismissConfirmDialog();
        String code = ShareLinkParser.formatCodeForDisplay(currentShare.code);
        String shareId = currentShare.id;
        confirmDialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.share_revoke_confirm_title)
                .setMessage(getString(R.string.share_revoke_confirm_message, code))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.share_revoke_button, (d, w) -> revoke(shareId))
                .show();
    }

    private void revoke(String shareId) {
        if (busy) {
            return;
        }
        busy = true;
        final long generation = ++shareGeneration;
        setBusy(true);
        clearMessage();
        shareRepository().revokeShare(shareId, () -> {
            if (!isAdded() || binding == null || generation != shareGeneration) {
                busy = false;
                return;
            }
            busy = false;
            setBusy(false);
            renderShare(null);
            showInfo(getString(R.string.share_revoked_feedback));
        }, error -> onError(generation, error));
    }

    private void setBusy(boolean busy) {
        binding.buttonGenerateShare.setEnabled(!busy);
        binding.buttonGenerateShare.setText(busy
                ? R.string.share_generating
                : R.string.share_generate_button);
        binding.buttonRevokeShare.setEnabled(!busy);
    }

    private void clearMessage() {
        binding.shareStatusMessage.setVisibility(View.GONE);
    }

    private void showError(String message) {
        binding.shareStatusMessage.setText(message);
        binding.shareStatusMessage.setTextColor(
                com.google.android.material.color.MaterialColors.getColor(
                        binding.shareStatusMessage, androidx.appcompat.R.attr.colorError));
        binding.shareStatusMessage.setVisibility(View.VISIBLE);
    }

    private void showInfo(String message) {
        binding.shareStatusMessage.setText(message);
        binding.shareStatusMessage.setTextColor(
                com.google.android.material.color.MaterialColors.getColor(
                        binding.shareStatusMessage, androidx.appcompat.R.attr.colorPrimary));
        binding.shareStatusMessage.setVisibility(View.VISIBLE);
    }

    private String mapErrorMessage(Throwable error) {
        return mapErrorMessage(getResources(), error);
    }

    static String mapErrorMessage(android.content.res.Resources resources, Throwable error) {
        if (error instanceof ShareException se) {
            if (se.failure == ShareFailure.AUTH_REQUIRED) {
                return resources.getString(R.string.share_error_auth_required);
            }
            if (se.failure == ShareFailure.OFFLINE) {
                return resources.getString(R.string.share_error_offline);
            }
            if (se.failure == ShareFailure.PAYLOAD_TOO_LARGE) {
                return resources.getString(R.string.share_error_payload_too_large);
            }
            if (se.failure == ShareFailure.ACTIVE_LIMIT_REACHED) {
                return resources.getString(R.string.share_error_active_limit_reached);
            }
            if (se.failure == ShareFailure.RATE_LIMITED) {
                return resources.getString(R.string.share_error_rate_limited);
            }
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
        shareGeneration++;
        busy = false;
        dismissConfirmDialog();
        binding = null;
        super.onDestroyView();
    }
}
