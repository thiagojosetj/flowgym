package io.github.thiagojosetj.gym.data.local.row;

import androidx.annotation.Nullable;

/** Lightweight template name projection for routine slot labels and reminders. */
public class TemplateNameRow {
    public String id;
    public String name;
    @Nullable
    public Long archivedAt;
    @Nullable
    public Long deletedAt;
}
