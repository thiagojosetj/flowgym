package io.github.thiagojosetj.gym.ui.settings;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.List;
import java.util.function.Consumer;

import io.github.thiagojosetj.gym.core.Event;
import io.github.thiagojosetj.gym.data.local.entity.SyncConflictEntity;
import io.github.thiagojosetj.gym.data.repository.AccountRepository;
import io.github.thiagojosetj.gym.data.repository.AccountRepository.AccountUiState;
import io.github.thiagojosetj.gym.data.repository.AccountRepository.MergeChoice;
import io.github.thiagojosetj.gym.data.repository.ExportRepository;
import io.github.thiagojosetj.gym.data.repository.SettingsRepository;
import io.github.thiagojosetj.gym.data.sync.SyncEngine;
import io.github.thiagojosetj.gym.domain.export.BackupImportReport;
import io.github.thiagojosetj.gym.domain.export.UserDataExport;
import io.github.thiagojosetj.gym.domain.model.WeightUnit;
import io.github.thiagojosetj.gym.domain.settings.AppSettings;
import io.github.thiagojosetj.gym.service.RoutineReminderScheduler;

/** Account-level settings. Writes go straight to the repository; the screen re-renders from LiveData. */
public final class SettingsViewModel extends ViewModel {

    private final SettingsRepository repository;
    @Nullable
    private final RoutineReminderScheduler routineReminders;
    @Nullable
    private final AccountRepository accountRepository;
    @Nullable
    private final ExportRepository exportRepository;
    private final LiveData<AppSettings> settings;
    private final MutableLiveData<Event<String>> feedback = new MutableLiveData<>();

    public SettingsViewModel(SettingsRepository repository) {
        this(repository, null, null, null);
    }

    public SettingsViewModel(SettingsRepository repository,
                             @Nullable RoutineReminderScheduler routineReminders) {
        this(repository, routineReminders, null, null);
    }

    public SettingsViewModel(SettingsRepository repository,
                             @Nullable RoutineReminderScheduler routineReminders,
                             @Nullable AccountRepository accountRepository) {
        this(repository, routineReminders, accountRepository, null);
    }

    public SettingsViewModel(SettingsRepository repository,
                             @Nullable RoutineReminderScheduler routineReminders,
                             @Nullable AccountRepository accountRepository,
                             @Nullable ExportRepository exportRepository) {
        this.repository = repository;
        this.routineReminders = routineReminders;
        this.accountRepository = accountRepository;
        this.exportRepository = exportRepository;
        this.settings = repository.observeSettings();
    }

    public LiveData<AppSettings> settings() {
        return settings;
    }

    @Nullable
    public LiveData<AccountUiState> accountState() {
        return accountRepository == null ? null : accountRepository.observeState();
    }

    public LiveData<Event<String>> feedback() {
        return feedback;
    }

    public void setDefaultRestSeconds(int seconds) {
        repository.setDefaultRestSeconds(seconds);
    }

    public void setRestSoundEnabled(boolean enabled) {
        repository.setRestSoundEnabled(enabled);
    }

    public void setRestVibrationEnabled(boolean enabled) {
        repository.setRestVibrationEnabled(enabled);
    }

    public void setWeightUnit(WeightUnit unit) {
        repository.setWeightUnit(unit);
    }

    public void setPrefillFromPrevious(boolean enabled) {
        repository.setPrefillFromPrevious(enabled);
    }

    public void setPostSetAdvanceFocus(boolean enabled) {
        repository.setPostSetAdvanceFocus(enabled);
    }

    public void setRoutineRemindersEnabled(boolean enabled) {
        repository.setRoutineRemindersEnabled(enabled);
        if (routineReminders != null) {
            routineReminders.refreshAsync();
        }
    }

    public void hasLocalData(Consumer<Boolean> onResult) {
        if (accountRepository == null) {
            onResult.accept(false);
            return;
        }
        accountRepository.hasLocalData(onResult,
                err -> feedback.setValue(new Event<>(messageOf(err))));
    }

    public void register(@Nullable String serverUrl, String email, String password,
                         @Nullable String displayName, String successMessage) {
        if (accountRepository == null) {
            return;
        }
        accountRepository.register(serverUrl, email, password, displayName,
                result -> feedback.setValue(new Event<>(formatSyncFeedback(successMessage, result))),
                err -> feedback.setValue(new Event<>(messageOf(err))));
    }

    public void login(@Nullable String serverUrl, String email, String password,
                      MergeChoice mergeChoice, String successMessage) {
        if (accountRepository == null) {
            return;
        }
        accountRepository.login(serverUrl, email, password, mergeChoice,
                result -> feedback.setValue(new Event<>(formatSyncFeedback(successMessage, result))),
                err -> feedback.setValue(new Event<>(messageOf(err))));
    }

