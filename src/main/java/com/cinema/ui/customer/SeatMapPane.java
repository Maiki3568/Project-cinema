package com.cinema.ui.customer;

import com.cinema.model.SeatType;
import com.cinema.model.ShowtimeSeat;
import com.cinema.util.FormatUtil;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * Reusable interactive cinema seat map with curved screen bar, row labels (A..H),
 * seat numbers (1..10), status/type color styling, and legend.
 */
public class SeatMapPane extends VBox {
    private final Consumer<ShowtimeSeat> onToggleSeat;
    private final Label screenBar;
    private final GridPane grid;
    private final Set<Integer> selectedSeatIds;

    public SeatMapPane(Set<Integer> selectedSeatIds, Consumer<ShowtimeSeat> onToggleSeat) {
        this.selectedSeatIds = selectedSeatIds;
        this.onToggleSeat = onToggleSeat;

        setSpacing(14);
        setAlignment(Pos.TOP_CENTER);
        setPadding(new Insets(8));

        screenBar = new Label("MÀN HÌNH");
        screenBar.getStyleClass().add("screen-bar");
        screenBar.setMaxWidth(540);
        screenBar.setPrefWidth(520);

        grid = new GridPane();
        grid.setHgap(7);
        grid.setVgap(7);
        grid.setAlignment(Pos.CENTER);

        getChildren().addAll(screenBar, grid, buildLegend());
    }

    public void render(List<ShowtimeSeat> seats) {
        grid.getChildren().clear();
        if (seats == null || seats.isEmpty()) {
            Label empty = new Label("Suất chiếu này chưa có sơ đồ ghế.");
            empty.getStyleClass().add("muted-text");
            grid.add(empty, 0, 0);
            return;
        }

        // Group by row label preserving alphabetical order
        Map<String, List<ShowtimeSeat>> byRow = new TreeMap<>();
        int maxCol = 0;
        for (ShowtimeSeat ss : seats) {
            String row = (ss.getRowLabel() != null && !ss.getRowLabel().isBlank()) ? ss.getRowLabel() : "?";
            byRow.computeIfAbsent(row, k -> new ArrayList<>()).add(ss);
            if (ss.getSeatNumber() > maxCol) maxCol = ss.getSeatNumber();
        }

        // Column header numbers
        for (int c = 1; c <= maxCol; c++) {
            Label colLbl = new Label(String.valueOf(c));
            colLbl.getStyleClass().add("muted-text");
            colLbl.setMinWidth(44);
            colLbl.setAlignment(Pos.CENTER);
            grid.add(colLbl, c, 0);
        }

        int rowIdx = 1;
        for (Map.Entry<String, List<ShowtimeSeat>> entry : byRow.entrySet()) {
            String rowLabel = entry.getKey();
            Label leftLbl = new Label(rowLabel);
            leftLbl.setStyle("-fx-font-weight: 800; -fx-font-size: 13px;");
            leftLbl.setMinWidth(24);
            leftLbl.setAlignment(Pos.CENTER);
            grid.add(leftLbl, 0, rowIdx);

            for (ShowtimeSeat ss : entry.getValue()) {
                Button btn = new Button(ss.getSeatLabel());
                btn.setId("seat-" + ss.getSeatLabel());
                btn.getStyleClass().add("seat-btn");
                applySeatStyle(btn, ss);

                String tip = String.format("Ghế %s • %s • %s • Phụ thu: %s",
                        ss.getSeatLabel(),
                        ss.getSeatType().getLabel(),
                        ss.getStatus().getLabel(),
                        FormatUtil.money(ss.getPriceModifier()));
                btn.setTooltip(new Tooltip(tip));

                if (!ss.isSelectable()) {
                    btn.setDisable(true);
                } else {
                    btn.setOnAction(e -> {
                        if (onToggleSeat != null) onToggleSeat.accept(ss);
                        applySeatStyle(btn, ss);
                    });
                }

                grid.add(btn, ss.getSeatNumber(), rowIdx);
            }

            Label rightLbl = new Label(rowLabel);
            rightLbl.setStyle("-fx-font-weight: 800; -fx-font-size: 13px;");
            rightLbl.setMinWidth(24);
            rightLbl.setAlignment(Pos.CENTER);
            grid.add(rightLbl, maxCol + 1, rowIdx);

            rowIdx++;
        }
    }

    private void applySeatStyle(Button btn, ShowtimeSeat ss) {
        btn.getStyleClass().removeAll("seat-available", "seat-vip", "seat-selected", "seat-booked", "seat-reserved", "seat-broken");
        if (ss.isBroken() || ss.getStatus() == ShowtimeSeat.Status.UNDER_REPAIR) {
            btn.getStyleClass().add("seat-broken");
            btn.setText("✕");
        } else if (ss.getStatus() == ShowtimeSeat.Status.BOOKED) {
            btn.getStyleClass().add("seat-booked");
        } else if (ss.getStatus() == ShowtimeSeat.Status.RESERVED) {
            btn.getStyleClass().add("seat-reserved");
        } else if (selectedSeatIds.contains(ss.getSeatId())) {
            btn.getStyleClass().add("seat-selected");
        } else if (ss.getSeatType() == SeatType.VIP) {
            btn.getStyleClass().add("seat-vip");
        } else {
            btn.getStyleClass().add("seat-available");
        }
    }

    private javafx.scene.layout.FlowPane buildLegend() {
        Map<String, String> items = new LinkedHashMap<>();
        items.put("seat-available", "Trống (Thường)");
        items.put("seat-vip", "VIP (+25.000 ₫)");
        items.put("seat-selected", "Đang chọn");
        items.put("seat-reserved", "Đang giữ");
        items.put("seat-booked", "Đã bán");
        items.put("seat-broken", "Hỏng / Bảo trì");

        javafx.scene.layout.FlowPane legend = new javafx.scene.layout.FlowPane(16, 8);
        legend.setAlignment(Pos.CENTER);
        legend.setPadding(new Insets(10, 8, 2, 8));
        items.forEach((cls, text) -> {
            javafx.scene.layout.Region box = new javafx.scene.layout.Region();
            box.getStyleClass().addAll("seat-legend-swatch", cls);
            Label lbl = new Label(text);
            lbl.getStyleClass().add("muted-text");
            HBox pair = new HBox(6, box, lbl);
            pair.setAlignment(Pos.CENTER_LEFT);
            legend.getChildren().add(pair);
        });
        return legend;
    }
}
