package com.smartfuel.models.sqlite;

import java.util.List;

public interface IConfigurationDao {
    long[] addAllConfigurations(List<Configuration> paramList);

    long addConfiguration(Configuration paramConfiguration);

    Configuration getConfigurationByName(String paramString);

    List<Configuration> getConfigurationList();

    long updateConfiguration(Configuration paramConfiguration);
}