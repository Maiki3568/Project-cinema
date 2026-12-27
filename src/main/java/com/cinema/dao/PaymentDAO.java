package com.cinema.dao;

import com.cinema.model.Payment;
import com.cinema.model.PaymentMethod;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public class PaymentDAO extends BaseDAO {
    public List<Payment> findByBookingId(int bookingId) {
        return query("SELECT * FROM payments WHERE booking_id = ? ORDER BY id DESC", this::mapRow, bookingId);
    }

    public int insert(Connection conn, Payment p) throws SQLException {
        int id;
        if (p.getPaymentDate() == null) {
            id = insertAndGetId(conn, """
                    INSERT INTO payments (booking_id, amount, method, transaction_id, cash_received, change_amount, payment_date)
                    VALUES (?, ?, ?, ?, ?, ?, NOW())
                    """,
                    p.getBookingId(), p.getAmount(), p.getMethod().name(),
                    p.getTransactionId(), p.getCashReceived(), p.getChangeAmount());
        } else {
            id = insertAndGetId(conn, """
                    INSERT INTO payments (booking_id, amount, method, transaction_id, cash_received, change_amount, payment_date)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """,
                    p.getBookingId(), p.getAmount(), p.getMethod().name(),
                    p.getTransactionId(), p.getCashReceived(), p.getChangeAmount(), p.getPaymentDate());
        }
        p.setId(id);
        return id;
    }

    private Payment mapRow(ResultSet rs) throws SQLException {
        Payment p = new Payment();
        p.setId(rs.getInt("id"));
        p.setBookingId(rs.getInt("booking_id"));
        p.setAmount(rs.getBigDecimal("amount"));
        p.setMethod(PaymentMethod.fromString(rs.getString("method")));
        p.setTransactionId(rs.getString("transaction_id"));
        p.setCashReceived(rs.getBigDecimal("cash_received"));
        p.setChangeAmount(rs.getBigDecimal("change_amount"));
        p.setPaymentDate(getLocalDateTime(rs, "payment_date"));
        return p;
    }
}
