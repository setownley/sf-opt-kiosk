package com.smartfuel.service.security;

import static org.junit.Assert.assertEquals;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import com.smartfuel.service.repository.IConfigurationRepository;
import com.smartfuel.service.sqlite.models.Configuration;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@RunWith(RobolectricTestRunner.class)
public class SecureConfigStoreTest {

    static class FakeConfigRepo implements IConfigurationRepository {
        private final Map<String, String> map = new ConcurrentHashMap<>();

        @Override
        public long[] addAllConfigurations(List<Configuration> paramList) {
            for (Configuration c : paramList) map.put(c.getName(), c.getValue());
            return new long[paramList.size()];
        }

        @Override
        public long addConfiguration(Configuration paramConfiguration) {
            map.put(paramConfiguration.getName(), paramConfiguration.getValue());
            return 1L;
        }

        @Override
        public Configuration getConfigurationByName(String paramString) {
            String v = map.get(paramString);
            return v == null ? null : new Configuration(paramString, v);
        }

        @Override
        public List<Configuration> getConfigurationList() {
            List<Configuration> list = new ArrayList<>();
            for (Map.Entry<String, String> e : map.entrySet()) list.add(new Configuration(e.getKey(), e.getValue()));
            return list;
        }

        @Override
        public long updateConfiguration(Configuration paramConfiguration) {
            map.put(paramConfiguration.getName(), paramConfiguration.getValue());
            return 1L;
        }
    }

    @Test
    public void deleteEncrypted_overwritesBothValues() {
        Context context = ApplicationProvider.getApplicationContext();
        FakeConfigRepo repo = new FakeConfigRepo();

        // Prepopulate encrypted entries
        String prefix = "dmg.token.123";
        repo.addConfiguration(new Configuration(prefix + ".iv", "abc"));
        repo.addConfiguration(new Configuration(prefix + ".ct", "def"));

        SecureConfigStore store = new SecureConfigStore(context, repo);
        store.deleteEncrypted(prefix);

        assertEquals("", repo.getConfigurationByName(prefix + ".iv").getValue());
        assertEquals("", repo.getConfigurationByName(prefix + ".ct").getValue());
    }
}

