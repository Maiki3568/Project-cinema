package com.cinema.security;

import com.cinema.dao.UserDAO;
import com.cinema.model.Booking;
import com.cinema.model.User;
import com.cinema.model.UserRole;
import com.cinema.util.AuthorizationException;

import java.util.EnumSet;
import java.util.Set;

/** Central service-layer authorization checks. Never rely solely on hiding UI buttons. */
public final class AuthorizationService {
    private static final UserDAO USER_DAO = new UserDAO();

    private AuthorizationService() {}

    public static User requireLoggedIn(User actor) {
        if (actor == null) {
            throw new AuthorizationException("Vui lòng đăng nhập để thực hiện thao tác này.");
        }
        User fresh = USER_DAO.findById(actor.getId());
        if (fresh == null || !fresh.isActive()) {
            actor.setActive(false);
            throw new AuthorizationException("Tài khoản đã bị khóa.");
        }
        actor.setRole(fresh.getRole());
        actor.setActive(fresh.isActive());
        actor.setStaffId(fresh.getStaffId());
        actor.setStaffCinemaId(fresh.getStaffCinemaId());
        actor.setStaffCinemaName(fresh.getStaffCinemaName());
        return actor;
    }

    public static void requireRole(User actor, UserRole... allowed) {
        requireLoggedIn(actor);
        Set<UserRole> set = EnumSet.noneOf(UserRole.class);
        for (UserRole r : allowed) set.add(r);
        if (!set.contains(actor.getRole())) {
            throw new AuthorizationException("Bạn không có quyền thực hiện thao tác này.");
        }
    }

    public static void requireAdmin(User actor) {
        requireRole(actor, UserRole.ADMIN);
    }

    public static void requireStaffOrAdmin(User actor) {
        requireRole(actor, UserRole.STAFF, UserRole.ADMIN);
    }

    public static void requireBookingAccess(User actor, Booking booking) {
        requireLoggedIn(actor);
        if (booking == null) {
            throw new AuthorizationException("Không tìm thấy đơn đặt vé.");
        }
        if (actor.getRole() == UserRole.ADMIN || actor.getRole() == UserRole.STAFF) {
            return;
        }
        if (booking.getUserId() == null || booking.getUserId() != actor.getId()) {
            throw new AuthorizationException("Bạn không có quyền truy cập đơn đặt vé của người khác.");
        }
    }
}