    public void loginWithGoogle(@Nullable String serverUrl, String idToken,
                                MergeChoice mergeChoice, String successMessage) {
        if (accountRepository == null) {
            return;
        }
        accountRepository.loginWithGoogle(serverUrl, idToken, mergeChoice,
                result -> feedback.setValue(new Event<>(formatSyncFeedback(successMessage, result))),
                err -> feedback.setValue(new Event<>(messageOf(err))));
    }

    public void syncNow(String successMessage, String authExpiredMessage) {
        if (accountRepository == null) {
            return;
        }
        accountRepository.syncNow(
                result -> {
                    if (result.outcome == SyncEngine.Outcome.AUTH_EXPIRED) {
                        feedback.setValue(new Event<>(authExpiredMessage));
                    } else if (result.outcome == SyncEngine.Outcome.SUCCESS) {
                        feedback.setValue(new Event<>(successMessage));
                    } else if (result.message != null) {
                        feedback.setValue(new Event<>(result.message));
                    }
                },
                err -> feedback.setValue(new Event<>(messageOf(err))));
    }

    public void logout(boolean keepLocalCopy, String successMessage) {
        if (accountRepository == null) {
            return;
        }
        accountRepository.logout(keepLocalCopy,
                () -> feedback.setValue(new Event<>(successMessage)),
                err -> feedback.setValue(new Event<>(messageOf(err))));
    }

    public void loadUnresolvedConflicts(Consumer<List<SyncConflictEntity>> onResult) {
        if (accountRepository == null) {
            return;
        }
        accountRepository.loadUnresolvedConflicts(onResult,
                err -> feedback.setValue(new Event<>(messageOf(err))));
    }

    public void resolveConflict(String conflictId, Runnable onDone) {
        if (accountRepository == null) {
            return;
        }
        accountRepository.resolveConflict(conflictId, onDone,
                err -> feedback.setValue(new Event<>(messageOf(err))));
    }

    public String suggestedJsonFilename() {
        return exportRepository == null ? "flowgym-backup.json" : exportRepository.suggestedJsonFilename();
    }

    public String suggestedCsvFilename() {
        return exportRepository == null ? "flowgym-historico.csv" : exportRepository.suggestedCsvFilename();
    }

    public String suggestedBodyCsvFilename() {
        return exportRepository == null ? "flowgym-medidas.csv" : exportRepository.suggestedBodyCsvFilename();
    }

    public void exportJson(
            ExportRepository.OutputStreamOpener opener,
            java.util.function.Function<UserDataExport.Summary, String> successFormatter,
            String errorMessage) {
        if (exportRepository == null) {
            return;
        }
        exportRepository.exportJson(
                opener,
                summary -> feedback.setValue(new Event<>(successFormatter.apply(summary))),
                err -> feedback.setValue(new Event<>(errorMessage)));
    }

    public void exportCsv(
            ExportRepository.OutputStreamOpener opener,
            java.util.function.Function<UserDataExport.Summary, String> successFormatter,
            String errorMessage) {
        if (exportRepository == null) {
            return;
        }
        exportRepository.exportCsv(
                opener,
                summary -> feedback.setValue(new Event<>(successFormatter.apply(summary))),
                err -> feedback.setValue(new Event<>(errorMessage)));
    }

    public void exportBodyMeasurementsCsv(
            ExportRepository.OutputStreamOpener opener,
            java.util.function.Function<UserDataExport.Summary, String> successFormatter,
            String errorMessage) {
        if (exportRepository == null) {
            return;
        }
        exportRepository.exportBodyMeasurementsCsv(
                opener,
                summary -> feedback.setValue(new Event<>(successFormatter.apply(summary))),
                err -> feedback.setValue(new Event<>(errorMessage)));
    }

    public void inspectJsonBackup(
            ExportRepository.InputStreamOpener opener,
            Consumer<UserDataExport> onReady,
            Consumer<Throwable> onError) {
        if (exportRepository == null) {
            return;
        }
        exportRepository.inspectJsonBackup(opener, onReady, onError);
    }

    public void importJsonBackup(
            UserDataExport backup,
            java.util.function.Function<BackupImportReport, String> successFormatter,
            String errorMessage) {
        if (exportRepository == null) {
            return;
        }
        exportRepository.importJsonBackup(
                backup,
                report -> feedback.setValue(new Event<>(successFormatter.apply(report))),
                err -> feedback.setValue(new Event<>(errorMessage)));
    }

    private static String formatSyncFeedback(String prefix, SyncEngine.SyncResult result) {
        if (result.outcome == SyncEngine.Outcome.SUCCESS) {
            return prefix;
        }
        return result.message == null ? prefix : prefix + " (" + result.message + ")";
    }

    private static String messageOf(Throwable error) {
        return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
    }
}
