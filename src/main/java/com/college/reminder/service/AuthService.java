package com.college.reminder.service;

import com.college.reminder.dao.UserDao;
import com.college.reminder.model.User;
import com.college.reminder.util.PasswordUtil;
import com.college.reminder.util.ValidationUtil;

import java.util.Optional;

/**
 * Handles user registration, secure BCrypt authentication, and active session state.
 */
public class AuthService {

    private final UserDao userDao;
    private User currentUser;

    public AuthService(UserDao userDao) {
        this.userDao = userDao;
    }

    public User login(String username, String password) {
        ValidationUtil.validateLogin(username, password);
        Optional<User> opt = userDao.findByUsername(username.trim());
        if (opt.isEmpty()) {
            throw new IllegalArgumentException("Invalid username or password.");
        }
        User user = opt.get();
        if (!PasswordUtil.verifyPassword(password, user.getPasswordHash())) {
            throw new IllegalArgumentException("Invalid username or password.");
        }
        this.currentUser = user;
        return user;
    }

    public User register(String username, String fullName, String email, String password) {
        ValidationUtil.validateRegistration(username, fullName, email, password);
        String cleanUsername = username.trim();
        if (userDao.existsByUsername(cleanUsername)) {
            throw new IllegalArgumentException("Username '" + cleanUsername + "' is already taken.");
        }
        User user = new User();
        user.setUsername(cleanUsername);
        user.setFullName(fullName.trim());
        user.setEmail(email != null ? email.trim() : "");
        user.setPasswordHash(PasswordUtil.hashPassword(password));
        User created = userDao.createUser(user);
        this.currentUser = created;
        return created;
    }

    public void logout() {
        this.currentUser = null;
    }

    public User getCurrentUser() {
        return currentUser;
    }

    public boolean isLoggedIn() {
        return currentUser != null;
    }
}
