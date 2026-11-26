package com.bookworm.repository;

import com.bookworm.entity.Book;
import com.bookworm.entity.BookFormat;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

/** Building blocks for the dynamic filtering/searching done by GET /api/books. */
public final class BookSpecifications {

    private BookSpecifications() {
    }

    /**
     * Combines every non-null criterion with AND. A blank search text is ignored.
     *
     * @param q free text, matched (case-insensitively) against title, author name, description,
     *          category and sub tags
     */
    public static Specification<Book> matching(String q, String category, BookFormat format, String language,
                                               BigDecimal minPrice, BigDecimal maxPrice) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (q != null && !q.isBlank()) {
                String pattern = "%" + escapeLike(q.trim().toLowerCase(Locale.ROOT)) + "%";
                Join<Object, Object> author = root.join("author", JoinType.LEFT);
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern, '\\'),
                        cb.like(cb.lower(author.get("name")), pattern, '\\'),
                        cb.like(cb.lower(root.get("description")), pattern, '\\'),
                        cb.like(cb.lower(root.get("category")), pattern, '\\'),
                        cb.like(cb.lower(root.get("subTags")), pattern, '\\')));
            }
            if (category != null && !category.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("category")), category.trim().toLowerCase(Locale.ROOT)));
            }
            if (format != null) {
                predicates.add(cb.equal(root.get("format"), format));
            }
            if (language != null && !language.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("language")), language.trim().toLowerCase(Locale.ROOT)));
            }
            if (minPrice != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("price"), minPrice));
            }
            if (maxPrice != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("price"), maxPrice));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    /** Books flagged is_recommended / is_bestseller / is_new_launch (attribute: recommended, bestseller, newLaunch). */
    public static Specification<Book> flagged(String attribute) {
        return (root, query, cb) -> cb.isTrue(root.get(attribute));
    }

    /** Books in the same category or by the same author, excluding the book itself. */
    public static Specification<Book> relatedTo(Book book) {
        return (root, query, cb) -> {
            Predicate sameCategory = cb.equal(root.get("category"), book.getCategory());
            Predicate related = book.getAuthor() == null
                    ? sameCategory
                    : cb.or(sameCategory, cb.equal(root.get("author").get("id"), book.getAuthor().getId()));
            return cb.and(cb.notEqual(root.get("id"), book.getId()), related);
        };
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
