package com.smartfuel.models.kiosk;

public class UserResponse {
    public Account account;

    public boolean active;

    public String firstName;

    public String id;

    public String lastName;

    public String userName;

    public static class Account {
        public String email;

        public String id;

        public String name;
    }
}
