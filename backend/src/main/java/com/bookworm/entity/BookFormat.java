package com.bookworm.entity;

import java.util.Locale;
import java.util.Optional;

/**
 * Book format. The database stores the human readable label
 * ('Paperback', 'Hardcover', 'eBook') - see {@link BookFormatConverter}.
 */
public enum BookFormat {
    PAPERBACK("Paperback"),
    HARDCOVER("Hardcover"),
    EBOOK("eBook");

    private final String label;

    BookFormat(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** Lenient parse: ignores case, spaces, hyphens and underscores ("Hard Cover", "E_BOOK", "ebook"). */
    public static Optional<BookFormat> parse(String value) {
        if (value == null) {
            return Optional.empty();
        }
        String normalized = value.replaceAll("[^A-Za-z]", "").toLowerCase(Locale.ROOT);
        for (BookFormat format : values()) {
            if (format.label.toLowerCase(Locale.ROOT).equals(normalized)) {
                return Optional.of(format);
            }
        }
        return Optional.empty();
    }
}
