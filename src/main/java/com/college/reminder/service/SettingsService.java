package com.college.reminder.service;

import com.college.reminder.dao.ApplicationSettingsDao;
import com.college.reminder.model.ApplicationSettings;

/**
 * Manages loading and persisting user application and hardware settings.
 */
public class SettingsService {

    private final ApplicationSettingsDao settingsDao;
    private volatile ApplicationSettings cachedSettings;

    public SettingsService(ApplicationSettingsDao settingsDao) {
        this.settingsDao = settingsDao;
    }

    public ApplicationSettings loadForUser(long userId) {
        ApplicationSettings settings = settingsDao.findOrCreateByUserId(userId);
        this.cachedSettings = settings;
        return settings;
    }

    public ApplicationSettings getCurrentSettings(long userId) {
        if (cachedSettings == null || cachedSettings.getUserId() != userId) {
            return loadForUser(userId);
        }
        return cachedSettings;
    }

    public ApplicationSettings save(ApplicationSettings settings) {
        ApplicationSettings saved = settingsDao.save(settings);
        this.cachedSettings = saved;
        return saved;
    }

    public void clearCache() {
        this.cachedSettings = null;
    }
}
