package com.cinema.service;

import com.cinema.dao.ReportDAO;
import com.cinema.model.User;
import com.cinema.security.AuthorizationService;

import java.time.LocalDate;
import java.util.List;

public class ReportService {
    private final ReportDAO reportDAO = new ReportDAO();

    public ReportDAO.DashboardSummary getDashboardSummary(User actor, LocalDate from, LocalDate to) {
        AuthorizationService.requireAdmin(actor);
        return reportDAO.getDashboardSummary(from, to);
    }

    public List<ReportDAO.DailyRevenue> getDailyRevenue(User actor, LocalDate from, LocalDate to) {
        AuthorizationService.requireAdmin(actor);
        return reportDAO.getDailyRevenue(from, to);
    }

    public List<ReportDAO.TopMovie> getTopMovies(User actor, LocalDate from, LocalDate to, int limit) {
        AuthorizationService.requireAdmin(actor);
        return reportDAO.getTopMovies(from, to, limit);
    }

    public List<ReportDAO.RevenueRow> getRevenueByDate(User actor, LocalDate from, LocalDate to) {
        AuthorizationService.requireAdmin(actor);
        return reportDAO.getRevenueByDate(from, to);
    }

    public List<ReportDAO.RevenueRow> getRevenueByMovie(User actor, LocalDate from, LocalDate to) {
        AuthorizationService.requireAdmin(actor);
        return reportDAO.getRevenueByMovie(from, to);
    }

    public List<ReportDAO.RevenueRow> getRevenueByCinema(User actor, LocalDate from, LocalDate to) {
        AuthorizationService.requireAdmin(actor);
        return reportDAO.getRevenueByCinema(from, to);
    }
}
