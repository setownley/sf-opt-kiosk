package com.smartfuel.repository;

import com.smartfuel.models.sqlite.Configuration;
import com.smartfuel.models.sqlite.IConfigurationDao;
import java.util.List;
import javax.inject.Inject;

public class ConfigurationDataSource implements IConfigurationRepository {
    private IConfigurationDao IConfigurationDao;

    @Inject
    public ConfigurationDataSource(IConfigurationDao paramIConfigurationDao) {
        this.IConfigurationDao = paramIConfigurationDao;
    }

    public long[] addAllConfigurations(List<Configuration> paramList) {
        return this.IConfigurationDao.addAllConfigurations(paramList);
    }

    public long addConfiguration(Configuration paramConfiguration) {
        return this.IConfigurationDao.addConfiguration(paramConfiguration);
    }

    public Configuration getConfigurationByName(String paramString) {
        return this.IConfigurationDao.getConfigurationByName(paramString);
    }

    public List<Configuration> getConfigurationList() {
        return this.IConfigurationDao.getConfigurationList();
    }

    public long updateConfiguration(Configuration paramConfiguration) {
        return this.IConfigurationDao.updateConfiguration(paramConfiguration);
    }
}
