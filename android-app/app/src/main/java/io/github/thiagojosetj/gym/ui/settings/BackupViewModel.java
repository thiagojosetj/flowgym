package io.github.thiagojosetj.gym.ui.settings;

import android.net.Uri;
import androidx.lifecycle.*;
import java.util.Arrays;
import io.github.thiagojosetj.gym.data.repository.BackupRepository;

public final class BackupViewModel extends ViewModel {
    private final BackupRepository repository;
    boolean restoring;
    final MutableLiveData<Boolean> busy = new MutableLiveData<>(false);
    final MutableLiveData<BackupRepository.Result> result = new MutableLiveData<>();
    public BackupViewModel(BackupRepository repository) { this.repository = repository; }
    void run(Uri uri, char[] password, boolean restore) {
        if (Boolean.TRUE.equals(busy.getValue())) { Arrays.fill(password, '\0'); return; }
        restoring = restore;
        result.setValue(null);
        busy.setValue(true);
        java.util.function.Consumer<BackupRepository.Result> done = value -> {
            busy.setValue(false);
            result.setValue(value);
        };
        if (restore) repository.restoreFrom(uri, password, done);
        else repository.exportTo(uri, password, done);
    }
}
