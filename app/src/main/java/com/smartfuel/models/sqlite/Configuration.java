package com.smartfuel.models.sqlite;

public class Configuration {
    private String name;

    private String value;

    public Configuration(String paramString1, String paramString2) {
        setName(paramString1);
        setValue(paramString2);
    }

    public String getName() {
        return this.name;
    }

    public String getValue() {
        return this.value;
    }

    public void setName(String paramString) {
        this.name = paramString;
    }

    public void setValue(String paramString) {
        this.value = paramString;
    }
}