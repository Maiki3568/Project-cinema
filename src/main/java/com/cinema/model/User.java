package com.cinema.model;

import java.time.LocalDateTime;

public class User {
    private int id;
    private String username;
    private String email;
    private String passwordHash;
    private String fullName;
    private String phone;
    private UserRole role = UserRole.CUSTOMER;
    private boolean active = true;
    private LocalDateTime createdAt;
    private Integer staffId;
    private Integer staffCinemaId;
    private String staffCinemaName;

    public User() {}

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public UserRole getRole() { return role; }
    public void setRole(UserRole role) { this.role = role; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public Integer getStaffId() { return staffId; }
    public void setStaffId(Integer staffId) { this.staffId = staffId; }

    public Integer getStaffCinemaId() { return staffCinemaId; }
    public void setStaffCinemaId(Integer staffCinemaId) { this.staffCinemaId = staffCinemaId; }

    public String getStaffCinemaName() { return staffCinemaName; }
    public void setStaffCinemaName(String staffCinemaName) { this.staffCinemaName = staffCinemaName; }

    public String getDisplayName() {
        return (fullName != null && !fullName.isBlank()) ? fullName : username;
    }

    @Override
    public String toString() {
        return getDisplayName() + " (" + username + ")";
    }
}
