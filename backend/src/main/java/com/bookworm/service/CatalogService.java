package com.bookworm.service;

import com.bookworm.dto.BookDto.AuthorResponse;
import com.bookworm.dto.BookDto.BookResponse;
import com.bookworm.dto.PageResponse;
import com.bookworm.entity.Book;
import com.bookworm.entity.BookFormat;
import com.bookworm.exception.ApiException;
import com.bookworm.repository.AuthorRepository;
import com.bookworm.repository.BookRepository;
import com.bookworm.repository.BookSpecifications;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CatalogService {

    public static final int MAX_PAGE_SIZE = 100;

    private final BookRepository books;
    private final AuthorRepository authors;

    public CatalogService(BookRepository books, AuthorRepository authors) {
        this.books = books;
        this.authors = authors;
    }

    /**
     * Dynamic search/filter. Every parameter is optional; supplied ones are ANDed.
     *
     * @param sortBy relevance (default: best selling, then best rated), price_asc, price_desc or rating
     */
    public PageResponse<BookResponse> search(String q, String category, String format, String language,
                                             BigDecimal minPrice, BigDecimal maxPrice, String sortBy, int page,
                                             int size) {
        BookFormat bookFormat = null;
        if (format != null && !format.isBlank()) {
            bookFormat = BookFormat.parse(format)
                    .orElseThrow(() -> ApiException.badRequest("INVALID_FORMAT",
                            "format must be one of Paperback, Hardcover, eBook"));
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw ApiException.badRequest("INVALID_PRICE_RANGE", "minPrice must not be greater than maxPrice");
        }
        Specification<Book> spec = BookSpecifications.matching(q, category, bookFormat, language, minPrice, maxPrice);
        return PageResponse.of(books.findAll(spec, pageable(page, size, sort(sortBy))), BookResponse::from);
    }

    public PageResponse<BookResponse> recommended(int page, int size) {
        Sort sort = Sort.by(Sort.Order.desc("rating").nullsLast(), Sort.Order.asc("id"));
        return PageResponse.of(books.findAll(BookSpecifications.flagged("recommended"), pageable(page, size, sort)),
                BookResponse::from);
    }

    public PageResponse<BookResponse> bestsellers(int page, int size) {
        Sort sort = Sort.by(Sort.Order.desc("copiesSold").nullsLast(), Sort.Order.asc("id"));
        return PageResponse.of(books.findAll(BookSpecifications.flagged("bestseller"), pageable(page, size, sort)),
                BookResponse::from);
    }

    public PageResponse<BookResponse> newLaunches(int page, int size) {
        Sort sort = Sort.by(Sort.Order.desc("id"));
        return PageResponse.of(books.findAll(BookSpecifications.flagged("newLaunch"), pageable(page, size, sort)),
                BookResponse::from);
    }

    public BookResponse get(int bookId) {
        return BookResponse.from(find(bookId));
    }

    public List<BookResponse> related(int bookId, int limit) {
        Book book = find(bookId);
        Sort sort = Sort.by(Sort.Order.desc("copiesSold").nullsLast(), Sort.Order.asc("id"));
        return books.findAll(BookSpecifications.relatedTo(book), PageRequest.of(0, Math.min(limit, MAX_PAGE_SIZE), sort))
                .stream().map(BookResponse::from).toList();
    }

    public List<String> categories() {
        return books.findDistinctCategories();
    }

    public PageResponse<AuthorResponse> authors(String q, int page, int size) {
        Pageable pageable = pageable(page, size, Sort.by("name"));
        var result = q == null || q.isBlank()
                ? authors.findAll(pageable)
                : authors.findByNameContainingIgnoreCase(q.trim(), pageable);
        return PageResponse.of(result, AuthorResponse::from);
    }

    public Book find(int bookId) {
        return books.findById(bookId).orElseThrow(() -> ApiException.notFound("Book not found"));
    }

    private static Sort sort(String sortBy) {
        String key = sortBy == null || sortBy.isBlank() ? "relevance" : sortBy.trim().toLowerCase(Locale.ROOT);
        return switch (key) {
            case "relevance" -> Sort.by(Sort.Order.desc("copiesSold").nullsLast(),
                    Sort.Order.desc("rating").nullsLast(), Sort.Order.asc("id"));
            case "price_asc" -> Sort.by(Sort.Order.asc("price"), Sort.Order.asc("id"));
            case "price_desc" -> Sort.by(Sort.Order.desc("price"), Sort.Order.asc("id"));
            case "rating" -> Sort.by(Sort.Order.desc("rating").nullsLast(), Sort.Order.asc("id"));
            default -> throw ApiException.badRequest("INVALID_SORT",
                    "sortBy must be one of relevance, price_asc, price_desc, rating");
        };
    }

    private static Pageable pageable(int page, int size, Sort sort) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE), sort);
    }
}
