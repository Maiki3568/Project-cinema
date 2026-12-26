package com.cinema.ui.admin;

import com.cinema.model.User;
import com.cinema.ui.staff.OrderLookupView;
import javafx.scene.Parent;

/** Admin bookings & payments management view (reuses full OrderLookupView with filter, PDF & refund). */
public class AdminBookingsView {
    private final OrderLookupView delegate;

    public AdminBookingsView(User actor) {
        this.delegate = new OrderLookupView(actor);
    }

    public Parent getRoot() {
        return delegate.getRoot();
    }
}
