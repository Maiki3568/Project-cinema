package com.cinema.service;

import com.cinema.dao.UserDAO;
import com.cinema.model.User;
import com.cinema.model.UserRole;
import com.cinema.security.AuthorizationService;
import com.cinema.security.PasswordUtil;
import com.cinema.util.ValidationException;

import java.util.regex.Pattern;

public class AuthService {
    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-zA-Z0-9_.]{5,50}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private final UserDAO userDAO = new UserDAO();

    public User login(String username, String password) {
        if (username == null || username.isBlank()) {
            throw new ValidationException("Vui lòng nhập tên đăng nhập.");
        }
        if (password == null || password.isEmpty()) {
            throw new ValidationException("Vui lòng nhập mật khẩu.");
        }
        User user = userDAO.findByUsername(username.trim());
        if (user == null || user.getPasswordHash() == null) {
            throw new ValidationException("Tên đăng nhập hoặc mật khẩu không đúng.");
        }
        if (!user.isActive()) {
            throw new ValidationException("Tài khoản của bạn đã bị khóa. Vui lòng liên hệ quản trị viên.");
        }
        if (!PasswordUtil.verify(password, user.getPasswordHash())) {
            throw new ValidationException("Tên đăng nhập hoặc mật khẩu không đúng.");
        }
        user.setPasswordHash(null);
        return user;
    }

    public static String validateUsername(String username) {
        String u = username == null ? "" : username.trim();
        if (!USERNAME_PATTERN.matcher(u).matches()) {
            throw new ValidationException("Tên đăng nhập phải từ 5–50 ký tự, chỉ gồm chữ cái, số, dấu chấm hoặc gạch dưới.");
        }
        return u;
    }

    public static String validateEmail(String email) {
        String e = email == null ? "" : email.trim().toLowerCase();
        if (!EMAIL_PATTERN.matcher(e).matches()) {
            throw new ValidationException("Email không hợp lệ.");
        }
        return e;
    }

    public static String validatePassword(String password) {
        String pw = password == null ? "" : password;
        if (pw.length() < 8 || pw.length() > 100) {
            throw new ValidationException("Mật khẩu phải từ 8 đến 100 ký tự.");
        }
        return pw;
    }

    public User register(String username, String email, String password, String confirmPassword,
                         String fullName, String phone) {
        String u = validateUsername(username);
        String e = validateEmail(email);
        String pw = validatePassword(password);

        if (confirmPassword != null && !pw.equals(confirmPassword)) {
            throw new ValidationException("Mật khẩu xác nhận không khớp.");
        }
        if (userDAO.findByUsername(u) != null) {
            throw new ValidationException("Tên đăng nhập đã tồn tại.");
        }
        if (userDAO.findByEmail(e) != null) {
            throw new ValidationException("Email này đã được đăng ký.");
        }

        User user = new User();
        user.setUsername(u);
        user.setEmail(e);
        user.setPasswordHash(PasswordUtil.hash(pw));
        user.setFullName(fullName != null && !fullName.isBlank() ? fullName.trim() : u);
        user.setPhone(phone != null && !phone.isBlank() ? phone.trim() : null);
        user.setRole(UserRole.CUSTOMER);
        user.setActive(true);
        userDAO.insert(user);
        user.setPasswordHash(null);
        return user;
    }

    public User updateProfile(User actor, String fullName, String email, String phone) {
        AuthorizationService.requireLoggedIn(actor);
        String e = email == null ? "" : email.trim().toLowerCase();
        if (!EMAIL_PATTERN.matcher(e).matches()) {
            throw new ValidationException("Email không hợp lệ.");
        }
        User existing = userDAO.findByEmail(e);
        if (existing != null && existing.getId() != actor.getId()) {
            throw new ValidationException("Email này đã được tài khoản khác sử dụng.");
        }
        User fresh = userDAO.findById(actor.getId());
        if (fresh == null) throw new ValidationException("Không tìm thấy tài khoản.");
        fresh.setFullName(fullName != null && !fullName.isBlank() ? fullName.trim() : fresh.getUsername());
        fresh.setEmail(e);
        fresh.setPhone(phone != null && !phone.isBlank() ? phone.trim() : null);
        userDAO.updateProfile(fresh);
        fresh.setPasswordHash(null);
        return fresh;
    }

    public void changePassword(User actor, String currentPassword, String newPassword, String confirmPassword) {
        AuthorizationService.requireLoggedIn(actor);
        if (newPassword == null || newPassword.length() < 8 || newPassword.length() > 100) {
            throw new ValidationException("Mật khẩu mới phải từ 8 đến 100 ký tự.");
        }
        if (!newPassword.equals(confirmPassword)) {
            throw new ValidationException("Mật khẩu xác nhận không khớp.");
        }
        User fresh = userDAO.findById(actor.getId());
        if (fresh == null || !PasswordUtil.verify(currentPassword, fresh.getPasswordHash())) {
            throw new ValidationException("Mật khẩu hiện tại không đúng.");
        }
        userDAO.updatePassword(actor.getId(), PasswordUtil.hash(newPassword));
    }

    public static boolean isValidEmail(String email) {
        return email != null && EMAIL_PATTERN.matcher(email.trim()).matches();
    }
}
