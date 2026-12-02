package io.github.thiagojosetj.gym.ui.sharing;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.MaterialColors;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.Executor;

import io.github.thiagojosetj.gym.R;
import io.github.thiagojosetj.gym.data.remote.FlowGymApiClient.ShareLinkRecord;
import io.github.thiagojosetj.gym.databinding.ItemMyShareBinding;
import io.github.thiagojosetj.gym.domain.sharing.ShareKind;
import io.github.thiagojosetj.gym.domain.sharing.ShareLinkParser;
import io.github.thiagojosetj.gym.domain.sharing.ShareLinkStatus;
import io.github.thiagojosetj.gym.ui.common.ListDiffing;
import io.github.thiagojosetj.gym.ui.sharing.MySharesViewModel.ShareRow;

/**
 * Renders published share links with honest status labels and restricts copy/send/revoke actions
 * strictly to active links.
 */
public class MySharesAdapter extends ListAdapter<ShareRow, MySharesAdapter.Holder> {

    public interface Listener {
        void onCopyCode(ShareRow row);

        void onCopyLink(ShareRow row);

        void onSendShare(ShareRow row);

        void onRevokeShare(ShareRow row);
    }

    private static final DiffUtil.ItemCallback<ShareRow> DIFF = new DiffUtil.ItemCallback<>() {
        @Override
        public boolean areItemsTheSame(@NonNull ShareRow a, @NonNull ShareRow b) {
            return Objects.equals(a.record.id, b.record.id);
        }

        @Override
        public boolean areContentsTheSame(@NonNull ShareRow a, @NonNull ShareRow b) {
            return Objects.equals(a.status, b.status)
                    && a.revoking == b.revoking
                    && Objects.equals(a.record.title, b.record.title)
                    && Objects.equals(a.record.code, b.record.code)
                    && Objects.equals(a.record.expiresAt, b.record.expiresAt)
                    && Objects.equals(a.record.revokedAt, b.record.revokedAt)
                    && a.record.includePlannedWeights == b.record.includePlannedWeights
                    && a.record.includeNotes == b.record.includeNotes;
        }
    };

    private final Listener listener;

    public MySharesAdapter(Listener listener, Executor diffExecutor) {
        super(ListDiffing.config(DIFF, diffExecutor));
        this.listener = listener;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemMyShareBinding binding = ItemMyShareBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new Holder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.bind(getItem(position), listener);
    }

    public static final class Holder extends RecyclerView.ViewHolder {

        private final ItemMyShareBinding views;

        Holder(ItemMyShareBinding views) {
            super(views.getRoot());
            this.views = views;
        }

        void bind(ShareRow row, Listener listener) {
            Context context = views.getRoot().getContext();
            ShareLinkRecord record = row.record;

            views.shareItemTitle.setText(record.title);
            bindStatus(context, row.status);

            String kindLabel = context.getString(record.kind == ShareKind.ROUTINE
                    ? R.string.share_import_kind_routine
                    : R.string.share_import_kind_template);
            String formattedCode = ShareLinkParser.formatCodeForDisplay(record.code);
            views.shareItemMeta.setText(context.getString(R.string.my_shares_meta_line, kindLabel, formattedCode));

            String weightsStatus = context.getString(record.includePlannedWeights
                    ? R.string.share_import_weights_included
                    : R.string.share_import_weights_omitted);
            String notesStatus = context.getString(record.includeNotes
                    ? R.string.share_import_notes_included
                    : R.string.share_import_notes_omitted);
            views.shareItemPrivacy.setText(
                    context.getString(R.string.my_shares_privacy_line, weightsStatus, notesStatus));

            views.shareItemDates.setText(formatDates(context, record, row.status));

            boolean active = row.status == ShareLinkStatus.ACTIVE;
            views.shareItemActions.setVisibility(active ? View.VISIBLE : View.GONE);
            if (active) {
                views.buttonCopyCode.setOnClickListener(v -> listener.onCopyCode(row));
                views.buttonCopyLink.setOnClickListener(v -> listener.onCopyLink(row));
                views.buttonSendShare.setOnClickListener(v -> listener.onSendShare(row));
                views.buttonRevokeShare.setEnabled(!row.revoking);
                views.buttonRevokeShare.setOnClickListener(v -> listener.onRevokeShare(row));
            } else {
                views.buttonCopyCode.setOnClickListener(null);
                views.buttonCopyLink.setOnClickListener(null);
                views.buttonSendShare.setOnClickListener(null);
                views.buttonRevokeShare.setOnClickListener(null);
            }
        }

        private void bindStatus(Context context, ShareLinkStatus status) {
            int labelRes;
            int colorAttr;
            if (status == ShareLinkStatus.ACTIVE) {
                labelRes = R.string.my_shares_status_active;
                colorAttr = androidx.appcompat.R.attr.colorPrimary;
            } else if (status == ShareLinkStatus.REVOKED) {
                labelRes = R.string.my_shares_status_revoked;
                colorAttr = androidx.appcompat.R.attr.colorError;
            } else {
                labelRes = R.string.my_shares_status_expired;
                colorAttr = com.google.android.material.R.attr.colorOnSurfaceVariant;
            }
            views.shareItemStatus.setText(context.getString(labelRes));
            views.shareItemStatus.setTextColor(MaterialColors.getColor(views.shareItemStatus, colorAttr));
        }

        private static String formatDates(Context context, ShareLinkRecord record, ShareLinkStatus status) {
            String created = formatDate(record.createdAt);
            if (status == ShareLinkStatus.REVOKED && record.revokedAt != null) {
                return context.getString(
                        R.string.my_shares_revoked_date, created, formatDate(record.revokedAt));
            }
            if (record.expiresAt != null) {
                int res = status == ShareLinkStatus.EXPIRED
                        ? R.string.my_shares_expired_date
                        : R.string.my_shares_expires_date;
                return context.getString(res, created, formatDate(record.expiresAt));
            }
            return context.getString(R.string.my_shares_created_date, created);
        }

        private static String formatDate(Instant instant) {
            DateTimeFormatter fmt = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.getDefault());
            return instant.atZone(ZoneId.systemDefault()).toLocalDate().format(fmt);
        }
    }
}
