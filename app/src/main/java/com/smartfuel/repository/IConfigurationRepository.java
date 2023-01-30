package com.smartfuel.repository;

import com.smartfuel.models.sqlite.Configuration;
import java.util.List;

public interface IConfigurationRepository {
    long[] addAllConfigurations(List<Configuration> paramList);

    long addConfiguration(Configuration paramConfiguration);

    Configuration getConfigurationByName(String paramString);

    List<Configuration> getConfigurationList();

    long updateConfiguration(Configuration paramConfiguration);
}
