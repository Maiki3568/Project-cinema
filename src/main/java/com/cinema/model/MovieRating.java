package com.cinema.model;

/**
 * Vietnamese film age classification (P, K, T13, T16, T18).
 * Replaces legacy incompatible C16/C18/PG-13 ratings.
 */
public enum MovieRating {
    P("P", "Phổ biến mọi lứa tuổi"),
    K("K", "Dưới 13 tuổi cần người bảo hộ"),
    T13("T13", "Khán giả từ 13 tuổi trở lên"),
    T16("T16", "Khán giả từ 16 tuổi trở lên"),
    T18("T18", "Khán giả từ 18 tuổi trở lên");

    private final String code;
    private final String description;

    MovieRating(String code, String description) {
        this.code = code;
        this.description = description;
    }

    public String getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    @Override
    public String toString() {
        return code;
    }

    public static MovieRating fromString(String s) {
        if (s == null || s.isBlank()) return P;
        String norm = s.trim().toUpperCase().replace("-", "").replace("_", "").replace(" ", "");
        return switch (norm) {
            case "P", "G" -> P;
            case "K", "PG" -> K;
            case "T13", "C13", "PG13" -> T13;
            case "T16", "C16" -> T16;
            case "T18", "C18", "R", "NC17" -> T18;
            default -> {
                for (MovieRating r : values()) {
                    if (r.code.equalsIgnoreCase(norm)) yield r;
                }
                yield P;
            }
        };
    }
}
