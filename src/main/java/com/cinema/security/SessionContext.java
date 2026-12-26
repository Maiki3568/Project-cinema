package com.cinema.security;

import com.cinema.model.User;
import com.cinema.model.UserRole;

/** Holds the currently authenticated desktop user. */
public final class SessionContext {
    private static volatile User currentUser;

    private SessionContext() {}

    public static User getCurrentUser() {
        return currentUser;
    }

    public static void setCurrentUser(User user) {
        currentUser = user;
    }

    public static void clear() {
        currentUser = null;
    }

    public static boolean isLoggedIn() {
        return currentUser != null;
    }

    public static boolean hasRole(UserRole role) {
        return currentUser != null && currentUser.getRole() == role;
    }
}
