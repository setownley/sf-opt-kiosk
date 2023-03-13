package com.smartfuel.components;

import android.app.Service;
import com.smartfuel.models.sqlite.IConfigurationDao;
import com.smartfuel.repository.IConfigurationRepository;
import com.smartfuel.repository.OptDatabase;
import com.smartfuel.service.OPTService;
import com.smartfuel.modules.KioskModule;
import com.smartfuel.modules.NetworkModule;
import com.smartfuel.modules.OptModule;
import dagger.Component;
import javax.inject.Singleton;

@Component(dependencies = {}, modules = {KioskModule.class, OptModule.class, NetworkModule.class})
@Singleton
public interface IKioskComponent {
    IConfigurationDao configurationDao();

    IConfigurationRepository configurationRepository();

    void inject(OPTService<Service> paramOPTService);

    OptDatabase optDatabase();

    Service service();
}
